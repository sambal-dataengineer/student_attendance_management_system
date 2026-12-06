package com.sambal.attendancetracker.presentation.stats

import com.sambal.attendancetracker.domain.attendance.AttendanceMath
import com.sambal.attendancetracker.domain.model.Answer
import com.sambal.attendancetracker.domain.model.AppSettings
import com.sambal.attendancetracker.domain.model.AttendanceCount
import com.sambal.attendancetracker.domain.model.CheckIn
import com.sambal.attendancetracker.domain.model.CheckInStatus
import com.sambal.attendancetracker.domain.model.SetupState
import com.sambal.attendancetracker.domain.schedule.AppTime
import com.sambal.attendancetracker.domain.schedule.TimeRange
import com.sambal.attendancetracker.domain.usecase.CalculateWhatIf
import com.sambal.attendancetracker.domain.usecase.ObserveStats
import com.sambal.attendancetracker.domain.usecase.WhatIfAction
import com.sambal.attendancetracker.testfakes.FakeCheckInRepository
import com.sambal.attendancetracker.testfakes.FakeSemesterRepository
import com.sambal.attendancetracker.testfakes.FakeSettingsRepository
import com.sambal.attendancetracker.testfakes.FakeSlotRepository
import com.sambal.attendancetracker.testfakes.FakeSubjectRepository
import com.sambal.attendancetracker.testfakes.testSlot
import com.sambal.attendancetracker.testfakes.testSubject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.collect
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
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime

@OptIn(ExperimentalCoroutinesApi::class)
class StatsViewModelTest {
    private val testDispatcher = StandardTestDispatcher()

    private lateinit var settingsRepository: FakeSettingsRepository
    private lateinit var semesterRepository: FakeSemesterRepository
    private lateinit var subjectRepository: FakeSubjectRepository
    private lateinit var slotRepository: FakeSlotRepository
    private lateinit var checkInRepository: FakeCheckInRepository
    private lateinit var viewModel: StatsViewModel

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        settingsRepository =
            FakeSettingsRepository(AppSettings(targetPercent = 75, setupState = SetupState.ACTIVE))
        semesterRepository = FakeSemesterRepository()
        subjectRepository = FakeSubjectRepository()
        slotRepository = FakeSlotRepository()
        checkInRepository = FakeCheckInRepository(subjectRepository)
        viewModel =
            StatsViewModel(
                observeStats =
                    ObserveStats(
                        settingsRepository = settingsRepository,
                        semesterRepository = semesterRepository,
                        subjectRepository = subjectRepository,
                        slotRepository = slotRepository,
                        checkInRepository = checkInRepository,
                    ),
                calculateWhatIf = CalculateWhatIf(),
            )
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun statsViewModel_outputEqualsAttendanceMathForSameCountsAndWhatIf() =
        runTest(testDispatcher) {
            seedStatsData()
            val job = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect() }
            advanceUntilIdle()

            val expectedMathsCount = AttendanceCount(attended = 18, total = 22)
            val expectedLabCount = AttendanceCount(attended = 11, total = 18)
            val expectedOverall = AttendanceMath.overall(listOf(expectedMathsCount, expectedLabCount))

            val state = viewModel.uiState.value
            assertTrue(state.isLoaded && state.hasAnyData)
            assertEquals(expectedOverall, state.overallCount)
            assertEquals(AttendanceMath.percent(expectedOverall), state.overallPercent)
            assertEquals(AttendanceMath.targetStatus(expectedOverall, 75), state.overallStatus)

            val mathsCard = state.subjects.first { it.stats.subjectId == "s1" }
            assertEquals(expectedMathsCount, mathsCard.stats.count)
            assertEquals(AttendanceMath.percent(expectedMathsCount), mathsCard.stats.percent)
            assertEquals(AttendanceMath.bunkCount(listOf(Answer.ATTENDED, Answer.BUNKED)), mathsCard.stats.bunkCount)

            viewModel.onToggleSubject("s1")
            viewModel.onSetWhatIfAction("s1", WhatIfAction.SKIP)
            viewModel.onChangeWhatIfClasses("s1", 1)
            advanceUntilIdle()

            val expandedMaths =
                viewModel.uiState.value.subjects
                    .first { it.stats.subjectId == "s1" }
            assertTrue(expandedMaths.isExpanded)
            val expectedSkip = AttendanceMath.whatIfSkip(expectedMathsCount, classes = 2, weight = 1)
            assertEquals(expectedSkip, expandedMaths.whatIf.result.count)
            assertEquals(AttendanceMath.targetStatus(expectedSkip, 75), expandedMaths.whatIf.result.targetStatus)

            viewModel.onSetWhatIfAction("s2", WhatIfAction.ATTEND)
            viewModel.onChangeWhatIfClasses("s2", 2)
            advanceUntilIdle()

            val labWhatIf =
                viewModel.uiState.value.subjects
                    .first { it.stats.subjectId == "s2" }
                    .whatIf.result
            val expectedAttend = AttendanceMath.whatIfAttend(expectedLabCount, classes = 3, weight = 2)
            assertEquals(expectedAttend, labWhatIf.count)
            assertEquals(AttendanceMath.percent(expectedAttend), labWhatIf.percent)
            assertEquals(AttendanceMath.targetStatus(expectedAttend, 75), labWhatIf.targetStatus)
            job.cancel()
        }

    private fun seedStatsData() {
        subjectRepository.flow.value =
            listOf(
                testSubject("s1", "Maths", openingAttended = 17, openingTotal = 20),
                testSubject("s2", "Lab", openingAttended = 10, openingTotal = 16),
            )
        slotRepository.flow.value =
            listOf(
                testSlot("sl1", "s1", AppTime.MONDAY, LocalTime.of(9, 0), LocalTime.of(9, 50), weight = 1),
                testSlot("sl2", "s2", 1, LocalTime.of(14, 0), LocalTime.of(15, 40), weight = 2),
            )
        checkInRepository.checkInsFlow.value =
            listOf(
                answered("c1", "s1", Answer.ATTENDED, weight = 1),
                answered("c2", "s1", Answer.BUNKED, weight = 1),
                answered("c3", "s2", Answer.PARTIAL, weight = 2),
            )
    }

    private fun answered(
        id: String,
        subjectId: String,
        answer: Answer,
        weight: Int,
    ): CheckIn =
        CheckIn(
            id = id,
            subjectId = subjectId,
            slotId = "slot-$id",
            localDate = LocalDate.of(2026, 12, 7),
            timeRange = TimeRange(LocalTime.of(9, 0), LocalTime.of(9, 50)),
            weight = weight,
            dueAt = Instant.parse("2026-12-07T04:20:00Z"),
            status = CheckInStatus.NOTIFIED,
            answer = answer,
            attendedPeriods =
                when (answer) {
                    Answer.ATTENDED -> weight
                    Answer.PARTIAL -> 1
                    else -> 0
                },
            answeredAt = Instant.parse("2026-12-07T04:25:00Z"),
            updatedAt = Instant.parse("2026-12-07T04:25:00Z"),
        )
}
