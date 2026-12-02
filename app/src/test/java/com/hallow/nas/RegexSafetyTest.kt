package com.hallow.nas

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

// Android's regex engine (ICU) doesn't take every JVM flag: nothing in the app may use the ones that throw or behave differently there.
class RegexSafetyTest {
    @Test fun noJvmOnlyRegexFeatures() {
        val banned = listOf("UNICODE_CHARACTER_CLASS", "(?U)", "CANON_EQ", "\\p{Is", "\\p{java", "\\X", "\\R")
        val found = File("src/main/java").walkTopDown().filter { it.isFile && it.extension == "kt" }.flatMap { f ->
            f.readLines().withIndex().flatMap { (i, l) -> banned.filter { l.contains(it) }.map { "${f.name}:${i + 1} $it" } }
        }.toList()
        assertTrue(found.joinToString("\n"), found.isEmpty())
    }
}
