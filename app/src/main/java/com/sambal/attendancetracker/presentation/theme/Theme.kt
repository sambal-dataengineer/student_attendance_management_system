package com.sambal.attendancetracker.presentation.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

@Immutable
data class AttendanceSemanticColors(
    val onTrack: Color,
    val onTrackContainer: Color,
    val onOnTrackContainer: Color,
    val behind: Color,
    val behindContainer: Color,
    val onBehindContainer: Color,
    val mixedContainer: Color,
    val onMixedContainer: Color,
    val holidayContainer: Color,
    val onHolidayContainer: Color,
    val calendarGreyContainer: Color,
    val onCalendarGreyContainer: Color,
)

private val LightSemanticColors =
    AttendanceSemanticColors(
        onTrack = OnTrackGreenLight,
        onTrackContainer = OnTrackContainerLight,
        onOnTrackContainer = OnOnTrackContainerLight,
        behind = BehindRedLight,
        behindContainer = BehindContainerLight,
        onBehindContainer = OnBehindContainerLight,
        mixedContainer = MixedBlueContainerLight,
        onMixedContainer = OnMixedBlueContainerLight,
        holidayContainer = HolidayYellowContainerLight,
        onHolidayContainer = OnHolidayYellowContainerLight,
        calendarGreyContainer = CalendarGreyContainerLight,
        onCalendarGreyContainer = OnCalendarGreyContainerLight,
    )

private val DarkSemanticColors =
    AttendanceSemanticColors(
        onTrack = OnTrackGreenDark,
        onTrackContainer = OnTrackContainerDark,
        onOnTrackContainer = OnOnTrackContainerDark,
        behind = BehindRedDark,
        behindContainer = BehindContainerDark,
        onBehindContainer = OnBehindContainerDark,
        mixedContainer = MixedBlueContainerDark,
        onMixedContainer = OnMixedBlueContainerDark,
        holidayContainer = HolidayYellowContainerDark,
        onHolidayContainer = OnHolidayYellowContainerDark,
        calendarGreyContainer = CalendarGreyContainerDark,
        onCalendarGreyContainer = OnCalendarGreyContainerDark,
    )

private val LocalAttendanceSemanticColors =
    staticCompositionLocalOf { LightSemanticColors }

private val LightColorScheme =
    lightColorScheme(
        primary = BrandPrimaryLight,
        onPrimary = BrandOnPrimaryLight,
        primaryContainer = BrandPrimaryContainerLight,
        onPrimaryContainer = BrandOnPrimaryContainerLight,
        secondary = BrandSecondaryLight,
        onSecondary = BrandOnSecondaryLight,
        secondaryContainer = BrandSecondaryContainerLight,
        onSecondaryContainer = BrandOnSecondaryContainerLight,
        tertiary = BrandTertiaryLight,
        onTertiary = BrandOnTertiaryLight,
        tertiaryContainer = BrandTertiaryContainerLight,
        onTertiaryContainer = BrandOnTertiaryContainerLight,
        background = BrandBackgroundLight,
        onBackground = BrandOnBackgroundLight,
        surface = BrandSurfaceLight,
        onSurface = BrandOnSurfaceLight,
        surfaceVariant = BrandSurfaceVariantLight,
        onSurfaceVariant = BrandOnSurfaceVariantLight,
        outline = BrandOutlineLight,
        error = BrandErrorLight,
        onError = BrandOnErrorLight,
        errorContainer = BrandErrorContainerLight,
        onErrorContainer = BrandOnErrorContainerLight,
    )

private val DarkColorScheme =
    darkColorScheme(
        primary = BrandPrimaryDark,
        onPrimary = BrandOnPrimaryDark,
        primaryContainer = BrandPrimaryContainerDark,
        onPrimaryContainer = BrandOnPrimaryContainerDark,
        secondary = BrandSecondaryDark,
        onSecondary = BrandOnSecondaryDark,
        secondaryContainer = BrandSecondaryContainerDark,
        onSecondaryContainer = BrandOnSecondaryContainerDark,
        tertiary = BrandTertiaryDark,
        onTertiary = BrandOnTertiaryDark,
        tertiaryContainer = BrandTertiaryContainerDark,
        onTertiaryContainer = BrandOnTertiaryContainerDark,
        background = BrandBackgroundDark,
        onBackground = BrandOnBackgroundDark,
        surface = BrandSurfaceDark,
        onSurface = BrandOnSurfaceDark,
        surfaceVariant = BrandSurfaceVariantDark,
        onSurfaceVariant = BrandOnSurfaceVariantDark,
        outline = BrandOutlineDark,
        error = BrandErrorDark,
        onError = BrandOnErrorDark,
        errorContainer = BrandErrorContainerDark,
        onErrorContainer = BrandOnErrorContainerDark,
    )

object AttendanceTheme {
    val colors: AttendanceSemanticColors
        @Composable
        @ReadOnlyComposable
        get() = LocalAttendanceSemanticColors.current
}

@Composable
fun AttendanceTrackerTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    val semanticColors = if (darkTheme) DarkSemanticColors else LightSemanticColors

    CompositionLocalProvider(LocalAttendanceSemanticColors provides semanticColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography,
            content = content,
        )
    }
}
