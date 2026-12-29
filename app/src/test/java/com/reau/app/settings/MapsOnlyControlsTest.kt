// SPDX-License-Identifier: AGPL-3.0-only

package com.reau.app.settings

import com.reau.app.aa.JoystickBindings
import com.reau.app.service.LiveTuning
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The joystick page in use and the volume lock, as the settings say them with maps only on and off. */
class MapsOnlyControlsTest {
    private val saved = "media.up.once=HOME;map.left.once=NEXT_SONG"
    private val on = REauSettings(mapsOnly = true, joystick = saved)
    private val off = REauSettings(joystick = saved)

    @Test
    fun `MAPS-TC-14 the page in use is the fixed one with mode on and the saved string stays`() {
        for (joystick in listOf(saved, "", REauSettings.DEFAULT_JOYSTICK)) {
            val settings = on.copy(joystick = joystick)
            assertEquals(JoystickBindings.MAPS_ONLY, settings.joystickPage)
            assertEquals(joystick, settings.joystick)
        }
    }

    @Test
    fun `MAPS-TC-15 mode off decodes the saved page`() {
        assertEquals(JoystickBindings.decode(saved), off.joystickPage)
    }

    @Test
    fun `MAPS-TC-18 changing only mapsOnly retunes the joystick and the fit`() {
        for ((before, after) in listOf(off to on, on to off)) {
            // NEW_STREAM: the tests run on the debug variant, which starts with stronger video on, and maps only holds it off.
            assertEquals(setOf(LiveTuning.Step.REFIT, LiveTuning.Step.AUTO_CROP, LiveTuning.Step.JOYSTICK, LiveTuning.Step.NEW_STREAM), LiveTuning.steps(before, after))
        }
    }

    @Test
    fun `MAPS-TC-25 the volume lock is off with mode on and follows the volume card with mode off`() {
        for (card in listOf(true, false)) {
            assertFalse(on.copy(volumeCard = card).volumeLockOn)
            assertEquals(card, off.copy(volumeCard = card).volumeLockOn)
        }
        assertTrue(off.volumeLockOn)
    }
}
