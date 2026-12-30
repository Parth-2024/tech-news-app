package com.parth.technews.work

import android.content.Context
import android.os.Build
import androidx.hilt.work.HiltWorker
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.parth.technews.account.Account
import com.parth.technews.data.Downloads
import com.parth.technews.data.RevealClock
import com.parth.technews.data.Settings
import com.parth.technews.data.readEdition
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import java.io.IOException
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged

/**
 * Tells the owner when the job has not made the morning edition in time. The phone checks by itself, so it still works when
 * GitHub's computers or the timer are what failed.
 */
class LateNews @Inject constructor(account: Account, settings: Settings) {
    val wanted: Flow<Boolean> = combine(account.reader, settings.lateAlert) { reader, on -> on && reader?.owner == true }.distinctUntilChanged()

    companion object {
        /** Editions are dated in India. */
        private val India = ZoneId.of("Asia/Kolkata")

        /** The job has had three tries by then. */
        private val Deadline = LocalTime.of(5, 0)

        fun next(now: ZonedDateTime): ZonedDateTime = RevealClock.next(now.withZoneSameInstant(India), Deadline)

        /** Whether an edition should be out by [now] that is newer than [latest]. */
        fun isLate(latest: String, now: ZonedDateTime): Boolean {
            val there = now.withZoneSameInstant(India)
            return there.toLocalTime() >= Deadline && latest < there.toLocalDate().toString()
        }
    }
}

/** Looks at the published edition, not at the phone's copy. */
@HiltWorker
class LateNewsWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val downloads: Downloads,
    private val notifier: Notifier,
) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val latest = try {
            readEdition(downloads.get("news.json")).edition
        } catch (_: IOException) {
            if (runAttemptCount < 3) return Result.retry()
            null
        } catch (_: IllegalArgumentException) {
            null
        }
        if (latest == null || LateNews.isLate(latest, ZonedDateTime.now())) notifier.warnOfLateNews(latest)
        return Result.success()
    }

    companion object {
        fun start(context: Context) {
            val request = OneTimeWorkRequestBuilder<LateNewsWorker>().setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            // Otherwise a sleeping phone may wait hours. Older versions would need a lasting notification for this.
            if (Build.VERSION.SDK_INT >= 31) request.setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
            WorkManager.getInstance(context).enqueueUniqueWork("late", ExistingWorkPolicy.REPLACE, request.build())
        }
    }
}
