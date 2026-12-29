// SPDX-License-Identifier: AGPL-3.0-only

package com.reau.app.service

/** How a stop tells the rider to stop Android Auto's head unit server: not at all, inside the no-dash notice, or with a notice of its own. */
enum class StopNotice { NONE, IN_NO_DASH_NOTICE, OWN_NOTICE }

/**
 * The reminder of the maps-only fork. Android Auto's head unit server is started and stopped by the rider alone: REau only says that it is still on,
 * once, at each stop of a projection that ran.
 */
object EndOfProjection {
    /** [mapsOnly] is asked only for a step that stops a run; a start that failed while preparing, and a redial, stop none. */
    fun notice(before: Projection, step: Step, mapsOnly: () -> Boolean): StopNotice {
        val stopsARun = before.phase == Phase.RUNNING && step.state.phase == Phase.STOPPED
        return when {
            !stopsARun || !mapsOnly() -> StopNotice.NONE
            step.effects.any { it is ProjectionEffect.NotifyNoDash } -> StopNotice.IN_NO_DASH_NOTICE
            else -> StopNotice.OWN_NOTICE
        }
    }

    /** The ride log's line for a notice that carries the reminder. */
    fun logLine(notice: StopNotice, posted: Boolean): String =
        "stop notice ${notice.name}: " + if (posted) "posted" else "not posted, notifications are off"
}
