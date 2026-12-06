package com.sambal.attendancetracker.presentation.onboarding

import app.cash.turbine.test
import com.sambal.attendancetracker.domain.model.AppSettings
import com.sambal.attendancetracker.domain.model.ClassSlot
import com.sambal.attendancetracker.domain.model.OnboardingProgress
import com.sambal.attendancetracker.domain.model.OnboardingStep
import com.sambal.attendancetracker.domain.model.OpeningBalance
import com.sambal.attendancetracker.domain.model.OpeningBalanceValidationResult
import com.sambal.attendancetracker.domain.model.Semester
import com.sambal.attendancetracker.domain.model.SetupState
import com.sambal.attendancetracker.domain.model.Subject
import com.sambal.attendancetracker.domain.model.SubjectWithBalance
import com.sambal.attendancetracker.domain.repository.OnboardingProgressStore
import com.sambal.attendancetracker.domain.repository.SemesterRepository
import com.sambal.attendancetracker.domain.repository.SettingsRepository
import com.sambal.attendancetracker.domain.repository.SlotRepository
import com.sambal.attendancetracker.domain.repository.SubjectRepository
import com.sambal.attendancetracker.domain.schedule.AlarmScheduler
import com.sambal.attendancetracker.domain.schedule.TimeRange
import com.sambal.attendancetracker.domain.text.CleanNameResult
import com.sambal.attendancetracker.domain.text.TextHygiene
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.Instant
import java.time.LocalDate

@OptIn(ExperimentalCoroutinesApi::class)
class OnboardingTimetableViewModelTest {
    private val testDispatcher = StandardTestDispatcher()

    private lateinit var settingsRepository: FakeSettingsRepository
    private lateinit var semesterRepository: FakeSemesterRepository
    private lateinit var progressStore: FakeProgressStore
    private lateinit var subjectRepository: FakeSubjectRepository
    private lateinit var slotRepository: FakeSlotRepository

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        settingsRepository = FakeSettingsRepository()
        semesterRepository = FakeSemesterRepository()
        progressStore = FakeProgressStore()
        subjectRepository = FakeSubjectRepository()
        slotRepository = FakeSlotRepository()
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun createViewModel(): OnboardingTimetableViewModel =
        OnboardingTimetableViewModel(
            settingsRepository = settingsRepository,
            semesterRepository = semesterRepository,
            onboardingProgressStore = progressStore,
            subjectRepository = subjectRepository,
            slotRepository = slotRepository,
            alarmScheduler = AlarmScheduler {},
        )

    @Test
    fun init_restoresSetupNextWeekdayFromSettings() =
        runTest(testDispatcher) {
            settingsRepository.setInitial(
                AppSettings(
                    setupState = SetupState.IN_PROGRESS,
                    setupNextWeekday = 3,
                ),
            )
            val viewModel = createViewModel()
            advanceUntilIdle()

            assertTrue(viewModel.uiState.value.isLoaded)
            assertEquals(3, viewModel.uiState.value.currentSetupWeekday)
        }

    @Test
    fun timetableDayLoop_advancesEachDayAndRestOfWeekReachesSummary() =
        runTest(testDispatcher) {
            val viewModel = createViewModel()
            advanceUntilIdle()

            viewModel.onCompleteDay(restOfWeekNoClasses = false)
            advanceUntilIdle()
            assertEquals(1, viewModel.uiState.value.currentSetupWeekday)
            assertEquals(1, settingsRepository.current.setupNextWeekday)
            assertEquals(SetupState.IN_PROGRESS, settingsRepository.current.setupState)

            viewModel.onCompleteDay(restOfWeekNoClasses = false)
            advanceUntilIdle()
            assertEquals(2, viewModel.uiState.value.currentSetupWeekday)
            assertEquals(2, settingsRepository.current.setupNextWeekday)

            viewModel.navEvents.test {
                viewModel.onCompleteDay(restOfWeekNoClasses = true)
                assertEquals(
                    OnboardingTimetableNavEvent.ToStep(OnboardingStep.TIMETABLE_SUMMARY),
                    awaitItem(),
                )
            }
            assertEquals(OnboardingStep.TIMETABLE_SUMMARY, progressStore.current.currentStep)
            assertEquals(SetupState.IN_PROGRESS, settingsRepository.current.setupState)
        }

