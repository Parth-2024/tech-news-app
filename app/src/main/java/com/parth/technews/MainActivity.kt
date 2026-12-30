package com.parth.technews

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.parth.technews.data.Look
import com.parth.technews.ui.Action
import com.parth.technews.ui.HelpAction
import com.parth.technews.ui.HelpViewModel
import com.parth.technews.ui.MainScreen
import com.parth.technews.ui.MainViewModel
import com.parth.technews.ui.NewsTheme
import com.parth.technews.ui.SettingsAction
import com.parth.technews.ui.SettingsViewModel
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    private val viewModel: MainViewModel by viewModels()
    private val settings: SettingsViewModel by viewModels()
    private val help: HelpViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            val chosen by settings.state.collectAsStateWithLifecycle()
            val dark = when (chosen.look) {
                Look.System -> isSystemInDarkTheme()
                Look.Light -> false
                Look.Dark -> true
            }
            // The clock and battery at the top must stay readable when the app's look isn't the phone's.
            LaunchedEffect(dark) {
                val bars = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { dark }
                enableEdgeToEdge(bars, bars)
            }
            NewsTheme(dark) { MainScreen(viewModel, settings, help) }
        }
        // Turning the phone, or coming back from the recent apps, must not open the story again.
        if (savedInstanceState == null && intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY == 0) openStory(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        openStory(intent)
    }

    /** Only an id is taken from outside. The story itself comes from the phone's own editions. */
    private fun openStory(intent: Intent) {
        intent.getStringExtra(STORY)?.let { viewModel.onAction(Action.OpenStory(it)) }
        if (intent.getBooleanExtra(FEEDBACK, false)) help.onAction(HelpAction.OpenFeedback)
    }

    override fun onStart() {
        super.onStart()
        viewModel.onAction(Action.Refresh(byUser = false))
        settings.onAction(SettingsAction.SyncNow)
    }

    companion object {
        private const val STORY = "story"
        private const val FEEDBACK = "feedback"

        /** Opens the list of what readers wrote. */
        fun openFeedback(context: Context): Intent = open(context).putExtra(FEEDBACK, true)

        /** Opens the app, on one story if [storyId] is given. */
        fun open(context: Context, storyId: String? = null): Intent = Intent(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            .apply { if (storyId != null) putExtra(STORY, storyId) }
    }
}
