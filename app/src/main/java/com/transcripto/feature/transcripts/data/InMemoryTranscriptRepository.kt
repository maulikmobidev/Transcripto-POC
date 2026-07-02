package com.transcripto.feature.transcripts.data

import android.util.Log
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.transcripto.core.auth.AuthManager
import com.transcripto.core.data.AppJson
import com.transcripto.core.data.AudioDurationHelper
import com.transcripto.core.domain.DataError
import com.transcripto.core.domain.Result
import com.transcripto.feature.transcripts.domain.TranscriptRemoteDataSource
import com.transcripto.feature.transcripts.domain.TranscriptRepository
import com.transcripto.feature.transcripts.presentation.model.TranscriptAccuracy
import com.transcripto.feature.transcripts.presentation.model.TranscriptCardUi
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class InMemoryTranscriptRepository @Inject constructor(
    private val remoteDataSource: TranscriptRemoteDataSource,
    private val authManager: AuthManager
) : TranscriptRepository {

    private val db by lazy { FirebaseFirestore.getInstance() }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    
    // Local in-memory cache for Guest Mode or offline fallback
    private val guestTranscripts = MutableStateFlow<List<TranscriptCardUi>>(emptyList())

    private val _transcriptionState = MutableStateFlow<com.transcripto.feature.transcripts.domain.TranscriptionState?>(null)
    override val transcriptionState: Flow<com.transcripto.feature.transcripts.domain.TranscriptionState?> = _transcriptionState.asStateFlow()
    
    override fun cancelTranscription() {
        _transcriptionState.value = null
    }

    override suspend fun transcribeFile(
        filePath: String,
        fileName: String,
        onProgress: (completed: Int, total: Int) -> Unit
    ): Result<TranscriptCardUi, DataError> = withContext(Dispatchers.IO) {
        val file = File(filePath)
        if (!file.exists()) {
            val error = DataError.Local.NOT_FOUND
            _transcriptionState.value = com.transcripto.feature.transcripts.domain.TranscriptionState.Error(filePath, error)
            return@withContext Result.Error(error)
        }

        val fileBytes = try {
            file.readBytes()
        } catch (e: Exception) {
            val error = DataError.Local.UNKNOWN
            _transcriptionState.value = com.transcripto.feature.transcripts.domain.TranscriptionState.Error(filePath, error)
            return@withContext Result.Error(error)
        }

        val progressCallback: (Int, Int) -> Unit = { completed, total ->
            val percent = ((completed.toFloat() / total) * 80).toInt()
            _transcriptionState.value = com.transcripto.feature.transcripts.domain.TranscriptionState.Progress(
                filePath = filePath,
                percent = percent,
                completed = completed,
                total = total
            )
            onProgress(completed, total)
        }

        val result = remoteDataSource.transcribeAudio(fileBytes, fileName, filePath, progressCallback)

        return@withContext when (result) {
            is Result.Error -> {
                _transcriptionState.value = com.transcripto.feature.transcripts.domain.TranscriptionState.Error(
                    filePath = filePath,
                    error = result.error
                )
                Result.Error(result.error)
            }
            is Result.Success -> {
                val data = result.data
                val duration = AudioDurationHelper.getDurationFormatted(filePath)

                val speakerCount = if (data.speakerLines.isNotEmpty()) {
                    data.speakerLines.map { it.speakerId }.distinct().size.coerceAtLeast(1)
                } else {
                    1
                }

                val speakerLinesJson = try {
                    AppJson.encodeToString(
                        kotlinx.serialization.builtins.ListSerializer(SerializableSpeakerLine.serializer()),
                        data.speakerLines
                    )
                } catch (e: Exception) {
                    Log.e("InMemoryTranscriptRepo", "Failed to serialize speaker lines: ${e.message}")
                    "[]"
                }

                val newTranscript = TranscriptCardUi(
                    id = UUID.randomUUID().toString(),
                    title = fileName.substringBeforeLast("."),
                    date = SimpleDateFormat("MMMM dd, yyyy", Locale.getDefault()).format(Date()),
                    duration = duration,
                    speakerCount = speakerCount,
                    accuracy = TranscriptAccuracy.HIGH,
                    isCompleted = true,
                    fullText = data.fullText,
                    speakerLinesJson = speakerLinesJson
                )

                val user = authManager.currentUser.value
                if (user != null) {
                    // Save directly to Firestore
                    try {
                        val docData = mapOf(
                            "id" to newTranscript.id,
                            "title" to newTranscript.title,
                            "date" to newTranscript.date,
                            "duration" to newTranscript.duration,
                            "speakerCount" to newTranscript.speakerCount,
                            "accuracy" to newTranscript.accuracy.name,
                            "isCompleted" to newTranscript.isCompleted,
                            "isFeatured" to newTranscript.isFeatured,
                            "featuredLabel" to newTranscript.featuredLabel,
                            "description" to newTranscript.description,
                            "fullText" to newTranscript.fullText,
                            "speakerLinesJson" to newTranscript.speakerLinesJson,
                            "updatedAt" to System.currentTimeMillis(),
                            "deleted" to false
                        )
                        db.collection("users").document(user.uid)
                            .collection("transcripts").document(newTranscript.id)
                            .set(docData).await()
                    } catch (e: Exception) {
                        Log.e("InMemoryTranscriptRepo", "Failed to save to Firestore: ${e.message}", e)
                    }
                } else {
                    // Guest Mode
                    guestTranscripts.value = guestTranscripts.value + newTranscript
                }

                _transcriptionState.value = com.transcripto.feature.transcripts.domain.TranscriptionState.Success(
                    filePath = filePath,
                    transcriptId = newTranscript.id
                )
                Result.Success(newTranscript)
            }
        }
    }

    override fun getTranscriptsFlow(): Flow<List<TranscriptCardUi>> {
        // If logged in, observe Firestore collection, otherwise observe guestTranscripts Flow
        return callbackFlow {
            var listenerRegistration: ListenerRegistration? = null

            val job = launch {
                authManager.currentUser.collectLatest { user ->
                    listenerRegistration?.remove()
                    if (user != null) {
                        listenerRegistration = db.collection("users").document(user.uid)
                            .collection("transcripts")
                            .whereEqualTo("deleted", false)
                            .addSnapshotListener { snapshot, error ->
                                if (error != null) {
                                    Log.e("InMemoryTranscriptRepo", "Firestore listener error", error)
                                    return@addSnapshotListener
                                }
                                if (snapshot != null) {
                                    val list = snapshot.documents.mapNotNull { doc ->
                                        try {
                                            TranscriptCardUi(
                                                id = doc.getString("id") ?: return@mapNotNull null,
                                                title = doc.getString("title") ?: "",
                                                date = doc.getString("date") ?: "",
                                                duration = doc.getString("duration") ?: "",
                                                speakerCount = doc.getLong("speakerCount")?.toInt() ?: 1,
                                                accuracy = TranscriptAccuracy.valueOf(doc.getString("accuracy") ?: "HIGH"),
                                                isCompleted = doc.getBoolean("isCompleted") ?: true,
                                                isFeatured = doc.getBoolean("isFeatured") ?: false,
                                                featuredLabel = doc.getString("featuredLabel"),
                                                description = doc.getString("description"),
                                                fullText = doc.getString("fullText") ?: "",
                                                speakerLinesJson = doc.getString("speakerLinesJson") ?: "[]"
                                            )
                                        } catch (e: Exception) {
                                            Log.e("InMemoryTranscriptRepo", "Failed to parse document: ${e.message}")
                                            null
                                        }
                                    }
                                    trySend(list)
                                }
                            }
                    } else {
                        // Guest mode: emit the guest list flow
                        guestTranscripts.collect { guestList ->
                            trySend(guestList)
                        }
                    }
                }
            }

            awaitClose {
                listenerRegistration?.remove()
                job.cancel()
            }
        }
    }

    override suspend fun getTranscriptById(id: String): TranscriptCardUi? {
        val user = authManager.currentUser.value
        if (user != null) {
            return try {
                val doc = db.collection("users").document(user.uid)
                    .collection("transcripts").document(id)
                    .get().await()
                if (doc.exists() && doc.getBoolean("deleted") != true) {
                    TranscriptCardUi(
                        id = doc.getString("id") ?: id,
                        title = doc.getString("title") ?: "",
                        date = doc.getString("date") ?: "",
                        duration = doc.getString("duration") ?: "",
                        speakerCount = doc.getLong("speakerCount")?.toInt() ?: 1,
                        accuracy = TranscriptAccuracy.valueOf(doc.getString("accuracy") ?: "HIGH"),
                        isCompleted = doc.getBoolean("isCompleted") ?: true,
                        isFeatured = doc.getBoolean("isFeatured") ?: false,
                        featuredLabel = doc.getString("featuredLabel"),
                        description = doc.getString("description"),
                        fullText = doc.getString("fullText") ?: "",
                        speakerLinesJson = doc.getString("speakerLinesJson") ?: "[]"
                    )
                } else {
                    null
                }
            } catch (e: Exception) {
                Log.e("InMemoryTranscriptRepo", "Failed to get transcript: ${e.message}", e)
                null
            }
        } else {
            return guestTranscripts.value.find { it.id == id }
        }
    }

    override suspend fun deleteTranscriptById(id: String) {
        val user = authManager.currentUser.value
        if (user != null) {
            try {
                // Soft delete by updating "deleted" to true in Firestore
                db.collection("users").document(user.uid)
                    .collection("transcripts").document(id)
                    .update("deleted", true, "updatedAt", System.currentTimeMillis()).await()
            } catch (e: Exception) {
                Log.e("InMemoryTranscriptRepo", "Failed to soft delete: ${e.message}", e)
            }
        } else {
            guestTranscripts.value = guestTranscripts.value.filterNot { it.id == id }
        }
    }
}
