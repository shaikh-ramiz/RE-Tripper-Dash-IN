// SPDX-License-Identifier: AGPL-3.0-only

package com.reau.app.service

import com.reau.app.aa.AaScreenWatch
import com.reau.app.settings.REauSettings
import com.reau.app.video.FrameFit
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * What the live sides (they need Android) do with maps only is read from the source, as [LookGateWiredTest] does; what the rules themselves do is in
 * the tests of the settings and of the joystick.
 */
class MapsOnlyIsWiredTest {
    private val sides = File("src/main/java/com/reau/app/service/LiveSides.kt").readText()

    private fun String.between(start: String, end: String): String {
        assertTrue("the anchor is gone: $start", contains(start))
        val rest = substringAfter(start)
        assertTrue("the end anchor is gone after '$start': $end", rest.contains(end))
        return rest.substringBefore(end)
    }

    private fun count(text: String) = Regex(Regex.escape(text)).findAll(sides).count()

    @Test
    fun `MAPS-TC-12 the start mapping is placed as asked and the kept zoom comes with the screen taken for the map`() {
        assertTrue("shown.startedWith(it)" in sides)
        assertEquals("maps only zooms through the one-crop path alone", 0, count("liveZoom.apply("))
        assertTrue("if (started && card == null) shown.again()" in sides)
    }

    @Test
    fun `MAPS-TC-13 the refit and the zoom step go by the crop's screen`() {
        assertTrue("shown.remap(mapping)" in sides.between("override fun remap(mapping: FrameFit.Mapping) {", "private fun zoomHere("))
        val zoomHere = sides.between("private fun zoomHere(", "private fun panelZoomUndo()")
        assertTrue("val screen = com.reau.app.aa.AaScreens.watch.crop.value" in zoomHere && "LiveZoom.appliesTo(screen)" in zoomHere)
    }

    @Test
    fun `MAPS-TC-24 the joystick's page at the start and at a change is the page in use`() {
        assertTrue("bindings = setup.settings?.joystickPage ?: JoystickBindings.DEFAULT" in sides)
        assertTrue("val page = settings.joystickPage" in sides)
        assertEquals(0, count("JoystickBindings.decode("))
    }

    @Test
    fun `MFIX-TC-17 the joystick's call guard follows the page in use and reads the phone's calls`() {
        assertTrue("callPresence = com.reau.app.aa.mapsOnlyPageGuard({ joystick.bindings }, setup.callPresence())" in sides)
        assertTrue("callPresence = { com.reau.app.phone.CallPresence.forPhone(context)::read }" in sides)
    }

    @Test
    fun `MAPS-TC-26 every assignment of the volume lock takes volumeLockOn`() {
        val assigned = Regex("""volumeLock\??\.enabled = (\S+)""").findAll(sides).map { it.groupValues[1] }.toList()
        assertEquals(listOf("setup.settings.volumeLockOn", "settings.volumeLockOn", "settings.volumeLockOn"), assigned)
        val joystickStep = sides.between("if (LiveTuning.Step.JOYSTICK in steps) {", "if (LiveTuning.Step.STATS_OVERLAY in steps)")
        assertTrue("volumeLock?.enabled = settings.volumeLockOn" in joystickStep)
    }

    /** The remaps asked when Android Auto goes to its menu and on to an app: the follower hears each change of the crop's screen. */
    private fun remapsOnScreenChanges(settings: REauSettings): List<FrameFit.Mapping> {
        val watch = AaScreenWatch {}
        watch.pin(settings.pinnedScreen)
        val remapped = mutableListOf<FrameFit.Mapping>()
        val follower = FitFollower({ settings }, { remapped += it }, {})
        var shown = watch.crop.value
        for (change in listOf({ watch.homeSent(1_000) }, { watch.selectSent(5_000) })) {
            change()
            if (watch.crop.value != shown) {
                shown = watch.crop.value
                follower.on(shown)
            }
        }
        return remapped
    }

    @Test
    fun `MFIX-TC-8 no remap on a screen change with mode on`() {
        for (saved in listOf(true, false)) {
            assertEquals("$saved", emptyList<FrameFit.Mapping>(), remapsOnScreenChanges(REauSettings(mapsOnly = true, autoCrop = saved)))
        }
        // The same changes with mode off and the automatic crop on are followed, so the check above can fail.
        assertEquals(2, remapsOnScreenChanges(REauSettings(mapsOnly = false, autoCrop = true)).size)
    }

    @Test
    fun `MFIX-TC-8 the live sides send no navigation key of their own`() {
        assertEquals(0, count("KEY_NAVIGATION"))
        assertEquals(0, count("KeepOnMap"))
    }
}
