package com.kubrobe.kubrocards.data

import android.content.Context
import androidx.glance.appwidget.updateAll
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.kubrobe.kubrocards.core.Srs
import com.kubrobe.kubrocards.widget.CardWidget
import java.util.concurrent.TimeUnit

/** Sends widget reviews and minutes to your tracker and pulls fresh cards. Runs hourly and soon after you grade. */
class SyncWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val ok = syncNow(applicationContext)
        return if (ok || runAttemptCount >= 3) Result.success() else Result.retry()
    }

    companion object {
        private const val PERIODIC = "kubro-sync-hourly"
        private const val SOON = "kubro-sync-soon"
        private val online = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()

        /** One sync, used by the worker and by the app's "Sync now" button. Returns true when it worked. */
        suspend fun syncNow(context: Context): Boolean {
            val store = Store.get(context)
            if (!store.isSetUp) return false
            val before = store.state.value
            val reviews = before.pendingReviews
            val study = before.pendingStudy
            val ok = try {
                val res = Api.sync(store.syncUrl, store.appKey, reviews, Srs.studyToSend(study))
                val data = res.data ?: throw IllegalStateException("No cards came back.")
                store.update { s ->
                    // keep anything graded while the request was on its way
                    val left = s.copy(
                        pendingReviews = s.pendingReviews.drop(reviews.size),
                        // minutes added to a sent day meanwhile stay; only what was sent is taken off
                        pendingStudy = s.pendingStudy.mapIndexedNotNull { i, item ->
                            if (i >= study.size) item
                            else (item.minutes - study[i].minutes).let { rest -> if (rest > 1e-6) item.copy(minutes = rest) else null }
                        },
                    )
                    Srs.applyServer(left, data, res.summary, System.currentTimeMillis())
                }
                true
            } catch (e: Exception) {
                store.update { it.copy(lastError = e.message ?: e.javaClass.simpleName) }
                false
            }
            CardWidget().updateAll(context)
            if (ok && store.state.value.pendingReviews.isNotEmpty()) scheduleSoon(context)
            return ok
        }

        fun schedulePeriodic(context: Context) {
            val req = PeriodicWorkRequestBuilder<SyncWorker>(1, TimeUnit.HOURS)
                .setConstraints(online)
                .build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(PERIODIC, ExistingPeriodicWorkPolicy.KEEP, req)
        }

        /** Sync a little after grading, so a quick run of cards goes up in one request. */
        fun scheduleSoon(context: Context) {
            val req = OneTimeWorkRequestBuilder<SyncWorker>()
                .setConstraints(online)
                .setInitialDelay(20, TimeUnit.SECONDS)
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 1, TimeUnit.MINUTES)
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(SOON, ExistingWorkPolicy.KEEP, req)
        }
    }
}
