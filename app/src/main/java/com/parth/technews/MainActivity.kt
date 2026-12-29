package com.parth.technews

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import com.parth.technews.ui.Action
import com.parth.technews.ui.MainScreen
import com.parth.technews.ui.MainViewModel
import com.parth.technews.ui.NewsTheme
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    private val viewModel: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent { NewsTheme { MainScreen(viewModel) } }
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
    }

    override fun onStart() {
        super.onStart()
        viewModel.onAction(Action.Refresh(byUser = false))
    }

    companion object {
        private const val STORY = "story"

        /** Opens the app, on one story if [storyId] is given. */
        fun open(context: Context, storyId: String? = null): Intent = Intent(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            .apply { if (storyId != null) putExtra(STORY, storyId) }
    }
}
