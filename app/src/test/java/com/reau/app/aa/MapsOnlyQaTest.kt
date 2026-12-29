// SPDX-License-Identifier: AGPL-3.0-only

package com.reau.app.aa

import com.reau.app.dash.protocol.DashButtonEvent
import com.reau.app.phone.CallState
import com.reau.app.phone.Presence
import com.reau.app.settings.REauSettings
import com.reau.app.video.LiveZoom
import com.reau.app.video.ZoomMemory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** QA checks of maps only, written from the requirements' acceptance criteria (stage 08). */
class MapsOnlyQaTest {
    private val on = REauSettings(mapsOnly = true)
    private var call = CallState.IDLE
    private var presence = Presence.NONE

    private fun map(callCard: Boolean = false) =
        JoystickMap(on.joystickPage, callState = { call }, callPresence = { presence }).also {
            it.volumeLock.enabled = on.volumeLockOn
            it.callCard = callCard
        }

    /** What the press sends, with a song's side that is held against the dash's ghost taken once its time has come. */
    private fun JoystickMap.sentBy(code: Int, atMs: Long): List<AaCommand> =
        press(DashButtonEvent.fromCode(code), atMs).sent + release(atMs + JoystickMap.HELD_SIDE_MS)?.sent.orEmpty()

    @Test
    fun `MAPS-TC-49 a media side or centre press 1 to 5 s after a volume press still acts`() {
        val expected = mapOf(
            0x0A to ServiceDiscoveryResponse.KEY_MEDIA_PREVIOUS,
            0x09 to ServiceDiscoveryResponse.KEY_MEDIA_NEXT,
            0x05 to ServiceDiscoveryResponse.KEY_MEDIA_PLAY_PAUSE,
        )
        for (volume in listOf(0x06, 0x07)) {
            for ((code, keycode) in expected) {
                for (after in listOf(1_000L, 3_000L, 5_000L)) {
                    val joystick = map()
                    joystick.press(DashButtonEvent.fromCode(volume), 0)
                    assertEquals(
                        "volume $volume, code $code after $after ms",
                        listOf<AaCommand>(AaCommand.Key(keycode)),
                        joystick.sentBy(code, after),
                    )
                }
            }
        }
    }

    /** MAPS-REQ-8.1 and threat T1: whatever the dash (or a forged packet) sends, only the listed kinds of command come out. */
    @Test
    fun `MAPS-TC-50 no dash code in any call state gives a command that moves Android Auto's focus, the map's down aside`() {
        val mediaKeys = setOf(
            ServiceDiscoveryResponse.KEY_MEDIA_PREVIOUS,
            ServiceDiscoveryResponse.KEY_MEDIA_NEXT,
            ServiceDiscoveryResponse.KEY_MEDIA_PLAY_PAUSE,
        )
        var commands = 0
        var navigations = 0
        for (read in Presence.entries) {
            presence = read
            for (state in CallState.entries) {
                call = state
                for (card in listOf(false, true)) {
                    for (code in 0x00..0xFF) {
                        for (command in map(card).sentBy(code, 0)) {
                            commands++
                            val case = "$read, $state, card $card, code $code: $command"
                            if (command == AaCommand.Key(ServiceDiscoveryResponse.KEY_NAVIGATION)) {
                                navigations++
                                assertTrue(case, code == 0x15 && read == Presence.NONE)
                                continue
                            }
                            val allowed = when (command) {
                                is AaCommand.Key -> command.keycode in mediaKeys
                                is AaCommand.Volume, is AaCommand.CallVolume, is AaCommand.PanelZoom -> true
                                AaCommand.AnswerCall, AaCommand.EndCall -> true
                                else -> false
                            }
                            assertTrue(case, allowed)
                        }
                    }
                }
            }
        }
        assertTrue("the codes were read", commands > 0)
        assertTrue("the map's down was read", navigations > 0)
    }

    private class Kept(override var percent: Int = LiveZoom.MIN) : ZoomMemory

    @Test
    fun `MAPS-TC-51 zoom goes in 25 percent steps between 100 and 300 and the next projection keeps it`() {
        val memory = Kept()
        val zoom = LiveZoom(memory)
        assertFalse("already at 100", zoom.step(-1))
        for (expected in 125..300 step 25) {
            assertTrue(zoom.step(1))
            assertEquals(expected, zoom.percent)
            assertEquals("kept for the next projection", expected, LiveZoom(memory).percent)
        }
        assertFalse("already at 300", zoom.step(1))
        assertEquals(300, zoom.percent)
        assertTrue(zoom.step(-1))
        assertEquals(275, LiveZoom(memory).percent)
    }
}
