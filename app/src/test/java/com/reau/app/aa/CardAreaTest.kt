// SPDX-License-Identifier: AGPL-3.0-only

package com.reau.app.aa

import com.reau.app.aa.proto.Media
import com.reau.app.dash.DashConfig
import com.reau.app.settings.Fit
import com.reau.app.settings.LeftHandNavFit
import com.reau.app.settings.REauSettings
import com.reau.app.video.FrameFit
import com.reau.app.video.LiveZoom
import com.reau.app.video.RectPx
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The card area declared to Android Auto with maps only on (MFIX-DES-8): the insets, when they are sent and what the ride log says of them.
 * Whether Android Auto places its cards by them is not known from these tests: only the dash can say.
 */
class CardAreaTest {
    private val frame = RectPx(0, 0, AaVideo.WIDTH, AaVideo.HEIGHT)
    private val dest = RectPx(0, 0, 528, 304)

    private fun shown(x: Int, y: Int, w: Int, h: Int) = FrameFit.Mapping(RectPx(x, y, w, h), dest)

    private fun top(value: Int) = Media.Insets.newBuilder().setTop(value).setBottom(0).setLeft(0).setRight(0).build()

    private val sent = mutableListOf<AapMessage>()
    private val lines = mutableListOf<String>()

    private fun declaration(enabled: Boolean = true, settings: () -> REauSettings) =
        CardDeclaration({ settings().cardFrame }, { sent += it }, { lines += it }, enabled)

    private fun request(message: AapMessage) = message.parse(Media.UpdateUiConfigRequest.newBuilder()).build()

    private val mapsOn = REauSettings(mapsOnly = true)

    @Test
    fun `MFIX-TC-26 both factory fits leave a strip below what the dash shows, and it is the one declared`() {
        for (fit in listOf(REauSettings.DEFAULT_NAV_FIT, LeftHandNavFit.LEFT_HAND_FIT)) {
            for ((area, bottom) in listOf(DashConfig.VIDEO_FRAME to 467, DashConfig.FULL_FRAME to 462)) {
                val settings = mapsOn.copy(navFit = fit, videoFrame = area.id)
                val card = settings.cardFrame!!
                // The source rectangle and the content area are both in the pixels of Android Auto's 800x480 frame.
                assertEquals(frame, card.content)
                assertEquals("$fit in $area", bottom, card.shown.source.bottom)
                assertEquals("$fit in $area", top(bottom), CardArea.insets(card.shown, card.content))
            }
        }
    }

    @Test
    fun `MFIX-TC-27 a rider's crop is declared from its own bottom edge`() {
        assertEquals(top(358), CardArea.insets(shown(100, 20, 587, 338), frame))
        val settings = mapsOn.copy(navFit = REauSettings.DEFAULT_NAV_FIT.copy(cropPercent = 90, cropX = 100, cropY = 20))
        assertEquals(top(settings.navMapping.source.bottom), CardArea.insets(settings.cardFrame!!.shown, frame))
    }

    @Test
    fun `MFIX-TC-28 with nothing hidden below there is no declaration`() {
        assertNull(CardArea.insets(shown(0, 0, 800, 480), frame))
        assertNull(CardArea.insets(shown(0, 200, 800, 400), frame))
        val whole = mapsOn.copy(navFit = REauSettings.DEFAULT_NAV_FIT.copy(fit = Fit.WHOLE_VISIBLE))
        assertNull(CardArea.insets(whole.cardFrame!!.shown, whole.cardFrame!!.content))
    }

    @Test
    fun `MFIX-TC-29 a crop that reaches the bottom but hides the top or a side gets none, the known limit`() {
        assertNull(CardArea.insets(shown(0, 80, 694, 400), frame))
        assertNull(CardArea.insets(shown(106, 80, 694, 400), frame))
    }

    @Test
    fun `MFIX-TC-30 with margins the insets are measured from the content area, in the same pixels`() {
        val settings = mapsOn.copy(marginW = 0, marginH = 80)
        val content = settings.cardFrame!!.content
        assertEquals(RectPx(0, 40, 800, 400), content)
        assertEquals(top(260), CardArea.insets(shown(0, 40, 500, 260), content))
        assertNull("the content area's bottom, not the frame's", CardArea.insets(shown(0, 80, 624, 360), content))
    }

