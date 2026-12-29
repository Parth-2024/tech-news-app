package com.parth.technews.widget

import android.content.Context
import android.text.format.DateFormat
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.appWidgetBackground
import androidx.glance.appwidget.lazy.LazyColumn
import androidx.glance.appwidget.lazy.items
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.layout.Column
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.padding
import androidx.glance.material3.ColorProviders
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import com.parth.technews.MainActivity
import com.parth.technews.R
import com.parth.technews.data.Headlines
import com.parth.technews.data.NewsRepository
import com.parth.technews.data.Story
import com.parth.technews.data.minutes
import com.parth.technews.ui.Dark
import com.parth.technews.ui.Light
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.flow.first

/** The day's headlines on the home screen. */
class HeadlinesWidget : GlanceAppWidget() {
    @EntryPoint
    @InstallIn(SingletonComponent::class)
    interface Parts {
        fun news(): NewsRepository
    }

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val headlines = EntryPointAccessors.fromApplication(context, Parts::class.java).news().headlines(minutes())
        val first = headlines.first()
        provideContent {
            // An update can reuse this content, so it listens for changes instead of reading once.
            val now by headlines.collectAsState(first)
            GlanceTheme(ColorProviders(Light, Dark)) { Content(now) }
        }
    }
}

class HeadlinesReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget = HeadlinesWidget()
}

suspend fun updateWidgets(context: Context) = HeadlinesWidget().updateAll(context)

@Composable
private fun Content(headlines: Headlines) {
    val context = LocalContext.current
    val edition = headlines.edition
    val openApp = actionStartActivity(MainActivity.open(context))
    Column(
        GlanceModifier.fillMaxSize().appWidgetBackground().background(ImageProvider(R.drawable.widget_background)).padding(top = 4.dp).clickable(openApp),
    ) {
        Column(GlanceModifier.fillMaxWidth().padding(16.dp, 10.dp, 16.dp, 6.dp).clickable(openApp)) {
            Text(context.getString(R.string.app_name), style = TextStyle(GlanceTheme.colors.onSurface, 16.sp, FontWeight.Medium), maxLines = 1)
            if (edition != null) Text(context.dayText(edition.edition), style = TextStyle(GlanceTheme.colors.onSurfaceVariant, 13.sp), maxLines = 1)
        }
        if (edition != null) {
            LazyColumn(GlanceModifier.fillMaxSize()) { items(edition.stories) { Headline(it) } }
        } else {
            val arrivesAt = headlines.arrivesAt
            Text(
                if (arrivesAt != null) context.getString(R.string.widget_waiting, context.clockText(arrivesAt)) else context.getString(R.string.widget_empty),
                GlanceModifier.padding(horizontal = 16.dp), TextStyle(GlanceTheme.colors.onSurfaceVariant, 14.sp),
            )
        }
    }
}

@Composable
private fun Headline(story: Story) {
    Column(
        GlanceModifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)
            .clickable(actionStartActivity(MainActivity.open(LocalContext.current, story.id))),
    ) {
        Text(story.topic, style = TextStyle(GlanceTheme.colors.onSurfaceVariant, 12.sp), maxLines = 1)
        Text(story.headline, style = TextStyle(GlanceTheme.colors.onSurface, 15.sp, FontWeight.Medium), maxLines = 3)
    }
}

private fun Context.dayText(date: String): String =
    LocalDate.parse(date).format(DateTimeFormatter.ofPattern("EEEE d MMMM", resources.configuration.locales[0]))

private fun Context.clockText(time: LocalTime): String =
    time.format(DateTimeFormatter.ofPattern(if (DateFormat.is24HourFormat(this)) "HH:mm" else "h:mm a", resources.configuration.locales[0]))
