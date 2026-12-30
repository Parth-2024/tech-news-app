package com.parth.technews.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.parth.technews.audio.Listening
import com.parth.technews.audio.StoryPlayer
import com.parth.technews.data.AppUpdate
import com.parth.technews.data.Edition
import com.parth.technews.data.ModelGuide
import com.parth.technews.data.NewsRepository
import com.parth.technews.data.Settings
import com.parth.technews.data.Story
import com.parth.technews.data.Telling
import com.parth.technews.data.WeekRecap
import com.parth.technews.data.minutes
import com.parth.technews.work.MorningAlarm
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.LocalDate
import java.time.LocalTime
import javax.inject.Inject
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class MainState(
    val loaded: Boolean = false,
    /** A refresh the reader asked for is running. */
    val refreshing: Boolean = false,
    /** The last download failed. */
    val failed: Boolean = false,
    val edition: Edition? = null,
    /** Earlier editions, newest first. */
    val past: List<Edition> = emptyList(),
    /** Topics whose stories come first. */
    val favourites: Set<String> = emptySet(),
    /** Names whose stories come before that. */
    val followed: Set<String> = emptySet(),
    /** Today's edition is due but isn't on the phone. */
    val late: Boolean = false,
    /** An edition is on the phone but its time hasn't come. */
    val waiting: Boolean = false,
    val saved: List<Story> = emptyList(),
    val guide: ModelGuide? = null,
    val time: LocalTime = LocalTime.of(7, 0),
    val timeChosen: Boolean = true,
    /** A newer version of the app, unless the reader put it off today. */
    val update: AppUpdate? = null,
    /** The weekly recap, or null before the first one. */
    val week: WeekRecap? = null,
    /** The reader hasn't opened or put away [week]. */
    val weekNew: Boolean = false,
    /** A newer version, also after "Not now". */
    val newest: AppUpdate? = null,
    /** What is being read aloud, or null. */
    val listening: Listening? = null,
) {
    val savedIds: Set<String> = saved.mapTo(HashSet()) { it.id }
}

sealed interface Action {
    /** [byUser] says whether a failure is worth a message. */
    data class Refresh(val byUser: Boolean) : Action
    data class Save(val story: Story) : Action
    data class Unsave(val story: Story) : Action
    data class SetTime(val time: LocalTime) : Action
    data class Shown(val edition: Edition) : Action
    data class SetFavourite(val topic: String, val on: Boolean) : Action
    data class Follow(val name: String) : Action
    data class Unfollow(val name: String) : Action
    data class OpenStory(val id: String) : Action

    /** Another story in the timeline on a story page. */
    data class OpenTelling(val telling: Telling) : Action
    /** Plays the story, or pauses or resumes it if it's already on. */
    data class Listen(val story: Story) : Action
    /** The same for only the headlines of [edition]. */
    data class ListenToHeadlines(val edition: Edition) : Action
    /** Reads [stories] in a row, or pauses or resumes if [key] is already on. */
    data class ListenToAll(val key: String, val stories: List<Story>) : Action
    data object PlayOrPause : Action
    data object NextStory : Action
    data object PreviousStory : Action
    data object StopListening : Action
    data class SetSpeed(val speed: Float) : Action
    data class WeekSeen(val week: String) : Action
    data object RestartListening : Action
    data object PutOffUpdate : Action
    data object AlarmAccessChanged : Action
}

