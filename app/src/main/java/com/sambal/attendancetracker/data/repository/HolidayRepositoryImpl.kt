package com.sambal.attendancetracker.data.repository

import androidx.room.withTransaction
import com.sambal.attendancetracker.data.local.AttendanceDatabase
import com.sambal.attendancetracker.data.local.dao.HolidayDao
import com.sambal.attendancetracker.data.local.entity.HolidayEntity
import com.sambal.attendancetracker.data.local.mapper.toDomain
import com.sambal.attendancetracker.domain.model.Holiday
import com.sambal.attendancetracker.domain.repository.HolidayRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.LocalDate
import java.util.UUID
import javax.inject.Inject

class HolidayRepositoryImpl
    @Inject
    constructor(
        private val database: AttendanceDatabase,
        private val holidayDao: HolidayDao,
    ) : HolidayRepository {
        override fun observeAll(): Flow<List<Holiday>> =
            holidayDao.observeAll().map { entities -> entities.map { it.toDomain() } }

        override suspend fun isHoliday(date: LocalDate): Boolean = holidayDao.getByDate(date.toString()) != null

        override suspend fun addHoliday(date: LocalDate): Holiday =
            database.withTransaction {
                val dateKey = date.toString()
                val existing = holidayDao.getByDate(dateKey)
                if (existing != null) {
                    existing.toDomain()
                } else {
                    val now = System.currentTimeMillis()
                    val entity =
                        HolidayEntity(
                            id = UUID.randomUUID().toString(),
                            holidayDate = dateKey,
                            createdAt = now,
                            updatedAt = now,
                            version = 1,
                        )
                    holidayDao.insertIgnore(entity)
                    (holidayDao.getByDate(dateKey) ?: entity).toDomain()
                }
            }

        override suspend fun removeHoliday(date: LocalDate) {
            holidayDao.deleteByDate(date.toString())
        }
    }
