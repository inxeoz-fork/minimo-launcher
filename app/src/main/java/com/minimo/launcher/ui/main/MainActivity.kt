package com.minimo.launcher.ui.main

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import com.minimo.launcher.ui.home.metro.MetroLauncherScreen
import com.minimo.launcher.ui.home.metro.MetroViewModel
import com.minimo.launcher.ui.theme.AppTheme

/** The only activity in the launcher. Android owns Home, Back, and Recents. */
class MainActivity : ComponentActivity() {
    private val viewModel: MetroViewModel by viewModels { MetroViewModel.factory(this) }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            AppTheme {
                MetroLauncherScreen(viewModel = viewModel)
            }
        }
    }
}