@HiltViewModel
class MainViewModel @Inject constructor(
    private val news: NewsRepository,
    private val settings: Settings,
    private val alarm: MorningAlarm,
    private val player: StoryPlayer,
) : ViewModel() {
    private data class Work(val running: Boolean = false, val byUser: Boolean = false, val failed: Boolean = false, val finishedAt: Long = 0)

    private val work = MutableStateFlow(Work())
    private val failures = Channel<Unit>(Channel.CONFLATED)

    /** One item each time a refresh the reader asked for fails. */
    val refreshFailed = failures.receiveAsFlow()

    val listenFailed = player.failed

    private val lost = Channel<Unit>(Channel.CONFLATED)

    /** One item each time a story in a timeline can't be fetched. */
    val tellingFailed = lost.receiveAsFlow()

    private val opened = Channel<Story>(Channel.CONFLATED)

    /** Stories to open because their headline was tapped in the widget, an alert, the player or a timeline. */
    val storyOpened = opened.receiveAsFlow()

    // Ticks on the minute, so an edition appears by itself while the app is open.
    private val clock = minutes()

    private val page = combine(news.edition(clock), news.hasEdition, clock) { edition, hasAny, now -> Triple(edition, hasAny, now) }
    private data class Choices(val time: LocalTime, val timeChosen: Boolean, val favourites: Set<String>, val followed: Set<String>, val weekSeen: String?)

    private val choices = combine(settings.revealTime, settings.timeChosen, settings.favourites, settings.followed, settings.weekSeen, ::Choices)
    private data class Update(val newest: AppUpdate?, val shown: AppUpdate?)

    private val update = combine(news.update(), settings.updatePutOff, clock) { update, putOff, now -> Update(update, update.takeIf { putOff != now.toLocalDate() }) }
    private data class Files(val guide: ModelGuide?, val update: Update, val editions: List<Edition>, val week: WeekRecap?)

    private val files = combine(news.guide, update, news.editions, news.week(clock), ::Files)

    private val content = combine(page, news.saved, files, choices, work) { (edition, hasAny, now), saved, (guide, update, editions, week), (time, chosen, favourites, followed, weekSeen), work ->
        MainState(
            loaded = true,
            refreshing = work.running && work.byUser,
            failed = work.failed,
            edition = edition,
            past = edition?.let { shown -> editions.filter { it.edition < shown.edition } }.orEmpty(),
            favourites = favourites,
            followed = followed,
            late = edition != null && now.toLocalTime() >= time && LocalDate.parse(edition.edition) < now.toLocalDate(),
            waiting = edition == null && hasAny,
            saved = saved,
            guide = guide,
            time = time,
            timeChosen = chosen,
            update = update.shown,
            newest = update.newest,
            week = week,
            weekNew = week != null && week.week != weekSeen,
        )
    }

    val state = combine(content, player.listening) { content, listening -> content.copy(listening = listening) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), MainState())

    fun onAction(action: Action) {
        when (action) {
            is Action.Refresh -> refresh(action.byUser)
            is Action.Save -> viewModelScope.launch { news.save(action.story, System.currentTimeMillis()) }
            is Action.Unsave -> viewModelScope.launch { news.unsave(action.story.id) }
            is Action.SetTime -> viewModelScope.launch {
                settings.setRevealTime(action.time)
                alarm.set()
            }
            is Action.Shown -> viewModelScope.launch { news.markShown(action.edition) }
            is Action.SetFavourite -> viewModelScope.launch { settings.setFavourite(action.topic, action.on) }
            is Action.Follow -> viewModelScope.launch { settings.follow(action.name) }
            is Action.Unfollow -> viewModelScope.launch { settings.unfollow(action.name) }
            is Action.OpenStory -> viewModelScope.launch { news.story(action.id)?.let { opened.send(it) } }
            is Action.OpenTelling -> viewModelScope.launch {
                val story = news.story(action.telling)
                if (story == null) lost.send(Unit) else opened.send(story)
            }
            is Action.Listen -> player.toggle(action.story)
            is Action.ListenToHeadlines -> player.toggle(action.edition)
            is Action.ListenToAll -> viewModelScope.launch { player.toggleAll(action.key, action.stories, settings.speed.first()) }
            Action.PlayOrPause -> player.playOrPause()
            Action.NextStory -> player.next()
            Action.PreviousStory -> player.previous()
            Action.StopListening -> player.stop()
            is Action.SetSpeed -> {
                player.setSpeed(action.speed)
                viewModelScope.launch { settings.setSpeed(action.speed) }
            }
            is Action.WeekSeen -> viewModelScope.launch { settings.setWeekSeen(action.week) }
            Action.RestartListening -> player.restart()
            Action.PutOffUpdate -> viewModelScope.launch { settings.putOffUpdate(LocalDate.now()) }
            Action.AlarmAccessChanged -> viewModelScope.launch { alarm.set() }
        }
    }

    private fun refresh(byUser: Boolean) {
        val last = work.value
        val fresh = !last.failed && System.currentTimeMillis() - last.finishedAt < 15 * 60_000
        if (last.running) {
            if (byUser) work.value = last.copy(byUser = true)
            return
        }
        if (!byUser && fresh) return
        work.value = last.copy(running = true, byUser = byUser)
        viewModelScope.launch {
            val ok = news.refresh()
            val asked = work.value.byUser
            work.value = Work(failed = !ok, finishedAt = System.currentTimeMillis())
            if (!ok && asked) failures.send(Unit)
        }
    }
}
