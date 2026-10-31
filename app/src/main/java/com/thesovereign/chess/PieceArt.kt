package com.thesovereign.chess

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import kotlin.math.sin

/**
 * Procedural cyber-chrome chess pieces (no bitmaps).
 *
 * Everything is drawn in a local unit space (1.0 = piece size, origin = centre of the base
 * on the tile, y points down). [draw] scales the canvas so shaders are reused for every piece.
 *  - tilt 1.0  -> straight top-down view (heads sit on the base, like the reference render)
 *  - tilt 0.7  -> 2.5D view (a stem lifts the head above the base)
 */
internal class PieceArt {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val path = Path()
    private val rect = RectF()
    private var accent = 0xFFA8F01C.toInt()

    private val silverHead: Shader = RadialGradient(
        -0.09f, -0.11f, 0.52f,
        intArrayOf(0xFFFFFFFF.toInt(), 0xFFD6DCDE.toInt(), 0xFF8D989B.toInt(), 0xFF40484B.toInt()),
        floatArrayOf(0f, 0.32f, 0.72f, 1f), Shader.TileMode.CLAMP
    )
    private val blackHead: Shader = RadialGradient(
        -0.09f, -0.11f, 0.52f,
        intArrayOf(0xFF737D82.toInt(), 0xFF2A3033.toInt(), 0xFF0B0D0E.toInt(), 0xFF000000.toInt()),
        floatArrayOf(0f, 0.30f, 0.72f, 1f), Shader.TileMode.CLAMP
    )
    private val silverStem: Shader = LinearGradient(
        -0.23f, 0f, 0.23f, 0f,
        intArrayOf(0xFF5E676A.toInt(), 0xFFF4F7F7.toInt(), 0xFF9AA4A7.toInt(), 0xFF4A5255.toInt()),
        floatArrayOf(0f, 0.38f, 0.72f, 1f), Shader.TileMode.CLAMP
    )
    private val blackStem: Shader = LinearGradient(
        -0.23f, 0f, 0.23f, 0f,
        intArrayOf(0xFF050606.toInt(), 0xFF424B4F.toInt(), 0xFF111415.toInt(), 0xFF000000.toInt()),
        floatArrayOf(0f, 0.38f, 0.72f, 1f), Shader.TileMode.CLAMP
    )
    private val baseShader: Shader = RadialGradient(
        -0.10f, -0.12f, 0.55f,
        intArrayOf(0xFF3C4447.toInt(), 0xFF101314.toInt(), 0xFF000000.toInt()),
        floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP
    )

    private fun ac(a: Int): Int = withAlpha(accent, a)

    /**
     * @param tilt  1 = top view, ~0.7 = 2.5D view
     * @param lift  hover height in piece-size units
     * @param glow  0..1 extra neon (selected / spawning)
     */
    fun draw(
        canvas: Canvas, kind: Char, white: Boolean, cx: Float, cy: Float, size: Float,
        tilt: Float, lift: Float, alpha: Float, glow: Float, time: Float, accentColor: Int
    ) {
        if (alpha <= 0.01f || size <= 1f) return
        accent = accentColor
        val pulse = 0.82f + 0.18f * sin(time * 3.2f)
        val hf = ((1f - tilt) / 0.30f).coerceIn(0f, 1f)
        val stemH = hf * when (kind) {
            'P' -> 0.26f
            'R' -> 0.38f
            'N' -> 0.40f
            'B' -> 0.46f
            'Q' -> 0.54f
            else -> 0.60f
        }

        canvas.save()
        canvas.translate(cx, cy)
        canvas.scale(size, size)
        val layered = alpha < 0.99f
        if (layered) {
            canvas.saveLayerAlpha(-0.9f, -1.6f - lift, 0.9f, 0.8f, (alpha * 255f).toInt().coerceIn(0, 255))
        }

        val bmp = PieceBitmaps.get(Prefs.pieceColor(white), kind)
        if (bmp != null) {
            // carved image pieces (colour chosen in Settings)
            canvas.save()
            canvas.translate(0f, 0.10f)
            drawShadow(canvas, 0.38f, lift)
            canvas.restore()
            canvas.translate(0f, -lift)
            drawGroundRing(canvas, glow, pulse)
            drawPieceBitmap(canvas, bmp, kind, white)
        } else {
            drawShadow(canvas, tilt, lift)
            canvas.translate(0f, -lift)
            drawBase(canvas, tilt, glow, pulse)
            if (stemH > 0.02f) drawStem(canvas, white, stemH)
            canvas.save()
            canvas.translate(0f, -stemH)
            when (kind) {
                'P' -> pawn(canvas, white, pulse, glow)
                'R' -> rook(canvas, white, pulse)
                'N' -> knight(canvas, white, pulse)
                'B' -> bishop(canvas, white, pulse)
                'Q' -> queen(canvas, white, pulse)
                else -> king(canvas, white, pulse)
            }
            canvas.restore()
        }

        if (layered) canvas.restore()
        canvas.restore()
    }

