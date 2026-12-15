package com.pulselens.heartratemonitor

import android.graphics.Color as AndroidColor
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.pulselens.heartratemonitor.domain.model.ThemeMode
import com.pulselens.heartratemonitor.domain.repository.UserPreferencesRepository
import com.pulselens.heartratemonitor.navigation.PulseNavHost
import com.pulselens.heartratemonitor.ui.onboarding.OnboardingDisclaimerScreen
import com.pulselens.heartratemonitor.ui.theme.PulseLensTheme
import dagger.hilt.android.AndroidEntryPoint
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class MainAppUiState(
    val isReady: Boolean = false,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val disclaimerAccepted: Boolean = false
)

@HiltViewModel
class MainAppViewModel @Inject constructor(
    private val preferencesRepository: UserPreferencesRepository
) : ViewModel() {

    val uiState: StateFlow<MainAppUiState> = preferencesRepository.preferencesFlow
        .map { prefs ->
            MainAppUiState(
                isReady = true,
                themeMode = prefs.themeMode,
                disclaimerAccepted = prefs.disclaimerAccepted
            )
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = MainAppUiState()
        )

    fun acceptDisclaimer() {
        viewModelScope.launch {
            preferencesRepository.setDisclaimerAccepted(true)
        }
    }
}

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val viewModel: MainAppViewModel = hiltViewModel()
            val appState by viewModel.uiState.collectAsStateWithLifecycle()
            val systemDark = isSystemInDarkTheme()
            val useDark = when (appState.themeMode) {
                ThemeMode.SYSTEM -> systemDark
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }

            SideEffect {
                val barStyle = if (useDark) {
                    SystemBarStyle.dark(AndroidColor.TRANSPARENT)
                } else {
                    SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
                }
                enableEdgeToEdge(statusBarStyle = barStyle, navigationBarStyle = barStyle)
            }

            PulseLensTheme(themeMode = appState.themeMode) {
                when {
                    !appState.isReady -> {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(MaterialTheme.colorScheme.background)
                        )
                    }
                    !appState.disclaimerAccepted -> {
                        OnboardingDisclaimerScreen(
                            onAcceptDisclaimer = viewModel::acceptDisclaimer
                        )
                    }
                    else -> {
                        PulseNavHost()
                    }
                }
            }
        }
    }
}
