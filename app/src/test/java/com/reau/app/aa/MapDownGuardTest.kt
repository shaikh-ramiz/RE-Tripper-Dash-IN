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
import org.junit.Assert.assertNull
import org.junit.Test

/** The guard of the maps-only page's map down (MFIX-DES-7): no navigation key while a call is present or calls cannot be read. */
class MapDownGuardTest {
    private val navigation = listOf<AaCommand>(AaCommand.Key(ServiceDiscoveryResponse.KEY_NAVIGATION))
    private val down = DashButtonEvent.fromCode(0x15)
    private var presence = Presence.NONE
    private var call = CallState.IDLE
    private var reads = 0

    /** A joystick wired as the projection wires it: the guard follows the page in use. */
    private fun map(settings: REauSettings = REauSettings(mapsOnly = true), callCard: Boolean = false): JoystickMap {
        var joystick: JoystickMap? = null
        val guard = mapsOnlyPageGuard({ joystick?.bindings }) { reads++; presence }
        return JoystickMap(settings.joystickPage, callState = { call }, callPresence = guard).also {
            it.callCard = callCard
            joystick = it
        }
    }

    private val ridersPage = REauSettings(
        joystick = JoystickBindings.DEFAULT.with(Slot(Mode.MAP, Control.DOWN, Gesture.ONCE), Action.OPEN_NAVIGATION).encode(),
    )

    @Test
    fun `MFIX-TC-14 map down sends the navigation key only with no call, whatever the card and the answering switch say`() {
        for (read in Presence.entries) {
            for (card in listOf(false, true)) {
                // With "Answer calls" off the joystick's own call state is always idle.
                for (answering in listOf(false, true)) {
                    for (state in if (answering) CallState.entries else listOf(CallState.IDLE)) {
                        presence = read
                        call = state
                        val cardsCall = card && state != CallState.IDLE
                        val expected = if (read == Presence.NONE && !cardsCall) navigation else emptyList()
                        val press = map(callCard = card).press(down, 0)
                        val case = "$read, card $card, answering $answering, $state"
                        assertEquals(case, expected, press.sent)
                        if (expected.isEmpty()) assertNull(case, press.echo)
                    }
                }
            }
        }
    }

    @Test
    fun `MFIX-TC-14 a blocked press draws nothing and the legend waits for the next tap of the mode`() {
        presence = Presence.PRESENT
        val joystick = map()
        val blocked = joystick.press(down, 0)
        assertNull(blocked.echo)
        assertNull(blocked.legend)
        assertEquals(Mode.MAP, joystick.press(DashButtonEvent.fromCode(0x13), 5_000).legend)
    }

    @Test
    fun `MFIX-TC-15 the log line names the reason`() {
        assertEquals(listOf("map down once -> KEY_NAVIGATION sent"), map().press(down, 0).lines)
        assertEquals(EchoLabel.of(Action.OPEN_NAVIGATION), map().press(down, 0).echo)
        presence = Presence.PRESENT
        assertEquals(listOf("map down once -> nothing: call present"), map().press(down, 0).lines)
        presence = Presence.UNREADABLE
        assertEquals(listOf("map down once -> nothing: call state unreadable"), map().press(down, 0).lines)
    }

    @Test
    fun `MFIX-TC-16 with mode off the rider's page reads nothing and is unchanged`() {
        presence = Presence.PRESENT
        val press = map(ridersPage).press(down, 0)
        assertEquals(navigation, press.sent)
        assertEquals(listOf("map down once -> Key(keycode=${ServiceDiscoveryResponse.KEY_NAVIGATION})"), press.lines)
        assertEquals(0, reads)
        assertEquals("the default parameter never blocks", navigation, JoystickMap(ridersPage.joystickPage).press(down, 0).sent)
    }

    @Test
    fun `MFIX-TC-17 the guard follows the page in use when mode is switched during a projection`() {
        presence = Presence.PRESENT
        val joystick = map(ridersPage)
        assertEquals(navigation, joystick.press(down, 0).sent)
        joystick.bindings = REauSettings(mapsOnly = true).joystickPage
        assertEquals(emptyList<AaCommand>(), joystick.press(down, 5_000).sent)
        assertEquals(1, reads)
        joystick.bindings = ridersPage.joystickPage
        assertEquals(navigation, joystick.press(down, 10_000).sent)
        assertEquals("no read with mode off", 1, reads)
    }

    @Test
    fun `MFIX-TC-17 the other presses of the maps-only page read nothing`() {
        val joystick = map()
        for ((index, code) in listOf(0x09, 0x0A, 0x05, 0x06, 0x07, 0x13, 0x14, 0x18).withIndex()) {
            joystick.press(DashButtonEvent.fromCode(code), index * 5_000L)
        }
        assertEquals(0, reads)
    }
}
