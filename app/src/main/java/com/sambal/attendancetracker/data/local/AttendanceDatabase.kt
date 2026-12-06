package com.sambal.attendancetracker.data.local

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.sambal.attendancetracker.data.local.dao.AttendanceEventDao
import com.sambal.attendancetracker.data.local.dao.CheckInDao
import com.sambal.attendancetracker.data.local.dao.HolidayDao
import com.sambal.attendancetracker.data.local.dao.NotificationLogDao
import com.sambal.attendancetracker.data.local.dao.SemesterDao
import com.sambal.attendancetracker.data.local.dao.SettingsDao
import com.sambal.attendancetracker.data.local.dao.SlotDao
import com.sambal.attendancetracker.data.local.dao.SubjectDao
import com.sambal.attendancetracker.data.local.entity.AttendanceEventEntity
import com.sambal.attendancetracker.data.local.entity.CheckInEntity
import com.sambal.attendancetracker.data.local.entity.ClassSlotEntity
import com.sambal.attendancetracker.data.local.entity.HolidayEntity
import com.sambal.attendancetracker.data.local.entity.NotificationLogEntity
import com.sambal.attendancetracker.data.local.entity.OpeningBalanceEntity
import com.sambal.attendancetracker.data.local.entity.SemesterEntity
import com.sambal.attendancetracker.data.local.entity.SettingsEntity
import com.sambal.attendancetracker.data.local.entity.SubjectEntity

/**
 * Local Room database for Attendance Tracker (source of truth).
 *
 * Migration Policy (PROJECT_SPEC.md section 6):
 * - Room schema export is enabled (`app/schemas`) and every schema version is committed.
 * - Never edit an already-applied Migration. Any schema change must bump [version], add a new
 *   explicit Migration, and include a Room migration test.
 * - `fallbackToDestructiveMigration` is strictly forbidden in all builds.
 */
@Database(
    entities = [
        SettingsEntity::class,
        SemesterEntity::class,
        SubjectEntity::class,
        OpeningBalanceEntity::class,
        ClassSlotEntity::class,
        CheckInEntity::class,
        AttendanceEventEntity::class,
        HolidayEntity::class,
        NotificationLogEntity::class,
    ],
    version = 3,
    exportSchema = true,
)
abstract class AttendanceDatabase : RoomDatabase() {
    abstract fun settingsDao(): SettingsDao

    abstract fun semesterDao(): SemesterDao

    abstract fun subjectDao(): SubjectDao

    abstract fun slotDao(): SlotDao

    abstract fun checkInDao(): CheckInDao

    abstract fun attendanceEventDao(): AttendanceEventDao

    abstract fun holidayDao(): HolidayDao

    abstract fun notificationLogDao(): NotificationLogDao

    companion object {
        const val DATABASE_NAME = "attendance.db"

        /**
         * Adds `createdAt` to `class_slots` (E11) and backfills existing rows from `updatedAt`.
         */
        val MIGRATION_1_2: Migration =
            object : Migration(1, 2) {
                override fun migrate(db: SupportSQLiteDatabase) {
                    db.execSQL("ALTER TABLE class_slots ADD COLUMN createdAt INTEGER NOT NULL DEFAULT 0")
                    db.execSQL("UPDATE class_slots SET createdAt = updatedAt")
                }
            }

        /**
         * Adds `notificationSuppressed` to `check_ins` so E22 holiday removals re-open
         * already-ended check-ins silently into Pending without posting notifications.
         */
        val MIGRATION_2_3: Migration =
            object : Migration(2, 3) {
                override fun migrate(db: SupportSQLiteDatabase) {
                    db.execSQL(
                        "ALTER TABLE check_ins ADD COLUMN notificationSuppressed INTEGER NOT NULL DEFAULT 0",
                    )
                }
            }
    }
}
