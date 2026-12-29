// SPDX-License-Identifier: AGPL-3.0-only

package com.reau.app.settings

import com.reau.app.aa.AaScreen
import com.reau.app.aa.JoystickBindings
import com.reau.app.aa.ServiceDiscoveryResponse
import com.reau.app.service.LiveTuning
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** What maps only must not change: the motorcycle announcement, and with mode off every rule as upstream wrote it. */
class MapsOnlyParityTest {
    @Test
    fun `MAPS-TC-45 the motorcycle announcement is on by default and in the Android Auto config with mode on`() {
        val on = REauSettings(mapsOnly = true)
        // With the identity held at the release's, the rest of the configuration is the same.
        assertEquals(REauSettings(googleHeadUnit = false).aaConfig, on.aaConfig)
        // Field 9 (vehicle_type) = 3, a motorcycle: fixed in every build (the bytes are read in GoogleMotorcycleAnnouncementTest and REauIdentityTest).
        val sent = ServiceDiscoveryResponse(on.aaConfig).data.joinToString("") { "%02X".format(it) }
        assertTrue("4803" in sent)
    }

    @Test
    fun `MAPS-TC-70 with mode on the stream settings are the release's, and the dash, the video and the AA config never read the mode`() {
        val release = REauSettings.defaultsOf(debugBuild = false)
        val on = REauSettings.defaultsOf(debugBuild = true).copy(mapsOnly = true).sanitized(debugBuild = true)
        val built = com.reau.app.stream.VideoLoop.Settings().withRider(on)
        // safetyAsks: the release's guard asks nothing; the plain release settings built in this (debug) variant would say the build's.
        assertEquals(com.reau.app.stream.VideoLoop.Settings().withRider(release).copy(safetyAsks = false), built)
        val sources = java.io.File("src/main/java/com/reau/app")
        val files = sources.resolve("dash").walk() + sources.resolve("video").walk() + sources.resolve("aa/AaConfig.kt")
        for (file in files.filter { it.isFile }) assertTrue(file.path, "mapsOnly" !in file.readText())
    }

    @Test
    fun `MAPS-TC-46 with mode off the crop, the page, the volume lock and the retune steps are upstream's`() {
        val changed = REauSettings(
            mapsOnly = false,
            volumeCard = false,
            joystick = "media.up.once=HOME",
            navFit = REauSettings.DEFAULT_NAV_FIT.copy(cropX = 40),
        )
        for (s in listOf(REauSettings(), changed)) {
            for (screen in AaScreen.entries) assertEquals(if (screen == AaScreen.NAV) s.navMapping else s.mapping, s.mappingFor(screen))
            assertEquals(JoystickBindings.decode(s.joystick), s.joystickPage)
            assertEquals(s.volumeCard, s.volumeLockOn)
        }
        assertEquals(setOf(LiveTuning.Step.REFIT, LiveTuning.Step.JOYSTICK, LiveTuning.Step.DASH_EXTRAS), LiveTuning.steps(REauSettings(), changed))
    }
}
