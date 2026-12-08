package com.sambal.attendancetracker.debugdemo

import android.content.Context
import com.sambal.attendancetracker.R
import com.sambal.attendancetracker.presentation.settings.DemoActionUiText
import com.sambal.attendancetracker.presentation.settings.SettingsDemoAction
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class DebugSettingsDemoAction
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
        private val demoDataSeeder: DemoDataSeeder,
    ) : SettingsDemoAction {
        override val uiText: DemoActionUiText
            get() =
                DemoActionUiText(
                    title = context.getString(R.string.settings_load_demo_data_title),
                    subtitle = context.getString(R.string.settings_load_demo_data_subtitle),
                    dialogTitle = context.getString(R.string.settings_load_demo_dialog_title),
                    dialogBody = context.getString(R.string.settings_load_demo_dialog_body),
                    confirmLabel = context.getString(R.string.settings_load_demo_confirm),
                    cancelLabel = context.getString(R.string.settings_load_demo_cancel),
                    completedMessage = context.getString(R.string.settings_load_demo_completed),
                )

        override suspend fun loadDemoData() {
            demoDataSeeder.loadIntoApp(markPostEndHolidays = true)
        }
    }
