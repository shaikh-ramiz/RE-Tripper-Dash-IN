// SPDX-License-Identifier: AGPL-3.0-only

package com.reau.app.phone

import android.media.AudioManager
import android.telephony.TelephonyManager
import org.junit.Assert.assertEquals
import org.junit.Test

/** The fail-closed reading of a call for the map's down (MFIX-DES-6): the pure rule and the Reader with fake sources. */
class CallPresenceTest {
    private val idle = TelephonyManager.CALL_STATE_IDLE
    private val normal = AudioManager.MODE_NORMAL

    /** The three sources, faked, counting what was asked. */
    private class Sources(
        var telephony: () -> Int? = { TelephonyManager.CALL_STATE_IDLE },
        var telecom: () -> Boolean? = { false },
        var mode: () -> Int? = { AudioManager.MODE_NORMAL },
        var permitted: () -> Boolean = { true },
    ) {
        var reads = 0
        var permissionChecks = 0

        fun reader() = CallPresence.Reader(
            permitted = { permissionChecks++; permitted() },
            telephony = { reads++; telephony() },
            telecomInCall = { reads++; telecom() },
            audioMode = { reads++; mode() },
        )
    }

    @Test
    fun `MFIX-TC-9 every combination of the readings gives the rule's answer`() {
        val telephonies = listOf(null, idle, TelephonyManager.CALL_STATE_RINGING, TelephonyManager.CALL_STATE_OFFHOOK)
        val telecoms = listOf(null, false, true)
        val modes = listOf(
            null, normal, AudioManager.MODE_RINGTONE, AudioManager.MODE_IN_CALL, AudioManager.MODE_IN_COMMUNICATION,
            AudioManager.MODE_CALL_SCREENING, AudioManager.MODE_INVALID,
        )
        for (readable in listOf(true, false)) {
            for (telephony in telephonies) {
                for (telecom in telecoms) {
                    for (mode in modes) {
                        val expected = when {
                            !readable || telephony == null || telecom == null || mode == null -> Presence.UNREADABLE
                            telephony != idle || telecom || mode != normal -> Presence.PRESENT
                            else -> Presence.NONE
                        }
                        assertEquals(
                            "readable $readable, telephony $telephony, telecom $telecom, mode $mode",
                            expected,
                            CallPresence.of(readable, telephony, telecom, mode),
                        )
                    }
                }
            }
        }
    }

    @Test
    fun `MFIX-TC-9 a voice app's call that only Telecom or the audio mode shows is present`() {
        assertEquals(Presence.PRESENT, CallPresence.of(true, idle, true, normal))
        assertEquals(Presence.PRESENT, CallPresence.of(true, idle, false, AudioManager.MODE_IN_COMMUNICATION))
        assertEquals(Presence.PRESENT, Sources(telecom = { true }).reader().read())
        assertEquals(Presence.PRESENT, Sources(mode = { AudioManager.MODE_IN_COMMUNICATION }).reader().read())
        assertEquals(Presence.NONE, Sources().reader().read())
    }

    @Test
    fun `MFIX-TC-10 a failed telephony read with no Telecom call and normal audio is unreadable`() {
        assertEquals(Presence.UNREADABLE, CallPresence.of(true, null, false, normal))
        assertEquals(Presence.UNREADABLE, Sources(telephony = { null }).reader().read())
    }

    @Test
    fun `MFIX-TC-11 a source that throws gives unreadable`() {
        val refused = { throw SecurityException("refused") }
        assertEquals(Presence.UNREADABLE, Sources(telephony = refused).reader().read())
        assertEquals(Presence.UNREADABLE, Sources(telecom = refused).reader().read())
        assertEquals(Presence.UNREADABLE, Sources(mode = refused).reader().read())
    }

    @Test
    fun `MFIX-TC-12 without the permissions no source is called and the answer is unreadable`() {
        val sources = Sources(permitted = { false })
        assertEquals(Presence.UNREADABLE, sources.reader().read())
        assertEquals(0, sources.reads)
        val failing = Sources(permitted = { error("cannot be checked") })
        assertEquals(Presence.UNREADABLE, failing.reader().read())
        assertEquals(0, failing.reads)
    }

    @Test
    fun `MFIX-TC-13 the permission is asked once when the Reader is built and never by a read`() {
        val sources = Sources()
        val reader = sources.reader()
        assertEquals(1, sources.permissionChecks)
        repeat(3) { reader.read() }
        assertEquals(1, sources.permissionChecks)
        assertEquals(9, sources.reads)
    }
}
