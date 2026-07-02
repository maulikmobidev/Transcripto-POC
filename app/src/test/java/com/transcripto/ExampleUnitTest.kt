package com.transcripto

import com.transcripto.feature.transcripts.data.batch.BatchOutputFile
import com.transcripto.feature.transcripts.data.batch.DiarizedTranscript
import com.transcripto.feature.transcripts.data.batch.TranscriptEntry
import com.transcripto.feature.transcripts.data.batch.JobInitRequest
import com.transcripto.feature.transcripts.data.batch.JobParameters
import com.transcripto.feature.transcripts.data.SerializableSpeakerLine
import com.transcripto.core.apikey.ApiKeyManager
import kotlinx.serialization.json.Json
import kotlinx.coroutines.runBlocking
import org.junit.Test
import org.junit.Assert.*

class ExampleUnitTest {

    private val lenientJson = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
    }

    private val requestJson = Json {
        encodeDefaults = true
        explicitNulls = false
    }

    private fun parseDiarizedTranscript(json: String): DiarizedTranscript {
        return try {
            val output = lenientJson.decodeFromString(BatchOutputFile.serializer(), json)
            val diarized = output.diarizedTranscript
            if (diarized != null && diarized.entries.isNotEmpty()) {
                return diarized
            }

            // Fallback 1: Use timestamps
            val ts = output.timestamps
            if (ts != null && ts.words.isNotEmpty()) {
                val entries = mutableListOf<TranscriptEntry>()
                val words = ts.words
                val starts = ts.startTimeSeconds
                val ends = ts.endTimeSeconds
                for (i in words.indices) {
                    val start = starts.getOrNull(i) ?: 0.0
                    val end = ends.getOrNull(i) ?: 0.0
                    entries.add(
                        TranscriptEntry(
                            speakerId = "1",
                            transcript = words[i],
                            startTimeSeconds = start,
                            endTimeSeconds = end
                        )
                    )
                }
                return DiarizedTranscript(entries = entries)
            }

            // Fallback 2: Use plain transcript
            if (output.transcript.isNotEmpty()) {
                return DiarizedTranscript(
                    entries = listOf(
                        TranscriptEntry(
                            speakerId = "1",
                            transcript = output.transcript,
                            startTimeSeconds = 0.0,
                            endTimeSeconds = 0.0
                        )
                    )
                )
            }

            DiarizedTranscript(entries = emptyList())
        } catch (e: Exception) {
            DiarizedTranscript(entries = emptyList())
        }
    }

    private fun buildSpeakerLines(entries: List<TranscriptEntry>): List<SerializableSpeakerLine> {
        if (entries.isEmpty()) return emptyList()

        val speakerMap = mutableMapOf<String, Int>()
        var nextSpeakerIndex = 0
        val mergedLines = mutableListOf<SerializableSpeakerLine>()

        for (entry in entries) {
            val speakerIndex = speakerMap.getOrPut(entry.speakerId) { nextSpeakerIndex++ }
            val personNumber = speakerIndex + 1
            val displayName = "Speaker $personNumber"
            val initials = "S$personNumber"
            val avatarColorIndex = speakerIndex % 5

            val lastLine = mergedLines.lastOrNull()
            if (lastLine != null && lastLine.speakerId == entry.speakerId) {
                val updatedLine = lastLine.copy(
                    text = "${lastLine.text} ${entry.transcript}".trim(),
                    endTimeSeconds = entry.endTimeSeconds
                )
                mergedLines[mergedLines.lastIndex] = updatedLine
            } else {
                mergedLines.add(
                    SerializableSpeakerLine(
                        speakerId = entry.speakerId,
                        displayName = displayName,
                        initials = initials,
                        avatarColorIndex = avatarColorIndex,
                        text = entry.transcript,
                        startTimeSeconds = entry.startTimeSeconds,
                        endTimeSeconds = entry.endTimeSeconds
                    )
                )
            }
        }
        return mergedLines
    }

    @Test
    fun testNormalParsing() {
        val json = """
{
    "request_id": "20260627_115fd5d7",
    "transcript": "Hello, how are you?",
    "diarized_transcript": {
        "entries": [
            {
                "transcript": "Hello, how are you?",
                "start_time_seconds": 1.0,
                "end_time_seconds": 3.0,
                "speaker_id": "2"
            }
        ]
    }
}
        """.trimIndent()

        val transcript = parseDiarizedTranscript(json)
        assertEquals(1, transcript.entries.size)
        assertEquals("2", transcript.entries[0].speakerId)
        assertEquals("Hello, how are you?", transcript.entries[0].transcript)
        assertEquals(1.0, transcript.entries[0].startTimeSeconds, 0.001)
        assertEquals(3.0, transcript.entries[0].endTimeSeconds, 0.001)
    }

    @Test
    fun testFallbackTimestamps() {
        val json = """
{
    "request_id": "20260627_115fd5d7",
    "transcript": "Hello, how are you?",
    "timestamps": {
        "words": [
            "Hello, how are you?"
        ],
        "start_time_seconds": [
            1.5
        ],
        "end_time_seconds": [
            3.5
        ]
    }
}
        """.trimIndent()

        val transcript = parseDiarizedTranscript(json)
        assertEquals(1, transcript.entries.size)
        assertEquals("1", transcript.entries[0].speakerId)
        assertEquals("Hello, how are you?", transcript.entries[0].transcript)
        assertEquals(1.5, transcript.entries[0].startTimeSeconds, 0.001)
        assertEquals(3.5, transcript.entries[0].endTimeSeconds, 0.001)
    }

    @Test
    fun testFallbackPlainTranscript() {
        val json = """
{
    "request_id": "20260627_115fd5d7",
    "transcript": "Hello, how are you?"
}
        """.trimIndent()

        val transcript = parseDiarizedTranscript(json)
        assertEquals(1, transcript.entries.size)
        assertEquals("1", transcript.entries[0].speakerId)
        assertEquals("Hello, how are you?", transcript.entries[0].transcript)
        assertEquals(0.0, transcript.entries[0].startTimeSeconds, 0.001)
        assertEquals(0.0, transcript.entries[0].endTimeSeconds, 0.001)
    }

    @Test
    fun testMergingSpeakerLines() {
        val entries = listOf(
            TranscriptEntry("2", "Could you introduce yourself?", 9.73, 11.21),
            TranscriptEntry("1", "Yes", 11.21, 12.61),
            TranscriptEntry("1", "I am Moolik, an application developer.", 15.05, 45.05)
        )

        val speakerLines = buildSpeakerLines(entries)

        // Should merge the consecutive "1" entries
        assertEquals(2, speakerLines.size)

        // First speaker line (Speaker 1)
        assertEquals("2", speakerLines[0].speakerId)
        assertEquals("Speaker 1", speakerLines[0].displayName)
        assertEquals("Could you introduce yourself?", speakerLines[0].text)
        assertEquals(9.73, speakerLines[0].startTimeSeconds, 0.001)
        assertEquals(11.21, speakerLines[0].endTimeSeconds, 0.001)

        // Second speaker line (Speaker 2)
        assertEquals("1", speakerLines[1].speakerId)
        assertEquals("Speaker 2", speakerLines[1].displayName)
        assertEquals("Yes I am Moolik, an application developer.", speakerLines[1].text)
        assertEquals(11.21, speakerLines[1].startTimeSeconds, 0.001)
        assertEquals(45.05, speakerLines[1].endTimeSeconds, 0.001)
    }

    @Test
    fun testJobInitRequestSerialization() {
        val requestDefault = JobInitRequest(
            jobParameters = JobParameters()
        )

        // Using standard AppJson (encodeDefaults = false)
        val defaultJsonStr = lenientJson.encodeToString(JobInitRequest.serializer(), requestDefault)
        assertFalse(defaultJsonStr.contains("with_diarization"))
        assertFalse(defaultJsonStr.contains("num_speakers"))

        val requestWithSpeakers = JobInitRequest(
            jobParameters = JobParameters(
                withDiarization = true,
                numSpeakers = 2
            )
        )

        // Using requestJson (encodeDefaults = true)
        val requestJsonStr = requestJson.encodeToString(JobInitRequest.serializer(), requestWithSpeakers)
        assertTrue(requestJsonStr.contains("with_diarization"))
        assertTrue(requestJsonStr.contains("num_speakers"))
        assertTrue(requestJsonStr.contains("\"with_diarization\":true"))
        assertTrue(requestJsonStr.contains("\"num_speakers\":2"))

        // Auto-detection serialization
        val requestAuto = JobInitRequest(
            jobParameters = JobParameters(
                withDiarization = true,
                numSpeakers = null
            )
        )
        val requestAutoStr = requestJson.encodeToString(JobInitRequest.serializer(), requestAuto)
        assertTrue(requestAutoStr.contains("with_diarization"))
        assertFalse(requestAutoStr.contains("num_speakers"))
    }

    @Test
    fun testSarvamWebTranscriptParsing() {
        val json = """
{
    "request_id": "20260629_db087a25-1a60-460e-a5f3-f0d904beed19",
    "transcript": "સબસ્ક્રાઇબ કરો આ ચેનલને. મારા બાપા શું કામ બોખલાયા છે યાર? એ તું સીધી નાહવા જા તો ઊભી થા ચલ. અરે યાર ચાલ ચાલ ચાલ ચાલ ચાલ ચાલ એ બહાર નીકળ સીકણ ભાઈ કાય યુ એટલું ચાલ લે યાર એ બહાર નીકળ છે કે ના ચાલે યાર અંદરથી બંધ કર દે છે હો. શું છે? મને સોલિડ આઈટમ છે. અરે યાર મારી ઉપર ના ચડીશ, પાંચ મિનિટ ઊંઘવા દે, જે કંઈ બી કેવું હોય એ વિરેન જઈને કે યાર. બે વિરલ્યા હા. મને એક ફાઈન આઈડિયા આવ્યો છે. બસ. આપણે છે ને આને ઊંઘની ગોળી આપી દઈએ. બે ગાન ચક્કર હમ. ઓલરેડી એની બુદ્ધિ બેર મારી ગઈ છે, આપણે આને ઊંઘની દવા આપીશું ને કંઈ આડ અસર થઈ તો ધંધે લાગીશું લા. ના ના ના ઊંઘની ગોળીથી એવું કંઈ નહીં થાય. ઊંઘની ગોળીથી છે ને એને ખાલી ઊંઘ જ આવી જશે. હું સાચું કહું છું આપણે છે ને એને ઊંઘની ગોળી આપીએ. બે નવપાસકું બંધ થા. એ આમાં નવપાસ ક્યાંથી આવ્યું? બે તારો બાપો સાયન્સ ભણેલો છે. એ સાયન્સ ક્યાંથી આવ્યું આમાં? બે તું ચૂપ થા રે, બે ચૂપ થા, હું તને કહીશ. તું શું કરતા? હું તને કહી દઉં છું હવે તું ચોક કર્યા નહીં તો. હવે તો જો કઈ આ રે કર બોલો આ દરવાજો કેમ ખુલ્લો? મનિયો ક્યાં ગયો? મહારાજ, મારા શાળાને આશીર્વાદ આપો અને હા જમ્યા વગર જવાનું નથી. Radhe Radhe"
}
        """.trimIndent()

        val transcript = parseDiarizedTranscript(json)
        assertEquals(1, transcript.entries.size)
        assertEquals("1", transcript.entries[0].speakerId)
        assertTrue(transcript.entries[0].transcript.startsWith("સબસ્ક્રાઇબ કરો આ ચેનલને."))
        assertTrue(transcript.entries[0].transcript.endsWith("Radhe Radhe"))
        assertEquals(0.0, transcript.entries[0].startTimeSeconds, 0.001)
        assertEquals(0.0, transcript.entries[0].endTimeSeconds, 0.001)

        val speakerLines = buildSpeakerLines(transcript.entries)
        assertEquals(1, speakerLines.size)
        assertEquals("Speaker 1", speakerLines[0].displayName)
        assertTrue(speakerLines[0].text.startsWith("સબસ્ક્રાઇબ કરો આ ચેનલને."))
    }

    @Test
    fun testUploadUrlsParsing() {
        val json = """
{
    "job_id": "20260629_3bada330-d8f9-4bc6-8a2d-3fda2b382162",
    "job_state": "Accepted",
    "upload_urls": {
        "vidssave.com Koi Nu Kari Nakhe Aenu Nathi _ Shu Thayu_ _ Malhar Thakar _ Yash Soni _ Funny Comedy Scenes 48KBPS.mp3": {
            "file_url": "https://appsprodpublicsa.blob.core.windows.net/bulk-upload-storage/jobs/2026-06-29/SPEECH_TO_TEXT_BULK/3bada330-d8f9-4bc6-8a2d-3fda2b382162/inputs/vidssave.com%20Koi%20Nu%20Kari%20Nakhe%20Aenu%20Nathi%20_%20Shu%20Thayu_%20_%20Malhar%20Thakar%20_%20Yash%20Soni%20_%20Funny%20Comedy%20Scenes%2048KBPS.mp3?se=2026-06-29T07%3A04%3A34Z&sp=w&sv=2025-05-05&sr=b&sig=p3giG%2BW5%2Bm11i2Llq0j6NSxQXRaFK3sRkNVEjSANTes%3D",
            "file_metadata": null
        }
    },
    "storage_container_type": "Azure_V1"
}
        """.trimIndent()

        val response = lenientJson.decodeFromString(
            com.transcripto.feature.transcripts.data.batch.UploadFilesResponse.serializer(),
            json
        )
        assertEquals("20260629_3bada330-d8f9-4bc6-8a2d-3fda2b382162", response.jobId)
        assertEquals("Accepted", response.jobState)
        assertEquals("Azure_V1", response.storageContainerType)
        assertEquals(1, response.uploadUrls.size)
        
        val key = "vidssave.com Koi Nu Kari Nakhe Aenu Nathi _ Shu Thayu_ _ Malhar Thakar _ Yash Soni _ Funny Comedy Scenes 48KBPS.mp3"
        assertTrue(response.uploadUrls.containsKey(key))
        assertNotNull(response.uploadUrls[key])
        assertTrue(response.uploadUrls[key]!!.fileUrl.contains("vidssave.com%20Koi%20Nu%20Kari%20Nakhe%20Aenu%20Nathi"))
    }

    @Test
    fun testDownloadUrlsParsing() {
        val json = """
{
    "job_id": "20260629_3bada330-d8f9-4bc6-8a2d-3fda2b382162",
    "job_state": "Completed",
    "download_urls": {
        "0.json": {
            "file_url": "https://appsprodpublicsa.blob.core.windows.net/bulk-upload-storage/jobs/2026-06-29/SPEECH_TO_TEXT_BULK/3bada330-d8f9-4bc6-8a2d-3fda2b382162/outputs/0.json?se=2026-06-29T07%3A05%3A36Z&sp=r&sv=2025-05-05&sr=b&sig=yZaSGH/I/xvkVfohLaJfgKOLUXwDgr19zTXRV9Mh7s4%3D",
            "file_metadata": null
        }
    },
    "storage_container_type": "Azure_V1"
}
        """.trimIndent()

        val response = lenientJson.decodeFromString(
            com.transcripto.feature.transcripts.data.batch.DownloadFilesResponse.serializer(),
            json
        )
        assertEquals("20260629_3bada330-d8f9-4bc6-8a2d-3fda2b382162", response.jobId)
        assertEquals("Completed", response.jobState)
        assertEquals("Azure_V1", response.storageContainerType)
        assertEquals(1, response.downloadUrls.size)
        assertTrue(response.downloadUrls.containsKey("0.json"))
        assertEquals(
            "https://appsprodpublicsa.blob.core.windows.net/bulk-upload-storage/jobs/2026-06-29/SPEECH_TO_TEXT_BULK/3bada330-d8f9-4bc6-8a2d-3fda2b382162/outputs/0.json?se=2026-06-29T07%3A05%3A36Z&sp=r&sv=2025-05-05&sr=b&sig=yZaSGH/I/xvkVfohLaJfgKOLUXwDgr19zTXRV9Mh7s4%3D",
            response.downloadUrls["0.json"]!!.fileUrl
        )
    }}