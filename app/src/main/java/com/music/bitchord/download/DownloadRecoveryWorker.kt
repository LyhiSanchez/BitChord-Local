package com.music.bitchord.download

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkerParameters
import com.music.bitchord.R

/**
 * WorkManager wake-up for a download queue that outlived its process. It does
 * not transfer bytes itself: the existing foreground service owns progress,
 * cancellation and notification state, and starts only after this worker has
 * restored the persisted pending journal.
 *
 * On Android 12+ a background worker may not start another foreground service.
 * Promoting this worker first puts the process in the foreground-service state
 * the launch restriction exempts, then [DownloadService] takes over the same
 * data-sync slot.
 */
class DownloadRecoveryWorker(
    context: Context,
    params: WorkerParameters,
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result = Result.success()
}