    // ---------------------------------------------------------------- image pieces

    private val bmpPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val srcRect = Rect()
    private val dstRect = RectF()

    /** Soft team-coloured ellipse on the tile under an image piece (brighter when selected / chased). */
    private fun drawGroundRing(c: Canvas, glow: Float, pulse: Float) {
        rect.set(-0.40f, -0.01f, 0.40f, 0.29f)
        solid(ac((26 + 70 * glow).toInt().coerceIn(0, 255)))
        c.drawOval(rect, paint)
        neon((120 * pulse + 110 * glow).toInt().coerceIn(0, 255), 0.03f)
        c.drawOval(rect, paint)
    }

    private fun drawPieceBitmap(c: Canvas, bmp: Bitmap, kind: Char, white: Boolean) {
        c.save()
        if (!white && kind == 'N') c.scale(-1f, 1f)   // knights of the two sides face each other
        srcRect.set(0, 0, bmp.width, bmp.height)
        dstRect.set(-0.5f, -0.78f, 0.5f, 0.22f)
        c.drawBitmap(bmp, srcRect, dstRect, bmpPaint)
        c.restore()
    }

    // ---------------------------------------------------------------- shared parts

    private fun fillShape(white: Boolean) {
        paint.style = Paint.Style.FILL
        paint.shader = if (white) silverHead else blackHead
        paint.color = Color.WHITE
    }

    private fun lineShape(white: Boolean, w: Float = 0.014f) {
        paint.shader = null
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = w
        paint.strokeCap = Paint.Cap.ROUND
        paint.color = if (white) 0xFF161A1C.toInt() else ac(200)
    }

    private fun neon(a: Int, w: Float) {
        paint.shader = null
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = w
        paint.strokeCap = Paint.Cap.ROUND
        paint.color = ac(a)
    }

    private fun solid(color: Int) {
        paint.shader = null
        paint.style = Paint.Style.FILL
        paint.color = color
    }

    private fun highlight(c: Canvas, white: Boolean, x: Float, y: Float, rx: Float, ry: Float) {
        solid(Color.argb(if (white) 190 else 95, 255, 255, 255))
        rect.set(x - rx, y - ry, x + rx, y + ry)
        c.drawOval(rect, paint)
    }

    private fun drawShadow(c: Canvas, tilt: Float, lift: Float) {
        val l = lift.coerceIn(0f, 1f)
        val s = 1f - 0.22f * l
        solid(Color.argb((150 * (1f - 0.55f * l)).toInt(), 0, 0, 0))
        rect.set(-0.42f * s + 0.04f, -0.42f * tilt * s + 0.06f, 0.42f * s + 0.04f, 0.42f * tilt * s + 0.06f)
        c.drawOval(rect, paint)
    }

    private fun drawBase(c: Canvas, tilt: Float, glow: Float, pulse: Float) {
        val ry = 0.40f * tilt
        val th = 0.07f * ((1f - tilt) / 0.30f).coerceIn(0f, 1f)
        if (th > 0.005f) {
            solid(0xFF050607.toInt())
            rect.set(-0.40f, -ry + th, 0.40f, ry + th)
            c.drawOval(rect, paint)
        }
        rect.set(-0.40f, -ry, 0.40f, ry)
        paint.style = Paint.Style.FILL
        paint.shader = baseShader
        paint.color = Color.WHITE
        c.drawOval(rect, paint)
        neon((34 * pulse + 70 * glow).toInt(), 0.11f)
        c.drawOval(rect, paint)
        neon((235 * pulse + 20 * glow).toInt(), 0.034f)
        c.drawOval(rect, paint)
        rect.set(-0.31f, -0.31f * tilt, 0.31f, 0.31f * tilt)
        neon(120, 0.012f)
        c.drawOval(rect, paint)
    }