    @Test
    fun `MFIX-TC-31 the joystick's zoom from 100 to 300 never shows the declared strip`() {
        val card = mapsOn.cardFrame!!
        val declared = card.content.y + CardArea.insets(card.shown, card.content)!!.top
        for (percent in 100..300 step 10) {
            val zoomed = LiveZoom.fromBottom(card.shown, percent)
            assertTrue("at $percent the dash shows down to ${zoomed.source.bottom}", zoomed.source.bottom <= declared)
        }
    }

    @Test
    fun `MFIX-TC-32 one request when the video channel is up, with only the content insets`() {
        val told = declaration { mapsOn }
        told.changed()
        assertTrue("nothing before the video channel is set up", sent.isEmpty() && lines.isEmpty())
        told.videoReady()
        told.videoReady()
        told.changed()
        val message = sent.single()
        assertEquals(Channel.ID_VID, message.channel)
        assertEquals(Media.MsgType.MEDIA_MESSAGE_UPDATE_UI_CONFIG_REQUEST_VALUE, message.type)
        val config = request(message).uiConfig
        assertEquals(top(467), config.contentInsets)
        assertFalse(config.hasMargins() || config.hasStableContentInsets() || config.hasUiTheme())
        assertEquals(listOf("card area: declared content_insets top=467 bottom=0 left=0 right=0, margins 0x0"), lines)
    }

    @Test
    fun `MFIX-TC-32 it is sent again only when the insets change, and once in each session`() {
        var settings = mapsOn
        val told = declaration { settings }
        told.videoReady()
        settings = mapsOn.copy(navFit = REauSettings.DEFAULT_NAV_FIT.copy(cropX = 0))
        told.changed()
        assertEquals("a move sideways changes no inset", 1, sent.size)
        settings = mapsOn.copy(navFit = REauSettings.DEFAULT_NAV_FIT.copy(cropY = 30))
        told.changed()
        assertEquals(listOf(467, 435), sent.map { request(it).uiConfig.contentInsets.top })
        declaration { settings }.videoReady()
        assertEquals("the next session is told too", 3, sent.size)
    }

    @Test
    fun `MFIX-TC-32 a crop with nothing hidden below sends nothing and says so once`() {
        var settings = mapsOn.copy(navFit = REauSettings.DEFAULT_NAV_FIT.copy(cropY = 75))
        val told = declaration { settings }
        told.videoReady()
        told.changed()
        assertTrue(sent.isEmpty())
        assertEquals(listOf("card area: not sent: nothing hidden below"), lines)
        settings = mapsOn
        told.changed()
        assertEquals(1, sent.size)
        // Back to it: the design sends nothing to take an earlier declaration back.
        settings = mapsOn.copy(navFit = REauSettings.DEFAULT_NAV_FIT.copy(cropY = 75))
        told.changed()
        assertEquals(1, sent.size)
        assertEquals("card area: not sent: nothing hidden below", lines.last())
    }

    @Test
    fun `MFIX-TC-32 with maps only off nothing is sent or logged, and switching it on tells the session`() {
        var settings = REauSettings(mapsOnly = false)
        assertNull(settings.cardFrame)
        val told = declaration { settings }
        told.videoReady()
        told.changed()
        assertTrue(sent.isEmpty() && lines.isEmpty())
        settings = mapsOn
        told.changed()
        settings = REauSettings(mapsOnly = false)
        told.changed()
        settings = mapsOn
        told.changed()
        assertEquals(1, sent.size)
        assertEquals(1, lines.size)
    }

    @Test
    fun `MFIX-TC-32 with the code switch off nothing is sent`() {
        assertFalse("the switch ships off (MFIX-CR-7)", CARD_DECLARATION)
        val told = declaration(enabled = false) { mapsOn }
        told.videoReady()
        told.changed()
        assertTrue(sent.isEmpty())
        assertEquals(listOf("card area: off by switch"), lines)
    }

