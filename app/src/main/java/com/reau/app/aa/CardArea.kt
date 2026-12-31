// SPDX-License-Identifier: AGPL-3.0-only
// The maps-only fork's own file (MFIX-DES-8), under this project's licence, AGPL-3.0 (LICENSE, NOTICE).

package com.reau.app.aa

import com.reau.app.aa.proto.Media
import com.reau.app.video.FrameFit
import com.reau.app.video.RectPx

/**
 * Whether the card area is declared at all. Off: on the bike, a build with it on showed Android Auto's wallpaper on the dash and no map. The declaration is the likely
 * cause, not a proven one (MFIX-CR-7). Message cards may show on the dash without it.
 */
const val CARD_DECLARATION = false

/** What a declaration is made of: the navigation's fit [shown] and the [content] area it takes the picture from, both in the pixels of Android Auto's frame. */
internal data class CardFrame(val shown: FrameFit.Mapping, val content: RectPx)

/**
 * Where Android Auto is free to put its cards: below what the dash shows. It is told as content insets, which leave the map, the video margins and the crop as they
 * are. Whether Android Auto places its cards by them is not known.
 */
internal object CardArea {
    /**
     * [shown]'s bottom edge as the top inset of [content]; null when the dash shows down to the content's bottom, so there is no strip below. A crop that reaches the
     * bottom and hides only the top or a side gets none either: a known limit, accepted by the owner.
     */
    fun insets(shown: FrameFit.Mapping, content: RectPx): Media.Insets? {
        if (shown.source.bottom >= content.bottom) return null
        return Media.Insets.newBuilder().setTop(shown.source.bottom - content.y).setBottom(0).setLeft(0).setRight(0).build()
    }
}

/**
 * What one Android Auto session has been told of the card area: one request once its video channel is set up, another only when the insets change. No reply is waited
 * for and nothing is retried. [frame] is read at each look and is null with maps only off, when nothing is sent. Called from the session's read thread and the
 * projection's threads, hence the lock.
 */
internal class CardDeclaration(
    private val frame: () -> CardFrame?,
    private val send: (AapMessage) -> Unit,
    private val log: (String) -> Unit,
    private val enabled: Boolean = CARD_DECLARATION,
) {
    private var videoUp = false
    private var declared: Media.Insets? = null
    private var said: String? = null

    @Synchronized
    fun videoReady() {
        videoUp = true
        changed()
    }

    /** The settings or the stream's area may have changed. */
    @Synchronized
    fun changed() {
        if (!videoUp) return
        val now = frame() ?: return
        val insets = if (enabled) CardArea.insets(now.shown, now.content) else null
        val line = when {
            !enabled -> "off by switch"
            insets == null -> "not sent: nothing hidden below"
            else -> "declared content_insets top=${insets.top} bottom=${insets.bottom} left=${insets.left} right=${insets.right}, " +
                "margins ${AaVideo.WIDTH - now.content.w}x${AaVideo.HEIGHT - now.content.h}"
        }
        if (insets != null && insets != declared) {
            declared = insets
            send(request(insets))
        }
        if (line != said) {
            said = line
            log("card area: $line")
        }
    }

    private fun request(insets: Media.Insets) = AapMessage(
        Channel.ID_VID, Media.MsgType.MEDIA_MESSAGE_UPDATE_UI_CONFIG_REQUEST_VALUE,
        Media.UpdateUiConfigRequest.newBuilder().setUiConfig(Media.UiConfig.newBuilder().setContentInsets(insets)).build(),
    )

    companion object {
        /** The ride log's line of Android Auto's answer. A payload that cannot be read is said, never thrown: it must not end the session. */
        fun replyLine(message: AapMessage): String = "card area: reply " + runCatching {
            val reply = message.parse(Media.UpdateUiConfigReply.newBuilder())
            if (reply.hasStatus()) "status ${reply.status}" else "with no status"
        }.getOrDefault("unreadable")
    }
}
