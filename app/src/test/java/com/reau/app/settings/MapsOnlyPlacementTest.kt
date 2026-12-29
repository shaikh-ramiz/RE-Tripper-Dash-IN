// SPDX-License-Identifier: AGPL-3.0-only

package com.reau.app.settings

import com.reau.app.aa.AaScreen
import com.reau.app.aa.AaVideo
import com.reau.app.dash.DashConfig
import com.reau.app.service.LiveTuning
import com.reau.app.video.LiveZoom
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The crop and the zoom with maps only on and off: with it on, every screen is placed and zoomed as the navigation's. */
class MapsOnlyPlacementTest {
    private val on = REauSettings(mapsOnly = true)
    private val off = REauSettings()
    private val adjusted = on.copy(navFit = REauSettings.DEFAULT_NAV_FIT.copy(cropX = 40, cropY = 10))
    private val zooms = LiveZoom.MIN..LiveZoom.MAX step LiveZoom.STEP

    @Test
    fun `MAPS-TC-6 mappingFor returns the saved navigation fit for all four states with mode on`() {
        for (settings in listOf(on, adjusted)) {
            for (screen in AaScreen.entries) assertEquals("$screen", settings.navMapping, settings.mappingFor(screen))
        }
        assertNotEquals("the rider's own fit is honoured", on.navMapping, adjusted.navMapping)
    }

    @Test
    fun `MAPS-TC-7 mappingFor returns upstream's values with mode off`() {
        for (screen in AaScreen.entries) {
            assertEquals("$screen", if (screen == AaScreen.NAV) off.navMapping else off.mapping, off.mappingFor(screen))
        }
    }

    @Test
    fun `MAPS-TC-8 a refit is needed when mapsOnly flips`() {
        assertTrue(off.refitNeeded(on))
        assertTrue(on.refitNeeded(off))
    }

    /** Equal fits place every screen alike, yet the flip changes which screens are zoomed, so the picture is placed again. */
    @Test
    fun `MAPS-TC-8 a refit is needed when mapsOnly flips and the navigation fit equals the apps fit`() {
        val equal = off.copy(navFit = off.appsFit)
        val flipped = equal.copy(mapsOnly = true)
        for (screen in AaScreen.entries) assertEquals("$screen", equal.mappingFor(screen), flipped.mappingFor(screen))
        // NEW_STREAM: the tests run on the debug variant, which starts with stronger video on, and maps only holds it off.
        val steps = setOf(LiveTuning.Step.REFIT, LiveTuning.Step.AUTO_CROP, LiveTuning.Step.JOYSTICK, LiveTuning.Step.NEW_STREAM)
        assertEquals(steps, LiveTuning.steps(equal, flipped))
        assertEquals(steps, LiveTuning.steps(flipped, equal))
    }

    @Test
    fun `MAPS-TC-9 both factory fits lie inside the 800x480 picture at every zoom`() {
        for (fit in listOf(REauSettings.DEFAULT_NAV_FIT, LeftHandNavFit.LEFT_HAND_FIT)) {
            for (area in listOf(DashConfig.VIDEO_FRAME, DashConfig.FULL_FRAME)) {
                val mapping = on.copy(navFit = fit, videoFrame = area.id).navMapping
                for (percent in zooms) {
                    val source = LiveZoom.fromBottom(mapping, percent).source
                    assertTrue(
                        "$fit in $area at $percent%: $source",
                        source.x >= 0 && source.y >= 0 && source.right <= AaVideo.WIDTH && source.bottom <= AaVideo.HEIGHT,
                    )
                }
            }
        }
    }

    /** The default fit is the one for a rail at the left (MFIX-REQ-6.1); whether the rail shows is only seen on the dash. */
    @Test
    fun `MAPS-TC-9 the default navigation crop never reaches left of 90 at any zoom`() {
        for (percent in zooms) {
            val source = LiveZoom.fromBottom(on.navMapping, percent).source
            assertTrue("$percent% starts at ${source.x}", source.x >= RAIL_WIDTH)
        }
    }

    private fun shown(settings: REauSettings, screen: AaScreen, zoom: LiveZoom) =
        zoom.applyFor(settings.pinnedScreen ?: screen, settings.mappingFor(screen))

    private fun zoomed() = LiveZoom().apply { repeat(2) { step(1) } }

    @Test
    fun `MAPS-TC-10 the zoom applies on every state with mode on`() {
        val zoom = zoomed()
        for (screen in AaScreen.entries) assertEquals("$screen", zoom.apply(on.navMapping), shown(on, screen, zoom))
        assertNotEquals(on.navMapping, zoom.apply(on.navMapping))
    }

    @Test
    fun `MAPS-TC-11 the zoom applies only on the navigation with mode off`() {
        val zoom = zoomed()
        for (screen in AaScreen.entries) {
            val expected = if (screen == AaScreen.NAV) zoom.apply(off.navMapping) else off.mapping
            assertEquals("$screen", expected, shown(off, screen, zoom))
        }
    }

    private companion object {
        /** Android Auto's side rail: the left 90 pixels of its 800x480 picture. */
        const val RAIL_WIDTH = 90
    }
}
