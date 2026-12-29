// SPDX-License-Identifier: AGPL-3.0-only

package com.reau.app.aa

import com.reau.app.aa.JoystickBindings.Action
import com.reau.app.aa.JoystickBindings.Control
import com.reau.app.aa.JoystickBindings.Gesture
import com.reau.app.aa.JoystickBindings.Mode
import com.reau.app.aa.JoystickBindings.Slot
import com.reau.app.dash.EchoLabel
import com.reau.app.dash.protocol.DashButtonEvent
import com.reau.app.phone.CallState
import com.reau.app.phone.Presence
import com.reau.app.settings.REauSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The fixed maps-only page, and the joystick that reads it: what each dash code gives, the calls above it and the volume lock. */
class MapsOnlyJoystickTest {
    private val page = JoystickBindings.MAPS_ONLY
    private val on = REauSettings(mapsOnly = true)
    private var call = CallState.IDLE

    private fun map(settings: REauSettings = on, callCard: Boolean = false) =
        JoystickMap(settings.joystickPage, callState = { call }).also {
            it.volumeLock.enabled = settings.volumeLockOn
            it.callCard = callCard
        }

    /** One press on a fresh map, so no bounce, combo or quiet time of another press is in the way. */
    private fun sent(code: Int, callCard: Boolean = false) = map(callCard = callCard).sentBy(code, 0)

    /** What the press sends, with a song's side that is held against the dash's ghost taken once its time has come. */
    private fun JoystickMap.sentBy(code: Int, atMs: Long): List<AaCommand> =
        press(DashButtonEvent.fromCode(code), atMs).sent + release(atMs + JoystickMap.HELD_SIDE_MS)?.sent.orEmpty()

    private fun key(keycode: Int) = listOf<AaCommand>(AaCommand.Key(keycode))

    @Test
    fun `MAPS-TC-16 every slot of the page has its fixed action`() {
        val once = mapOf(
            (Mode.MEDIA to Control.LEFT) to Action.PREVIOUS_SONG,
            (Mode.MEDIA to Control.RIGHT) to Action.NEXT_SONG,
            (Mode.MEDIA to Control.UP) to Action.VOLUME_UP,
            (Mode.MEDIA to Control.DOWN) to Action.VOLUME_DOWN,
            (Mode.MEDIA to Control.CENTER) to Action.PLAY_PAUSE,
            (Mode.MAP to Control.LEFT) to Action.ZOOM_OUT,
            (Mode.MAP to Control.RIGHT) to Action.ZOOM_IN,
            (Mode.MAP to Control.DOWN) to Action.OPEN_NAVIGATION,
        )
        for (slot in JoystickBindings.SLOTS) {
            val expected = if (slot.gesture == Gesture.ONCE) once[slot.mode to slot.control] ?: Action.NOTHING else Action.NOTHING
            assertEquals(slot.key, expected, page[slot])
        }
    }

    @Test
    fun `MAPS-TC-17 no command of the page moves the focus or opens another screen or app`() {
        val forbidden = setOf(
            Action.HOME, Action.CONFIRM, Action.BACK, Action.WHEEL_PREVIOUS, Action.WHEEL_NEXT, Action.ASSISTANT, Action.OPEN_MUSIC,
            Action.OPEN_NAVIGATION, Action.SWAP_MAP_MUSIC,
        )
        val navigation = Slot(Mode.MAP, Control.DOWN, Gesture.ONCE)
        assertEquals(Action.OPEN_NAVIGATION, page[navigation])
        val used = JoystickBindings.SLOTS.filter { it != navigation }.map { page[it] }.toSet()
        assertEquals(emptySet<Action>(), used intersect forbidden)
    }

    @Test
    fun `MAPS-TC-19 each dash code gives the expected command`() {
        assertEquals(key(ServiceDiscoveryResponse.KEY_MEDIA_PREVIOUS), sent(0x0A))
        assertEquals(key(ServiceDiscoveryResponse.KEY_MEDIA_NEXT), sent(0x09))
        assertEquals(listOf<AaCommand>(AaCommand.Volume(1)), sent(0x06))
        assertEquals(listOf<AaCommand>(AaCommand.Volume(-1)), sent(0x07))
        assertEquals(key(ServiceDiscoveryResponse.KEY_MEDIA_PLAY_PAUSE), sent(0x05))
        assertEquals(listOf<AaCommand>(AaCommand.PanelZoom(-1)), sent(0x14))
        assertEquals(listOf<AaCommand>(AaCommand.PanelZoom(1)), sent(0x13))
    }

