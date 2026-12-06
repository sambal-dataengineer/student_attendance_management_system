package com.sambal.attendancetracker.presentation.timetable

import androidx.lifecycle.SavedStateHandle
import app.cash.turbine.test
import com.sambal.attendancetracker.domain.attendance.WeightSuggestion
import com.sambal.attendancetracker.domain.model.AppSettings
import com.sambal.attendancetracker.domain.model.ClassSlot
import com.sambal.attendancetracker.domain.model.DuplicateSubjectException
import com.sambal.attendancetracker.domain.model.OpeningBalance
import com.sambal.attendancetracker.domain.model.OpeningBalanceValidationResult
import com.sambal.attendancetracker.domain.model.Semester
import com.sambal.attendancetracker.domain.model.SetupState
import com.sambal.attendancetracker.domain.model.SlotLimitExceededException
import com.sambal.attendancetracker.domain.model.SlotOverlapException
import com.sambal.attendancetracker.domain.model.Subject
import com.sambal.attendancetracker.domain.model.SubjectLimitExceededException
import com.sambal.attendancetracker.domain.model.SubjectWithBalance
import com.sambal.attendancetracker.domain.repository.SemesterRepository
import com.sambal.attendancetracker.domain.repository.SettingsRepository
import com.sambal.attendancetracker.domain.repository.SlotRepository
import com.sambal.attendancetracker.domain.repository.SubjectRepository
import com.sambal.attendancetracker.domain.schedule.SlotRange
import com.sambal.attendancetracker.domain.schedule.TimeRange
import com.sambal.attendancetracker.domain.schedule.findOverlap
import com.sambal.attendancetracker.domain.text.CleanNameResult
import com.sambal.attendancetracker.domain.text.TextHygiene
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
class AddEditClassViewModelTest {
    private val testDispatcher = StandardTestDispatcher()

    private lateinit var semesterRepository: FakeSemesterRepository
    private lateinit var subjectRepository: FakeSubjectRepository
    private lateinit var slotRepository: FakeSlotRepository
    private lateinit var settingsRepository: FakeSettingsRepository

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        semesterRepository = FakeSemesterRepository()
        subjectRepository = FakeSubjectRepository()
        slotRepository = FakeSlotRepository(subjectRepository)
        settingsRepository = FakeSettingsRepository(AppSettings(periodMinutes = 50))
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun createViewModel(
        handle: SavedStateHandle = SavedStateHandle(mapOf(AddEditClassViewModel.ARG_WEEKDAY to 0)),
    ): AddEditClassViewModel =
        AddEditClassViewModel(
            savedStateHandle = handle,
            semesterRepository = semesterRepository,
            subjectRepository = subjectRepository,
            slotRepository = slotRepository,
            settingsRepository = settingsRepository,
        )

    @Test
    fun endTimeBeforeOrEqualStart_setsErrorAndDisablesSave() =
        runTest(testDispatcher) {
            val viewModel = createViewModel()
            val collectJob =
                backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
                    viewModel.uiState.collect()
                }
            advanceUntilIdle()

            viewModel.onStartTimeSelected(10, 0)
            viewModel.onEndTimeSelected(10, 0)
            advanceUntilIdle()

            assertTrue(viewModel.uiState.value.isEndBeforeOrEqualStart)
            assertFalse(viewModel.uiState.value.isSaveEnabled)

            viewModel.onEndTimeSelected(9, 45)
            advanceUntilIdle()

            assertTrue(viewModel.uiState.value.isEndBeforeOrEqualStart)
            assertFalse(viewModel.uiState.value.isSaveEnabled)

            viewModel.onEndTimeSelected(10, 50)
            advanceUntilIdle()

