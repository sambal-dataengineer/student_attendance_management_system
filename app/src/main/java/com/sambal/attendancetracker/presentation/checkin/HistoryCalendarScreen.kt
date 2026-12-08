package com.sambal.attendancetracker.presentation.checkin

import android.content.res.Configuration
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sambal.attendancetracker.R
import com.sambal.attendancetracker.domain.calendar.CalendarClassRecord
import com.sambal.attendancetracker.domain.calendar.CalendarDayEvaluation
import com.sambal.attendancetracker.domain.calendar.CalendarMonthRange
import com.sambal.attendancetracker.domain.calendar.DayStatus
import com.sambal.attendancetracker.domain.model.Answer
import com.sambal.attendancetracker.domain.schedule.AppTime
import com.sambal.attendancetracker.domain.schedule.TimeRange
import com.sambal.attendancetracker.domain.usecase.CalendarDayData
import com.sambal.attendancetracker.presentation.components.weekdayShortNameRes
import com.sambal.attendancetracker.presentation.theme.AttendanceTrackerTheme
import kotlinx.coroutines.flow.distinctUntilChanged
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

private val SCREEN_PADDING = 16.dp
private val CELL_GAP = 6.dp
private val HEADER_GAP = 8.dp
private val BACK_BUTTON_SIZE = 48.dp
private const val DAYS_IN_WEEK = 7

private val MONTH_YEAR_FORMATTER: DateTimeFormatter =
    DateTimeFormatter.ofPattern("MMMM yyyy", Locale.US)

const val TEST_TAG_CALENDAR_SCREEN = "history_calendar_screen"
const val TEST_TAG_CALENDAR_PREV_MONTH = "calendar_prev_month"
const val TEST_TAG_CALENDAR_NEXT_MONTH = "calendar_next_month"
const val TEST_TAG_CALENDAR_MONTH_TITLE = "calendar_month_title"
const val TEST_TAG_CALENDAR_PAGER = "calendar_pager"
const val TEST_TAG_CALENDAR_DAY_SHEET = "calendar_day_sheet"

fun calendarDayCellTag(date: LocalDate): String = "calendar_day_$date"

@Composable
fun HistoryCalendarRoute(
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: HistoryCalendarViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    HistoryCalendarScreen(
        state = uiState,
        onNavigateBack = onNavigateBack,
        onSelectPage = viewModel::onSelectPage,
        onPreviousMonth = viewModel::onPreviousMonth,
        onNextMonth = viewModel::onNextMonth,
        onDayTapped = viewModel::onDayTapped,
        onDismissDaySheet = viewModel::onDismissDaySheet,
        modifier = modifier,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HistoryCalendarScreen(
    state: HistoryCalendarUiState,
    onNavigateBack: () -> Unit,
    onSelectPage: (Int) -> Unit,
    onPreviousMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onDayTapped: (LocalDate) -> Unit,
    onDismissDaySheet: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Scaffold(
        modifier =
            modifier
                .fillMaxSize()
                .testTag(TEST_TAG_CALENDAR_SCREEN),
        topBar = {
            TopAppBar(
                title = { Text(text = stringResource(R.string.calendar_title)) },
                navigationIcon = {
                    IconButton(
                        onClick = onNavigateBack,
                        modifier = Modifier.sizeIn(minWidth = BACK_BUTTON_SIZE, minHeight = BACK_BUTTON_SIZE),
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_arrow_back),
                            contentDescription = stringResource(R.string.onboarding_back_cd),
                        )
                    }
                },
            )
        },
    ) { innerPadding ->
        if (!state.isLoaded) {
            Box(
                modifier =
                    Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator()
            }
        } else {
            CalendarContent(
                state = state,
                onSelectPage = onSelectPage,
                onPreviousMonth = onPreviousMonth,
                onNextMonth = onNextMonth,
                onDayTapped = onDayTapped,
                modifier =
                    Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
            )
        }
    }

    val selectedDay = state.selectedDay
    if (selectedDay != null) {
        ModalBottomSheet(onDismissRequest = onDismissDaySheet) {
            CalendarDayBottomSheetContent(day = selectedDay)
        }
    }
}

