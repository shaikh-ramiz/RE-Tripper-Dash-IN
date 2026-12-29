// SPDX-License-Identifier: AGPL-3.0-only

package com.reau.app.service

import com.reau.app.aa.AaLinkState
import com.reau.app.service.ProjectionEvent.AndroidAutoChanged
import com.reau.app.service.ProjectionEvent.DashChanged
import com.reau.app.service.ProjectionEvent.Start
import com.reau.app.service.ProjectionEvent.Stop
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The reminder to stop Android Auto's head unit server: which stop posts it, where it travels, and how it is wired. REau only reminds. */
class ServerReminderTest {
    private val running = Projection(phase = Phase.RUNNING)
    private val stopped = Projection(phase = Phase.STOPPED, stopping = true)
    private val noDash = ProjectionEffect.NotifyNoDash(20 * 60_000L)

    private fun noticeOf(before: Projection, after: Projection, vararg effects: ProjectionEffect, mapsOnly: Boolean = true) =
        EndOfProjection.notice(before, Step(after, effects.toList())) { mapsOnly }

    @Test
    fun `MFIX-TC-21 a stop of a run has its notice by cause, and nothing else has one`() {
        assertEquals("the rider's stop or an error", StopNotice.OWN_NOTICE, noticeOf(running, stopped, ProjectionEffect.Release))
        assertEquals("a stop by itself", StopNotice.IN_NO_DASH_NOTICE, noticeOf(running, stopped, noDash, ProjectionEffect.Release))
        assertEquals("mode off", StopNotice.NONE, noticeOf(running, stopped, ProjectionEffect.Release, mapsOnly = false))
        assertEquals("mode off, by itself", StopNotice.NONE, noticeOf(running, stopped, noDash, mapsOnly = false))
        val preparing = Projection(phase = Phase.PREPARING)
        assertEquals("a start that failed or was cancelled", StopNotice.NONE, noticeOf(preparing, stopped, ProjectionEffect.Release))
        assertEquals("a redial", StopNotice.NONE, noticeOf(running, running.copy(dashRetries = 1), ProjectionEffect.StartDash))
        assertEquals("already stopped", StopNotice.NONE, noticeOf(stopped, Projection()))
        assertEquals("a start", StopNotice.NONE, noticeOf(Projection(), preparing, ProjectionEffect.Prepare))
    }

    @Test
    fun `MFIX-TC-22 the setting is not read on a step that stops no run`() {
        var reads = 0
        val read = { reads++; true }
        EndOfProjection.notice(running, Step(running, emptyList()), read)
        EndOfProjection.notice(Projection(), Step(Projection(phase = Phase.PREPARING), emptyList()), read)
        EndOfProjection.notice(Projection(phase = Phase.PREPARING), Step(stopped, emptyList()), read)
        assertEquals(0, reads)
        EndOfProjection.notice(running, Step(stopped, emptyList()), read)
        assertEquals(1, reads)
    }

    private val calls = mutableListOf<String>()
    private val log = mutableListOf<String>()
    private val scheduled = mutableListOf<() -> Unit>()
    private var now = 0L

    private var refusal: String? = null

    private inner class Recording : ProjectionController.Ports {
        override fun prepare(): String? = refusal
        override fun release() { calls += "release" }
        override fun startAndroidAuto() = Unit
        override fun stopAndroidAuto() = Unit
        override fun startDash() = Unit
        override fun stopDash() = Unit
        override fun startVideo() = Unit
        override fun stopVideo() = Unit
        override fun schedule(delayMs: Long, action: () -> Unit): () -> Unit {
            scheduled += action
            return {}
        }
    }

    private fun controller(mapsOnly: () -> Boolean) = ProjectionController(
        Recording(), { log += it }, clock = { now },
        onNoDashStop = { minutes, remind -> calls += "noDash $minutes $remind" },
        mapsOnly = mapsOnly,
        onServerReminder = { calls += "reminder" },
    )

    private fun streaming(mapsOnly: () -> Boolean): ProjectionController {
        val c = controller(mapsOnly)
        c.submit(Start)
        c.submit(AndroidAutoChanged(AaLinkState.ACTIVE))
        return c
    }

    private fun stopForNoDash(c: ProjectionController) {
        c.submit(DashChanged(DashLink.DROPPED))
        now = ProjectionMachine.NO_DASH_STOP_MS
        scheduled.last().invoke()
    }

    private fun told() = calls.filter { it != "release" }

    @Test
    fun `MFIX-TC-23 a stop for no dash carries the reminder in its notice and posts no other`() {
        stopForNoDash(streaming { true })
        assertEquals(listOf("noDash 20 true"), told())
    }

