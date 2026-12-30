package com.parth.technews.work

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.net.toUri
import com.parth.technews.MainActivity
import com.parth.technews.R
import com.parth.technews.data.Edition
import com.parth.technews.data.Mention
import com.parth.technews.data.Story
import dagger.hilt.android.qualifiers.ApplicationContext
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import javax.inject.Inject

class Notifier @Inject constructor(@ApplicationContext private val context: Context) {
    /** Says the edition is here if the reader wants to hear that, and separately which followed names are in it. */
    fun announce(edition: Edition, mentions: List<Mention>, morning: Boolean) {
        if (!allowed()) return
        val manager = context.getSystemService(NotificationManager::class.java)
        if (mentions.isNotEmpty()) alert(manager, mentions)
        if (!morning) return
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL, context.getString(R.string.channel_name), NotificationManager.IMPORTANCE_DEFAULT)
        )
        val open = PendingIntent.getActivity(
            context, 0, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val count = edition.stories.size
        val notification = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(context.resources.getQuantityString(R.plurals.edition_ready, count, count))
            .setContentText(edition.stories.first().headline)
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        manager.notify(1, notification)
    }

    /** Says that big news came in after the morning edition. */
    fun tellOfEvening(stories: List<Story>) {
        if (!allowed()) return
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(EVENING, context.getString(R.string.evening_title), NotificationManager.IMPORTANCE_DEFAULT)
        )
        // One story opens straight away. Several are at the top of the News tab.
        val open = PendingIntent.getActivity(
            context, 3, MainActivity.open(context, stories.singleOrNull()?.id), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val lines = NotificationCompat.InboxStyle()
        stories.forEach { lines.addLine(it.headline) }
        val notification = NotificationCompat.Builder(context, EVENING)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(context.resources.getQuantityString(R.plurals.evening_ready, stories.size, stories.size))
            .setContentText(stories.first().headline)
            .setStyle(if (stories.size == 1) NotificationCompat.BigTextStyle() else lines)
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        manager.notify(3, notification)
    }

    /** Tells the owner that readers wrote. [latest] is the newest message. */
    fun tellOfFeedback(count: Int, latest: String) {
        if (!allowed()) return
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(NotificationChannel(READERS, context.getString(R.string.readers), NotificationManager.IMPORTANCE_DEFAULT))
        val open = PendingIntent.getActivity(context, 5, MainActivity.openFeedback(context), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val notification = NotificationCompat.Builder(context, READERS)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(context.resources.getQuantityString(R.plurals.readers_wrote, count, count))
            .setContentText(latest)
            .setStyle(NotificationCompat.BigTextStyle().bigText(latest))
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        manager.notify(5, notification)
    }

    /** Warns the owner that the job has not made today's edition. [latest] is the newest one, or null if that couldn't be checked. */
    fun warnOfLateNews(latest: String?) {
        if (!allowed()) return
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(NotificationChannel(LATE, context.getString(R.string.late_title), NotificationManager.IMPORTANCE_DEFAULT))
        val open = PendingIntent.getActivity(context, 4, Intent(Intent.ACTION_VIEW, JOB.toUri()), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val body = if (latest == null) context.getString(R.string.late_unknown_body) else context.getString(R.string.late_body, LocalDate.parse(latest).format(DateTimeFormatter.ofPattern("d MMMM")))
        val notification = NotificationCompat.Builder(context, LATE)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(context.getString(if (latest == null) R.string.late_unknown else R.string.late_now))
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        manager.notify(4, notification)
    }

    private fun allowed() = Build.VERSION.SDK_INT < 33 ||
        context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    private fun alert(manager: NotificationManager, mentions: List<Mention>) {
        manager.createNotificationChannel(
            NotificationChannel(FOLLOWED, context.getString(R.string.channel_followed), NotificationManager.IMPORTANCE_DEFAULT)
        )
        // One story opens straight away. Several are at the top of the News tab.
        val open = PendingIntent.getActivity(
            context, 2, MainActivity.open(context, mentions.singleOrNull()?.story?.id), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val names = mentions.flatMap { it.names }.distinct()
        val title = when (names.size) {
            1 -> context.getString(R.string.followed_one, names[0])
            2 -> context.getString(R.string.followed_two, names[0], names[1])
            else -> context.getString(R.string.followed_more, names[0], names[1], names.size - 2)
        }
        val lines = NotificationCompat.InboxStyle()
        mentions.take(6).forEach { lines.addLine(it.story.headline) }
        val notification = NotificationCompat.Builder(context, FOLLOWED)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(mentions.first().story.headline)
            .setStyle(if (mentions.size == 1) NotificationCompat.BigTextStyle() else lines)
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        manager.notify(2, notification)
    }

    private companion object {
        const val CHANNEL = "morning"
        const val EVENING = "evening"
        const val FOLLOWED = "followed"
        const val LATE = "late"
        const val READERS = "readers"
        const val JOB = "https://github.com/Parth-2024/tech-news-app/actions/workflows/nightly.yml"
    }
}
