package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.CloneGridApp
import com.example.ui.MainViewModel
import com.example.ui.theme.CloneGridTheme

class MainActivity : ComponentActivity() {
    private lateinit var appContainer: AppContainer

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Configure Firebase App Check with launch intent before any UI, ViewModels, or Firebase calls.
        configureAppCheck(this, intent)

        enableEdgeToEdge()

        appContainer = AppContainer(applicationContext)
        val viewModel = ViewModelProvider(
            this,
            MainViewModel.Factory(appContainer)
        )[MainViewModel::class.java]

        setContent {
            val prefs by viewModel.preferences.collectAsStateWithLifecycle()
            CloneGridTheme(themeMode = prefs.themeMode) {
                CloneGridApp(viewModel = viewModel)
            }
        }
    }
}
