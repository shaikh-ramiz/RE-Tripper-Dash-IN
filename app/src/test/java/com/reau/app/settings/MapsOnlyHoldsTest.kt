// SPDX-License-Identifier: AGPL-3.0-only

package com.reau.app.settings

import com.reau.app.aa.AaScreen
import com.reau.app.aa.ServiceDiscoveryResponse
import com.reau.app.data.KeystoreBackedPrefsTest
import com.reau.app.service.LiveTuning
import com.reau.app.service.PodSides
import com.reau.app.stream.VideoLoop
import com.reau.app.update.UpdateCardInfo
import com.reau.app.update.UpdateNotice
import com.reau.app.update.ReleaseCheck
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The settings maps only holds, as they are in effect with it on and off. */
class MapsOnlyHoldsTest {
    @Test
    fun `MFIX-TC-1 the automatic crop is held off with mode on and is the saved value with mode off`() {
        for (saved in listOf(true, false)) {
            val off = REauSettings(mapsOnly = false, autoCrop = saved)
            val on = off.copy(mapsOnly = true)
            assertEquals(saved, off.autoCropInEffect)
            assertFalse(on.autoCropInEffect)
            assertEquals("the saved value is never written", saved, on.autoCrop)
            assertEquals(saved, on.copy(mapsOnly = false).autoCropInEffect)
        }
    }

    /** Every held setting saved at a value maps only does not hold it at; the debug build's start has the extras on. */
    private val chosen = REauSettings.defaultsOf(debugBuild = true).copy(
        autoCrop = true, fixedCrop = FixedCrop.APPS, strongerVideo = true, containBigFrames = true, reactToStalledOutput = true,
        googleHeadUnit = true, updateNotice = true,
    )

    private fun savedHeld(s: REauSettings) =
        listOf(s.autoCrop, s.fixedCrop, s.strongerVideo, s.containBigFrames, s.reactToStalledOutput, s.googleHeadUnit, s.updateNotice)

    private fun source(path: String) = File("src/main/java/com/reau/app/$path").readText()

    @Test
    fun `MFIX-TC-1 each held value is held with mode on and is the saved one with mode off`() {
        for (saved in listOf(true, false)) {
            val off = REauSettings(
                strongerVideo = saved, containBigFrames = saved, reactToStalledOutput = saved, googleHeadUnit = saved, updateNotice = saved,
            )
            val on = off.copy(mapsOnly = true)
            val inEffect = { s: REauSettings ->
                listOf(s.strongerVideoInEffect, s.containBigFramesInEffect, s.reactToStalledOutputInEffect, s.googleHeadUnitInEffect, s.updateNoticeInEffect)
            }
            assertEquals(List(5) { saved }, inEffect(off))
            assertEquals(List(5) { false }, inEffect(on))
            assertEquals(listOf(saved, false), listOf(off.strongerVideoInUse(), on.strongerVideoInUse()))
            assertEquals(listOf(saved, false), listOf(off.containBigFramesInUse(), on.containBigFramesInUse()))
        }
        for (tab in FixedCrop.entries) {
            assertEquals(tab, REauSettings(fixedCrop = tab).fixedCropInEffect)
            assertEquals(FixedCrop.NAV, REauSettings(fixedCrop = tab, mapsOnly = true).fixedCropInEffect)
        }
    }

    @Test
    fun `MFIX-TC-2 the saved values survive mode on, off and on through the store`() {
        val prefs = KeystoreBackedPrefsTest.FakePrefs()
        val store = SettingsStore(prefs, debugBuild = true)
        store.save(chosen)
        for (mode in listOf(true, false, true)) {
            store.save(store.load().copy(mapsOnly = mode))
            assertEquals("mode $mode", savedHeld(chosen), savedHeld(store.load()))
        }
    }

    @Test
    fun `MFIX-TC-2 only the derived bit rate follows the value in effect`() {
        val on = chosen.copy(mapsOnly = true).sanitized(debugBuild = true)
        assertEquals(400_000, on.streamBitrateBps)
        assertTrue(on.reactToStalledOutput)
        assertEquals(512_000, on.copy(mapsOnly = false).sanitized(debugBuild = true).streamBitrateBps)
    }

    @Test
    fun `MFIX-TC-3 the values held at the release's are upstream's release defaults`() {
        val release = REauSettings.defaultsOf(debugBuild = false)
        val on = chosen.copy(mapsOnly = true)
        assertEquals(release.strongerVideo, on.strongerVideoInEffect)
        assertEquals(release.containBigFrames, on.containBigFramesInEffect)
        assertEquals(release.reactToStalledOutput, on.reactToStalledOutputInEffect)
        assertEquals(release.googleHeadUnit, on.googleHeadUnitInEffect)
        assertEquals(release.videoProfiles(), on.videoProfiles())
    }

