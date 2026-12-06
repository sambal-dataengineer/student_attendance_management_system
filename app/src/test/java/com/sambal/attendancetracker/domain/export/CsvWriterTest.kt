package com.sambal.attendancetracker.domain.export

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CsvWriterTest {
    @Test
    fun write_includesUtf8BomAndCrlfLineEndings() {
        val csv =
            CsvWriter.write(
                headers = listOf("subject", "periods"),
                rows =
                    listOf(
                        listOf(CsvCell.Text("Maths"), CsvCell.Numeric("1")),
                    ),
            )

        assertTrue(csv.startsWith(CsvWriter.UTF8_BOM))
        assertEquals(
            "${CsvWriter.UTF8_BOM}subject,periods\r\nMaths,1\r\n",
            csv,
        )
    }

    @Test
    fun write_quotesCommasDoubleQuotesAndNewlinesPerRfc4180() {
        val csv =
            CsvWriter.write(
                headers = listOf("a", "b", "c"),
                rows =
                    listOf(
                        listOf(
                            CsvCell.Text("Maths, Adv"),
                            CsvCell.Text("Lab \"A\""),
                            CsvCell.Text("Line1\nLine2"),
                        ),
                    ),
            )

        val q = '"'
        val expected =
            "${CsvWriter.UTF8_BOM}a,b,c${CsvWriter.CRLF}" +
                "${q}Maths, Adv$q,${q}Lab $q${q}A$q$q$q,${q}Line1${'\n'}Line2$q${CsvWriter.CRLF}"
        assertEquals(expected, csv)
    }

    @Test
    fun write_neutralizesFormulaInjectionInTextButNotNumericCells() {
        val csv =
            CsvWriter.write(
                headers = listOf("text", "leading_space", "tab", "cr", "num"),
                rows =
                    listOf(
                        listOf(
                            CsvCell.Text("=SUM(A1:A2)"),
                            CsvCell.Text("  +123"),
                            CsvCell.Text("\t-45"),
                            CsvCell.Text("\r@cmd"),
                            CsvCell.Numeric("-5"),
                        ),
                    ),
            )

        val q = '"'
        val expected =
            "${CsvWriter.UTF8_BOM}text,leading_space,tab,cr,num${CsvWriter.CRLF}" +
                "'=SUM(A1:A2),'  +123,'${'\t'}-45,$q'${'\r'}@cmd$q,-5${CsvWriter.CRLF}"
        assertEquals(expected, csv)
    }

    @Test
    fun neutralizeFormula_handlesAllFormulaTriggerCharacters() {
        assertEquals("'=1+1", CsvWriter.neutralizeFormula("=1+1"))
        assertEquals("'+1+1", CsvWriter.neutralizeFormula("+1+1"))
        assertEquals("'-1+1", CsvWriter.neutralizeFormula("-1+1"))
        assertEquals("'@SUM(1)", CsvWriter.neutralizeFormula("@SUM(1)"))
        assertEquals("Normal Subject", CsvWriter.neutralizeFormula("Normal Subject"))
        assertEquals("", CsvWriter.neutralizeFormula(""))
    }
}
