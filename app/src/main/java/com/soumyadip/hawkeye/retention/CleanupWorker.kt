package com.soumyadip.hawkeye.retention

import android.content.Context
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.soumyadip.hawkeye.classifier.ClassifierConfigRepository
import com.soumyadip.hawkeye.data.AppDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class CleanupWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        try {
            val context = applicationContext
            
            // Check if retention is disabled completely. Even if it is,
            // we should not delete any records manually, but we still respect
            // any existing expiresAtMillis on rows? Wait, if they disabled it,
            // we just skip the worker completely. Let's keep that logic.
            val configRepo = ClassifierConfigRepository(context)
            val retentionDays = configRepo.getConfig().retentionDays
            if (retentionDays <= 0) {
                Log.d(TAG, "Database retention is disabled (retentionDays = $retentionDays). Skipping cleanup.")
                return@withContext Result.success()
            }

            val currentTime = System.currentTimeMillis()
            val dao = AppDatabase.getDatabase(context).urgentMessageDao()
            val deletedCount = dao.deleteExpiredMessages(currentTime)

            Log.d(
                TAG,
                "Auto-retention cleanup complete: Deleted $deletedCount expired messages (currentTime: $currentTime).",
            )
            Result.success()
        } catch (e: Exception) {
            Log.e(TAG, "Error performing auto-retention database cleanup: ${e.message}", e)
            Result.retry()
        }
    }

    companion object {
        private const val TAG = "HawkEyeCleanupWorker"
    }
}
