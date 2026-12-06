package com.sambal.attendancetracker.presentation.today

import com.sambal.attendancetracker.domain.model.ClassSlot
import com.sambal.attendancetracker.domain.model.OpeningBalance
import com.sambal.attendancetracker.domain.model.Semester
import com.sambal.attendancetracker.domain.model.Subject
import com.sambal.attendancetracker.domain.model.SubjectWithBalance
import com.sambal.attendancetracker.domain.repository.SemesterRepository
import com.sambal.attendancetracker.domain.repository.SlotRepository
import com.sambal.attendancetracker.domain.repository.SubjectRepository
import com.sambal.attendancetracker.domain.schedule.TimeRange
import com.sambal.attendancetracker.presentation.timetable.TimetableViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset

@OptIn(ExperimentalCoroutinesApi::class)
class TodayAndTimetableViewModelTest {
    private val testDispatcher = StandardTestDispatcher()

    private lateinit var mutableClock: MutableClock
    private lateinit var semesterRepository: FakeSemesterRepository
    private lateinit var subjectRepository: FakeSubjectRepository
    private lateinit var slotRepository: FakeSlotRepository

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        // 2026-12-07T18:45:00Z is Monday UTC, Tuesday 00:15 IST (weekday = 1).
        mutableClock = MutableClock(Instant.parse("2026-12-07T18:45:00Z"))
        semesterRepository = FakeSemesterRepository()
        subjectRepository = FakeSubjectRepository()
        slotRepository = FakeSlotRepository()
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun todayViewModel_usesIstWeekday_ordersByStartTime_andRefreshesOnDateChange() =
        runTest(testDispatcher) {
            subjectRepository.setSubjects(
                listOf(subject("s1", "Maths"), subject("s2", "Physics Lab"), subject("s3", "Chemistry")),
            )
            // Insert afternoon slot before morning slot to assert start-time ordering.
            slotRepository.setSlots(
                listOf(
                    slot("tue-lab", "s2", weekday = 1, startHour = 14, endHour = 15, endMin = 40, weight = 2),
                    slot("tue-math", "s1", weekday = 1, startHour = 9, endHour = 9, endMin = 50, weight = 1),
                    slot("wed-chem", "s3", weekday = 2, startHour = 10, endHour = 10, endMin = 50, weight = 1),
                ),
            )

            val viewModel = TodayViewModel(mutableClock, semesterRepository, subjectRepository, slotRepository)
            val collectJob =
                backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect() }
            advanceUntilIdle()

            val state = viewModel.uiState.value
            assertTrue(state.isLoaded)
            assertEquals(1, state.weekday)
            assertEquals(listOf("Maths", "Physics Lab"), state.classes.map { it.subjectName })
            assertEquals("9:00 AM \u2013 9:50 AM", state.classes[0].formattedTimeRange)
            assertEquals(1, state.classes[0].weight)
            assertEquals("2:00 PM \u2013 3:40 PM", state.classes[1].formattedTimeRange)
            assertEquals(2, state.classes[1].weight)

            // Advance clock to Wednesday IST (weekday = 2).
            mutableClock.instant = Instant.parse("2026-12-08T19:00:00Z")
            viewModel.refreshToday()
            advanceUntilIdle()

