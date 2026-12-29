// SPDX-License-Identifier: AGPL-3.0-only

package com.reau.app.ui

import com.reau.app.R
import com.reau.app.aa.AaScreen
import com.reau.app.settings.FitParams
import com.reau.app.settings.FixedCrop
import com.reau.app.settings.HELD_FIELDS
import com.reau.app.settings.REauSettings
import com.reau.app.settings.holdsRow
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The screens and texts of maps only: the held rows, the update group, the fit panel and the strings. There is no Compose test on the JVM, so what a
 * screen draws is read from its source; the rules behind it are pure and are run.
 */
class MapsOnlyScreensTest {
    private val folders = listOf("values", "values-pt", "values-es", "values-hi", "values-it", "values-th", "values-de", "values-fr", "values-in", "values-ko")

    /** The texts that name the maps-only switch by its own title. */
    private val naming = listOf("held_by_maps_only", "held_updates", "joystick_maps_only", "fit_maps_only")

    private fun source(path: String) = File("src/main/java/com/reau/app/$path").readText()

    private fun function(path: String, start: String) = source(path).substringAfter(start).substringBefore("\n}\n")

    private fun text(folder: String, name: String): String =
        Regex("""<string name="$name">(.*?)</string>""").find(File("src/main/res/$folder/strings.xml").readText())?.groupValues?.get(1)
            ?: error("no $name in $folder")

    private val modeOn = REauSettings(mapsOnly = true)

    @Test
    fun `MFIX-TC-18 the settings UI writes no held field, the crop tab through the fit panel included`() {
        val held = function("ui/components/SettingsRows.kt", "fun HeldRow(")
        for (way in listOf("onChange", "toggleable", "clickable", "REauSwitch")) assertFalse("a held row has $way", way in held)
        val branch = function("ui/SettingsDebug.kt", "internal fun SettingSwitch(").substringAfter("if (held) {").substringBefore("return")
        assertTrue(branch, "HeldRow(" in branch)
        for (way in listOf("onChange", "checked", "SwitchRow")) assertFalse("the held branch has $way", way in branch)
        val rows = source("ui/SettingsNoDashStop.kt") + source("ui/UpdateGroup.kt")
        for (field in HELD_FIELDS.filter { it.hasRow }) {
            val constant = field.name.replace(Regex("[A-Z]"), "_$0").uppercase()
            assertTrue("no held row for ${field.name}", "holdsRow(Held.$constant)" in rows)
        }
        val panel = source("ui/FitPanel.kt")
        assertEquals("the tab's own write is the only one of the crop tab", 1, Regex("""copy\(fixedCrop""").findAll(panel).count())
        assertEquals("and only the tabs call it", 1, Regex("""\bonTab\(""").findAll(panel).count())
        for (field in listOf("fixedCrop =", "autoCrop =")) assertFalse(field, field in source("ui/FitAssistantCard.kt"))
    }

    @Test
    fun `MFIX-TC-19 with mode on a held row has no control, and the update group shows only the version line`() {
        for (field in HELD_FIELDS) {
            assertEquals(field.name, field.hasRow, modeOn.holdsRow(field))
            assertFalse(field.name, REauSettings(mapsOnly = false).holdsRow(field))
        }
        val group = function("ui/UpdateGroup.kt", "internal fun UpdateGroup(")
        assertTrue(group, Regex("""if \(settings\.holdsRow\(Held\.UPDATE_NOTICE\)\) \{\s*InstalledVersionRow\(\)\s*} else \{\s*UpdateRow\(""").containsMatchIn(group))
        val version = function("ui/UpdateGroup.kt", "private fun InstalledVersionRow()")
        assertTrue(version, "R.string.update_sub_idle, BuildConfig.VERSION_NAME" in version)
        for (gone in listOf("Button", "stored", "cards", "UpdateRow", "update_check_title")) assertFalse("the version line has $gone", gone in version)
        val kept = Regex("""cards\.(\w+)""").findAll(group).map { it.groupValues[1] }.toList()
        assertEquals("the kept answer is only ever saved", listOf("updateAnswer", "saveUpdateAnswer"), kept)
    }

    @Test
    fun `MFIX-TC-20 no new or changed fork string is empty or left in English in the nine other languages`() {
        assertEquals(
            "Keeps the map’s crop on the dash whatever Android Auto shows, and gives the joystick fixed controls; " +
                "in map mode, one press down brings the map back, except during a call (this needs the Phone permissions, on the Permissions screen). " +
                "REau also holds some video and update settings off, keeping your own choices, and reminds you to stop Android Auto’s head unit server. " +
                "The crop, joystick and video data rate change at once; other settings may wait until you turn the projection off and on.",
            text("values", "maps_only"),
        )
        for (name in naming + listOf("maps_only", "fit_reset_text_maps", "fit_assistant_end_text_maps", "notif_title_stop_server", "notif_text_stop_server")) {
            for (folder in folders) {
                assertTrue("$folder/$name", text(folder, name).isNotBlank())
                if (folder != "values") assertNotEquals("$folder/$name is the English text", text("values", name), text(folder, name))
            }
        }
    }

