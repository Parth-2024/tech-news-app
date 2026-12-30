package com.parth.technews.ui

import android.content.ActivityNotFoundException
import androidx.activity.compose.BackHandler
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FabPosition
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.parth.technews.R
import com.parth.technews.data.Edition
import com.parth.technews.data.FileJson
import com.parth.technews.data.Story
import com.parth.technews.data.timelineOf
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch

private enum class Tab(@StringRes val label: Int, @StringRes val title: Int, @DrawableRes val icon: Int) {
    News(R.string.tab_news, R.string.app_name, R.drawable.ic_news),
    Models(R.string.tab_models, R.string.tab_models, R.drawable.ic_models),
}

@Composable
fun MainScreen(viewModel: MainViewModel, settings: SettingsViewModel, help: HelpViewModel) {
    val helping by help.state.collectAsStateWithLifecycle()
    val chosen by settings.state.collectAsStateWithLifecycle()
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val refreshFailed = stringResource(R.string.couldnt_refresh)
    val texts = LocalResources.current
    LaunchedEffect(settings, texts) { settings.messages.collect { snackbar.showSnackbar(texts.getString(it)) } }
    val listenFailed = stringResource(R.string.listen_failed)
    LaunchedEffect(viewModel) { viewModel.listenFailed.collect { snackbar.showSnackbar(listenFailed) } }
    val storyFailed = stringResource(R.string.timeline_failed)
    LaunchedEffect(viewModel) { viewModel.tellingFailed.collect { snackbar.showSnackbar(storyFailed) } }
    LaunchedEffect(viewModel) { viewModel.refreshFailed.collect { snackbar.showSnackbar(refreshFailed) } }
    LaunchedEffect(state.edition?.edition, state.edition?.evening?.isEmpty()) { state.edition?.let { viewModel.onAction(Action.Shown(it)) } }
    MainScreenContent(state, chosen, helping, snackbar, viewModel.storyOpened, help.sent, help.feedbackOpened, viewModel::onAction, settings::onAction, help::onAction)
}

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
private fun MainScreenContent(
    state: MainState,
    chosen: SettingsState,
    help: HelpState,
    snackbar: SnackbarHostState,
    storyOpened: Flow<Story>,
    feedbackSent: Flow<Unit>,
    feedbackOpened: Flow<Unit>,
    onAction: (Action) -> Unit,
    onSettings: (SettingsAction) -> Unit,
    onHelp: (HelpAction) -> Unit,
) {
    var tab by rememberSaveable { mutableStateOf(Tab.News) }
    var savedOpen by rememberSaveable { mutableStateOf(false) }
    var settingsOpen by rememberSaveable { mutableStateOf(false) }
    var fieldId by rememberSaveable { mutableStateOf<String?>(null) }
    // The past day being read, or null for the latest edition.
    var day by rememberSaveable { mutableStateOf<String?>(null) }
    val pastDay = remember(day, state.past) { state.past.find { it.edition == day } }
    var daysOpen by rememberSaveable { mutableStateOf(false) }
    var topicsOpen by rememberSaveable { mutableStateOf(false) }
    // What is typed in the search. Null while search is closed.
    var query by rememberSaveable { mutableStateOf<String?>(null) }
    val searchList = rememberLazyListState()
    // Each edition starts on every story.
    var topic by rememberSaveable((pastDay ?: state.edition)?.edition) { mutableStateOf<String?>(null) }
    // The whole story is kept, so its page survives a new edition or being unsaved.
    var openStory by rememberSaveable { mutableStateOf<String?>(null) }
    // The stories to go back to when this one was opened from another one's page.
    var trail by rememberSaveable { mutableStateOf(emptyList<String>()) }
    LaunchedEffect(storyOpened) {
        storyOpened.collect {
            val next = FileJson.encodeToString(it)
            if (next == openStory) return@collect
            // Going to a story that is already on the way back doesn't make the way longer.
            trail = (trail + listOfNotNull(openStory)).takeWhile { json -> json != next }
            openStory = next
        }
    }
    val closeStory = {
        openStory = trail.lastOrNull()
        trail = trail.dropLast(1)
    }
    // Writing feedback: about this story, or about the app when it is empty. Null while the sheet is closed.
    var writing by rememberSaveable { mutableStateOf<String?>(null) }
    var readingFeedback by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(feedbackOpened) {
        feedbackOpened.collect {
            openStory = null
            trail = emptyList()
            readingFeedback = true
        }
    }
    var weekOpen by rememberSaveable { mutableStateOf(false) }
    val weekList = rememberLazyListState()
    val openWeek: () -> Unit = {
        weekList.requestScrollToItem(0)
        weekOpen = true
        state.week?.let { onAction(Action.WeekSeen(it.week)) }
    }
    // The two models being compared. Null while that page is closed.
    var pair by rememberSaveable { mutableStateOf<Pair<String, String>?>(null) }
    val latestList = rememberLazyListState()
    val pastList = rememberSaveable(day, saver = LazyListState.Saver) { LazyListState() }
    val newsList = if (pastDay == null) latestList else pastList
    val savedList = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val resources = LocalResources.current
    val uris = LocalUriHandler.current
    LaunchedEffect(feedbackSent, resources) {
        feedbackSent.collect {
            writing = null
            scope.launch { snackbar.showSnackbar(resources.getString(R.string.feedback_sent)) }
        }
    }
    val openLink: (String) -> Unit = { url ->
        try {
            if (url.startsWith("https://")) uris.openUri(url)
        } catch (_: IllegalArgumentException) {
            scope.launch { snackbar.showSnackbar(resources.getString(R.string.couldnt_open)) }
        } catch (_: ActivityNotFoundException) {
            scope.launch { snackbar.showSnackbar(resources.getString(R.string.couldnt_open)) }
        }
    }

    SharedTransitionLayout {
        AnimatedContent(openStory ?: FEEDBACK.takeIf { readingFeedback && help.owner } ?: SETTINGS.takeIf { settingsOpen } ?: WEEK.takeIf { weekOpen && state.week != null } ?: COMPARE.takeIf { pair != null && state.guide != null }, transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(160)) }, label = "story") { json ->
            val visibility = this
            val photo: PhotoModifier = { Modifier.sharedElement(rememberSharedContentState(it.id), visibility) }
            val week = state.week
            if (json == FEEDBACK) {
                BackHandler { readingFeedback = false }
                FeedbackScreen(help, onHelp) { readingFeedback = false }
            } else if (json == SETTINGS) {
                BackHandler { settingsOpen = false }
                SettingsScreen(state, chosen, help, snackbar, { topicsOpen = true }, { writing = "" }, { readingFeedback = true }, openLink, onAction, onSettings) { settingsOpen = false }
            } else if (json == WEEK) {
                BackHandler { weekOpen = false }
                if (week != null) WeekScreen(week, state.guide, weekList, { openStory = FileJson.encodeToString(it) }, { weekOpen = false; tab = Tab.Models }) { weekOpen = false }
            } else if (json == COMPARE) {
                BackHandler { pair = null }
                // Kept while the page fades out.
                val shown = remember { mutableStateOf(pair) }.apply { pair?.let { value = it } }.value
                val guide = state.guide
                if (shown != null && guide != null) CompareScreen(guide, shown, { pair = it }, openLink) { pair = null }
            } else if (json != null) {
                val story = remember(json) { FileJson.decodeFromString<Story>(json) }
                BackHandler { closeStory() }
                val timeline = remember(story, state.edition, state.past) { timelineOf(story, listOfNotNull(state.edition) + state.past) }
                StoryScreen(story, timeline, story.id in state.savedIds, state.listening, help, snackbar, photo, openLink, closeStory, { writing = json }, onHelp, onAction)
            } else {
                Pages(
                    state, snackbar, tab, { tab = it }, savedOpen, { savedOpen = it }, fieldId, { fieldId = it }, topic, { topic = it }, newsList, savedList,
                    { openStory = FileJson.encodeToString(it) }, photo, { settingsOpen = true }, openLink, onAction,
                    pastDay, { day = null }, { daysOpen = true }, { topicsOpen = true }, openWeek, { pair = it },
                    query, { query = it; searchList.requestScrollToItem(0) }, searchList,
                )
            }
        }
    }
    if (daysOpen) DaysSheet(state, pastDay, { day = it }, openWeek) { daysOpen = false }
    writing?.let { about ->
        val story = remember(about) { if (about.isEmpty()) null else FileJson.decodeFromString<Story>(about) }
        FeedbackSheet(story, help, onHelp) {
            writing = null
            onHelp(HelpAction.Typing)
        }
    }
    if (topicsOpen) FollowSheet(state.followed, state.favourites, onAction) {
        topicsOpen = false
        newsList.requestScrollToItem(0)
    }
}

