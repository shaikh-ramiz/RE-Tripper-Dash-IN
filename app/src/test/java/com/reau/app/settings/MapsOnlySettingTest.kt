// SPDX-License-Identifier: AGPL-3.0-only

package com.reau.app.settings

import com.reau.app.data.KeystoreBackedPrefsTest
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The maps-only switch: off in a plain [REauSettings], on for a new install, kept, logged with the settings in use. */
class MapsOnlySettingTest {
    @Test
    fun `MAPS-TC-1 the data class default of mapsOnly is false`() {
        assertFalse(REauSettings().mapsOnly)
        assertFalse(REauSettings().sanitized().mapsOnly)
    }

    @Test
    fun `MAPS-TC-2 a fresh store loads the new install value`() {
        assertTrue(REauSettings.MAPS_ONLY_ON_NEW_INSTALL)
        assertEquals(REauSettings.MAPS_ONLY_ON_NEW_INSTALL, SettingsStore(KeystoreBackedPrefsTest.FakePrefs()).load().mapsOnly)
    }

    @Test
    fun `MAPS-TC-3 the rider's choice is kept by the store`() {
        val prefs = KeystoreBackedPrefsTest.FakePrefs()
        for (value in listOf(false, true, false)) {
            SettingsStore(prefs).save(REauSettings(mapsOnly = value))
            assertEquals(value, SettingsStore(prefs).load().mapsOnly)
        }
    }

    @Test
    fun `MAPS-TC-4 a store with other keys but no mapsOnly key reads true`() {
        val prefs = KeystoreBackedPrefsTest.FakePrefs()
        prefs.edit().putBoolean("spoken_alerts", true).apply()
        val loaded = SettingsStore(prefs).load()
        assertTrue("the other key was read", loaded.spokenAlerts)
        assertTrue(loaded.mapsOnly)
    }

    @Test
    fun `MAPS-TC-5 the settings in use line has the field`() {
        assertTrue("mapsOnly=false" in SettingsInUse.line(REauSettings()))
        assertTrue("mapsOnly=true" in SettingsInUse.line(REauSettings(mapsOnly = true)))
        assertEquals(listOf("mapsOnly: false -> true"), REauSettings().changesTo(REauSettings(mapsOnly = true)))
        val screen = File("src/main/java/com/reau/app/ui/SettingsScreen.kt").readText()
        assertTrue("R.string.maps_only_title, R.string.maps_only_sub, R.string.maps_only, s.mapsOnly, \"maps_only\"" in screen)
        assertTrue("change(s.copy(mapsOnly = it))" in screen)
        val folders = listOf("values", "values-pt", "values-es", "values-hi", "values-de", "values-fr", "values-in", "values-it", "values-ko", "values-th")
        for (folder in folders) {
            val strings = File("src/main/res/$folder/strings.xml").readText()
            for (name in listOf("maps_only_title", "maps_only_sub", "maps_only")) {
                assertTrue("$folder misses $name", "<string name=\"$name\">" in strings)
            }
        }
    }
}