    @Test
    fun `MFIX-TC-42 the fit panel's tab is the maps view with mode on, whatever is saved or looked at, and v0_5_0's with mode off`() {
        for (auto in listOf(true, false)) for (saved in FixedCrop.entries) for (screen in AaScreen.entries) {
            val looked = FitTab.opening(screen)
            val off = REauSettings(mapsOnly = false, autoCrop = auto, fixedCrop = saved)
            assertEquals(FitTab.NAV, FitTab.inForce(off.copy(mapsOnly = true), looked))
            assertEquals("$auto $saved $screen", if (auto) looked else FitTab.of(saved), FitTab.inForce(off, looked))
        }
    }

    @Test
    fun `MFIX-TC-43 with mode on the panel draws the line and neither tabs nor the note, and an edit changes the maps view only`() {
        val blocks = function("ui/FitPanel.kt", "private fun FitBlocks(")
        val held = blocks.substringAfter("if (s.mapsOnly) {").substringBefore("} else {")
        assertTrue(held, "MapsOnlyFitNote()" in held)
        for (gone in listOf("TabRail(", "AutoCropOffNote()")) {
            assertFalse(gone, gone in held)
            assertTrue("$gone is drawn with mode off", blocks.indexOf(gone) > blocks.indexOf("} else {"))
        }
        val note = function("ui/FitPanel.kt", "private fun MapsOnlyFitNote()")
        assertTrue(note, "mapsOnlyText(R.string.fit_maps_only)" in note && "testTag(\"fit_maps_only\")" in note)
        assertTrue("FitTab.NAV -> FitSteps(s.navFit, s.navMapping, s) { change(s.copy(navFit = it)) }" in source("ui/FitPanel.kt"))
        val adjusted = modeOn.copy(fixedCrop = FixedCrop.APPS, navFit = FitParams(modeOn.navFit.fit, 50, 1, 2, 3, 4))
        val reset = FitTab.NAV.restored(adjusted)
        assertEquals(adjusted, reset.copy(navFit = adjusted.navFit))
    }

    @Test
    fun `MFIX-TC-44 the reset dialog and the assistant's last step use the maps texts with mode on and upstream's with mode off`() {
        assertEquals(R.string.fit_reset_text_maps, fitResetText(mapsOnly = true))
        assertEquals(R.string.fit_reset_text, fitResetText(mapsOnly = false))
        assertEquals(R.string.fit_assistant_end_text_maps, stepText(FitAssistant.Step.END, mapsOnly = true))
        assertEquals(R.string.fit_assistant_end_text, stepText(FitAssistant.Step.END, mapsOnly = false))
        for (step in FitAssistant.Step.entries - FitAssistant.Step.END) assertEquals(stepText(step, false), stepText(step, true))
        assertTrue("stringResource(fitResetText(mapsOnly), name)" in source("ui/FitPanel.kt"))
        assertTrue("stringResource(stepText(state.step, s.mapsOnly))" in source("ui/FitAssistantCard.kt"))
        for (name in listOf("fit_reset_text_maps", "fit_assistant_end_text_maps")) {
            assertFalse("no tab to name", Regex("""\btab\b""", RegexOption.IGNORE_CASE).containsMatchIn(text("values", name)))
            for (folder in folders) assertFalse("$folder/$name takes no tab's name", "%" in text(folder, name))
        }
    }

    @Test
    fun `MFIX-TC-45 in all ten languages the four texts that name the switch take its title through a placeholder`() {
        for (folder in folders) for (name in naming) {
            val said = text(folder, name)
            assertEquals("$folder/$name: $said", 1, Regex("""%1\${'$'}s""").findAll(said).count())
            assertFalse("$folder/$name writes the title itself", text(folder, "maps_only_title") in said)
        }
        assertTrue("stringResource(text, stringResource(R.string.maps_only_title))" in source("ui/MapsOnlyText.kt"))
        val joystick = source("ui/JoystickScreen.kt")
        assertTrue("the notice is above the page", joystick.indexOf("if (settings.mapsOnly) MapsOnlyNotice()") in 0 until joystick.indexOf("ProfileCard(profile,"))
        assertTrue("mapsOnlyText(R.string.joystick_maps_only)" in function("ui/JoystickScreen.kt", "private fun MapsOnlyNotice()"))
        assertTrue("mapsOnlyText(R.string.held_by_maps_only)" in source("ui/SettingsDebug.kt"))
        assertTrue("mapsOnlyText(R.string.held_updates)" in source("ui/UpdateGroup.kt"))
    }
}