    @Test
    fun editDayFromSummary_returnsToChosenDayAndBackToSummary() =
        runTest(testDispatcher) {
            progressStore.setCurrentStep(OnboardingStep.TIMETABLE_SUMMARY)
            val viewModel = createViewModel()
            advanceUntilIdle()

            viewModel.navEvents.test {
                viewModel.onEditDayFromSummary(weekday = 2)
                assertEquals(
                    OnboardingTimetableNavEvent.ToStep(OnboardingStep.TIMETABLE_DAY),
                    awaitItem(),
                )
            }
            assertTrue(viewModel.uiState.value.isEditingDayFromSummary)
            assertEquals(2, viewModel.uiState.value.currentSetupWeekday)

            viewModel.navEvents.test {
                viewModel.onCompleteDay(restOfWeekNoClasses = false)
                assertEquals(
                    OnboardingTimetableNavEvent.ToStep(OnboardingStep.TIMETABLE_SUMMARY),
                    awaitItem(),
                )
            }
            assertFalse(viewModel.uiState.value.isEditingDayFromSummary)
        }

    @Test
    fun openingCounts_validatesSavesSkipsAndSetsActiveOnlyOnFinish() =
        runTest(testDispatcher) {
            val sem = semesterRepository.getOrCreateCurrentSemester()
            val maths = subjectRepository.createSubject(sem.id, "Maths")
            val physics = subjectRepository.createSubject(sem.id, "Physics")
            val viewModel = createViewModel()
            advanceUntilIdle()

            viewModel.navEvents.test {
                viewModel.onSummaryLooksGood()
                assertEquals(
                    OnboardingTimetableNavEvent.ToStep(OnboardingStep.OPENING_COUNTS),
                    awaitItem(),
                )
            }
            val currentSubjectId =
                viewModel.uiState.value.currentOpeningSubject
                    ?.subject
                    ?.id
            assertEquals(maths.subject.id, currentSubjectId)

            viewModel.onOpeningInputsChange(attended = "10", total = "8")
            viewModel.onOpeningSaveNext()
            assertEquals(
                OpeningBalanceValidationResult.AttendedExceedsTotal,
                viewModel.uiState.value.openingError,
            )

            viewModel.onOpeningInputsChange(attended = "6", total = "8")
            viewModel.onOpeningSaveNext()
            advanceUntilIdle()

            assertEquals(6, subjectRepository.balanceFor(maths.subject.id)?.attendedPeriods)
            assertEquals(8, subjectRepository.balanceFor(maths.subject.id)?.totalPeriods)
            val nextSubjectId =
                viewModel.uiState.value.currentOpeningSubject
                    ?.subject
                    ?.id
            assertEquals(physics.subject.id, nextSubjectId)
            assertEquals(SetupState.IN_PROGRESS, settingsRepository.current.setupState)

            viewModel.navEvents.test {
                viewModel.onOpeningSkip(skipAll = false)
                assertEquals(
                    OnboardingTimetableNavEvent.ToStep(OnboardingStep.ALL_SET),
                    awaitItem(),
                )
            }
            assertEquals(SetupState.IN_PROGRESS, settingsRepository.current.setupState)
            assertFalse(progressStore.current.isSetupComplete)

            viewModel.navEvents.test {
                viewModel.onAllSetFinish()
                assertEquals(OnboardingTimetableNavEvent.ToMainShell, awaitItem())
            }
            assertEquals(SetupState.ACTIVE, settingsRepository.current.setupState)
            assertTrue(progressStore.current.isSetupComplete)
        }

    @Test
    fun summaryLooksGood_withNoSubjects_skipsOpeningCountsAndAllSetBackNavigatesCorrectly() =
        runTest(testDispatcher) {
            val viewModel = createViewModel()
            advanceUntilIdle()

            viewModel.navEvents.test {
                viewModel.onSummaryLooksGood()
                assertEquals(
                    OnboardingTimetableNavEvent.ToStep(OnboardingStep.ALL_SET),
                    awaitItem(),
                )
            }
            assertEquals(SetupState.IN_PROGRESS, settingsRepository.current.setupState)

            var backTarget: OnboardingStep? = null
            viewModel.onBackPressed(OnboardingStep.ALL_SET) { backTarget = it }
            advanceUntilIdle()
            assertEquals(OnboardingStep.TIMETABLE_SUMMARY, backTarget)
            assertEquals(OnboardingStep.TIMETABLE_SUMMARY, progressStore.current.currentStep)
        }

