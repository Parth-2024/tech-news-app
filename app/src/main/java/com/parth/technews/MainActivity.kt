package com.parth.technews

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
    }

    override fun onStart() {
        super.onStart()
        viewModel.onAction(Action.Refresh(byUser = false))
    }
}
