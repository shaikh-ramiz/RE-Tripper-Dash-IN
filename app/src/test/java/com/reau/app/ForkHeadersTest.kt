// SPDX-License-Identifier: AGPL-3.0-only

package com.reau.app

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Test

/** The files the maps-only fork adds to upstream's tree carry its licence header (MFIX-DES-14, MFIX-REQ-5.1). A new fork file joins the list. */
class ForkHeadersTest {
    private val header = "// SPDX-License-Identifier: AGPL-3.0-only"

    private val main = "app/src/main/java/com/reau/app"
    private val test = "app/src/test/java/com/reau/app"

    private val forkFiles = listOf(
        "aa/CardArea.kt",
        "phone/CallPresence.kt",
        "service/EndOfProjection.kt",
        "settings/MapsOnlyHolds.kt",
        "settings/MapsOnlyStartLine.kt",
        "ui/MapsOnlyText.kt",
    ).map { "$main/$it" } + listOf(
        "ForkHeadersTest.kt",
        "aa/CardAreaTest.kt",
        "aa/MapDownGuardTest.kt",
        "aa/MapsOnlyJoystickTest.kt",
        "aa/MapsOnlyQaTest.kt",
        "phone/CallPresenceTest.kt",
        "service/MapsOnlyIsWiredTest.kt",
        "service/MapsOnlyLogContentTest.kt",
        "service/ServerReminderTest.kt",
        "settings/MapsOnlyControlsTest.kt",
        "settings/MapsOnlyHoldsTest.kt",
        "settings/MapsOnlyParityTest.kt",
        "settings/MapsOnlyPlacementTest.kt",
        "settings/MapsOnlySettingTest.kt",
        "settings/MapsOnlyStartLineTest.kt",
        "ui/MapsOnlyScreensTest.kt",
    ).map { "$test/$it" }

    private fun root(): File = generateSequence(File("").absoluteFile) { it.parentFile }.first { File(it, "settings.gradle.kts").isFile }

    @Test
    fun `MAPS-TC-69 every file the fork adds carries the licence header`() {
        val root = root()
        val without = forkFiles.filter { File(root, it).useLines { lines -> lines.firstOrNull() } != header }
        assertEquals("files without the header", emptyList<String>(), without)
    }
}
