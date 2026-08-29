package com.visionmate.edu.ui.home

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import com.visionmate.edu.R
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class HomeUiState(
    val statusMessage: String,
    val selectedMode: EducationMode? = null,
    val showPrivacy: Boolean = false
)

class HomeViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application

    private val _uiState = MutableStateFlow(
        HomeUiState(statusMessage = app.getString(R.string.status_ready))
    )
    val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()

    fun onMicrophonePressed() {
        _uiState.value = _uiState.value.copy(
            statusMessage = app.getString(R.string.status_mic_pressed)
        )
    }

    fun onModeSelected(mode: EducationMode) {
        val label = app.getString(mode.labelRes)
        _uiState.value = _uiState.value.copy(
            selectedMode = mode,
            statusMessage = app.getString(R.string.mode_selected, label)
        )
    }

    fun showPrivacy() {
        _uiState.value = _uiState.value.copy(showPrivacy = true)
    }

    fun hidePrivacy() {
        _uiState.value = _uiState.value.copy(showPrivacy = false)
    }
}
