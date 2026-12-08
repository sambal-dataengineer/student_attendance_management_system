package com.sambal.attendancetracker.presentation.settings

data class DemoActionUiText(
    val title: String,
    val subtitle: String,
    val dialogTitle: String,
    val dialogBody: String,
    val confirmLabel: String,
    val cancelLabel: String,
    val completedMessage: String,
)

/**
 * Debug-only Settings action hook; release builds bind [NoOpSettingsDemoAction] so demo data
 * code and strings never enter the release APK.
 */
interface SettingsDemoAction {
    val uiText: DemoActionUiText?
        get() = null

    suspend fun loadDemoData()
}

object NoOpSettingsDemoAction : SettingsDemoAction {
    override suspend fun loadDemoData() = Unit
}
