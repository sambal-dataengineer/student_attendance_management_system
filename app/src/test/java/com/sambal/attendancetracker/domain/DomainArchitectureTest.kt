package com.sambal.attendancetracker.domain

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class DomainArchitectureTest {
    @Test
    fun domainSources_containNoPlatformOrFrameworkImports() {
        val domainDir = locateDomainDirectory()
        val kotlinFiles =
            domainDir
                .walkTopDown()
                .filter { it.isFile && it.extension == "kt" }
                .toList()

        assertTrue("Expected at least one Kotlin file in ${domainDir.path}", kotlinFiles.isNotEmpty())

        val forbiddenPrefixes =
            listOf(
                "android.",
                "androidx.",
                "com.google.",
                "dagger.",
                "javax.inject.",
            )

        val violations = mutableListOf<String>()
        for (file in kotlinFiles) {
            file.readLines().forEachIndexed { index, rawLine ->
                val line = rawLine.trim()
                if (line.startsWith("import ")) {
                    val imported = line.removePrefix("import ").trim()
                    if (forbiddenPrefixes.any { imported.startsWith(it) }) {
                        violations.add("${file.name}:${index + 1}: $line")
                    }
                }
            }
        }

        assertTrue(
            "Forbidden imports found in domain package:\n${violations.joinToString("\n")}",
            violations.isEmpty(),
        )
    }

    private fun locateDomainDirectory(): File {
        val candidates =
            listOf(
                File("src/main/java/com/sambal/attendancetracker/domain"),
                File("app/src/main/java/com/sambal/attendancetracker/domain"),
            )
        return candidates.firstOrNull { it.isDirectory }
            ?: error("Could not locate domain directory from ${File(".").absolutePath}")
    }
}