/** Stands in for a story while the weekly recap is open. */
private const val WEEK = "week"

/** The same for two AI models side by side. */
private const val COMPARE = "compare"

/** The same for the settings. */
private const val SETTINGS = "settings"

/** The same for what readers wrote. */
private const val FEEDBACK = "feedback"

/** The two tabs and the saved list. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Pages(
    state: MainState,
    snackbar: SnackbarHostState,
    tab: Tab,
    setTab: (Tab) -> Unit,
    savedOpen: Boolean,
    setSavedOpen: (Boolean) -> Unit,
    fieldId: String?,
    setField: (String) -> Unit,
    topic: String?,
    setTopic: (String?) -> Unit,
    newsList: LazyListState,
    savedList: LazyListState,
    open: (Story) -> Unit,
    photo: PhotoModifier,
    openSettings: () -> Unit,
    openLink: (String) -> Unit,
    onAction: (Action) -> Unit,
    pastDay: Edition?,
    toLatest: () -> Unit,
    openDays: () -> Unit,
    openTopics: () -> Unit,
    openWeek: () -> Unit,
    compare: (Pair<String, String>) -> Unit,
    query: String?,
    setQuery: (String?) -> Unit,
    searchList: LazyListState,
) {
    val wide = LocalConfiguration.current.screenWidthDp >= 600
    val scope = rememberCoroutineScope()
    val resources = LocalResources.current
    val searching = query != null
    // Pages that cover the tabs.
    val covered = savedOpen || searching
    val inPast = pastDay != null && tab == Tab.News && !covered
    // The edition whose headlines the floating button reads.
    val spoken = (pastDay.takeIf { inPast } ?: state.edition)?.takeIf { !covered && it.headlinesAudio != null }
    val goBack = {
        when {
            searching -> setQuery(null)
            savedOpen -> setSavedOpen(false)
            inPast -> toLatest()
            else -> setTab(Tab.News)
        }
    }
    BackHandler(covered || tab == Tab.Models || inPast) { goBack() }
    val select: (Tab) -> Unit = {
        if (it == tab && it == Tab.News && !covered) { if (inPast) toLatest() else scope.launch { newsList.animateScrollToItem(0) } }
        setSavedOpen(false)
        setQuery(null)
        setTab(it)
    }

    Row(Modifier.fillMaxSize()) {
        if (wide) {
            NavigationRail(containerColor = MaterialTheme.colorScheme.surfaceContainer) {
                Tab.entries.forEach {
                    NavigationRailItem(
                        selected = it == tab && !covered, onClick = { select(it) },
                        icon = { Icon(painterResource(it.icon), null) }, label = { Text(stringResource(it.label)) },
                    )
                }
            }
        }
        Scaffold(
            topBar = {
                TopAppBar(
                    title = {
                        if (query != null) SearchField(query, setQuery)
                        else Text(stringResource(if (savedOpen) R.string.saved else if (inPast) R.string.past_day else tab.title), Modifier.semantics { heading() })
                    },
                    navigationIcon = {
                        if (covered || inPast) IconButton(goBack) {
                            Icon(painterResource(R.drawable.ic_back), stringResource(R.string.back))
                        }
                    },
                    actions = {
                        if (!covered) {
                            if (tab == Tab.News) IconButton({ setQuery("") }) { Icon(painterResource(R.drawable.ic_search), stringResource(R.string.search)) }
                            IconButton(openSettings) { Icon(painterResource(R.drawable.ic_settings), stringResource(R.string.settings)) }
                            IconButton({ setSavedOpen(true) }) { Icon(painterResource(R.drawable.ic_bookmark), stringResource(R.string.saved)) }
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(scrolledContainerColor = MaterialTheme.colorScheme.surface),
                )
            },
            bottomBar = {
                if (!wide && !covered) {
                    NavigationBar {
                        Tab.entries.forEach {
                            NavigationBarItem(
                                selected = it == tab, onClick = { select(it) },
                                icon = { Icon(painterResource(it.icon), null) }, label = { Text(stringResource(it.label)) },
                            )
                        }
                    }
                }
            },
            snackbarHost = { SnackbarHost(snackbar) },
            floatingActionButton = {
                val queue = state.listening?.queue
                if (queue != null) { if (!searching) EditionPlayer(state.listening, queue, onAction) }
                else if (spoken != null) HeadlinesButton(spoken, state.listening, onAction)
            },
            // In the middle, where it covers neither a card's Listen now nor its share and save buttons.
            floatingActionButtonPosition = FabPosition.Center,
        ) { padding ->
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.TopCenter) {
                when {
                    query != null -> SearchScreen(state, query, searchList, open)
                    savedOpen -> SavedScreen(state, savedList, open, photo, onAction) { story ->
                        onAction(Action.Unsave(story))
                        scope.launch {
                            snackbar.currentSnackbarData?.dismiss()
                            val result = snackbar.showSnackbar(resources.getString(R.string.removed), resources.getString(R.string.undo))
                            if (result == SnackbarResult.ActionPerformed) onAction(Action.Save(story))
                        }
                    }
                    !state.loaded -> CircularProgressIndicator(Modifier.align(Alignment.Center))
                    else -> PullToRefreshBox(state.refreshing, { onAction(Action.Refresh(byUser = true)) }, Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                        when (tab) {
                            Tab.News -> NewsScreen(state, pastDay, newsList, topic, setTopic, open, photo, openSettings, openDays, openTopics, openWeek, openLink, onAction)
                            Tab.Models -> ModelsScreen(state, fieldId, setField, openLink, compare, onAction)
                        }
                    }
                }
            }
        }
    }
}

/** Keeps lines readable on tablets. */
fun Modifier.readable(): Modifier = this.widthIn(max = 640.dp).fillMaxWidth()

/** A full-page message. It scrolls so pull to refresh works and large text fits. */
@Composable
fun BoxScope.Message(@StringRes title: Int, body: String, button: String? = null, onClick: () -> Unit = {}) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(32.dp),
        Arrangement.spacedBy(8.dp, Alignment.CenterVertically), Alignment.CenterHorizontally,
    ) {
        Text(stringResource(title), style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
        Text(body, Modifier.widthIn(max = 420.dp), color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
        if (button != null) Button(onClick, Modifier.padding(top = 12.dp)) { Text(button) }
    }
}
