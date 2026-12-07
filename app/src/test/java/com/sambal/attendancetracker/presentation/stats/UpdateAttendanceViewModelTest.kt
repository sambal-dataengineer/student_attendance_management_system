package com.sambal.attendancetracker.presentation.stats

import androidx.lifecycle.SavedStateHandle
import app.cash.turbine.test
import com.sambal.attendancetracker.domain.model.Answer
import com.sambal.attendancetracker.domain.model.AttendanceCount
import com.sambal.attendancetracker.domain.model.CheckIn
import com.sambal.attendancetracker.domain.model.CheckInStatus
import com.sambal.attendancetracker.domain.schedule.TimeRange
import com.sambal.attendancetracker.domain.usecase.ObservePortalSubjects
import com.sambal.attendancetracker.domain.usecase.UpdateSubjectFromPortal
import com.sambal.attendancetracker.testfakes.FakeCheckInRepository
import com.sambal.attendancetracker.testfakes.FakeSemesterRepository
import com.sambal.attendancetracker.testfakes.FakeSubjectRepository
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
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime

@OptIn(ExperimentalCoroutinesApi::class)
class UpdateAttendanceViewModelTest {
    private val testDispatcher = StandardTestDispatcher()

    private lateinit var subjectRepository: FakeSubjectRepository
    private lateinit var semesterRepository: FakeSemesterRepository
    private lateinit var checkInRepository: FakeCheckInRepository

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        subjectRepository = FakeSubjectRepository()
        semesterRepository = FakeSemesterRepository()
        checkInRepository = FakeCheckInRepository(subjectRepository)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun listAndDialogPrefill_reflectCombinedCountsAndZeroSubjects() =
        runTest(testDispatcher) {
            seedSubjectsAndCheckIns()
            val viewModel = createViewModel()
            val job = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect() }
            advanceUntilIdle()

            val subjects = viewModel.uiState.value.subjects
            assertEquals(2, subjects.size)

            val cn = subjects.first { it.subjectId == "cn" }
            assertEquals("CN", cn.subjectName)
            assertEquals(AttendanceCount(attended = 48, total = 58), cn.combinedCount)
            assertEquals(AttendanceCount(attended = 8, total = 10), cn.trackedCount)

            val os = subjects.first { it.subjectId == "os" }
            assertEquals("OS", os.subjectName)
            assertEquals(AttendanceCount.ZERO, os.combinedCount)
            assertEquals(AttendanceCount.ZERO, os.trackedCount)

            viewModel.onSubjectTapped(cn)
            advanceUntilIdle()
            val cnDialog = viewModel.uiState.value.dialog!!
            assertEquals("48", cnDialog.attendedInput)
            assertEquals("58", cnDialog.totalInput)
            assertTrue(cnDialog.canSave)
            assertNull(cnDialog.validationError)

