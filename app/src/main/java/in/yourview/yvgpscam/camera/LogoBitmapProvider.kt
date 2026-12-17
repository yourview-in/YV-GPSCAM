package `in`.yourview.yvgpscam.camera

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import `in`.yourview.yvgpscam.R

object LogoBitmapProvider {

    @Volatile
    private var cachedMasterLogo: Bitmap? = null

    fun loadStampLogoBitmap(context: Context, targetSizePx: Int = 160): Bitmap {
        val master = cachedMasterLogo?.takeIf { !it.isRecycled } ?: synchronized(this) {
            cachedMasterLogo?.takeIf { !it.isRecycled }
                ?: BitmapFactory.decodeResource(context.resources, R.drawable.img_brand_yv_logo)
                    ?.also { cachedMasterLogo = it }
        }
        return if (master != null) {
            // Return an independent scaled/copied bitmap because callers recycle the returned instance
            if (master.width == targetSizePx && master.height == targetSizePx) {
                master.copy(Bitmap.Config.ARGB_8888, false) ?: renderYvGoldMarkBitmap(targetSizePx)
            } else {
                runCatching {
                    Bitmap.createScaledBitmap(master, targetSizePx, targetSizePx, true)
                }.getOrElse { renderYvGoldMarkBitmap(targetSizePx) }
            }
        } else {
            renderYvGoldMarkBitmap(targetSizePx)
        }
    }

    fun renderYvGoldMarkBitmap(size: Int = 160): Bitmap {
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val s = size.toFloat()
        val cx = s / 2f
        val cy = s / 2f

        // Deep navy slate badge (#111D29)
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(17, 29, 41)
            style = Paint.Style.FILL
        }
        canvas.drawRoundRect(RectF(0f, 0f, s, s), s * 0.22f, s * 0.22f, bgPaint)

        val goldShader = LinearGradient(
            s * 0.15f, s * 0.15f, s * 0.85f, s * 0.85f,
            intArrayOf(
                Color.rgb(199, 138, 38),
                Color.rgb(247, 207, 107),
                Color.rgb(224, 158, 52)
            ),
            null,
            Shader.TileMode.CLAMP
        )

        val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = goldShader
            style = Paint.Style.STROKE
            strokeWidth = (s * 0.032f).coerceAtLeast(1.5f)
        }
        val outerR = s * 0.37f
        val innerR = s * 0.24f
        canvas.drawCircle(cx, cy, outerR, ringPaint)
        ringPaint.strokeWidth = (s * 0.022f).coerceAtLeast(1.2f)
        canvas.drawCircle(cx, cy, innerR, ringPaint)

        // Aperture blades
        for (i in 0 until 6) {
            val a1 = Math.toRadians((i * 60).toDouble())
            val a2 = Math.toRadians((i * 60 + 38).toDouble())
            canvas.drawLine(
                cx + (innerR * kotlin.math.cos(a1)).toFloat(),
                cy + (innerR * kotlin.math.sin(a1)).toFloat(),
                cx + (outerR * kotlin.math.cos(a2)).toFloat(),
                cy + (outerR * kotlin.math.sin(a2)).toFloat(),
                ringPaint
            )
        }

        // Emerald cardinal ticks
        val emeraldPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(16, 224, 154)
            style = Paint.Style.STROKE
            strokeWidth = (s * 0.032f).coerceAtLeast(1.5f)
            strokeCap = Paint.Cap.ROUND
        }
        val tickInner = s * 0.40f
        val tickOuter = s * 0.46f
        canvas.drawLine(cx, cy - tickInner, cx, cy - tickOuter, emeraldPaint)
        canvas.drawLine(cx, cy + tickInner, cx, cy + tickOuter, emeraldPaint)
        canvas.drawLine(cx - tickInner, cy, cx - tickOuter, cy, emeraldPaint)
        canvas.drawLine(cx + tickInner, cy, cx + tickOuter, cy, emeraldPaint)

        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = goldShader
            style = Paint.Style.FILL
        }

        // Geometric 'Y' watermark
        val yPath = Path().apply {
            moveTo(s * 0.34f, s * 0.37f)
            lineTo(s * 0.41f, s * 0.37f)
            lineTo(s * 0.46f, s * 0.47f)
            lineTo(s * 0.51f, s * 0.37f)
            lineTo(s * 0.57f, s * 0.37f)
            lineTo(s * 0.49f, s * 0.53f)
            lineTo(s * 0.49f, s * 0.66f)
            lineTo(s * 0.43f, s * 0.66f)
            lineTo(s * 0.43f, s * 0.53f)
            close()
        }
        canvas.drawPath(yPath, fillPaint)

        // Interlocking geometric 'V' watermark
        val vPath = Path().apply {
            moveTo(s * 0.50f, s * 0.50f)
            lineTo(s * 0.54f, s * 0.43f)
            lineTo(s * 0.58f, s * 0.56f)
            lineTo(s * 0.64f, s * 0.37f)
            lineTo(s * 0.70f, s * 0.37f)
            lineTo(s * 0.60f, s * 0.66f)
            lineTo(s * 0.55f, s * 0.66f)
            close()
        }
        canvas.drawPath(vPath, fillPaint)

        return bmp
    }
}