    private fun drawStem(c: Canvas, white: Boolean, h: Float) {
        path.reset()
        path.moveTo(-0.23f, 0f)
        path.lineTo(0.23f, 0f)
        path.quadTo(0.15f, -h * 0.5f, 0.12f, -h)
        path.lineTo(-0.12f, -h)
        path.quadTo(-0.15f, -h * 0.5f, -0.23f, 0f)
        path.close()
        paint.style = Paint.Style.FILL
        paint.shader = if (white) silverStem else blackStem
        paint.color = Color.WHITE
        c.drawPath(path, paint)
        lineShape(white)
        c.drawPath(path, paint)
        neon(210, 0.02f)
        c.drawLine(0f, -0.03f, 0f, -h + 0.03f, paint)
    }

    // ---------------------------------------------------------------- heads

    private fun pawn(c: Canvas, white: Boolean, pulse: Float, glow: Float) {
        fillShape(white)
        c.drawCircle(0f, 0f, 0.27f, paint)
        lineShape(white)
        c.drawCircle(0f, 0f, 0.27f, paint)
        rect.set(-0.20f, -0.20f, 0.20f, 0.20f)
        neon(70, 0.08f)
        c.drawArc(rect, 25f, 130f, false, paint)
        neon((150 + 80 * pulse + 25 * glow).toInt(), 0.034f)
        c.drawArc(rect, 25f, 130f, false, paint)
        highlight(c, white, -0.09f, -0.12f, 0.075f, 0.045f)
    }

    private fun rook(c: Canvas, white: Boolean, pulse: Float) {
        fillShape(white)
        for (i in 0 until 8) {
            c.save()
            c.rotate(i * 45f)
            rect.set(-0.055f, -0.37f, 0.055f, -0.20f)
            c.drawRoundRect(rect, 0.018f, 0.018f, paint)
            c.restore()
        }
        c.drawCircle(0f, 0f, 0.28f, paint)
        lineShape(white)
        c.drawCircle(0f, 0f, 0.28f, paint)
        neon(80, 0.07f)
        c.drawCircle(0f, 0f, 0.17f, paint)
        neon((200 + 55 * pulse).toInt(), 0.022f)
        c.drawCircle(0f, 0f, 0.17f, paint)
        solid(0xFF050607.toInt())
        c.drawCircle(0f, 0f, 0.085f, paint)
        solid(ac((190 + 60 * pulse).toInt()))
        c.drawCircle(0f, 0f, 0.035f, paint)
        highlight(c, white, -0.12f, -0.15f, 0.07f, 0.04f)
    }

    private fun knight(c: Canvas, white: Boolean, pulse: Float) {
        c.save()
        if (!white) c.scale(-1f, 1f)
        path.reset()
        path.moveTo(0.21f, 0.26f)
        path.cubicTo(0.25f, 0.06f, 0.23f, -0.12f, 0.13f, -0.27f)
        path.lineTo(0.12f, -0.39f)
        path.lineTo(0.02f, -0.29f)
        path.cubicTo(-0.09f, -0.30f, -0.19f, -0.20f, -0.31f, -0.04f)
        path.lineTo(-0.31f, 0.05f)
        path.cubicTo(-0.26f, 0.09f, -0.19f, 0.07f, -0.14f, 0.03f)
        path.cubicTo(-0.10f, 0.10f, -0.05f, 0.15f, -0.09f, 0.26f)
        path.close()
        fillShape(white)
        c.drawPath(path, paint)
        lineShape(white)
        c.drawPath(path, paint)

        path.reset()
        path.moveTo(0.17f, 0.20f)
        path.quadTo(0.20f, -0.02f, 0.10f, -0.24f)
        neon(70, 0.07f)
        c.drawPath(path, paint)
        neon((190 + 60 * pulse).toInt(), 0.028f)
        c.drawPath(path, paint)

        solid(ac(255))
        c.drawCircle(-0.09f, -0.13f, 0.026f, paint)
        highlight(c, white, -0.10f, -0.19f, 0.06f, 0.035f)
        c.restore()
    }

