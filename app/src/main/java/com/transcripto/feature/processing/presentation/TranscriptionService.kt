package com.transcripto.feature.processing.presentation

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.transcripto.MainActivity
import com.transcripto.core.domain.Result
import com.transcripto.feature.transcripts.domain.TranscriptRepository
import com.transcripto.R
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.io.File
import javax.inject.Inject

@AndroidEntryPoint
class TranscriptionService : Service() {

    @Inject
    lateinit var transcriptRepository: TranscriptRepository

    private val serviceJob = SupervisorJob()
    private val serviceScope = CoroutineScope(Dispatchers.Main + serviceJob)

    private val notificationId = 1001
    private val channelId = "transcription_channel"

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
    }

    companion object {
        private var currentlyTranscribingFilePath: String? = null
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val filePath = intent?.getStringExtra("filePath")
        if (filePath != null) {
            if (currentlyTranscribingFilePath == filePath) {
                return START_NOT_STICKY
            }
            currentlyTranscribingFilePath = filePath

            val notification = createProgressNotification(0)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(
                    notificationId,
                    notification,
                    android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
                )
            } else {
                startForeground(notificationId, notification)
            }
            transcribeInBackground(filePath)
        } else {
            stopSelf()
        }
        return START_NOT_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        super.onDestroy()
        serviceJob.cancel()
        currentlyTranscribingFilePath = null
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.cancel(notificationId)
    }

    private fun transcribeInBackground(filePath: String) {
        serviceScope.launch {
            val file = File(filePath)
            val name = file.name
            val result = transcriptRepository.transcribeFile(filePath, name) { completed, total ->
                val percent = ((completed.toFloat() / total) * 80).toInt()
                updateNotificationProgress(percent)
            }

            when (result) {
                is Result.Success -> {
                    if (!com.transcripto.TranscriptoApp.isAppInForeground) {
                        showCompletionNotification(result.data.id, name)
                    }
                }
                is Result.Error -> {
                    if (!com.transcripto.TranscriptoApp.isAppInForeground) {
                        val reason = if (result.error == com.transcripto.core.domain.DataError.Network.NO_INTERNET) {
                            "No internet connection."
                        } else {
                            "An error occurred."
                        }
                        showErrorNotification(name, reason)
                    }
                }
            }
            currentlyTranscribingFilePath = null
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                stopForeground(STOP_FOREGROUND_REMOVE)
            } else {
                stopForeground(true)
            }
            stopSelf()
        }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                channelId,
                "Transcription Progress",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Shows progress of background audio transcriptions"
            }
            val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            manager.createNotificationChannel(channel)
        }
    }

    private fun createProgressNotification(progress: Int): Notification {
        val intent = Intent(this, MainActivity::class.java).apply {
            putExtra("filePath", currentlyTranscribingFilePath ?: "")
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            this,
            1002,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, channelId)
            .setContentTitle("Transcribing Audio")
            .setContentText("Progress: $progress%")
            .setSmallIcon(R.drawable.ic_transcripto_app)
            .setProgress(100, progress, false)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(pendingIntent)
            .build()
    }

    private fun updateNotificationProgress(progress: Int) {
        val notification = createProgressNotification(progress)
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.notify(notificationId, notification)
    }

    private fun showCompletionNotification(transcriptId: String, fileName: String) {
        val intent = Intent(this, MainActivity::class.java).apply {
            putExtra("transcriptId", transcriptId)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        }
        val pendingIntent = PendingIntent.getActivity(
            this,
            0,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(this, channelId)
            .setContentTitle("Transcription Complete")
            .setContentText("Your transcript is done, please tap to view.")
            .setSmallIcon(R.drawable.ic_transcripto_app)
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            .build()

        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.notify(2002, notification)
    }

    private fun showErrorNotification(fileName: String, reason: String) {
        val notification = NotificationCompat.Builder(this, channelId)
            .setContentTitle("Transcription Failed")
            .setContentText("$reason Failed to transcribe $fileName.")
            .setSmallIcon(R.drawable.ic_transcripto_app)
            .setAutoCancel(true)
            .build()

        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.notify(2003, notification)
    }
}