    @Test
    fun `MFIX-TC-4 a value decided by the kind of build takes the release's answer with mode on and the build's with mode off`() {
        val on = chosen.copy(mapsOnly = true)
        for (debug in listOf(true, false)) {
            assertFalse(on.safetyAsksInEffect(debug))
            assertFalse(on.stalledOutputReactionInUse(debug))
            assertEquals(debug, chosen.safetyAsksInEffect(debug))
            assertEquals(debug, chosen.stalledOutputReactionInUse(debug))
        }
    }

    @Test
    fun `MFIX-TC-5 with mode on the daily check is not scheduled, asks nothing and posts nothing`() {
        val on = chosen.copy(mapsOnly = true)
        assertEquals(UpdateNotice.Plan.NOTHING, UpdateNotice.plan(UpdateNotice.jobWanted(on.updateNoticeInEffect), pending = false))
        assertEquals(UpdateNotice.Plan.CANCEL, UpdateNotice.plan(UpdateNotice.jobWanted(on.updateNoticeInEffect), pending = true))
        assertEquals(UpdateNotice.Decision.OFF, UpdateNotice.decide(on.updateNoticeInEffect, "0.0.1", ReleaseCheck.Result.NoRelease, null))
        val job = source("update/UpdateNoticeAndroid.kt")
        assertTrue("the job reads the value in effect", "val enabled = store.load().updateNoticeInEffect" in job)
        assertTrue("before anything is asked", job.indexOf("if (!enabled) {") in 0 until job.indexOf("ReleaseCheck.fetch(\""))
        val follow = job.substringAfter("fun follow(context: Context, settings: REauSettings) {").substringBefore("\n    }\n")
        assertTrue(follow, "sync(context, settings.updateNoticeInEffect)" in follow)
        assertTrue("a notice already posted goes", "if (settings.mapsOnly)" in follow && "cancel(UpdateNotice.NOTIFICATION_ID)" in follow)
    }

    @Test
    fun `MFIX-TC-5 with mode on a new version card left from before is not shown`() {
        val card = UpdateCardInfo("v9.9.9", "page", dev = false)
        assertNull(chosen.copy(mapsOnly = true).updateCardInEffect(card))
        assertEquals(card, chosen.updateCardInEffect(card))
        val follow = source("ui/HomeCardsFollow.kt")
        assertTrue("settings.updateCardInEffect(com.reau.app.update.UpdateCard.shown(" in follow)
        assertTrue("read again when a screen is left", "settings = store.load()" in follow)
    }

    @Test
    fun `MFIX-TC-6 with mode on the head unit is announced as upstream's release announces it`() {
        val release = REauSettings.defaultsOf(debugBuild = false).aaConfig
        val on = chosen.copy(mapsOnly = true)
        for (config in listOf(on.aaConfig, PodSides.aaConfigOf(on))) {
            assertFalse(config.googleHeadUnit)
            assertEquals(ServiceDiscoveryResponse.makeOf(release), ServiceDiscoveryResponse.makeOf(config))
            assertEquals(ServiceDiscoveryResponse.modelOf(release), ServiceDiscoveryResponse.modelOf(config))
            assertEquals(ServiceDiscoveryResponse.vehicleIdOf(release), ServiceDiscoveryResponse.vehicleIdOf(config))
        }
        assertTrue(chosen.aaConfig.googleHeadUnit)
    }

    @Test
    fun `MFIX-TC-7 each screen gives the pace the same input with mode on as with the automatic crop off`() {
        val on = chosen.copy(mapsOnly = true)
        val upstream = chosen.copy(autoCrop = false)
        for (screen in AaScreen.entries) {
            val withMode = on.pinnedScreen ?: screen
            val without = upstream.pinnedScreen ?: screen
            assertEquals("$screen", com.reau.app.stream.LightScreen.wanted(without), com.reau.app.stream.LightScreen.wanted(withMode))
        }
    }

    @Test
    fun `MFIX-TC-37 a change of the saved tab does nothing with mode on`() {
        val on = REauSettings(mapsOnly = true, autoCrop = false, fixedCrop = FixedCrop.NAV)
        val steps = LiveTuning.steps(on, on.copy(fixedCrop = FixedCrop.APPS))
        assertFalse("$steps", LiveTuning.Step.AUTO_CROP in steps || LiveTuning.Step.REFIT in steps)
    }

    @Test
    fun `MFIX-TC-37 a mode flip with the automatic crop off and the apps' tab saved changes the crop`() {
        val off = REauSettings(autoCrop = false, fixedCrop = FixedCrop.APPS)
        val on = off.copy(mapsOnly = true)
        for (steps in listOf(LiveTuning.steps(off, on), LiveTuning.steps(on, off))) {
            assertTrue("$steps", LiveTuning.Step.AUTO_CROP in steps && LiveTuning.Step.REFIT in steps)
        }
    }

