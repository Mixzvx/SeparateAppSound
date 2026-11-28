package com.separatesound.service

import android.app.Notification
import android.app.PendingIntent
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.Icon
import android.os.Bundle
import androidx.core.app.NotificationCompat
import com.separatesound.R
import org.json.JSONArray
import org.json.JSONObject

object HyperIslandPayloadBuilder {
    private const val ACTION_PREFIX = "miui.focus.action_"
    private const val PIC_PREFIX = "miui.focus.pic_"
    private const val PIC_APP_KEY = "app"
    private const val PIC_BLANK_KEY = "blank"
    private const val HIGHLIGHT_TEAL = "#00ACC1"

    data class ActionSpec(
        val key: String,
        val title: String,
        val pendingIntent: PendingIntent,
        val actionIntentType: Int // 1 = Activity, 2 = Broadcast, 3 = Service
    )

    /**
     * Builds a short status-bar/capsule label (<= 22 chars) for Live Updates and Island tickers.
     */
    fun buildShortPillText(
        appLabel: String?,
        externalName: String?,
        routingActive: Boolean,
        fallbackLabel: String,
        volumeLabel: String? = null,
        volumePercent: Int? = null
    ): String {
        val app = appLabel?.trim().orEmpty()
        val ext = externalName?.trim().orEmpty()
        val raw = when {
            routingActive && !volumeLabel.isNullOrBlank() && volumePercent != null ->
                "${truncatePart(volumeLabel.trim(), 15)} ${volumePercent.coerceIn(0, 100)}%"
            routingActive && app.isNotEmpty() && ext.isNotEmpty() ->
                "${truncatePart(app, 10)} → ${truncatePart(ext, 9)}"
            app.isNotEmpty() -> truncatePart(app, 18)
            else -> truncatePart(fallbackLabel, 18)
        }
        return raw.take(22)
    }

    private fun truncatePart(text: String, maxChars: Int): String {
        if (text.length <= maxChars) return text
        return text.take(maxChars - 1).trimEnd() + "…"
    }

    /**
     * Generates Xiaomi HyperOS (`miui.focus.param`) JSON compatible with HyperIsland templates.
     */
    fun buildFocusJson(
        protocol: Int,
        title: String,
        content: String,
        pillText: String,
        rightTitle: String,
        rightSubtitle: String,
        actionKeys: List<Pair<String, Pair<String, Int>>>,
        progressPercent: Int? = null
    ): String {
        val picApp = PIC_PREFIX + PIC_APP_KEY
        val picBlank = PIC_PREFIX + PIC_BLANK_KEY

        val animIcon = JSONObject().apply {
            put("type", 0)
            put("src", picApp)
            put("loop", false)
            put("autoplay", false)
        }
        val iconTextInfo = JSONObject().apply {
            put("animIconInfo", animIcon)
            put("title", title)
            put("content", content)
        }

        val leftPic = JSONObject().apply {
            put("type", 1)
            put("pic", picApp)
        }
        val leftArea = JSONObject().apply {
            put("type", 1)
            put("picInfo", leftPic)
            put("textInfo", JSONObject().apply {
                put("title", "")
                put("content", "")
            })
        }

        val blankPic = JSONObject().apply {
            put("type", 1)
            put("pic", picBlank)
        }
        val rightArea = JSONObject().apply {
            put("type", 1)
            put("picInfo", blankPic)
            put("textInfo", JSONObject().apply {
                put("title", rightTitle)
                put("content", rightSubtitle)
            })
        }

        val bigIsland = JSONObject().apply {
            put("imageTextInfoLeft", leftArea)
            put("imageTextInfoRight", rightArea)
        }
        val smallIsland = JSONObject().apply {
            put("picInfo", leftPic)
        }

        val paramIsland = JSONObject().apply {
            put("islandProperty", 1)
            put("islandPriority", 1)
            put("islandOrder", false)
            put("dismissIsland", false)
            put("maxSize", false)
            put("needCloseAnimation", true)
            put("highlightColor", HIGHLIGHT_TEAL)
            put("smallIslandArea", smallIsland)
            put("bigIslandArea", bigIsland)
        }

        val textButtons = JSONArray()
        for ((key, titleAndType) in actionKeys) {
            val (btnTitle, intentType) = titleAndType
            val actionRefKey = ACTION_PREFIX + key
            textButtons.put(
                JSONObject().apply {
                    put("type", 1)
                    put("actionTitle", btnTitle)
                    put("actionTitleColor", "#FFFFFF")
                    put("actionTitleColorDark", "#FFFFFF")
                    put("actionIntentType", intentType)
                    put("actionIntent", actionRefKey)
                    put("action", actionRefKey)
                }
            )
        }

        val paramV2 = JSONObject().apply {
            put("protocol", protocol.coerceAtLeast(2))
            put("business", "separate_app_sound")
            put("updatable", true)
            put("ticker", pillText)
            put("enableFloat", false)
            put("isShowNotification", true)
            put("islandFirstFloat", false)
            put("reopen", true)
            put("iconTextInfo", iconTextInfo)
            put("param_island", paramIsland)
            if (progressPercent != null) {
                put("progressInfo", JSONObject().apply {
                    put("progress", progressPercent.coerceIn(0, 100))
                    put("colorProgress", HIGHLIGHT_TEAL)
                    put("colorProgressEnd", "#26C6DA")
                })
            }
            if (textButtons.length() > 0) {
                put("textButton", textButtons)
            }
        }

        return JSONObject().apply {
            put("param_v2", paramV2)
            put("isShowNotification", true)
        }.toString()
    }

