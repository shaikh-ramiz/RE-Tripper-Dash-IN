// SPDX-License-Identifier: AGPL-3.0-only

package com.reau.app.phone

import android.content.Context
import android.media.AudioManager
import android.telecom.TelecomManager
import android.telephony.TelephonyManager

/** Whether a call is ringing or going on, as far as the map's down needs it: [UNREADABLE] when that cannot be told. */
enum class Presence { NONE, PRESENT, UNREADABLE }

/**
 * The one rule for "a call" that the maps-only page's map down uses, failing closed. It reads the phone's sources itself and not through [PhoneCalls],
 * whose state turns a failed read into no call and checks the permissions at every call.
 */
object CallPresence {
    /** A reading that is null failed. Telephony counts voice calls, Telecom the voice apps' own calls too, and the audio mode anything not normal. */
    fun of(readable: Boolean, telephony: Int?, telecomInCall: Boolean?, audioMode: Int?): Presence = when {
        !readable || telephony == null || telecomInCall == null || audioMode == null -> Presence.UNREADABLE
        telephony != TelephonyManager.CALL_STATE_IDLE || telecomInCall || audioMode != AudioManager.MODE_NORMAL -> Presence.PRESENT
        else -> Presence.NONE
    }

    /** The three sources read at each [read]; [permitted] is asked once, when this is built. A source that throws or gives null is a failed reading. */
    class Reader(
        permitted: () -> Boolean,
        private val telephony: () -> Int?,
        private val telecomInCall: () -> Boolean?,
        private val audioMode: () -> Int?,
    ) {
        private val readable = runCatching(permitted).getOrDefault(false)

        fun read(): Presence = if (!readable) {
            Presence.UNREADABLE
        } else {
            of(readable, attempt(telephony), attempt(telecomInCall), attempt(audioMode))
        }

        private fun <T> attempt(source: () -> T?): T? = runCatching(source).getOrNull()
    }

    /** The phone's Reader, built once per projection. */
    // The permission is taken once at projection start; a refused read throws and counts as unreadable.
    @Suppress("MissingPermission", "DEPRECATION") // callState is still the only reading with no listener
    fun forPhone(context: Context): Reader {
        val app = context.applicationContext
        val telephony = app.getSystemService(TelephonyManager::class.java)
        val telecom = app.getSystemService(TelecomManager::class.java)
        val audio = app.getSystemService(AudioManager::class.java)
        return Reader(
            permitted = { PhoneCalls(app).permitted() },
            telephony = { telephony?.callState },
            telecomInCall = { telecom?.isInCall },
            audioMode = { audio?.mode },
        )
    }
}
