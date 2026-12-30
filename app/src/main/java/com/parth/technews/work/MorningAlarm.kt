package com.parth.technews.work

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import com.parth.technews.data.NewsRepository
import com.parth.technews.data.RevealClock
import com.parth.technews.data.Settings
import com.parth.technews.widget.updateWidgets
import dagger.hilt.android.AndroidEntryPoint
import dagger.hilt.android.qualifiers.ApplicationContext
import java.time.LocalDate
import java.time.ZonedDateTime
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** Rings at the reader's time. Exact if they allowed "Alarms & reminders", otherwise about then. */
class MorningAlarm @Inject constructor(@ApplicationContext private val context: Context, private val settings: Settings, private val late: LateNews) {
    private val manager = context.getSystemService(AlarmManager::class.java)

    fun canBeExact(): Boolean = Build.VERSION.SDK_INT < 31 || manager.canScheduleExactAlarms()

    suspend fun set() {
        ring(RING, RevealClock.next(ZonedDateTime.now(), settings.revealTime.first()))
        if (late.wanted.first()) ring(CHECK, LateNews.next(ZonedDateTime.now())) else manager.cancel(intent(CHECK))
    }

    private fun intent(action: String) =
        PendingIntent.getBroadcast(context, 0, Intent(context, MorningReceiver::class.java).setAction(action), PendingIntent.FLAG_IMMUTABLE)

    private fun ring(action: String, time: ZonedDateTime) {
        val at = time.toInstant().toEpochMilli()
        val intent = intent(action)
        if (canBeExact()) {
            try {
                manager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, intent)
                return
            } catch (_: SecurityException) {
                // The permission was taken away a moment ago. Use the approximate alarm.
            }
        }
        manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, intent)
    }

    companion object {
        const val RING = "com.parth.technews.RING"
        const val CHECK = "com.parth.technews.CHECK"
    }
}

/** Handles the alarm, and sets it again after a restart, an update or a clock change. */
@AndroidEntryPoint
class MorningReceiver : BroadcastReceiver() {
    @Inject lateinit var alarm: MorningAlarm
    @Inject lateinit var news: NewsRepository
    @Inject lateinit var notifier: Notifier
    @Inject lateinit var settings: Settings

    override fun onReceive(context: Context, intent: Intent) {
        val rang = intent.action == MorningAlarm.RING
        val pending = goAsync()
        CoroutineScope(Dispatchers.Default).launch {
            try {
                alarm.set()
                if (intent.action == MorningAlarm.CHECK) LateNewsWorker.start(context)
                updateWidgets(context)
                if (rang) {
                    val edition = news.editionAt(ZonedDateTime.now())
                    if (edition?.edition == LocalDate.now().toString()) {
                        notifier.announce(edition, news.mentions(edition), settings.morningAlerts.first())
                        news.markEveningTold(ZonedDateTime.now())
                    } else {
                        DownloadWorker.announceWhenReady(context)
                    }
                }
            } finally {
                pending.finish()
            }
        }
    }
}