    fun decorateAsHyperIsland(
        context: Context,
        builder: NotificationCompat.Builder,
        protocol: Int,
        title: String,
        content: String,
        pillText: String,
        rightTitle: String,
        rightSubtitle: String,
        appDrawable: Drawable?,
        actions: List<ActionSpec>,
        progressPercent: Int? = null
    ): Notification {
        val actionsBundle = Bundle()
        val transparentIcon = createBlankIcon()
        for (spec in actions) {
            val actionObj = Notification.Action.Builder(transparentIcon, spec.title, spec.pendingIntent).build()
            actionsBundle.putParcelable(ACTION_PREFIX + spec.key, actionObj)
        }

        val appIcon = drawableToIcon(appDrawable)
            ?: Icon.createWithResource(context, R.drawable.ic_speaker_bt)
        val picsBundle = Bundle().apply {
            putParcelable(PIC_PREFIX + PIC_APP_KEY, appIcon)
            putParcelable(PIC_PREFIX + PIC_BLANK_KEY, transparentIcon)
        }

        val extras = Bundle().apply {
            putBundle("miui.focus.actions", actionsBundle)
            putBundle("miui.focus.pics", picsBundle)
        }
        builder.addExtras(extras)

        val notification = builder.build()
        val json = buildFocusJson(
            protocol = protocol,
            title = title,
            content = content,
            pillText = pillText,
            rightTitle = rightTitle,
            rightSubtitle = rightSubtitle,
            actionKeys = actions.map { it.key to (it.title to it.actionIntentType) },
            progressPercent = progressPercent
        )
        notification.extras.putString("miui.focus.param", json)
        return notification
    }

    private fun createBlankIcon(): Icon {
        val bmp = Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888)
        return Icon.createWithBitmap(bmp)
    }

    private fun drawableToIcon(drawable: Drawable?): Icon? {
        val d = drawable ?: return null
        val bmp = if (d is BitmapDrawable && d.bitmap != null) {
            val raw = d.bitmap
            if (raw.width > 96 || raw.height > 96) {
                Bitmap.createScaledBitmap(raw, 96, 96, true)
            } else {
                raw
            }
        } else {
            val w = d.intrinsicWidth.coerceIn(48, 96)
            val h = d.intrinsicHeight.coerceIn(48, 96)
            Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also { canvasBmp ->
                val canvas = Canvas(canvasBmp)
                d.setBounds(0, 0, canvas.width, canvas.height)
                d.draw(canvas)
            }
        }
        return Icon.createWithBitmap(bmp)
    }
}