    private fun bishop(c: Canvas, white: Boolean, pulse: Float) {
        path.reset()
        path.moveTo(0f, -0.42f)
        path.cubicTo(0.17f, -0.22f, 0.21f, -0.02f, 0.13f, 0.12f)
        path.lineTo(-0.13f, 0.12f)
        path.cubicTo(-0.21f, -0.02f, -0.17f, -0.22f, 0f, -0.42f)
        path.close()
        fillShape(white)
        c.drawPath(path, paint)
        lineShape(white)
        c.drawPath(path, paint)

        rect.set(-0.18f, 0.08f, 0.18f, 0.20f)
        fillShape(white)
        c.drawRoundRect(rect, 0.05f, 0.05f, paint)
        lineShape(white)
        c.drawRoundRect(rect, 0.05f, 0.05f, paint)

        neon(70, 0.07f)
        c.drawLine(0f, -0.36f, 0f, 0.05f, paint)
        neon((190 + 60 * pulse).toInt(), 0.022f)
        c.drawLine(0f, -0.36f, 0f, 0.05f, paint)
        c.drawLine(-0.075f, -0.08f, 0.075f, -0.20f, paint)
        solid(ac(255))
        c.drawCircle(0f, -0.37f, 0.03f, paint)
        highlight(c, white, -0.06f, -0.14f, 0.035f, 0.08f)
    }

    private fun queen(c: Canvas, white: Boolean, pulse: Float) {
        for (i in 0 until 8) {
            c.save()
            c.rotate(i * 45f)
            val tip = if (i % 2 == 0) -0.43f else -0.37f
            path.reset()
            path.moveTo(-0.075f, -0.20f)
            path.lineTo(0f, tip)
            path.lineTo(0.075f, -0.20f)
            path.close()
            fillShape(white)
            c.drawPath(path, paint)
            lineShape(white, 0.012f)
            c.drawPath(path, paint)
            c.restore()
        }
        fillShape(white)
        c.drawCircle(0f, 0f, 0.26f, paint)
        lineShape(white)
        c.drawCircle(0f, 0f, 0.26f, paint)
        neon(80, 0.07f)
        c.drawCircle(0f, 0f, 0.17f, paint)
        neon((200 + 55 * pulse).toInt(), 0.022f)
        c.drawCircle(0f, 0f, 0.17f, paint)
        solid(ac(255))
        c.drawCircle(0f, 0f, 0.075f, paint)
        solid(Color.argb(230, 255, 255, 255))
        c.drawCircle(-0.012f, -0.012f, 0.03f, paint)
        highlight(c, white, -0.12f, -0.14f, 0.07f, 0.04f)
    }

    private fun king(c: Canvas, white: Boolean, pulse: Float) {
        fillShape(white)
        c.drawCircle(0f, 0f, 0.25f, paint)
        lineShape(white)
        c.drawCircle(0f, 0f, 0.25f, paint)
        neon(80, 0.07f)
        c.drawCircle(0f, 0f, 0.16f, paint)
        neon((200 + 55 * pulse).toInt(), 0.022f)
        c.drawCircle(0f, 0f, 0.16f, paint)

        path.reset()
        path.addRect(-0.055f, -0.45f, 0.055f, -0.05f, Path.Direction.CW)
        path.addRect(-0.17f, -0.34f, 0.17f, -0.23f, Path.Direction.CW)
        neon(90, 0.05f)
        paint.strokeJoin = Paint.Join.ROUND
        c.drawPath(path, paint)
        solid(ac((225 + 30 * pulse).toInt()))
        c.drawPath(path, paint)
        solid(Color.argb(150, 255, 255, 255))
        c.drawRect(-0.012f, -0.43f, 0.012f, -0.07f, paint)
        solid(0xFF050607.toInt())
        c.drawCircle(0f, 0f, 0.06f, paint)
        solid(ac(255))
        c.drawCircle(0f, 0f, 0.028f, paint)
        highlight(c, white, -0.11f, -0.10f, 0.06f, 0.035f)
    }
}
