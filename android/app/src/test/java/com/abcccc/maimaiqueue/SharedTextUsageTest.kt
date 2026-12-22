package com.abcccc.maimaiqueue

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Every Android client draws text through the shared `Text` in ui-common (PanguText.kt), which
 * adds the space between Chinese and Latin letters or numbers and makes the `·` separator one
 * character wide. A file that imports Material's `Text` directly skips both; six files did until
 * 2026-12-22, two of them the 1.5.0 menu and dialog parts.
 */
class SharedTextUsageTest {
    @Test
    fun noClientSourceImportsMaterialTextDirectly() {
        val roots = listOf(
            File("src/main/java"),
            File("../ui-common/src/main/java"),
            File("../player-app/src/main/kotlin")
        )
        roots.forEach { assertTrue("missing source folder ${it.path}", it.isDirectory) }
        val direct = Regex("""^import androidx\.compose\.(material3\.Text|foundation\.text\.BasicText)\s*$""")
        val offenders = roots
            .flatMap { root -> root.walkTopDown().filter { it.isFile && it.extension == "kt" }.toList() }
            .filter { file -> file.readLines().any { direct.matches(it) } }
            .map { it.path }
        assertEquals(emptyList<String>(), offenders)
    }
}
