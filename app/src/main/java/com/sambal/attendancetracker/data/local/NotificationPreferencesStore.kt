package com.sambal.attendancetracker.data.local

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class NotificationPreferencesStore
    @Inject
    constructor(
        private val dataStore: DataStore<Preferences>,
    ) {
        val hasPromptedNotificationPermission: Flow<Boolean> =
            dataStore.data.map { preferences ->
                preferences[KEY_HAS_PROMPTED_PERMISSION] ?: false
            }

        suspend fun markNotificationPermissionPrompted() {
            dataStore.edit { preferences ->
                preferences[KEY_HAS_PROMPTED_PERMISSION] = true
            }
        }

        suspend fun clear() {
            dataStore.edit { preferences ->
                preferences.remove(KEY_HAS_PROMPTED_PERMISSION)
            }
        }

        private companion object {
            val KEY_HAS_PROMPTED_PERMISSION = booleanPreferencesKey("has_prompted_notification_permission")
        }
    }
