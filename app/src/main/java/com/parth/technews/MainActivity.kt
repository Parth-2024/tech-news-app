package com.parth.technews

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.parth.technews.data.NewsRepository
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlinx.coroutines.launch

/** Temporary: proves the data arrives. The real screens replace this once the look is chosen. */
@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    @Inject lateinit var news: NewsRepository

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        lifecycleScope.launch { news.refresh() }
        setContent {
            val guide = news.guide.collectAsStateWithLifecycle(null).value
            Text("Model fields: ${guide?.fields?.size ?: 0}", Modifier.safeDrawingPadding())
        }
    }
}
