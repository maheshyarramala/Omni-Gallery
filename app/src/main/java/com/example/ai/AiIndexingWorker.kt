package com.example.ai

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.TagVaultApplication

/**
 * Battery-aware, storage-aware WorkManager worker that runs bounded offline AI
 * indexing batches without network access.
 */
class AiIndexingWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as? TagVaultApplication ?: return Result.failure()
        val forceAll = inputData.getBoolean(KEY_FORCE_ALL, false)
        return try {
            app.aiCoordinator.runIndexingPass(
                forceAll = forceAll,
                isStopped = { isStopped }
            )
            Result.success()
        } catch (err: Throwable) {
            if (isStopped) Result.success() else Result.retry()
        }
    }

    companion object {
        const val KEY_FORCE_ALL = "force_all"
    }
}
