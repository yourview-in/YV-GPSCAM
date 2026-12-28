package `in`.yourview.yvgpscam.camera

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.util.LruCache
import `in`.yourview.yvgpscam.R

object LogoBitmapProvider {

    @Volatile
    private var cachedMasterLogo: Bitmap? = null
    private val scaledLogoCache = LruCache<Int, Bitmap>(8)

    private fun getOrDecodeMaster(context: Context): Bitmap? {
        return cachedMasterLogo?.takeIf { !it.isRecycled } ?: synchronized(this) {
            cachedMasterLogo?.takeIf { !it.isRecycled }
                ?: BitmapFactory.decodeResource(context.resources, R.drawable.img_brand_yv_logo)
                    ?.also { cachedMasterLogo = it }
        }
    }

    /**
     * Returns a shared, cached logo bitmap owned by [LogoBitmapProvider].
     * Callers MUST NOT recycle the returned bitmap.
     */
    fun getSharedStampLogoBitmap(context: Context, targetSizePx: Int = 160): Bitmap {
        val safeSize = targetSizePx.coerceIn(24, 512)
        scaledLogoCache.get(safeSize)?.let { cached ->
            if (!cached.isRecycled) return cached
        }
        val master = getOrDecodeMaster(context)
        val result = if (master != null) {
            if (master.width == safeSize && master.height == safeSize) {
                master
            } else {
                runCatching {
                    Bitmap.createScaledBitmap(master, safeSize, safeSize, true)
                }.getOrElse { renderYvGoldMarkBitmap(safeSize) }
            }
        } else {
            renderYvGoldMarkBitmap(safeSize)
        }
        scaledLogoCache.put(safeSize, result)
        return result
    }

    fun loadStampLogoBitmap(context: Context, targetSizePx: Int = 160): Bitmap {
        val shared = getSharedStampLogoBitmap(context, targetSizePx)
        // Return an independent copy because existing callers recycle the returned instance
        return shared.copy(Bitmap.Config.ARGB_8888, false) ?: renderYvGoldMarkBitmap(targetSizePx)
    }

    /**
     * Programmatic fallback rendering of the YVGPSCAM white-background map pin & dome mark.
     */
    fun renderYvGoldMarkBitmap(size: Int = 160): Bitmap {
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val s = size.toFloat()
        val cx = s / 2f

        // Crisp white rounded badge (#FFFFFF)
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            style = Paint.Style.FILL
        }
        canvas.drawRoundRect(RectF(0f, 0f, s, s), s * 0.22f, s * 0.22f, bgPaint)

        // Sky-blue dome backdrop
        val skyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(100, 210, 232)
            style = Paint.Style.FILL
        }
        canvas.drawArc(
            RectF(s * 0.14f, s * 0.26f, s * 0.86f, s * 0.90f),
            180f,
            180f,
            true,
            skyPaint
        )

        // Stylized colorful field base (green, orange, blue patches)
        val greenPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(74, 174, 62)
            style = Paint.Style.FILL
        }
        canvas.drawArc(
            RectF(s * 0.14f, s * 0.42f, s * 0.86f, s * 0.86f),
            0f,
            180f,
            true,
            greenPaint
        )
        val orangePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(245, 148, 36)
            style = Paint.Style.FILL
        }
        canvas.drawArc(
            RectF(s * 0.14f, s * 0.42f, s * 0.56f, s * 0.86f),
            115f,
            65f,
            true,
            orangePaint
        )
        val waterPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(55, 152, 218)
            style = Paint.Style.FILL
        }
        canvas.drawArc(
            RectF(s * 0.42f, s * 0.46f, s * 0.86f, s * 0.86f),
            0f,
            78f,
            true,
            waterPaint
        )

        // Red map pin centered over the landscape dome
        val pinPath = Path().apply {
            val headR = s * 0.17f
            val headCy = s * 0.30f
            addCircle(cx, headCy, headR, Path.Direction.CW)
            moveTo(cx - headR * 0.92f, headCy + headR * 0.32f)
            lineTo(cx, s * 0.62f)
            lineTo(cx + headR * 0.92f, headCy + headR * 0.32f)
            close()
        }
        val pinPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(212, 32, 32)
            style = Paint.Style.FILL
        }
        canvas.drawPath(pinPath, pinPaint)

        val pinOutline = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(142, 16, 16)
            style = Paint.Style.STROKE
            strokeWidth = (s * 0.02f).coerceAtLeast(1.2f)
        }
        canvas.drawPath(pinPath, pinOutline)

        val holePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            style = Paint.Style.FILL
        }
        canvas.drawCircle(cx, s * 0.30f, s * 0.06f, holePaint)

        // Wordmark strip hint
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(18, 18, 18)
            textAlign = Paint.Align.CENTER
            textSize = s * 0.105f
            isFakeBoldText = true
            letterSpacing = 0.12f
        }
        canvas.drawText("YVGPSCAM", cx, s * 0.91f, textPaint)

        return bmp
    }
}
