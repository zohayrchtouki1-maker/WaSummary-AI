package com.wasummary.ai.worker

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.wasummary.ai.WaSummaryApp
import com.wasummary.ai.ai.SummaryOutcome

class SummaryWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val app = applicationContext as WaSummaryApp
        return when (val outcome = app.summaryCoordinator.runSummary(postNotification = true)) {
            is SummaryOutcome.Success -> Result.success()
            SummaryOutcome.NoPendingMessages -> Result.success()
            is SummaryOutcome.Error -> {
                if (outcome.isRetryable && runAttemptCount < 3) {
                    Result.retry()
                } else {
                    Result.failure()
                }
            }
        }
    }
}
