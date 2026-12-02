package com.hallow.nas.ui

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

// Every icon the screens ask for is in FaData (a missing one would just be blank).
class IconsTest {
    @Test fun everyIconUsedIsThere() {
        val src = File("src/main/java/com/hallow/nas/ui").listFiles()!!.filter { it.name != "FaData.kt" }.joinToString("\n") { it.readText() }
        val direct = Regex("""(?:FaIcon\(|Lead\(|ListRow\(|IconAction\(|icon = )"([a-z0-9-]+)"""").findAll(src).map { it.groupValues[1] }
        val triples = Regex("""Triple\("[^"]*", "[^"]*", "([a-z0-9-]+)"\)""").findAll(src).map { it.groupValues[1] }
        val whens = src.lines().filter { it.contains("val icon = when") || it.contains("Lead(when") }
            .flatMap { l -> Regex("""-> "([a-z0-9-]+)"""").findAll(l).map { it.groupValues[1] }.toList() }
        val headline = Regex("""Triple\("([a-z0-9-]+)", P\.""").findAll(src).map { it.groupValues[1] }
        val used = (direct + triples + whens + headline).toSet()
        assertTrue(used.size > 30)
        val missing = used.filter { FaData.solid[it] == null }
        assertTrue("not in FaData: $missing", missing.isEmpty())
    }
}
