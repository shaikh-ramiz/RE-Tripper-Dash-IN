// SPDX-License-Identifier: AGPL-3.0-only

package com.reau.app.settings

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The ride log's line of what maps only holds, written at the start of a projection (MFIX-DES-13). */
class MapsOnlyStartLineTest {
    private val held = "autoCrop=off fixedCrop=nav strongerVideo=off safetyKeyframes=off containBigFrames=off " +
        "reactToStalledOutput=off updateNotice=off googleHeadUnit=off"

    /** A rider who saved the opposite of every held value. */
    private val saved = REauSettings(
        mapsOnly = true, autoCrop = true, fixedCrop = FixedCrop.APPS, strongerVideo = true, containBigFrames = true,
        reactToStalledOutput = true, updateNotice = true, googleHeadUnit = true,
    )

    @Test
    fun `MFIX-TC-33 the start line holds names, values, bit rates and the fit in use`() {
        assertEquals("maps-only holds: $held; video 400/200 kbps; fit: factory default", saved.sanitized().holdsStartLine())
    }

    @Test
    fun `MFIX-TC-33 the names and values are those of the one list of held settings`() {
        val line = saved.holdsStartLine()!!
        assertEquals(HELD_FIELDS.joinToString(" ") { "${it.name}=${it.inEffect(saved)}" }, line.substringAfter(": ").substringBefore(";"))
    }

    @Test
    fun `MFIX-TC-33 the fit is named factory default, factory left-hand or rider`() {
        val fits = mapOf(
            REauSettings.DEFAULT_NAV_FIT to "factory default",
            LeftHandNavFit.LEFT_HAND_FIT to "factory left-hand",
            REauSettings.DEFAULT_NAV_FIT.copy(cropPercent = 90) to "rider",
        )
        for ((fit, words) in fits) {
            assertEquals(words, saved.copy(navFit = fit).sanitized().holdsStartLine()!!.substringAfter("; fit: "))
        }
    }

    @Test
    fun `MFIX-TC-35 with mode off there is no start line`() {
        assertNull(saved.copy(mapsOnly = false).holdsStartLine())
    }

    @Test
    fun `MFIX-TC-35 the projection's start writes it after the settings in use, from the same settings`() {
        val prepare = File("src/main/java/com/reau/app/service/ProjectionService.kt").readText()
            .substringAfter("override fun prepare(): String? {").substringBefore("marks.reset()")
        val written = "inUse.holdsStartLine()?.let { RideDiagnostics.log(\"settings\", it) }"
        assertTrue(prepare, prepare.indexOf("SettingsInUse.line(inUse)") in 0 until prepare.indexOf(written))
    }
}