            assertFalse(viewModel.uiState.value.isEndBeforeOrEqualStart)
            assertTrue(viewModel.uiState.value.isSaveEnabled)
            collectJob.cancel()
        }

    @Test
    fun liveOverlapDetection_blocksOverlappingButAllowsTouchingRanges() =
        runTest(testDispatcher) {
            val maths = subjectRepository.createSubject("sem-1", "Maths")
            slotRepository.createSlot(
                subjectId = maths.subject.id,
                weekday = 0,
                timeRange = TimeRange(LocalTime.of(9, 0), LocalTime.of(9, 50)),
                weight = 1,
            )

            val viewModel = createViewModel()
            val collectJob =
                backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
                    viewModel.uiState.collect()
                }
            advanceUntilIdle()

            // Default 9:00-9:50 overlaps Maths.
            assertNotNull(viewModel.uiState.value.overlapConflict)
            assertEquals(
                "Maths",
                viewModel.uiState.value.overlapConflict
                    ?.subjectName,
            )
            assertFalse(viewModel.uiState.value.isSaveEnabled)

            // Touching end-to-start (9:50-10:40) must be allowed.
            viewModel.onStartTimeSelected(9, 50)
            viewModel.onEndTimeSelected(10, 40)
            advanceUntilIdle()

            assertNull(viewModel.uiState.value.overlapConflict)
            assertTrue(viewModel.uiState.value.isSaveEnabled)
            collectJob.cancel()
        }

    @Test
    fun editingSlot_ignoresSelfForOverlapAndUpdatesInPlace() =
        runTest(testDispatcher) {
            val maths = subjectRepository.createSubject("sem-1", "Maths")
            val slot =
                slotRepository.createSlot(
                    subjectId = maths.subject.id,
                    weekday = 0,
                    timeRange = TimeRange(LocalTime.of(9, 0), LocalTime.of(9, 50)),
                    weight = 1,
                )

            val handle =
                SavedStateHandle(
                    mapOf(
                        AddEditClassViewModel.ARG_WEEKDAY to 0,
                        AddEditClassViewModel.ARG_SLOT_ID to slot.id,
                    ),
                )
            val viewModel = createViewModel(handle)
            val collectJob =
                backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
                    viewModel.uiState.collect()
                }
            advanceUntilIdle()

            // Same slot range doesn't overlap with itself.
            assertNull(viewModel.uiState.value.overlapConflict)
            assertTrue(viewModel.uiState.value.isEditing)

            viewModel.onStartTimeSelected(9, 15)
            viewModel.onEndTimeSelected(10, 5)
            advanceUntilIdle()
            assertNull(viewModel.uiState.value.overlapConflict)

            viewModel.events.test {
                viewModel.onSave()
                advanceUntilIdle()
                assertEquals(AddEditClassEvent.Saved, awaitItem())
            }
            val updated = slotRepository.getSlotsForWeekday(0).single()
            assertEquals(LocalTime.of(9, 15), updated.timeRange.start)
            assertEquals(LocalTime.of(10, 5), updated.timeRange.end)
            collectJob.cancel()
        }

    @Test
    fun weightSuggestion_mapsOverTwoPeriodsToNeedsChoiceUntilPicked() =
        runTest(testDispatcher) {
            val maths = subjectRepository.createSubject("sem-1", "Maths")
            val viewModel = createViewModel()
            val collectJob =
                backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
                    viewModel.uiState.collect()
                }
            advanceUntilIdle()

            viewModel.onSelectExistingSubject(maths.subject.id)
            // 110m > 2 * 50m triggers WeightSuggestion.NeedsChoice.
            viewModel.onStartTimeSelected(10, 0)
            viewModel.onEndTimeSelected(11, 50)
            advanceUntilIdle()

            assertEquals(WeightSuggestion.NeedsChoice, viewModel.uiState.value.weightSuggestion)
            assertNull(viewModel.uiState.value.selectedWeight)

            viewModel.onSave()
            advanceUntilIdle()
            assertEquals(AddEditSaveError.WEIGHT_REQUIRED, viewModel.uiState.value.saveError)

            viewModel.onWeightSelected(2)
            advanceUntilIdle()
            assertEquals(2, viewModel.uiState.value.selectedWeight)
            assertNull(viewModel.uiState.value.saveError)

            viewModel.events.test {
                viewModel.onSave()
                advanceUntilIdle()
                assertEquals(AddEditClassEvent.Saved, awaitItem())
            }
            assertEquals(2, slotRepository.getSlotsForWeekday(0).single().weight)
            collectJob.cancel()
        }

    @Test
    fun duplicateSubjectAndNameHygiene_handledCorrectly() =
        runTest(testDispatcher) {
            val maths = subjectRepository.createSubject("sem-1", "Maths")
            val viewModel = createViewModel()
            val collectJob =
                backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
                    viewModel.uiState.collect()
                }
            advanceUntilIdle()

            viewModel.onSelectNewSubjectMode()
            viewModel.onNewSubjectNameChange("")
            advanceUntilIdle()
            viewModel.onSave()
            advanceUntilIdle()
            assertEquals(SubjectNameError.EMPTY, viewModel.uiState.value.subjectNameError)

            viewModel.onNewSubjectNameChange("A".repeat(41))
            advanceUntilIdle()
            assertEquals(SubjectNameError.TOO_LONG, viewModel.uiState.value.subjectNameError)

            viewModel.onNewSubjectNameChange("  maths ")
            advanceUntilIdle()
            assertEquals(
                maths.subject.id,
                viewModel.uiState.value.duplicateSubjectMatch
                    ?.id,
            )

            viewModel.onKeepEditingDuplicate()
            advanceUntilIdle()
            assertNull(viewModel.uiState.value.duplicateSubjectMatch)

            viewModel.onSelectExistingSubject(maths.subject.id, clearDraftName = true)
            advanceUntilIdle()
            assertFalse(viewModel.uiState.value.isNewSubject)
            assertEquals(maths.subject.id, viewModel.uiState.value.selectedSubjectId)
            collectJob.cancel()
        }

    @Test
    fun repositoryCaps_mapToFriendlySaveErrors() =
        runTest(testDispatcher) {
            val viewModel = createViewModel()
            val collectJob =
                backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
                    viewModel.uiState.collect()
                }
            advanceUntilIdle()

            viewModel.onSelectNewSubjectMode()
            viewModel.onNewSubjectNameChange("Physics")
            advanceUntilIdle()
            subjectRepository.nextError = SubjectLimitExceededException(30)
            viewModel.onSave()
            advanceUntilIdle()
            assertEquals(AddEditSaveError.SUBJECT_CAP_REACHED, viewModel.uiState.value.saveError)

            val existing = subjectRepository.createSubject("sem-1", "Physics")
            viewModel.onSelectExistingSubject(existing.subject.id)
            advanceUntilIdle()
            slotRepository.nextError = SlotLimitExceededException("Max 12 classes allowed on a single day")
            viewModel.onSave()
            advanceUntilIdle()
            assertEquals(AddEditSaveError.DAILY_SLOT_CAP_REACHED, viewModel.uiState.value.saveError)

            slotRepository.nextError = SlotLimitExceededException("Max 60 classes allowed in timetable")
            viewModel.onSave()
            advanceUntilIdle()
            assertEquals(AddEditSaveError.TOTAL_SLOT_CAP_REACHED, viewModel.uiState.value.saveError)
            collectJob.cancel()
        }

    @Test
    fun openingBalanceExpanded_validatesBeforeSavingAndSavedStateSurvivesRecreation() =
        runTest(testDispatcher) {
            val handle = SavedStateHandle(mapOf(AddEditClassViewModel.ARG_WEEKDAY to 0))
            val firstVm = createViewModel(handle)
            val job1 =
                backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
                    firstVm.uiState.collect()
                }
            advanceUntilIdle()

            firstVm.onSelectNewSubjectMode()
            firstVm.onNewSubjectNameChange("Chemistry")
            firstVm.onToggleOpeningExpanded()
            firstVm.onOpeningInputsChange(attended = "10", total = "8")
            firstVm.onStartTimeSelected(14, 0)
            firstVm.onEndTimeSelected(15, 40)
            advanceUntilIdle()
            job1.cancel()

            // Simulate process death recreation keeping the same SavedStateHandle.
            val restoredVm = createViewModel(handle)
            val job2 =
                backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
                    restoredVm.uiState.collect()
                }
            advanceUntilIdle()

            assertEquals("Chemistry", restoredVm.uiState.value.newSubjectName)
            assertEquals(LocalTime.of(14, 0), restoredVm.uiState.value.startTime)
            assertEquals(LocalTime.of(15, 40), restoredVm.uiState.value.endTime)
            assertEquals(2, restoredVm.uiState.value.selectedWeight)

            restoredVm.onSave()
            advanceUntilIdle()
            assertEquals(
                OpeningBalanceValidationResult.AttendedExceedsTotal,
                restoredVm.uiState.value.openingBalanceError,
            )

            restoredVm.onOpeningInputsChange(attended = "6", total = "8")
            advanceUntilIdle()
            restoredVm.events.test {
                restoredVm.onSave()
                advanceUntilIdle()
                assertEquals(AddEditClassEvent.Saved, awaitItem())
            }
            val created = subjectRepository.currentSubjects().single { it.subject.name == "Chemistry" }
            assertEquals(6, created.openingBalance?.attendedPeriods)
            assertEquals(8, created.openingBalance?.totalPeriods)
            job2.cancel()
        }

    private class FakeSettingsRepository(
        initial: AppSettings,
    ) : SettingsRepository {
        private val flow = MutableStateFlow(initial)

        override fun observeSettings(): Flow<AppSettings> = flow

        override suspend fun getSettings(): AppSettings = flow.value

        override suspend fun updatePreferences(
            periodMinutes: Int,
            targetPercent: Int,
        ): AppSettings = flow.value

        override suspend fun updateSetupProgress(
            setupState: SetupState,
            setupNextWeekday: Int,
        ): AppSettings = flow.value

        override suspend fun clearAllData() = Unit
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
        private val flow = MutableStateFlow<Semester?>(semester)

        override fun observeCurrentSemester(): Flow<Semester?> = flow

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
        var nextError: Throwable? = null

        fun currentSubjects(): List<SubjectWithBalance> = flow.value

        override fun observeActiveSubjects(semesterId: String): Flow<List<SubjectWithBalance>> =
            flow.map { list -> list.filter { it.subject.semesterId == semesterId && it.subject.archivedAt == null } }

        override fun observeSubject(subjectId: String): Flow<SubjectWithBalance?> =
            flow.map { list -> list.firstOrNull { it.subject.id == subjectId } }

        override suspend fun createSubject(
            semesterId: String,
            rawName: String,
            openingAttended: Int,
            openingTotal: Int,
        ): SubjectWithBalance {
            nextError?.let {
                nextError = null
                throw it
            }
            val valid = TextHygiene.cleanName(rawName) as CleanNameResult.Valid
            if (flow.value.any { it.subject.nameKey == valid.nameKey && it.subject.archivedAt == null }) {
                throw DuplicateSubjectException(valid.clean)
            }
            val subject =
                Subject(
                    id = "sub-${flow.value.size + 1}",
                    semesterId = semesterId,
                    name = valid.clean,
                    nameKey = valid.nameKey,
                    archivedAt = null,
                    updatedAt = Instant.EPOCH,
                )
            val created =
                SubjectWithBalance(
                    subject = subject,
                    openingBalance = OpeningBalance(subject.id, openingAttended, openingTotal),
                )
            flow.value = flow.value + created
            return created
        }

        override suspend fun renameSubject(
            subjectId: String,
            rawName: String,
        ): Subject = error("Not used")

        override suspend fun upsertOpeningBalance(
            subjectId: String,
            attendedPeriods: Int,
            totalPeriods: Int,
        ): OpeningBalance = OpeningBalance(subjectId, attendedPeriods, totalPeriods)

        override suspend fun archiveSubject(subjectId: String) = Unit
    }

    private class FakeSlotRepository(
        private val subjectRepository: FakeSubjectRepository,
    ) : SlotRepository {
        private val flow = MutableStateFlow<List<ClassSlot>>(emptyList())
        var nextError: Throwable? = null

        override fun observeActiveSlots(): Flow<List<ClassSlot>> = flow

        override fun observeSlotsForWeekday(weekday: Int): Flow<List<ClassSlot>> =
            flow.map { list -> list.filter { it.weekday == weekday && it.archivedAt == null } }

        override suspend fun getSlotsForWeekday(weekday: Int): List<ClassSlot> =
            flow.value.filter { it.weekday == weekday && it.archivedAt == null }

        override suspend fun createSlot(
            subjectId: String,
            weekday: Int,
            timeRange: TimeRange,
            weight: Int,
        ): ClassSlot {
            nextError?.let {
                nextError = null
                throw it
            }
            checkNoOverlap(weekday, timeRange, ignoreId = null)
            val slot =
                ClassSlot(
                    id = "slot-${flow.value.size + 1}",
                    subjectId = subjectId,
                    weekday = weekday,
                    timeRange = timeRange,
                    weight = weight,
                    updatedAt = Instant.EPOCH,
                )
            flow.value = flow.value + slot
            return slot
        }

        override suspend fun updateSlot(
            slotId: String,
            weekday: Int,
            timeRange: TimeRange,
            weight: Int,
        ): ClassSlot {
            checkNoOverlap(weekday, timeRange, ignoreId = slotId)
            val existing = flow.value.first { it.id == slotId }
            val updated =
                existing.copy(
                    weekday = weekday,
                    timeRange = timeRange,
                    weight = weight,
                    version = existing.version + 1,
                )
            flow.value = flow.value.map { if (it.id == slotId) updated else it }
            return updated
        }

        override suspend fun archiveSlot(slotId: String) {
            flow.value = flow.value.filterNot { it.id == slotId }
        }

        private fun checkNoOverlap(
            weekday: Int,
            timeRange: TimeRange,
            ignoreId: String?,
        ) {
            val namesById = subjectRepository.currentSubjects().associate { it.subject.id to it.subject.name }
            val existingRanges =
                flow.value
                    .filter { it.weekday == weekday && it.archivedAt == null }
                    .map { SlotRange(it.id, namesById[it.subjectId].orEmpty(), it.timeRange) }
            findOverlap(timeRange, existingRanges, ignoreId = ignoreId)?.let { conflict ->
                throw SlotOverlapException(conflict)
            }
        }
    }
}