@Composable
private fun CalendarContent(
    state: HistoryCalendarUiState,
    onSelectPage: (Int) -> Unit,
    onPreviousMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onDayTapped: (LocalDate) -> Unit,
    modifier: Modifier = Modifier,
) {
    val pagerState =
        rememberPagerState(
            initialPage = state.monthRange.indexOf(state.visibleMonth),
            pageCount = { state.monthRange.monthCount },
        )
    val latestVisibleMonth by rememberUpdatedState(state.visibleMonth)
    val latestRange by rememberUpdatedState(state.monthRange)

    // Sync settled user swipes to ViewModel so mid-animation states do not snap back.
    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.settledPage }
            .distinctUntilChanged()
            .collect { settledPage ->
                if (settledPage in 0 until latestRange.monthCount) {
                    val settledMonth = latestRange.monthAt(settledPage)
                    if (settledMonth != latestVisibleMonth) {
                        onSelectPage(settledPage)
                    }
                }
            }
    }

    LaunchedEffect(state.visibleMonth, state.monthRange) {
        val targetPage = state.monthRange.indexOf(state.visibleMonth)
        if (pagerState.currentPage != targetPage) {
            pagerState.animateScrollToPage(targetPage)
        }
    }

    val displayedMonth =
        if (pagerState.currentPage in 0 until state.monthRange.monthCount) {
            state.monthRange.monthAt(pagerState.currentPage)
        } else {
            state.visibleMonth
        }

    Column(
        modifier =
            modifier
                .verticalScroll(rememberScrollState())
                .padding(horizontal = SCREEN_PADDING, vertical = HEADER_GAP),
        verticalArrangement = Arrangement.spacedBy(HEADER_GAP),
    ) {
        MonthNavigationHeader(
            month = displayedMonth,
            canGoPrevious = state.monthRange.canGoPrevious(displayedMonth),
            canGoNext = state.monthRange.canGoNext(displayedMonth),
            onPreviousMonth = onPreviousMonth,
            onNextMonth = onNextMonth,
        )

        WeekdayHeaderRow()

        HorizontalPager(
            state = pagerState,
            modifier =
                Modifier
                    .fillMaxWidth()
                    .testTag(TEST_TAG_CALENDAR_PAGER),
        ) { pageIndex ->
            val pageMonth = state.monthRange.monthAt(pageIndex)
            val pageDays =
                if (pageMonth == state.visibleMonth && state.days.isNotEmpty()) {
                    state.days
                } else {
                    placeholderDaysForMonth(pageMonth = pageMonth, today = state.today)
                }
            MonthGrid(
                month = pageMonth,
                today = state.today,
                days = pageDays,
                onDayTapped = onDayTapped,
            )
        }

        Spacer(modifier = Modifier.height(HEADER_GAP))
        HorizontalDivider()
        Spacer(modifier = Modifier.height(HEADER_GAP))

        CalendarLegend()
    }
}

@Composable
private fun MonthNavigationHeader(
    month: YearMonth,
    canGoPrevious: Boolean,
    canGoNext: Boolean,
    onPreviousMonth: () -> Unit,
    onNextMonth: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        IconButton(
            onClick = onPreviousMonth,
            enabled = canGoPrevious,
            modifier =
                Modifier
                    .sizeIn(minWidth = BACK_BUTTON_SIZE, minHeight = BACK_BUTTON_SIZE)
                    .testTag(TEST_TAG_CALENDAR_PREV_MONTH),
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_chevron_left),
                contentDescription = stringResource(R.string.calendar_prev_month_cd),
            )
        }

        Text(
            text = month.format(MONTH_YEAR_FORMATTER),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.testTag(TEST_TAG_CALENDAR_MONTH_TITLE),
        )

        IconButton(
            onClick = onNextMonth,
            enabled = canGoNext,
            modifier =
                Modifier
                    .sizeIn(minWidth = BACK_BUTTON_SIZE, minHeight = BACK_BUTTON_SIZE)
                    .testTag(TEST_TAG_CALENDAR_NEXT_MONTH),
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_chevron_right),
                contentDescription = stringResource(R.string.calendar_next_month_cd),
            )
        }
    }
}

