package com.parth.technews.work

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.parth.technews.account.AccountSync
import com.parth.technews.data.NewsRepository
import com.parth.technews.data.Settings
import com.parth.technews.widget.updateWidgets
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import com.parth.technews.data.RevealClock
import java.time.Duration
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.flow.first

/** Downloads the latest files, and tells of an evening update that came with them. With [NOTIFY], also announces today's edition once it is here. */
@HiltWorker
class DownloadWorker @AssistedInject constructor(
    @Assisted private val context: Context,
    @Assisted params: WorkerParameters,
    private val news: NewsRepository,
    private val notifier: Notifier,
    private val settings: Settings,
    private val account: AccountSync,
    private val readers: ReaderFeedback,
) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        account.sync()
        val complete = news.refresh()
        updateWidgets(context)
        readers.check()
        if (inputData.getBoolean(NOTIFY, false)) {
            val edition = news.editionAt(ZonedDateTime.now())
            if (edition?.edition == LocalDate.now().toString()) {
                notifier.announce(edition, news.mentions(edition), settings.morningAlerts.first())
                news.markEveningTold(ZonedDateTime.now())
                return Result.success()
            }
            return if (runAttemptCount < 5) Result.retry() else Result.failure()
        }
        val evening = news.eveningNews(ZonedDateTime.now())
        if (evening.isNotEmpty()) {
            notifier.tellOfEvening(evening)
            news.markEveningTold(ZonedDateTime.now())
        }
        return if (complete || runAttemptCount >= 3) Result.success() else Result.retry()
    }

    companion object {
        private const val NOTIFY = "notify"
        private val online = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()

        /** Every few hours, so the overnight edition is on the phone well before morning. */
        fun schedule(context: Context) {
            val request = PeriodicWorkRequestBuilder<DownloadWorker>(3, TimeUnit.HOURS).setConstraints(online).build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork("download", ExistingPeriodicWorkPolicy.KEEP, request)
            // The job looks for an evening update at 18:17 and 19:17 in India, and can start late.
            val now = ZonedDateTime.now()
            val wait = Duration.between(now, RevealClock.next(now.withZoneSameInstant(ZoneId.of("Asia/Kolkata")), LocalTime.of(19, 30)))
            val evening = PeriodicWorkRequestBuilder<DownloadWorker>(1, TimeUnit.DAYS).setInitialDelay(wait).setConstraints(online).build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork("evening", ExistingPeriodicWorkPolicy.KEEP, evening)
        }

        fun announceWhenReady(context: Context) {
            val request = OneTimeWorkRequestBuilder<DownloadWorker>()
                .setConstraints(online).setInputData(workDataOf(NOTIFY to true)).build()
            WorkManager.getInstance(context).enqueueUniqueWork("announce", ExistingWorkPolicy.REPLACE, request)
        }
    }
}
