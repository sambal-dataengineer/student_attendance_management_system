package com.sambal.attendancetracker.domain.export

sealed interface CsvCell {
    data class Text(
        val value: String,
    ) : CsvCell

    data class Numeric(
        val value: String,
    ) : CsvCell
}

/**
 * Pure Kotlin RFC 4180 CSV serializer with UTF-8 BOM, CRLF line endings, and
 * spreadsheet formula-injection neutralization on text cells.
 */
object CsvWriter {
    const val UTF8_BOM = "\uFEFF"
    const val CRLF = "\r\n"
    private val FORMULA_TRIGGER_CHARS = setOf('=', '+', '-', '@')

    fun write(
        headers: List<String>,
        rows: List<List<CsvCell>>,
    ): String =
        buildString {
            // UTF-8 BOM ensures Excel on Windows opens Unicode symbols cleanly.
            append(UTF8_BOM)
            appendRow(headers.map { CsvCell.Text(it) })
            for (row in rows) {
                appendRow(row)
            }
        }

    internal fun formatCell(cell: CsvCell): String =
        when (cell) {
            is CsvCell.Text -> quoteIfNeeded(neutralizeFormula(cell.value))
            is CsvCell.Numeric -> quoteIfNeeded(cell.value)
        }

    internal fun neutralizeFormula(value: String): String {
        val startsWithControlTrigger = value.startsWith('\t') || value.startsWith('\r')
        val firstNonWhitespace = value.trimStart().firstOrNull()
        val startsWithFormulaChar = firstNonWhitespace != null && firstNonWhitespace in FORMULA_TRIGGER_CHARS
        // Prefixing ' prevents spreadsheets from executing user-entered text (like subject names) as formulas.
        return if (startsWithControlTrigger || startsWithFormulaChar) {
            "'$value"
        } else {
            value
        }
    }

    internal fun quoteIfNeeded(value: String): String {
        val needsQuoting =
            value.contains(',') ||
                value.contains('"') ||
                value.contains('\r') ||
                value.contains('\n')
        return if (needsQuoting) {
            val quote = '"'
            val escaped = value.replace("$quote", "$quote$quote")
            "$quote$escaped$quote"
        } else {
            value
        }
    }

    private fun StringBuilder.appendRow(cells: List<CsvCell>) {
        cells.forEachIndexed { index, cell ->
            if (index > 0) append(',')
            append(formatCell(cell))
        }
        append(CRLF)
    }
}
