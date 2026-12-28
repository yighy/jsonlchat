package com.yighy.jsonlchat.script

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.yighy.jsonlchat.MainApplication
import kotlinx.coroutines.flow.first
import java.util.concurrent.TimeUnit

/** Another attempt at getting an answer, see [nextStep]. */
class ReplyWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val app = applicationContext as MainApplication
        val uri = inputData.getString(CHANNEL_URI) ?: return Result.failure()
        val name = inputData.getString(CHANNEL_NAME) ?: return Result.failure()
        app.scriptRunner.launchReply(uri, name, inputData.getInt(ATTEMPT, 1))
        return Result.success()
    }

    companion object {
        const val CHANNEL_URI = "channelUri"
        const val CHANNEL_NAME = "channelName"
        const val ATTEMPT = "attempt"
    }
}

/**
 * Looks for messages whose writer sent no broadcast, and lets the scripts speak first. Runs at
 * the shortest period Android allows, and survives a restart of the phone.
 */
class PeriodicWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val app = applicationContext as MainApplication
        app.messageWatcher.scan()

        val now = System.currentTimeMillis()
        val last = app.settingsRepository.lastCheckAt.first()
        // A clock set back must not stop the checks
        if (now - last !in 0 until CHECK_EVERY_MS) {
            app.settingsRepository.setLastCheckAt(now)
            app.scriptRunner.runChecks()
        }
        return Result.success()
    }

    companion object {
        private const val NAME = "background"

        // A little under 30 minutes, as the period drifts and every second run should do it
        private const val CHECK_EVERY_MS = 25 * 60_000L

        fun schedule(context: Context, wanted: Boolean) {
            val manager = WorkManager.getInstance(context)
            if (wanted) {
                val work = PeriodicWorkRequestBuilder<PeriodicWorker>(15, TimeUnit.MINUTES).build()
                manager.enqueueUniquePeriodicWork(NAME, ExistingPeriodicWorkPolicy.KEEP, work)
            } else {
                manager.cancelUniqueWork(NAME)
            }
        }
    }
}
