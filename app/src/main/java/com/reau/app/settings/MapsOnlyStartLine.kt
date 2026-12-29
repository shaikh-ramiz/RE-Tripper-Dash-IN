// SPDX-License-Identifier: AGPL-3.0-only

package com.reau.app.settings

private const val BPS_PER_KBPS = 1000

/** Which fit the map crop is made from: one of upstream's factory ones, by either side of the road, or one the rider set. */
private fun REauSettings.navFitWords(): String = when (navFit) {
    REauSettings.DEFAULT_NAV_FIT -> "factory default"
    LeftHandNavFit.LEFT_HAND_FIT -> "factory left-hand"
    else -> "rider"
}

/**
 * The ride log's line at the start of a projection with maps only on (MFIX-DES-13): every held setting with its value in effect, the video's two bit
 * rates and the fit in use; null with maps only off, when the log says what upstream says. Fixed words, enum names and numbers only.
 */
fun REauSettings.holdsStartLine(): String? {
    if (!mapsOnly) return null
    val held = HELD_FIELDS.joinToString(" ") { "${it.name}=${it.inEffect(this)}" }
    val video = videoProfiles()
    return "maps-only holds: $held; video ${video.fullBps / BPS_PER_KBPS}/${video.reducedBps / BPS_PER_KBPS} kbps; fit: ${navFitWords()}"
}