    private class FakeSettingsRepository : SettingsRepository {
        private val flow = MutableStateFlow(AppSettings())

        val current: AppSettings
            get() = flow.value

        fun setInitial(settings: AppSettings) {
            flow.value = settings
        }

        override fun observeSettings(): Flow<AppSettings> = flow

        override suspend fun getSettings(): AppSettings = flow.value

        override suspend fun updatePreferences(
            periodMinutes: Int,
            targetPercent: Int,
        ): AppSettings = flow.value

        override suspend fun updateSetupProgress(
            setupState: SetupState,
            setupNextWeekday: Int,
        ): AppSettings {
            val updated =
                flow.value.copy(
                    setupState = setupState,
                    setupNextWeekday = setupNextWeekday,
                )
            flow.value = updated
            return updated
        }

        override suspend fun clearAllData() {
            flow.value = AppSettings()
        }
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
        private val subjects = MutableStateFlow<List<SubjectWithBalance>>(emptyList())

        fun balanceFor(subjectId: String): OpeningBalance? =
            subjects.value
                .firstOrNull { it.subject.id == subjectId }
                ?.openingBalance

        override fun observeActiveSubjects(semesterId: String): Flow<List<SubjectWithBalance>> =
            subjects.map { list ->
                list.filter { it.subject.semesterId == semesterId && it.subject.archivedAt == null }
            }

        override fun observeSubject(subjectId: String): Flow<SubjectWithBalance?> =
            subjects.map { list -> list.firstOrNull { it.subject.id == subjectId } }

        override suspend fun createSubject(
            semesterId: String,
            rawName: String,
            openingAttended: Int,
            openingTotal: Int,
        ): SubjectWithBalance {
            val valid = TextHygiene.cleanName(rawName) as CleanNameResult.Valid
            val subject =
                Subject(
                    id = "sub-${subjects.value.size + 1}",
                    semesterId = semesterId,
                    name = valid.clean,
                    nameKey = valid.nameKey,
                    archivedAt = null,
                    updatedAt = Instant.EPOCH,
                )
            val item =
                SubjectWithBalance(
                    subject = subject,
                    openingBalance = OpeningBalance(subject.id, openingAttended, openingTotal),
                )
            subjects.value = subjects.value + item
            return item
        }

        override suspend fun renameSubject(
            subjectId: String,
            rawName: String,
        ): Subject = error("Not used")

        override suspend fun upsertOpeningBalance(
            subjectId: String,
            attendedPeriods: Int,
            totalPeriods: Int,
        ): OpeningBalance {
            val balance = OpeningBalance(subjectId, attendedPeriods, totalPeriods)
            subjects.value =
                subjects.value.map { item ->
                    if (item.subject.id == subjectId) item.copy(openingBalance = balance) else item
                }
            return balance
        }

        override suspend fun archiveSubject(subjectId: String) = Unit
    }

    private class FakeSlotRepository : SlotRepository {
        private val slots = MutableStateFlow<List<ClassSlot>>(emptyList())

        override fun observeActiveSlots(): Flow<List<ClassSlot>> = slots

        override fun observeSlotsForWeekday(weekday: Int): Flow<List<ClassSlot>> =
            slots.map { list -> list.filter { it.weekday == weekday } }

        override suspend fun getSlotsForWeekday(weekday: Int): List<ClassSlot> =
            slots.value.filter { it.weekday == weekday }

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

        override suspend fun archiveSlot(slotId: String) = Unit
    }

    private class FakeProgressStore : OnboardingProgressStore {
        private val flow = MutableStateFlow(OnboardingProgress())

        val current: OnboardingProgress
            get() = flow.value

        override val progress: Flow<OnboardingProgress> = flow

        override suspend fun setCurrentStep(step: OnboardingStep) {
            flow.value = flow.value.copy(currentStep = step)
        }

        override suspend fun markBasicsDone() {
            flow.value =
                flow.value.copy(
                    currentStep = OnboardingStep.TIMETABLE_DAY,
                    isBasicsDone = true,
                )
        }

        override suspend fun markSetupComplete() {
            flow.value =
                OnboardingProgress(
                    currentStep = OnboardingStep.ALL_SET,
                    isBasicsDone = true,
                    isSetupComplete = true,
                )
        }

        override suspend fun reset() {
            flow.value = OnboardingProgress()
        }
    }
}
