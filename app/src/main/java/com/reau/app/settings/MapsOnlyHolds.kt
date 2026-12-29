// SPDX-License-Identifier: AGPL-3.0-only

package com.reau.app.settings

import com.reau.app.update.UpdateCardInfo

/*
 * The settings "maps only" ([REauSettings.mapsOnly]) holds at a fixed value while it is on: the value in effect, computed on read and never
 * written to the store, so switching the mode never changes what the rider saved. Everything that acts on a held setting reads it here;
 * the settings screens read and write the saved value.
 */

/** What a release starts with: the value a held setting takes where the held value is upstream's release one. */
private val release: REauSettings by lazy { REauSettings.defaultsOf(debugBuild = false) }

private fun <T> REauSettings.held(value: T, saved: T): T = if (mapsOnly) value else saved

/** "Switch the crop automatically" in effect: held off with maps only, so every screen is shown by upstream's one-crop path. */
val REauSettings.autoCropInEffect: Boolean get() = held(false, autoCrop)

/** The tab whose crop every screen gets with the automatic crop off: the map's with maps only, whatever tab was marked. */
val REauSettings.fixedCropInEffect: FixedCrop get() = held(FixedCrop.NAV, fixedCrop)

/** "Stronger video" in effect. */
val REauSettings.strongerVideoInEffect: Boolean get() = held(release.strongerVideo, strongerVideo)

/** "Contain big frames" in effect. */
val REauSettings.containBigFramesInEffect: Boolean get() = held(release.containBigFrames, containBigFrames)

/** "React to stalled output" as the rider's choice counts, before upstream's rule for the kind of build ([REauSettings.stalledOutputReactionInUse]). */
val REauSettings.reactToStalledOutputInEffect: Boolean get() = held(release.reactToStalledOutput, reactToStalledOutput)

/** "Present as Google's Desktop Head Unit" in effect. */
val REauSettings.googleHeadUnitInEffect: Boolean get() = held(release.googleHeadUnit, googleHeadUnit)

/** The daily update check in effect: off with maps only (a release has it on, so this is not the release value). */
val REauSettings.updateNoticeInEffect: Boolean get() = held(false, updateNotice)

/**
 * Whether the safety keyframes are asked for ([com.reau.app.dash.video.TransitionGuard]): upstream decides it by the kind of build alone, and
 * maps only takes the release's answer. No setting is saved for it.
 */
fun REauSettings.safetyAsksInEffect(debugBuild: Boolean = com.reau.app.BuildConfig.DEBUG): Boolean = held(false, debugBuild)

/** The home screen's "New version" card: none with maps only, also one made from an answer kept from before the mode was switched on. */
fun REauSettings.updateCardInEffect(card: UpdateCardInfo?): UpdateCardInfo? = held(null, card)

/**
 * One setting maps only holds: its name, whether Settings has an on/off row for it, and its value in effect as a fixed word or number
 * (for the ride log).
 */
class HeldField(val name: String, val hasRow: Boolean, val inEffect: (REauSettings) -> String)

private fun onOff(on: Boolean) = if (on) "on" else "off"

/** The held settings, each by name, for the settings row that draws it. */
object Held {
    val AUTO_CROP = HeldField("autoCrop", hasRow = true) { onOff(it.autoCropInEffect) }
    val FIXED_CROP = HeldField("fixedCrop", hasRow = false) { it.fixedCropInEffect.name.lowercase() }
    val STRONGER_VIDEO = HeldField("strongerVideo", hasRow = true) { onOff(it.strongerVideoInUse()) }
    val SAFETY_KEYFRAMES = HeldField("safetyKeyframes", hasRow = false) { onOff(it.safetyAsksInEffect()) }
    val CONTAIN_BIG_FRAMES = HeldField("containBigFrames", hasRow = true) { onOff(it.containBigFramesInUse()) }
    val REACT_TO_STALLED_OUTPUT = HeldField("reactToStalledOutput", hasRow = true) { onOff(it.stalledOutputReactionInUse()) }
    val UPDATE_NOTICE = HeldField("updateNotice", hasRow = true) { onOff(it.updateNoticeInEffect) }
    val GOOGLE_HEAD_UNIT = HeldField("googleHeadUnit", hasRow = true) { onOff(it.googleHeadUnitInEffect) }
}

/** Every held setting: the one list for the settings screens, the ride log and the "nothing is written" tests. */
val HELD_FIELDS: List<HeldField> = listOf(
    Held.AUTO_CROP, Held.FIXED_CROP, Held.STRONGER_VIDEO, Held.SAFETY_KEYFRAMES, Held.CONTAIN_BIG_FRAMES, Held.REACT_TO_STALLED_OUTPUT,
    Held.UPDATE_NOTICE, Held.GOOGLE_HEAD_UNIT,
)

/** Whether Settings draws [field]'s row as held, with no control: with maps only, for a held setting that has an on/off row. */
fun REauSettings.holdsRow(field: HeldField): Boolean = mapsOnly && field.hasRow
