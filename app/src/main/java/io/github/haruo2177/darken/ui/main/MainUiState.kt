package io.github.haruo2177.darken.ui.main

data class MainUiState(
    val dimEnabled: Boolean = false,
    val serviceRunning: Boolean = false,
    val showPermissionGuide: Boolean = false,
)
