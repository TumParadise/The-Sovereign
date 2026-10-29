package com.thesovereign.chess

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * Background hex-plate wall (cached bitmap) and the chamfered sci-fi frame with neon bars
 * that surrounds the board. All frame geometry is defined in board-plane coordinates
 * (x = column, y = row, board = 0..8) and projected through [proj], so the frame follows the
 * 2.5D tilt and the board spin animation automatically.
 */
internal class SciFiDecor {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val path = Path()
    private val rect = RectF()
    private var bg: Bitmap? = null

    fun build(w: Int, h: Int) {
        if (w <= 0 || h <= 0) return
        val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(b)
        val wf = w.toFloat()
        val hf = h.toFloat()
        paint.style = Paint.Style.FILL
        paint.shader = LinearGradient(
            0f, 0f, 0f, hf,
            intArrayOf(0xFF0D1213.toInt(), 0xFF020303.toInt(), 0xFF0A0E0F.toInt()),
            null, Shader.TileMode.CLAMP
        )
        c.drawRect(0f, 0f, wf, hf, paint)
        paint.shader = null

        // Hexagonal armour plates.
        val r = min(wf, hf) / 6.2f
        val hh = r * 0.8660254f
        val cols = (wf / (1.5f * r)).toInt() + 3
        val rows = (hf / (2f * hh)).toInt() + 3
        for (ci in -1..cols) {
            for (ri in -1..rows) {
                val cx = ci * 1.5f * r
                val cy = ri * 2f * hh + (if (ci % 2 != 0) hh else 0f)
                val shade = ((ci * 7 + ri * 13) and 3)
                hexPath(cx, cy, r * 0.97f)
                paint.style = Paint.Style.FILL
                paint.color = 0xFF0A0E0F.toInt() + (shade * 0x00020303)
                c.drawPath(path, paint)
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = r * 0.035f
                paint.color = 0xFF000000.toInt()
                c.drawPath(path, paint)
                hexPath(cx, cy, r * 0.90f)
                paint.strokeWidth = r * 0.012f
                paint.color = 0xFF1A2123.toInt()
                c.drawPath(path, paint)
            }
        }
        // Vignette.
        paint.style = Paint.Style.FILL
        paint.shader = RadialGradient(
            wf / 2f, hf / 2f, max(wf, hf) * 0.78f,
            intArrayOf(0x00000000, 0x00000000, 0xDD000000.toInt()),
            floatArrayOf(0f, 0.45f, 1f), Shader.TileMode.CLAMP
        )
        c.drawRect(0f, 0f, wf, hf, paint)
        paint.shader = null
        bg?.recycle()
        bg = b
    }

