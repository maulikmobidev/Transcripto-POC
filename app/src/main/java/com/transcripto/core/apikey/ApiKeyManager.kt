package com.transcripto.core.apikey

import android.content.Context
import android.util.Log
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.google.firebase.firestore.FirebaseFirestore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.tasks.await
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ApiKeyManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val dataStore: DataStore<Preferences>
) {
    companion object {
        private const val TAG = "ApiKeyManager"
        private const val SARVAM_COLLECTION = "sarvam_api_keys"

        private val KEY_ACTIVE_API_KEY = stringPreferencesKey("active_api_key")
        private val KEY_DEVELOPER_API_KEY = stringPreferencesKey("developer_api_key")
        private val KEY_IS_DEVELOPER_MODE = booleanPreferencesKey("is_developer_mode")
    }

    private val db by lazy { FirebaseFirestore.getInstance() }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val isDeveloperMode: StateFlow<Boolean> = dataStore.data
        .map { preferences -> preferences[KEY_IS_DEVELOPER_MODE] ?: false }
        .stateIn(scope, SharingStarted.Eagerly, false)

    val activeKey: StateFlow<String?> = dataStore.data
        .map { preferences -> preferences[KEY_ACTIVE_API_KEY] }
        .stateIn(scope, SharingStarted.Eagerly, null)

    val developerKey: StateFlow<String> = dataStore.data
        .map { preferences -> preferences[KEY_DEVELOPER_API_KEY] ?: "" }
        .stateIn(scope, SharingStarted.Eagerly, "")

    suspend fun initialize() {
        val currentActive = activeKey.value
        if (currentActive.isNullOrBlank()) {
            val fetched = fetchAvailableKeyFromFirestore()
            if (fetched != null) {
                setActiveKey(fetched)
            }
        }
    }

    /**
     * Always reads the key directly from DataStore (not the cached StateFlow)
     * so it works even before the StateFlow has emitted its first value.
     */
    suspend fun getCurrentKey(): String {
        val devMode = dataStore.data.map { it[KEY_IS_DEVELOPER_MODE] ?: false }.first()
        if (devMode) {
            return dataStore.data.map { it[KEY_DEVELOPER_API_KEY] ?: "" }.first()
        }
        val storedKey = dataStore.data.map { it[KEY_ACTIVE_API_KEY] }.first()
        if (!storedKey.isNullOrBlank()) {
            Log.d(TAG, "getCurrentKey → returning stored key from DataStore.")
            return storedKey
        }
        // No key in DataStore yet — try fetching one from Firestore
        Log.d(TAG, "getCurrentKey → no key in DataStore, fetching from Firestore...")
        val fetched = fetchAvailableKeyFromFirestore()
        if (fetched != null) {
            setActiveKey(fetched)
            return fetched
        }
        Log.e(TAG, "getCurrentKey → no key available anywhere.")
        return ""
    }

    suspend fun setActiveKey(key: String) {
        val trimmed = key.trim()
        dataStore.edit { preferences ->
            preferences[KEY_ACTIVE_API_KEY] = trimmed
        }
        Log.d(TAG, "Active API key updated in DataStore")
    }

    suspend fun clearActiveKey() {
        dataStore.edit { preferences ->
            preferences.remove(KEY_ACTIVE_API_KEY)
        }
        Log.d(TAG, "Active API key cleared from DataStore")
    }

    suspend fun setDeveloperKey(key: String) {
        val trimmed = key.trim()
        dataStore.edit { preferences ->
            preferences[KEY_DEVELOPER_API_KEY] = trimmed
        }
        Log.d(TAG, "Developer API key updated in DataStore to: $trimmed")
    }

    suspend fun toggleDeveloperMode() {
        val nextMode = !isDeveloperMode.value
        dataStore.edit { preferences ->
            preferences[KEY_IS_DEVELOPER_MODE] = nextMode
        }
        Log.d(TAG, "Developer mode toggled to: $nextMode")
    }

    suspend fun setDeveloperMode(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[KEY_IS_DEVELOPER_MODE] = enabled
        }
        Log.d(TAG, "Developer mode set to: $enabled")
    }

    /**
     * Deletes the exhausted key from Firestore, and sets the next available key as active.
     * Returns true if a replacement key was successfully set, false otherwise.
     */
    suspend fun handleExhaustedKey(exhaustedKey: String): Boolean {
        val trimmedExhausted = exhaustedKey.trim()
        if (trimmedExhausted.isBlank()) return false
        
        if (isDeveloperMode.value) {
            return false
        }

        try {
            val snapshot = db.collection(SARVAM_COLLECTION)
                .whereEqualTo("key", trimmedExhausted)
                .get()
                .await()
            for (doc in snapshot.documents) {
                db.collection(SARVAM_COLLECTION).document(doc.id).delete().await()
                Log.d(TAG, "Deleted exhausted key '${doc.id}' from Firestore.")
            }
        } catch (e: Exception) {
            Log.e(TAG, "Firestore delete failed for key: ${e.message}", e)
        }

        val nextKey = fetchAvailableKeyFromFirestore()
        return if (nextKey != null) {
            setActiveKey(nextKey)
            Log.d(TAG, "Switched to next available key from Firestore.")
            true
        } else {
            clearActiveKey()
            Log.d(TAG, "No more keys available in Firestore.")
            false
        }
    }

    suspend fun fetchAvailableKeyFromFirestore(): String? {
        return try {
            val snapshot = db.collection(SARVAM_COLLECTION).get().await()
            val doc = snapshot.documents.firstOrNull()
            doc?.getString("key")?.trim()
        } catch (e: Exception) {
            Log.e(TAG, "Failed to fetch replacement key from Firestore: ${e.message}", e)
            null
        }
    }

    /**
     * Adds a new API key to the shared sarvam_api_keys Firestore collection.
     * Name is auto-generated as "Key N" (incremental) by counting existing docs.
     * Sets as active in DataStore ONLY if no active key currently exists.
     */
    suspend fun addKeyToGlobalPool(key: String): Result<Unit> {
        val trimmed = key.trim()
        if (trimmed.isBlank()) return Result.failure(IllegalArgumentException("Key cannot be blank"))
        return try {
            // Auto-generate incremental name: count existing docs → "Key N+1"
            val existingCount = try {
                db.collection(SARVAM_COLLECTION).get().await().size()
            } catch (e: Exception) { 0 }
            val autoName = "Key ${existingCount + 1}"

            val docRef = db.collection(SARVAM_COLLECTION).document()
            val id = docRef.id
            val data = mapOf(
                "id"   to id,
                "name" to autoName,
                "key"  to trimmed
            )
            docRef.set(data).await()
            Log.d(TAG, "Added '$autoName' to Firestore global pool.")

            // Read directly from DataStore to avoid StateFlow race condition
            val currentActive = dataStore.data.map { it[KEY_ACTIVE_API_KEY] }.first()
            if (currentActive.isNullOrBlank()) {
                setActiveKey(trimmed)
                Log.d(TAG, "Set '$autoName' as active key (no prior active key in DataStore).")
            } else {
                Log.d(TAG, "Existing active key retained; '$autoName' added as additional pool key.")
            }

            // Also set as the active developer key if currently in developer mode,
            // so the developer can use the newly added key immediately.
            val devMode = dataStore.data.map { it[KEY_IS_DEVELOPER_MODE] ?: false }.first()
            if (devMode) {
                setDeveloperKey(trimmed)
                Log.d(TAG, "Set '$autoName' as the active developer key.")
            }

            Result.success(Unit)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to add key to global pool: ${e.message}", e)
            Result.failure(e)
        }
    }
}
