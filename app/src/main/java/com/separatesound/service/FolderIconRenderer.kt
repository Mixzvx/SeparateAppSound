package com.separatesound.service

import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import com.separatesound.data.AppEntry

/**
 * Renders Xiaomi-style folder composite drawables for multiple selected apps in notifications
 * and Dynamic Island thumbnails.
 */
internal object FolderIconRenderer {
    private const val CANVAS_SIZE = 96

    fun buildAppOrFolderDrawable(
        context: Context,
        apps: List<AppEntry>,
        useOwnAppIcon: Boolean
    ): Drawable? {
        val pm = context.packageManager
        if (useOwnAppIcon) {
            return runCatching { context.applicationInfo.loadIcon(pm) }.getOrNull()
        }
        if (apps.isEmpty()) return null
        if (apps.size == 1) {
            return runCatching { pm.getApplicationIcon(apps.first().packageName) }.getOrNull()
        }
        val drawables = apps.take(7).mapNotNull { entry ->
            runCatching { pm.getApplicationIcon(entry.packageName) }.getOrNull()
        }
        if (drawables.isEmpty()) return null
        if (drawables.size == 1) return drawables.first()
        return BitmapDrawable(context.resources, renderFolderBitmap(drawables))
    }

    fun renderFolderBitmap(drawables: List<Drawable>, sizePx: Int = CANVAS_SIZE): Bitmap {
        val bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val s = sizePx.toFloat()

        // Frosted rounded folder backdrop compatible with dark Dynamic Island and light notification panels
        val outerRect = RectF(0f, 0f, s, s)
        val outerRadius = s * 0.24f
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(72, 165, 178, 198)
            style = Paint.Style.FILL
        }
        canvas.drawRoundRect(outerRect, outerRadius, outerRadius, bgPaint)

        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(60, 255, 255, 255)
            style = Paint.Style.STROKE
            strokeWidth = (s * 0.018f).coerceAtLeast(1f)
        }
        val halfStroke = borderPaint.strokeWidth / 2f
        canvas.drawRoundRect(
            RectF(halfStroke, halfStroke, s - halfStroke, s - halfStroke),
            outerRadius,
            outerRadius,
            borderPaint
        )

        val pad = s * 0.11f
        val gap = s * 0.065f
        val innerSize = s - pad * 2f
        val cellSize = (innerSize - gap) / 2f

        when (drawables.size) {
            2 -> {
                val top = (s - cellSize) / 2f
                drawClippedIcon(canvas, drawables[0], pad, top, cellSize)
                drawClippedIcon(canvas, drawables[1], pad + cellSize + gap, top, cellSize)
            }
            3, 4 -> {
                for (index in drawables.indices) {
                    val col = index % 2
                    val row = index / 2
                    val left = pad + col * (cellSize + gap)
                    val top = pad + row * (cellSize + gap)
                    drawClippedIcon(canvas, drawables[index], left, top, cellSize)
                }
            }
            else -> {
                // Xiaomi Enlarged Folder style: first 3 fill 3 primary quadrants, remaining form a 2x2 subgrid
                drawClippedIcon(canvas, drawables[0], pad, pad, cellSize)
                drawClippedIcon(canvas, drawables[1], pad + cellSize + gap, pad, cellSize)
                drawClippedIcon(canvas, drawables[2], pad, pad + cellSize + gap, cellSize)

                val subOriginX = pad + cellSize + gap
                val subOriginY = pad + cellSize + gap
                val subGap = s * 0.032f
                val subCell = (cellSize - subGap) / 2f
                val miniApps = drawables.drop(3).take(4)
                for (i in miniApps.indices) {
                    val col = i % 2
                    val row = i / 2
                    val left = subOriginX + col * (subCell + subGap)
                    val top = subOriginY + row * (subCell + subGap)
                    drawClippedIcon(canvas, miniApps[i], left, top, subCell)
                }
            }
        }
        return bmp
    }

    private fun drawClippedIcon(
        canvas: Canvas,
        drawable: Drawable,
        left: Float,
        top: Float,
        size: Float
    ) {
        val radius = size * 0.24f
        val rect = RectF(left, top, left + size, top + size)
        val clipPath = Path().apply {
            addRoundRect(rect, radius, radius, Path.Direction.CW)
        }
        val saveCount = canvas.save()
        canvas.clipPath(clipPath)
        drawable.setBounds(
            left.toInt(),
            top.toInt(),
            (left + size).toInt().coerceAtLeast(left.toInt() + 1),
            (top + size).toInt().coerceAtLeast(top.toInt() + 1)
        )
        drawable.draw(canvas)
        canvas.restoreToCount(saveCount)
    }
}