            viewModel.onSubjectTapped(os)
            advanceUntilIdle()
            val osDialog = viewModel.uiState.value.dialog!!
            assertEquals("0", osDialog.attendedInput)
            assertEquals("0", osDialog.totalInput)
            assertTrue(osDialog.canSave)
            job.cancel()
        }

    @Test
    fun validationRules_disableSaveAndEmitExactInlineErrors() =
        runTest(testDispatcher) {
            seedSubjectsAndCheckIns()
            val viewModel = createViewModel()
            val job = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect() }
            advanceUntilIdle()

            val allSubjects = viewModel.uiState.value.subjects
            val cn = allSubjects.first { it.subjectId == "cn" }
            viewModel.onSubjectTapped(cn)
            advanceUntilIdle()

            // Empty field disables Save without throwing.
            viewModel.onAttendedInputChanged("")
            advanceUntilIdle()
            var dialog = requireNotNull(currentDialog(viewModel))
            assertFalse(dialog.canSave)
            assertNull(dialog.validationError)

            // Non-numeric input disables Save without throwing.
            viewModel.onAttendedInputChanged("abc")
            advanceUntilIdle()
            dialog = requireNotNull(viewModel.uiState.value.dialog)
            assertFalse(dialog.canSave)
            assertNull(dialog.validationError)

            // Portal attended > portal total.
            viewModel.onAttendedInputChanged("60")
            viewModel.onTotalInputChanged("58")
            advanceUntilIdle()
            dialog = requireNotNull(viewModel.uiState.value.dialog)
            assertFalse(dialog.canSave)
            assertEquals(UpdateValidationError.ATTENDED_EXCEEDS_TOTAL, dialog.validationError)

            // Portal total < tracked total (tracked = 8/10).
            viewModel.onAttendedInputChanged("5")
            viewModel.onTotalInputChanged("8")
            advanceUntilIdle()
            dialog = requireNotNull(viewModel.uiState.value.dialog)
            assertFalse(dialog.canSave)
            assertEquals(UpdateValidationError.TOTAL_BELOW_TRACKED, dialog.validationError)

            // Portal attended < tracked attended (tracked = 8/10).
            viewModel.onAttendedInputChanged("6")
            viewModel.onTotalInputChanged("12")
            advanceUntilIdle()
            dialog = requireNotNull(viewModel.uiState.value.dialog)
            assertFalse(dialog.canSave)
            assertEquals(UpdateValidationError.ATTENDED_BELOW_TRACKED, dialog.validationError)

            // Computed opening attended > opening total (9/10 with 8/10 tracked -> opening 1/0).
            viewModel.onAttendedInputChanged("9")
            viewModel.onTotalInputChanged("10")
            advanceUntilIdle()
            dialog = requireNotNull(viewModel.uiState.value.dialog)
            assertFalse(dialog.canSave)
            assertEquals(UpdateValidationError.DONT_ADD_UP, dialog.validationError)
            job.cancel()
        }

    @Test
    fun save_updatesOpeningBalance_keepsUserOnList_emitsSnackbar_andDoesNotTouchEvents() =
        runTest(testDispatcher) {
            seedSubjectsAndCheckIns()
            val eventsBefore = checkInRepository.eventsFlow.value
            val viewModel = createViewModel()
            val job = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect() }

            viewModel.events.test {
                advanceUntilIdle()
                val portalSubjects = viewModel.uiState.value.subjects
                val cn = portalSubjects.first { it.subjectId == "cn" }
                viewModel.onSubjectTapped(cn)
                viewModel.onAttendedInputChanged("50")
                viewModel.onTotalInputChanged("60")
                advanceUntilIdle()

                viewModel.onSave()
                advanceUntilIdle()

                assertEquals(UpdateAttendanceEvent.ShowUpdated, awaitItem())
                assertNull(viewModel.uiState.value.dialog)

                val updatedSubjects = viewModel.uiState.value.subjects
                val updatedCn = updatedSubjects.first { it.subjectId == "cn" }
                assertEquals(AttendanceCount(attended = 50, total = 60), updatedCn.combinedCount)
                val allSubjects = subjectRepository.flow.value
                val persisted = allSubjects.first { it.subject.id == "cn" }
                val persistedOpening = requireNotNull(persisted.openingBalance)
                assertEquals(42, persistedOpening.attendedPeriods)
                assertEquals(50, persistedOpening.totalPeriods)
                assertEquals(eventsBefore, checkInRepository.eventsFlow.value)
                cancelAndIgnoreRemainingEvents()
            }
            job.cancel()
        }

    @Test
    fun dialogState_survivesViewModelRecreationWithSavedStateHandle() =
        runTest(testDispatcher) {
            seedSubjectsAndCheckIns()
            val savedStateHandle = SavedStateHandle()
            val firstVm = createViewModel(savedStateHandle)
            val firstJob = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { firstVm.uiState.collect() }
            advanceUntilIdle()

            val firstSubjects = firstVm.uiState.value.subjects
            val cn = firstSubjects.first { it.subjectId == "cn" }
            firstVm.onSubjectTapped(cn)
            firstVm.onAttendedInputChanged("52")
            firstVm.onTotalInputChanged("62")
            advanceUntilIdle()
            firstJob.cancel()

            val recreatedVm = createViewModel(savedStateHandle)
            val secondJob =
                backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { recreatedVm.uiState.collect() }
            advanceUntilIdle()

            val restoredDialog = currentDialog(recreatedVm)
            assertNotNull(restoredDialog)
            assertEquals("cn", restoredDialog!!.subjectId)
            assertEquals("52", restoredDialog.attendedInput)
            assertEquals("62", restoredDialog.totalInput)
            secondJob.cancel()
        }

    private fun currentDialog(viewModel: UpdateAttendanceViewModel): UpdateDialogUiState? {
        val state = viewModel.uiState.value
        return state.dialog
    }

    private fun createViewModel(savedStateHandle: SavedStateHandle = SavedStateHandle()): UpdateAttendanceViewModel =
        UpdateAttendanceViewModel(
            savedStateHandle = savedStateHandle,
            observePortalSubjects =
                ObservePortalSubjects(
                    semesterRepository = semesterRepository,
                    subjectRepository = subjectRepository,
                    checkInRepository = checkInRepository,
                ),
            updateSubjectFromPortal = UpdateSubjectFromPortal(subjectRepository = subjectRepository),
        )

    private fun seedSubjectsAndCheckIns() {
        subjectRepository.flow.value =
            listOf(
                testSubject("cn", "CN", openingAttended = 40, openingTotal = 48),
                testSubject("os", "OS", openingAttended = 0, openingTotal = 0),
            )
        // Tracked CN = 8/10; cancelled and holiday add 0.
        checkInRepository.checkInsFlow.value =
            listOf(
                cnCheckIn("c1", Answer.ATTENDED, attended = 2, weight = 2),
                cnCheckIn("c2", Answer.ATTENDED, attended = 2, weight = 2),
                cnCheckIn("c3", Answer.ATTENDED, attended = 2, weight = 2),
                cnCheckIn("c4", Answer.PARTIAL, attended = 1, weight = 2),
                cnCheckIn("c5", Answer.ATTENDED, attended = 1, weight = 1),
                cnCheckIn("c6", Answer.BUNKED, attended = 0, weight = 1),
                cnCheckIn("c7", Answer.CANCELLED, attended = 0, weight = 1),
                cnCheckIn("c8", Answer.HOLIDAY, attended = 0, weight = 1),
            )
    }

    private fun cnCheckIn(
        id: String,
        answer: Answer,
        attended: Int,
        weight: Int,
    ): CheckIn =
        CheckIn(
            id = id,
            subjectId = "cn",
            slotId = "slot-$id",
            localDate = LocalDate.of(2026, 12, 7),
            timeRange = TimeRange(LocalTime.of(9, 0), LocalTime.of(9, 50)),
            weight = weight,
            dueAt = Instant.parse("2026-12-07T04:20:00Z"),
            status = CheckInStatus.NOTIFIED,
            answer = answer,
            attendedPeriods = attended,
            answeredAt = Instant.parse("2026-12-07T04:25:00Z"),
            updatedAt = Instant.parse("2026-12-07T04:25:00Z"),
        )
}