    @Test
    fun `MAPS-TC-20 the map mode's down opens the navigation with no call and nothing during one or with calls unreadable`() {
        assertEquals(key(ServiceDiscoveryResponse.KEY_NAVIGATION), sent(0x15))
        for (presence in listOf(Presence.PRESENT, Presence.UNREADABLE)) {
            val guarded = JoystickMap(on.joystickPage, callPresence = { presence })
            assertEquals("$presence", emptyList<AaCommand>(), guarded.sentBy(0x15, 0))
        }
    }

    @Test
    fun `MAPS-TC-21 while it rings the left answers and the right and the centre decline`() {
        call = CallState.RINGING
        for (card in listOf(false, true)) {
            for (code in listOf(0x02, 0x14, 0x0A)) assertEquals("card $card, $code", listOf<AaCommand>(AaCommand.AnswerCall), sent(code, card))
            for (code in listOf(0x01, 0x13, 0x09, 0x18, 0x05)) assertEquals("card $card, $code", listOf<AaCommand>(AaCommand.EndCall), sent(code, card))
        }
    }

    @Test
    fun `MAPS-TC-21 on a call with the card on the sides are the call's volume and the centre ends it`() {
        call = CallState.IN_CALL
        for (code in listOf(0x13, 0x09)) assertEquals("$code", listOf<AaCommand>(AaCommand.CallVolume(1)), sent(code, callCard = true))
        for (code in listOf(0x14, 0x0A)) assertEquals("$code", listOf<AaCommand>(AaCommand.CallVolume(-1)), sent(code, callCard = true))
        assertEquals(listOf<AaCommand>(AaCommand.EndCall), sent(0x16, callCard = true))
    }

    @Test
    fun `MAPS-TC-21 on a call with the card off the right or the centre ends it and the dash's volume codes step the call's volume`() {
        call = CallState.IN_CALL
        for (code in listOf(0x01, 0x13, 0x09, 0x16)) assertEquals("$code", listOf<AaCommand>(AaCommand.EndCall), sent(code))
        assertEquals(listOf<AaCommand>(AaCommand.CallVolume(1)), sent(0x03))
        assertEquals(listOf<AaCommand>(AaCommand.CallVolume(-1)), sent(0x04))
    }

    @Test
    fun `MAPS-TC-22 the legend and the echo use the fixed names`() {
        val joystick = map()
        assertEquals(
            mapOf(
                Control.LEFT to EchoLabel.of(Action.PREVIOUS_SONG),
                Control.RIGHT to EchoLabel.of(Action.NEXT_SONG),
                Control.UP to EchoLabel.of(Action.VOLUME_UP),
                Control.DOWN to EchoLabel.of(Action.VOLUME_DOWN),
                Control.CENTER to EchoLabel.of(Action.PLAY_PAUSE),
            ),
            joystick.legend(Mode.MEDIA).toMap(),
        )
        val mapLegend = joystick.legend(Mode.MAP).toMap()
        assertEquals(EchoLabel.of(Action.ZOOM_OUT), mapLegend[Control.LEFT])
        assertEquals(EchoLabel.of(Action.ZOOM_IN), mapLegend[Control.RIGHT])
        assertEquals("the map's down is named", EchoLabel.of(Action.OPEN_NAVIGATION), mapLegend[Control.DOWN])
        assertEquals(EchoLabel.of(Action.OPEN_NAVIGATION), map().press(DashButtonEvent.fromCode(0x15), 0).echo)
        assertEquals(EchoLabel.of(Action.NEXT_SONG), joystick.press(DashButtonEvent.fromCode(0x09), 0).echo)
    }

    @Test
    fun `MAPS-TC-23 the media controls are on and the info ring control is off`() {
        assertTrue(page.mediaControls)
        assertTrue(page.zoomControls)
        assertFalse(page.infoRingControl)
        assertEquals(Action.OPEN_NAVIGATION, page[Slot(Mode.MAP, Control.DOWN, Gesture.ONCE)])
    }

    @Test
    fun `MAPS-TC-27 with the lock off a side 1 to 5 s after a volume tap acts`() {
        for (after in listOf(1_000L, 3_000L, 4_999L)) {
            val joystick = map()
            joystick.press(DashButtonEvent.fromCode(0x06), 0)
            assertEquals("after $after ms", listOf<AaCommand>(AaCommand.PanelZoom(1)), joystick.press(DashButtonEvent.fromCode(0x13), after).sent)
        }
    }

    @Test
    fun `MAPS-TC-28 with mode off the lock drops that press`() {
        val joystick = map(REauSettings(joystick = page.encode()))
        joystick.press(DashButtonEvent.fromCode(0x06), 0)
        assertEquals(emptyList<AaCommand>(), joystick.press(DashButtonEvent.fromCode(0x13), 3_000).sent)
    }
}