    @Test
    fun `MFIX-TC-34 the automatic stop writes its line, of fixed words and the minutes`() {
        stopForNoDash(streaming { true })
        assertEquals(listOf("projection: no dash for 20 min, stopping by itself"), log.filter { "stopping by itself" in it })
    }

    @Test
    fun `MFIX-TC-24 the rider's stop posts one reminder, after the effects of the stop`() {
        val c = streaming { true }
        c.submit(Stop)
        c.submit(Stop)
        assertEquals(listOf("release", "reminder"), calls)
    }

    @Test
    fun `MFIX-TC-24 a setting that cannot be read posts no reminder, says so in the log and the stop goes on`() {
        val c = streaming { error("unreadable") }
        c.submit(Stop)
        assertEquals(listOf("release"), calls)
        assertEquals(false, c.state.stopping)
        assertTrue(log.toString(), log.any { "the stop notice failed" in it })
    }

    @Test
    fun `MFIX-TC-25 with mode off the no-dash stop keeps its notice and no stop posts a reminder`() {
        stopForNoDash(streaming { false })
        streaming { false }.submit(Stop)
        assertEquals(listOf("noDash 20 false"), told())
    }

    @Test
    fun `MFIX-TC-46 a run that ends on an error posts one reminder`() {
        val c = controller { true }
        c.submit(ProjectionEvent.StartCard)
        c.submit(ProjectionEvent.CardFailed("synthetic failure"))
        assertEquals(Phase.STOPPED, c.state.phase)
        assertEquals("synthetic failure", c.state.problem)
        assertEquals(listOf("reminder"), told())
    }

    @Test
    fun `MFIX-TC-47 a start that fails before any run posts no reminder`() {
        refusal = "synthetic refusal"
        val c = controller { true }
        c.submit(Start)
        assertEquals(Phase.STOPPED, c.state.phase)
        assertEquals(listOf("release"), calls)
    }

    @Test
    fun `MFIX-TC-48 a dropped dash that is tried again posts no reminder`() {
        val c = streaming { true }
        c.submit(DashChanged(DashLink.DROPPED))
        now = ProjectionMachine.NO_DASH_STOP_MS - 1
        scheduled.last().invoke()
        assertEquals("still running", Phase.RUNNING, c.state.phase)
        assertEquals("tried again", DashLink.CONNECTING, c.state.dash)
        c.submit(DashChanged(DashLink.READY))
        assertEquals(emptyList<String>(), calls)
    }

    @Test
    fun `MFIX-TC-23 the service passes the setting, the flag and the reminder to the notices`() {
        val service = File("src/main/java/com/reau/app/service/ProjectionService.kt").readText()
        for (line in listOf(
            "onNoDashStop = { minutes, remind -> ProjectionNotification.showStoppedNoDash(this, minutes, remind = remind) },",
            "mapsOnly = { SettingsStore.open(this).load().mapsOnly },",
            "onServerReminder = { ProjectionNotification.showServerReminder(this) },",
        )) assertTrue(line, line in service)
    }

    @Test
    fun `MFIX-TC-24 both notices show the reminder whole, open what they should and are logged`() {
        val source = File("src/main/java/com/reau/app/service/ProjectionNotification.kt").readText()
        val reminder = source.substringAfter("fun showServerReminder(").substringBefore("/**")
        for (part in listOf(
            "R.string.notif_title_stop_server", "R.string.notif_text_stop_server", "BigTextStyle()", "openAaSettings(context)",
            "setAutoCancel(true)", "Builder(context, CHANNEL_ID)", "ID_SERVER_REMINDER", "logStopNotice(context, StopNotice.OWN_NOTICE)",
        )) assertTrue(part, part in reminder)
        val noDashNotice = source.substringAfter("fun showStoppedNoDash(").substringBefore("\n    /**")
        for (part in listOf("if (remind)", "R.string.notif_text_stop_server", "BigTextStyle()", "logStopNotice(context, StopNotice.IN_NO_DASH_NOTICE)")) {
            assertTrue(part, part in noDashNotice)
        }
    }

    @Test
    fun `MFIX-TC-24 the log line says which notice and whether Android posted it`() {
        assertEquals("stop notice OWN_NOTICE: posted", EndOfProjection.logLine(StopNotice.OWN_NOTICE, posted = true))
        assertEquals("stop notice IN_NO_DASH_NOTICE: not posted, notifications are off", EndOfProjection.logLine(StopNotice.IN_NO_DASH_NOTICE, posted = false))
    }
}
