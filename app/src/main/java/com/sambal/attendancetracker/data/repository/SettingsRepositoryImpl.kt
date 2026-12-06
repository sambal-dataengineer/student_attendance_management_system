package com.sambal.attendancetracker.data.repository

import androidx.room.withTransaction
import com.sambal.attendancetracker.data.local.AttendanceDatabase
import com.sambal.attendancetracker.data.local.dao.SettingsDao
import com.sambal.attendancetracker.data.local.mapper.toDomain
import com.sambal.attendancetracker.data.local.mapper.toEntity
import com.sambal.attendancetracker.domain.model.AppSettings
import com.sambal.attendancetracker.domain.model.SetupState
import com.sambal.attendancetracker.domain.repository.SettingsRepository
import com.sambal.attendancetracker.domain.schedule.AppTime
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.Clock
import javax.inject.Inject

class SettingsRepositoryImpl
    @Inject
    constructor(
        private val database: AttendanceDatabase,
        private val settingsDao: SettingsDao,
        private val clock: Clock,
    ) : SettingsRepository {
        constructor(
            database: AttendanceDatabase,
            settingsDao: SettingsDao,
        ) : this(
            database = database,
            settingsDao = settingsDao,
            clock = Clock.system(AppTime.ZONE_ID),
        )

        override fun observeSettings(): Flow<AppSettings> =
            settingsDao.observe().map { entity -> entity?.toDomain() ?: AppSettings() }

        override suspend fun getSettings(): AppSettings =
            database.withTransaction {
                val existing = settingsDao.get()
                if (existing != null) {
                    existing.toDomain()
                } else {
                    val now = clock.instant()
                    val defaults = AppSettings(updatedAt = now)
                    settingsDao.insertIgnore(defaults.toEntity(version = 1))
                    (settingsDao.get() ?: defaults.toEntity(version = 1)).toDomain()
                }
            }

        override suspend fun updatePreferences(
            periodMinutes: Int,
            targetPercent: Int,
        ): AppSettings {
            // Validate bounds before opening a transaction so invalid input fails fast.
            AppSettings(periodMinutes = periodMinutes, targetPercent = targetPercent)
            return database.withTransaction {
                val existing = settingsDao.get()
                val now = clock.instant()
                val base = existing?.toDomain() ?: AppSettings(updatedAt = now)
                val updated =
                    base.copy(
                        periodMinutes = periodMinutes,
                        targetPercent = targetPercent,
                        updatedAt = now,
                    )
                val nextVersion = if (existing == null) 1 else existing.version + 1
                settingsDao.upsert(updated.toEntity(version = nextVersion))
                updated
            }
        }

        override suspend fun updateSetupProgress(
            setupState: SetupState,
            setupNextWeekday: Int,
        ): AppSettings {
            // Validate setupNextWeekday via AppSettings.init before opening a transaction.
            AppSettings(setupState = setupState, setupNextWeekday = setupNextWeekday)
            return database.withTransaction {
                val existing = settingsDao.get()
                val now = clock.instant()
                val base = existing?.toDomain() ?: AppSettings(updatedAt = now)
                val updated =
                    base.copy(
                        setupState = setupState,
                        setupNextWeekday = setupNextWeekday,
                        updatedAt = now,
                    )
                val nextVersion = if (existing == null) 1 else existing.version + 1
                settingsDao.upsert(updated.toEntity(version = nextVersion))
                updated
            }
        }

        override suspend fun clearAllData() {
            database.withTransaction {
                database.clearAllTables()
            }
        }
    }