@Composable
private fun WeekdayHeaderRow() {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(CELL_GAP),
    ) {
        for (weekday in AppTime.MONDAY..AppTime.SUNDAY) {
            Text(
                text = stringResource(weekdayShortNameRes(weekday)),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun MonthGrid(
    month: YearMonth,
    today: LocalDate,
    days: List<CalendarDayData>,
    onDayTapped: (LocalDate) -> Unit,
) {
    // Month starts on Monday (1 -> 0 leading blanks, ..., Sunday 7 -> 6 leading blanks).
    val leadingBlanks = month.atDay(1).dayOfWeek.value - 1
    val cells: List<CalendarDayData?> =
        buildList {
            repeat(leadingBlanks) { add(null) }
            addAll(days)
            val remainder = size % DAYS_IN_WEEK
            if (remainder != 0) {
                repeat(DAYS_IN_WEEK - remainder) { add(null) }
            }
        }
    val weeks = cells.chunked(DAYS_IN_WEEK)

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(CELL_GAP),
    ) {
        weeks.forEach { week ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(CELL_GAP),
            ) {
                week.forEach { dayData ->
                    if (dayData == null) {
                        Spacer(modifier = Modifier.weight(1f))
                    } else {
                        CalendarDayCell(
                            day = dayData,
                            today = today,
                            onClick = { onDayTapped(dayData.date) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }
    }
}

private fun placeholderDaysForMonth(
    pageMonth: YearMonth,
    today: LocalDate,
): List<CalendarDayData> =
    (1..pageMonth.lengthOfMonth()).map { dayOfMonth ->
        val date = pageMonth.atDay(dayOfMonth)
        CalendarDayData(
            date = date,
            isToday = date == today,
            isHoliday = false,
            evaluation = CalendarDayEvaluation(status = DayStatus.GREY, hasUnanswered = false),
            classes = emptyList(),
        )
    }

@Preview(showBackground = true)
@Preview(showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun HistoryCalendarScreenPreview() {
    val previewMonth = YearMonth.of(2026, 12)
    val today = LocalDate.of(2026, 12, 8)
    val sampleDays =
        (1..previewMonth.lengthOfMonth()).map { day ->
            val date = previewMonth.atDay(day)
            val evaluation =
                when (day) {
                    1, 2 -> CalendarDayEvaluation(DayStatus.GREEN, hasUnanswered = false)
                    3 -> CalendarDayEvaluation(DayStatus.RED, hasUnanswered = false)
                    4 -> CalendarDayEvaluation(DayStatus.BLUE, hasUnanswered = false)
                    5 -> CalendarDayEvaluation(DayStatus.HOLIDAY, hasUnanswered = false)
                    7 -> CalendarDayEvaluation(DayStatus.GREEN, hasUnanswered = true)
                    8 -> CalendarDayEvaluation(DayStatus.GREY, hasUnanswered = true)
                    else -> CalendarDayEvaluation(DayStatus.GREY, hasUnanswered = false)
                }
            val classes =
                if (day == 4) {
                    listOf(
                        CalendarClassRecord(
                            subjectName = "Maths",
                            timeRange = TimeRange(LocalTime.of(9, 0), LocalTime.of(9, 50)),
                            weight = 1,
                            answer = Answer.ATTENDED,
                        ),
                        CalendarClassRecord(
                            subjectName = "Physics Lab",
                            timeRange = TimeRange(LocalTime.of(14, 0), LocalTime.of(15, 40)),
                            weight = 2,
                            answer = Answer.PARTIAL,
                        ),
                    )
                } else {
                    emptyList()
                }
            CalendarDayData(
                date = date,
                isToday = date == today,
                isHoliday = day == 5,
                evaluation = evaluation,
                classes = classes,
            )
        }
    AttendanceTrackerTheme {
        Surface {
            HistoryCalendarScreen(
                state =
                    HistoryCalendarUiState(
                        isLoaded = true,
                        today = today,
                        visibleMonth = previewMonth,
                        monthRange =
                            CalendarMonthRange(
                                startMonth = YearMonth.of(2026, 8),
                                endMonth = YearMonth.of(2027, 1),
                            ),
                        canGoPrevious = true,
                        canGoNext = true,
                        days = sampleDays,
                    ),
                onNavigateBack = {},
                onSelectPage = {},
                onPreviousMonth = {},
                onNextMonth = {},
                onDayTapped = {},
                onDismissDaySheet = {},
            )
        }
    }
}
