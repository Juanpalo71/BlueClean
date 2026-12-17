package com.example

import android.content.Context
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.AppPreferences
import com.example.ui.CacheCleanerScreen
import com.example.ui.MainViewModel
import com.example.ui.WelcomeScreen
import com.example.ui.theme.BlueCleanTheme

class MainActivity : ComponentActivity() {

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(AppPreferences.wrapContextWithLocale(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val initialBlack = AppPreferences.isBlackThemeEnabled(this)
        applySystemBars(isBlackTheme = initialBlack)

        setContent {
            val viewModel: MainViewModel = viewModel()
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()

            LaunchedEffect(uiState.isBlackTheme) {
                applySystemBars(isBlackTheme = uiState.isBlackTheme)
            }

            BlueCleanTheme(isBlackTheme = uiState.isBlackTheme) {
                AnimatedContent(
                    targetState = uiState.showWelcomeScreen,
                    transitionSpec = { fadeIn() togetherWith fadeOut() },
                    label = "welcomeTransition",
                ) { showWelcome ->
                    if (showWelcome) {
                        WelcomeScreen(
                            onStartClick = { viewModel.dismissWelcomeScreen() },
                        )
                    } else {
                        CacheCleanerScreen(
                            viewModel = viewModel,
                            onLanguageChanged = { recreate() },
                        )
                    }
                }
            }
        }
    }

    private fun applySystemBars(isBlackTheme: Boolean) {
        if (isBlackTheme) {
            enableEdgeToEdge(
                statusBarStyle = SystemBarStyle.dark(Color.BLACK),
                navigationBarStyle = SystemBarStyle.dark(Color.BLACK),
            )
        } else {
            enableEdgeToEdge(
                statusBarStyle = SystemBarStyle.light(Color.WHITE, Color.WHITE),
                navigationBarStyle = SystemBarStyle.light(Color.WHITE, Color.WHITE),
            )
        }
    }
}