    private fun hexPath(cx: Float, cy: Float, r: Float) {
        path.reset()
        for (i in 0 until 6) {
            val a = i * PIF / 3f
            val x = cx + r * cos(a)
            val y = cy + r * sin(a)
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        path.close()
    }

    fun drawBackground(c: Canvas, w: Float, h: Float, accent: Int, t: Float) {
        val b = bg
        if (b != null) c.drawBitmap(b, 0f, 0f, null) else c.drawColor(0xFF050708.toInt())
        paint.style = Paint.Style.FILL
        paint.shader = RadialGradient(
            w / 2f, h / 2f, max(w, h) * 0.62f,
            intArrayOf(withAlpha(accent, (46 + 14 * sin(t * 1.6f)).toInt()), withAlpha(accent, 0)),
            null, Shader.TileMode.CLAMP
        )
        c.drawRect(0f, 0f, w, h, paint)
        paint.shader = null
    }

    // ------------------------------------------------------------------ frame

    private fun octagon(p: Path, proj: (Float, Float) -> Pt, m: Float, k: Float) {
        val xs = floatArrayOf(-m + k, 8f + m - k, 8f + m, 8f + m, 8f + m - k, -m + k, -m, -m)
        val ys = floatArrayOf(-m, -m, -m + k, 8f + m - k, 8f + m, 8f + m, 8f + m - k, -m + k)
        p.reset()
        for (i in 0 until 8) {
            val q = proj(ys[i], xs[i])
            if (i == 0) p.moveTo(q.x, q.y) else p.lineTo(q.x, q.y)
        }
        p.close()
    }

    private fun neonLine(c: Canvas, a: Pt, b: Pt, w: Float, accent: Int, core: Int, k: Float) {
        paint.style = Paint.Style.STROKE
        paint.strokeCap = Paint.Cap.ROUND
        paint.shader = null
        paint.strokeWidth = w * 2.8f
        paint.color = withAlpha(accent, (45 * k).toInt())
        c.drawLine(a.x, a.y, b.x, b.y, paint)
        paint.strokeWidth = w * 1.6f
        paint.color = withAlpha(accent, (100 * k).toInt())
        c.drawLine(a.x, a.y, b.x, b.y, paint)
        paint.strokeWidth = w
        paint.color = withAlpha(accent, (235 * k).toInt())
        c.drawLine(a.x, a.y, b.x, b.y, paint)
        paint.strokeWidth = w * 0.36f
        paint.color = withAlpha(core, (255 * k).toInt())
        c.drawLine(a.x, a.y, b.x, b.y, paint)
    }

    private fun grille(c: Canvas, proj: (Float, Float) -> Pt, x0: Float, y0: Float, x1: Float, y1: Float, unit: Float) {
        val p0 = proj(y0, x0)
        val p1 = proj(y0, x1)
        val p2 = proj(y1, x1)
        val p3 = proj(y1, x0)
        path.reset()
        path.moveTo(p0.x, p0.y); path.lineTo(p1.x, p1.y); path.lineTo(p2.x, p2.y); path.lineTo(p3.x, p3.y)
        path.close()
        paint.style = Paint.Style.FILL
        paint.shader = null
        paint.color = 0xFF010202.toInt()
        c.drawPath(path, paint)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = unit * 0.022f
        paint.color = 0xFF2E383B.toInt()
        for (i in 1..5) {
            val x = x0 + (x1 - x0) * i / 6f
            val a = proj(y0, x)
            val b = proj(y1, x)
            c.drawLine(a.x, a.y, b.x, b.y, paint)
        }
    }

    fun drawFrame(
        c: Canvas, proj: (Float, Float) -> Pt, unit: Float, accent: Int, t: Float,
        tiltMix: Float, bottomActive: Boolean, topActive: Boolean
    ) {
        val core = lerpColor(accent, 0xFFFFFFFF.toInt(), 0.72f)
        val breathe = 0.88f + 0.12f * sin(t * 2.4f)

        // Side wall (visible in the tilted view).
        octagon(path, proj, 1.0f, 0.95f)
        if (tiltMix > 0.01f) {
            path.offset(0f, unit * 0.38f * tiltMix)
            paint.style = Paint.Style.FILL
            paint.shader = null
            paint.color = 0xFF020303.toInt()
            c.drawPath(path, paint)
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = unit * 0.04f
            paint.color = withAlpha(accent, 80)
            c.drawPath(path, paint)
            octagon(path, proj, 1.0f, 0.95f)
        }

        // Outer plate.
        path.computeBounds(rect, true)
        paint.style = Paint.Style.FILL
        paint.shader = LinearGradient(
            rect.left, rect.top, rect.right, rect.bottom,
            intArrayOf(0xFF2A3134.toInt(), 0xFF0B0E0F.toInt(), 0xFF1B2124.toInt(), 0xFF050607.toInt()),
            floatArrayOf(0f, 0.35f, 0.7f, 1f), Shader.TileMode.CLAMP
        )
        c.drawPath(path, paint)
        paint.shader = null
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = unit * 0.03f
        paint.color = 0xFF3C4649.toInt()
        c.drawPath(path, paint)

        // Bevel seam.
        octagon(path, proj, 0.78f, 0.72f)
        paint.strokeWidth = unit * 0.07f
        paint.color = 0xFF000000.toInt()
        c.drawPath(path, paint)
        paint.strokeWidth = unit * 0.02f
        paint.color = 0xFF2E383B.toInt()
        c.drawPath(path, paint)

        // Vent grilles.
        grille(c, proj, 0.9f, -0.80f, 2.0f, -0.52f, unit)
        grille(c, proj, 6.0f, -0.80f, 7.1f, -0.52f, unit)
        grille(c, proj, 0.9f, 8.52f, 2.0f, 8.80f, unit)
        grille(c, proj, 6.0f, 8.52f, 7.1f, 8.80f, unit)

        // Corner neon blocks.
        val o = 0.84f
        val k = 0.78f
        val cw = unit * 0.17f
        neonLine(c, proj(-o, -o + k), proj(-o + k, -o), cw, accent, core, breathe)
        neonLine(c, proj(-o, 8f + o - k), proj(-o + k, 8f + o), cw, accent, core, breathe)
        neonLine(c, proj(8f + o - k, 8f + o), proj(8f + o, 8f + o - k), cw, accent, core, breathe)
        neonLine(c, proj(8f + o - k, -o), proj(8f + o, -o + k), cw, accent, core, breathe)

        // Side bars; the side of the player to move burns brighter.
        val bw = unit * 0.13f
        val kt = if (topActive) 1.15f * breathe else 0.42f
        val kb = if (bottomActive) 1.15f * breathe else 0.42f
        neonLine(c, proj(-0.86f, 2.4f), proj(-0.86f, 5.6f), bw, accent, core, kt)
        neonLine(c, proj(8.86f, 2.4f), proj(8.86f, 5.6f), bw, accent, core, kb)
        neonLine(c, proj(2.8f, -0.86f), proj(5.2f, -0.86f), bw * 0.7f, accent, core, 0.62f)
        neonLine(c, proj(2.8f, 8.86f), proj(5.2f, 8.86f), bw * 0.7f, accent, core, 0.62f)

        // Inner recess around the playing surface.
        val m = 0.24f
        val a = proj(-m, -m)
        val b = proj(-m, 8f + m)
        val d = proj(8f + m, 8f + m)
        val e = proj(8f + m, -m)
        path.reset()
        path.moveTo(a.x, a.y); path.lineTo(b.x, b.y); path.lineTo(d.x, d.y); path.lineTo(e.x, e.y)
        path.close()
        paint.style = Paint.Style.FILL
        paint.color = 0xFF020304.toInt()
        c.drawPath(path, paint)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = unit * 0.09f
        paint.color = withAlpha(accent, 40)
        c.drawPath(path, paint)
        paint.strokeWidth = unit * 0.03f
        paint.color = withAlpha(accent, 150)
        c.drawPath(path, paint)

        // Carbon tick marks inside the recess.
        paint.strokeWidth = unit * 0.016f
        paint.color = 0xFF1B2325.toInt()
        for (i in 0..16) {
            val s = -0.2f + i * 0.5f
            val t0 = proj(-0.21f, s); val t1 = proj(-0.06f, s)
            c.drawLine(t0.x, t0.y, t1.x, t1.y, paint)
            val u0 = proj(8.21f, s); val u1 = proj(8.06f, s)
            c.drawLine(u0.x, u0.y, u1.x, u1.y, paint)
            val l0 = proj(s, -0.21f); val l1 = proj(s, -0.06f)
            c.drawLine(l0.x, l0.y, l1.x, l1.y, paint)
            val r0 = proj(s, 8.21f); val r1 = proj(s, 8.06f)
            c.drawLine(r0.x, r0.y, r1.x, r1.y, paint)
        }
    }
}