            assertEquals(2, viewModel.uiState.value.weekday)
            val wedNames =
                viewModel.uiState.value.classes
                    .map { it.subjectName }
            assertEquals(listOf("Chemistry"), wedNames)
            collectJob.cancel()
        }

    @Test
    fun timetableViewModel_opensOnIstWeekday_togglesFullWeek_andSoftDeletes() =
        runTest(testDispatcher) {
            subjectRepository.setSubjects(listOf(subject("s1", "Maths"), subject("s2", "Physics")))
            slotRepository.setSlots(
                listOf(
                    slot("tue-1", "s1", weekday = 1, startHour = 11, endHour = 11, endMin = 50, weight = 1),
                    slot("tue-2", "s2", weekday = 1, startHour = 9, endHour = 10, endMin = 40, weight = 2),
                ),
            )

            val viewModel = TimetableViewModel(mutableClock, semesterRepository, subjectRepository, slotRepository)
            val collectJob =
                backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect() }
            advanceUntilIdle()

            assertEquals(1, viewModel.uiState.value.selectedWeekday)
            val tuesdayBefore =
                viewModel.uiState.value.slotsByWeekday[1]
                    ?.map { it.subjectName }
            assertEquals(listOf("Physics", "Maths"), tuesdayBefore)

            viewModel.onToggleFullWeek(true)
            advanceUntilIdle()
            assertTrue(viewModel.uiState.value.isFullWeek)

            val toDelete =
                viewModel.uiState.value.slotsByWeekday[1]!!
                    .first()
            viewModel.onSlotTapped(toDelete)
            viewModel.onRequestDelete(toDelete)
            viewModel.onConfirmDelete()
            advanceUntilIdle()

            assertEquals(listOf("tue-2"), slotRepository.archivedIds)
            val tuesdayAfter =
                viewModel.uiState.value.slotsByWeekday[1]
                    ?.map { it.subjectName }
            assertEquals(listOf("Maths"), tuesdayAfter)
            collectJob.cancel()
        }

    private fun subject(
        id: String,
        name: String,
    ): SubjectWithBalance =
        SubjectWithBalance(
            subject =
                Subject(
                    id = id,
                    semesterId = "sem-1",
                    name = name,
                    nameKey = name.lowercase(),
                    archivedAt = null,
                    updatedAt = Instant.EPOCH,
                ),
            openingBalance = OpeningBalance(id, 0, 0),
        )

    private fun slot(
        id: String,
        subjectId: String,
        weekday: Int,
        startHour: Int,
        endHour: Int,
        endMin: Int,
        weight: Int,
    ): ClassSlot =
        ClassSlot(
            id = id,
            subjectId = subjectId,
            weekday = weekday,
            timeRange = TimeRange(LocalTime.of(startHour, 0), LocalTime.of(endHour, endMin)),
            weight = weight,
            updatedAt = Instant.EPOCH,
        )

    private class MutableClock(
        var instant: Instant,
        private val zoneId: ZoneId = ZoneOffset.UTC,
    ) : Clock() {
        override fun getZone(): ZoneId = zoneId

        override fun withZone(zone: ZoneId): Clock = MutableClock(instant, zone)

        override fun instant(): Instant = instant
    }

    private class FakeSemesterRepository : SemesterRepository {
        private val semester =
            Semester(
                id = "sem-1",
                name = "Semester 1",
                startedOn = LocalDate.of(2026, 8, 1),
                endedOn = null,
                isCurrent = true,
                updatedAt = Instant.EPOCH,
            )

        override fun observeCurrentSemester(): Flow<Semester?> = MutableStateFlow(semester)

        override fun observeActiveSemesters(): Flow<List<Semester>> = MutableStateFlow(listOf(semester))

        override suspend fun getOrCreateCurrentSemester(): Semester = semester

        override suspend fun startNewSemester(
            name: String,
            startedOn: LocalDate,
        ): Semester = semester

        override suspend fun archiveSemester(semesterId: String) = Unit
    }

    private class FakeSubjectRepository : SubjectRepository {
        private val flow = MutableStateFlow<List<SubjectWithBalance>>(emptyList())

        fun setSubjects(items: List<SubjectWithBalance>) {
            flow.value = items
        }

        override fun observeActiveSubjects(semesterId: String): Flow<List<SubjectWithBalance>> = flow

        override fun observeSubject(subjectId: String): Flow<SubjectWithBalance?> =
            flow.map { list -> list.firstOrNull { it.subject.id == subjectId } }

        override suspend fun createSubject(
            semesterId: String,
            rawName: String,
            openingAttended: Int,
            openingTotal: Int,
        ): SubjectWithBalance = error("Not used")

        override suspend fun renameSubject(
            subjectId: String,
            rawName: String,
        ): Subject = error("Not used")

        override suspend fun upsertOpeningBalance(
            subjectId: String,
            attendedPeriods: Int,
            totalPeriods: Int,
        ): OpeningBalance = error("Not used")

        override suspend fun archiveSubject(subjectId: String) = Unit
    }

    private class FakeSlotRepository : SlotRepository {
        private val flow = MutableStateFlow<List<ClassSlot>>(emptyList())
        val archivedIds = mutableListOf<String>()

        fun setSlots(items: List<ClassSlot>) {
            flow.value = items
        }

        override fun observeActiveSlots(): Flow<List<ClassSlot>> = flow

        override fun observeSlotsForWeekday(weekday: Int): Flow<List<ClassSlot>> =
            flow.map { list -> list.filter { it.weekday == weekday } }

        override suspend fun getSlotsForWeekday(weekday: Int): List<ClassSlot> =
            flow.value.filter { it.weekday == weekday }

        override suspend fun createSlot(
            subjectId: String,
            weekday: Int,
            timeRange: TimeRange,
            weight: Int,
        ): ClassSlot = error("Not used")

        override suspend fun updateSlot(
            slotId: String,
            weekday: Int,
            timeRange: TimeRange,
            weight: Int,
        ): ClassSlot = error("Not used")

        override suspend fun archiveSlot(slotId: String) {
            archivedIds.add(slotId)
            flow.value = flow.value.filterNot { it.id == slotId }
        }
    }
}
