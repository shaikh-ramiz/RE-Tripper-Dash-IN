// SPDX-License-Identifier: AGPL-3.0-only

package com.reau.app.service

import com.reau.app.aa.AapMessage
import com.reau.app.aa.CardDeclaration
import com.reau.app.aa.Channel
import com.reau.app.aa.JoystickMap
import com.reau.app.aa.mapsOnlyPageGuard
import com.reau.app.aa.proto.Media
import com.reau.app.dash.protocol.DashButtonEvent
import com.reau.app.phone.CallState
import com.reau.app.phone.Presence
import com.reau.app.settings.REauSettings
import com.reau.app.settings.holdsStartLine
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * What the ride log's lines of the maps-only fork may hold (MFIX-DES-13): fixed words, enum names and numbers, so no position, route, contact, phone
 * number, Wi-Fi name, message content or account data (MFIX-REQ-18.2). Each line is taken from the code that writes it, with personal-looking text put
 * where the rider's own values are, and must match its whole pattern. It replaces MAPS-TC-44. The automatic stop's line is held by ServerReminderTest.
 */
class MapsOnlyLogContentTest {
    private val personal = listOf("12.9716", "+91 98765 43210", "HomeWiFi", "rider@example.com", "Asha")

    /** Every free-text setting of the rider's filled with [personal]. */
    private val settings = REauSettings(
        mapsOnly = true,
        cardImage = "content://pictures/" + personal.joinToString("/"),
        joystick = personal.joinToString(";"),
    )

    private fun assertFixed(pattern: String, lines: List<String>) {
        assertTrue("no line for $pattern", lines.isNotEmpty())
        for (line in lines) {
            assertTrue("not fixed words, enum names and numbers: $line", Regex(pattern).matches(line))
            for (text in personal) assertTrue("$text in: $line", text !in line)
        }
    }

    @Test
    fun `MFIX-TC-34 the start line`() {
        assertFixed(
            """maps-only holds:( [a-zA-Z]+=(on|off|nav))+; video \d+/\d+ kbps; fit: (factory default|factory left-hand|rider)""",
            listOfNotNull(settings.sanitized().holdsStartLine()),
        )
    }

    @Test
    fun `MFIX-TC-34 the card area's declaration`() {
        val lines = mutableListOf<String>()
        fun declare(enabled: Boolean, of: REauSettings) = CardDeclaration({ of.cardFrame }, {}, { lines += it }, enabled).videoReady()
        declare(true, settings)
        declare(false, settings)
        declare(true, settings.copy(navFit = REauSettings.DEFAULT_NAV_FIT.copy(cropY = 75)))
        assertEquals(3, lines.size)
        assertFixed(
            """card area: (declared content_insets top=\d+ bottom=\d+ left=\d+ right=\d+, margins \d+x\d+|not sent: nothing hidden below|off by switch)""",
            lines,
        )
    }

    @Test
    fun `MFIX-TC-34 the card area's reply`() {
        val type = Media.MsgType.MEDIA_MESSAGE_UPDATE_UI_CONFIG_REPLY_VALUE
        val replies = listOf(
            AapMessage(Channel.ID_VID, type, Media.UpdateUiConfigReply.newBuilder().setStatus(-1).build()),
            AapMessage(Channel.ID_VID, type, Media.UpdateUiConfigReply.getDefaultInstance().toBuilder().buildPartial()),
            AapMessage(Channel.ID_VID, 0x0b, type, 6, 7, byteArrayOf(2, 0x0b, 0, 3, 0x80.toByte(), 0x0a, 0x08)),
        )
        assertFixed("""card area: reply (status -?\d+|with no status|unreadable)""", replies.map(CardDeclaration::replyLine))
    }

    @Test
    fun `MFIX-TC-34 map down`() {
        val down = DashButtonEvent.fromCode(0x15)
        val lines = Presence.entries.flatMap { presence ->
            var joystick: JoystickMap? = null
            val map = JoystickMap(settings.joystickPage, callState = { CallState.IDLE }, callPresence = mapsOnlyPageGuard({ joystick?.bindings }) { presence })
            joystick = map
            val press = map.press(down, 0)
            listOf(JoystickMap.logLine(down::class.simpleName.orEmpty(), down.code, press.lines, map.callForLog().name))
        }
        assertFixed(
            """button \w+ 0x15 -> map down once -> (KEY_NAVIGATION sent|nothing: call present|nothing: call state unreadable) \[call=[A-Z_]+]""",
            lines,
        )
    }

    @Test
    fun `MFIX-TC-34 the stop notice`() {
        val lines = StopNotice.entries.filter { it != StopNotice.NONE }.flatMap { notice ->
            listOf(true, false).map { EndOfProjection.logLine(notice, it) }
        }
        assertFixed("""stop notice [A-Z_]+: (posted|not posted, notifications are off)""", lines)
    }

    /** The crop's line is written inside the live sides, which need a phone: its source says what may go into it, the fixed words and the tab's enum name. */
    @Test
    fun `MFIX-TC-34 the crop line`() {
        val say = File("src/main/java/com/reau/app/service/LiveSides.kt").readText()
            .substringAfter("private fun sayAutoCrop(").substringBefore("\n    }\n")
        val put = Regex("""\$(\{[^}"]*(\}|")|\w+)""").findAll(say).map { it.value }.toList()
        assertEquals(say, listOf("\${it.name.lowercase()}", "\${one ?: \""), put)
    }
}