    @Test
    fun `MFIX-TC-32 as shipped, with maps only on, neither factory crop sends a request`() {
        for (fit in listOf(REauSettings.DEFAULT_NAV_FIT, LeftHandNavFit.LEFT_HAND_FIT)) {
            for (area in listOf(DashConfig.VIDEO_FRAME, DashConfig.FULL_FRAME)) {
                lines.clear()
                val settings = mapsOn.copy(navFit = fit, videoFrame = area.id)
                // No switch is passed: this is the shipped constant, as a session gets it.
                val told = CardDeclaration({ settings.cardFrame }, { sent += it }, { lines += it })
                told.videoReady()
                told.changed()
                assertTrue("$fit in $area", sent.isEmpty())
                assertEquals("$fit in $area", listOf("card area: off by switch"), lines)
            }
        }
    }

    @Test
    fun `MFIX-TC-32 the reply's status is logged, and a payload that cannot be read ends nothing`() {
        val type = Media.MsgType.MEDIA_MESSAGE_UPDATE_UI_CONFIG_REPLY_VALUE
        val reply = AapMessage(Channel.ID_VID, type, Media.UpdateUiConfigReply.newBuilder().setStatus(0).build())
        assertEquals("card area: reply status 0", CardDeclaration.replyLine(reply))
        val empty = AapMessage(Channel.ID_VID, type, Media.UpdateUiConfigReply.getDefaultInstance().toBuilder().buildPartial())
        assertEquals("card area: reply with no status", CardDeclaration.replyLine(empty))
        val broken = AapMessage(Channel.ID_VID, 0x0b, type, 6, 7, byteArrayOf(2, 0x0b, 0, 3, 0x80.toByte(), 0x0a, 0x08))
        assertEquals("card area: reply unreadable", CardDeclaration.replyLine(broken))
    }

    private fun source(path: String) = java.io.File("src/main/java/com/reau/app/$path").readText()

    @Test
    fun `MFIX-TC-67 sessions get the shipped switch, and only the card area tells Android Auto about its layout`() {
        // Source text: it shows what the code says, not what Android Auto draws (MFIX-CR-7).
        assertTrue(
            "the receiver passes no switch of its own",
            "CardDeclaration(it, transport::send, { line -> AaLog.i(line) })" in source("aa/AaReceiver.kt"),
        )
        val layoutWords = listOf("UpdateUiConfigRequest", "ContentInsets")
        val builders = listOf("main", "debug", "release")
            .flatMap { java.io.File("src/$it").walk().filter { file -> file.extension == "kt" }.toList() }
            .filter { file -> file.readText().let { text -> layoutWords.any { it in text } } }
        assertEquals(listOf("CardArea.kt"), builders.map { it.name })
    }

    @Test
    fun `MFIX-TC-32 the session, the receiver and the projection are wired to the declaration`() {
        val control = source("aa/AapControl.kt")
        val setup = control.substringAfter("private fun mediaSinkSetupRequest(").substringBefore("private fun mediaSinkStopRequest(")
        assertTrue("after the focus grant", setup.indexOf("VideoFocusEvent(gain = true") in 0 until setup.indexOf("aapTransport.cardArea?.videoReady()"))
        assertTrue("CardDeclaration.replyLine(message)" in control)
        val receiver = source("aa/AaReceiver.kt")
        assertTrue("before the first message is read", receiver.indexOf("transport.cardArea = cardFrame?.let { CardDeclaration(") in 0 until receiver.indexOf("transport.startReading("))
        val live = source("service/LiveSides.kt")
        assertTrue("cardFrame = { tuned?.let { inStreamArea(it).cardFrame } }" in live)
        val retune = live.substringAfter("fun retune(settings: REauSettings) {").substringBefore("fun newAndroidAutoSession(")
        assertTrue("receiver?.cardAreaChanged()" in retune)
        val fallback = live.substringAfter("fun followFallback(").substringBefore("fun newLoop(")
        assertTrue("receiver?.cardAreaChanged()" in fallback)
        assertFalse("the Tripper Pod declares nothing", "cardFrame" in source("service/PodSides.kt"))
    }
}