    @Test
    fun `MFIX-TC-39 the held list has every held value, and the crop tab and the safety keyframes have no row`() {
        assertEquals(
            listOf("autoCrop", "fixedCrop", "strongerVideo", "safetyKeyframes", "containBigFrames", "reactToStalledOutput", "updateNotice", "googleHeadUnit"),
            HELD_FIELDS.map { it.name },
        )
        assertEquals(listOf("fixedCrop", "safetyKeyframes"), HELD_FIELDS.filterNot { it.hasRow }.map { it.name })
        val saved = REauSettings().fieldsOf(REauSettings().toString()).keys
        assertEquals("only the keyframes have no saved field", listOf("safetyKeyframes"), HELD_FIELDS.map { it.name }.filterNot { it in saved })
        assertEquals(
            listOf("off", "nav", "off", "off", "off", "off", "off", "off"),
            HELD_FIELDS.map { it.inEffect(chosen.copy(mapsOnly = true)) },
        )
        assertEquals(listOf("on", "apps", "on", "on", "on", "on", "on", "on"), HELD_FIELDS.map { it.inEffect(chosen) })
    }

    @Test
    fun `MFIX-TC-40 a mode switch asks a new stream only when stronger video is saved on`() {
        for (saved in listOf(true, false)) {
            val off = chosen.copy(strongerVideo = saved).sanitized(debugBuild = true)
            val on = off.copy(mapsOnly = true).sanitized(debugBuild = true)
            assertEquals(saved, LiveTuning.Step.NEW_STREAM in LiveTuning.steps(off, on))
            assertEquals(saved, LiveTuning.Step.NEW_STREAM in LiveTuning.steps(on, off))
        }
    }

    @Test
    fun `MFIX-TC-40 a stream is built with the release's extras with mode on and upstream's with mode off`() {
        val extras = { s: REauSettings -> VideoLoop.Settings().withRider(s).let { listOf(it.containBigFrames, it.reactToStall, it.safetyAsks) } }
        assertEquals(listOf(false, false, false), extras(chosen.copy(mapsOnly = true)))
        assertEquals(listOf(true, true, true), extras(chosen))
    }

    @Test
    fun `MFIX-TC-41 the daily job is scheduled again when mode goes off and cancelled when it goes on`() {
        val off = chosen.copy(mapsOnly = false)
        assertEquals(UpdateNotice.Plan.SCHEDULE, UpdateNotice.plan(UpdateNotice.jobWanted(off.updateNoticeInEffect), pending = false))
        assertEquals(UpdateNotice.Plan.CANCEL, UpdateNotice.plan(UpdateNotice.jobWanted(off.copy(mapsOnly = true).updateNoticeInEffect), pending = true))
        assertTrue("a saved change reaches the job", "UpdateNoticeAndroid.followSwitch(this, before, it)" in source("MainActivity.kt"))
        assertTrue(
            "the switch of maps only puts it in step both ways",
            "if (before.mapsOnly != after.mapsOnly) follow(context, after)" in source("update/UpdateNoticeAndroid.kt"),
        )
    }

    @Test
    fun `MFIX-TC-36 with mode on every screen gets the map crop whatever tab and switch are saved`() {
        val adjusted = REauSettings.DEFAULT_NAV_FIT.copy(cropX = 40)
        for (auto in listOf(true, false)) for (tab in FixedCrop.entries) for (fit in listOf(REauSettings.DEFAULT_NAV_FIT, adjusted)) {
            val off = REauSettings(mapsOnly = false, autoCrop = auto, fixedCrop = tab, navFit = fit)
            val on = off.copy(mapsOnly = true)
            for (screen in AaScreen.entries) {
                assertEquals("$auto $tab $screen", AaScreen.NAV, on.cropScreen(screen))
                assertEquals("$auto $tab $screen", on.navMapping, on.mappingFor(screen))
                assertEquals("mode off is upstream's rule", if (auto) screen else tab.screen, off.cropScreen(screen))
            }
            assertEquals("the saved tab is never written", tab, on.fixedCrop)
        }
    }

    @Test
    fun `MFIX-TC-1 with mode on the screen is taken for the map and no touch takes the focus away`() {
        val on = REauSettings(mapsOnly = true, autoCrop = true)
        assertEquals(AaScreen.NAV, on.pinnedScreen)
        for (screen in AaScreen.entries) assertFalse("$screen", on.clearsFocusOn(screen))
        val off = on.copy(mapsOnly = false)
        assertNull(off.pinnedScreen)
        assertTrue(off.clearsFocusOn(AaScreen.NAV))
    }

    @Test
    fun `MFIX-TC-1 a mode flip takes the automatic crop to a running projection only when the saved switch is on`() {
        for (saved in listOf(true, false)) {
            val off = REauSettings(autoCrop = saved)
            val on = off.copy(mapsOnly = true)
            assertEquals(saved, LiveTuning.Step.AUTO_CROP in LiveTuning.steps(off, on))
            assertEquals(saved, LiveTuning.Step.AUTO_CROP in LiveTuning.steps(on, off))
        }
    }
}
