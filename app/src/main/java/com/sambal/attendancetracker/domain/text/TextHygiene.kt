package com.sambal.attendancetracker.domain.text

import java.text.Normalizer
import java.util.Locale

private const val MAX_SUBJECT_NAME_LENGTH = 40
private val WHITESPACE_RUN = Regex("\\s+")

sealed interface CleanNameResult {
    data class Valid(
        val clean: String,
        val nameKey: String,
    ) : CleanNameResult

    data object Empty : CleanNameResult

    data object TooLong : CleanNameResult
}

object TextHygiene {
    /**
     * Normalizes, converts line-break/tab control whitespace to spaces, strips remaining control
     * characters, and validates a subject name to prevent look-alike duplicates.
     */
    fun cleanName(raw: String): CleanNameResult {
        // NFKC folds full-width forms and compatibility ligatures before whitespace/length checks.
        val normalized = Normalizer.normalize(raw, Normalizer.Form.NFKC)
        // Convert tabs and line breaks to spaces before stripping ISO control chars so words stay split.
        val breaksAsSpaces = normalized.replace('\t', ' ').replace('\n', ' ').replace('\r', ' ')
        val withoutControl = breaksAsSpaces.filterNot { Character.isISOControl(it) }
        val collapsed = withoutControl.trim().replace(WHITESPACE_RUN, " ")
        return when {
            collapsed.isEmpty() -> CleanNameResult.Empty
            collapsed.length > MAX_SUBJECT_NAME_LENGTH -> CleanNameResult.TooLong
            else ->
                CleanNameResult.Valid(
                    clean = collapsed,
                    nameKey = collapsed.lowercase(Locale.ROOT),
                )
        }
    }
}
