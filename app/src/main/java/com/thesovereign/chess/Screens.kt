package com.thesovereign.chess

import android.content.Context
import android.content.SharedPreferences
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PathMeasure
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

internal const val MATCH = ViewGroup.LayoutParams.MATCH_PARENT
internal const val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT

internal const val NEON_GREEN = 0xFFA8F01C.toInt()
internal const val NEON_CLASSIC = 0xFF3AA0FF.toInt()

internal fun accentOf(classic: Boolean): Int = if (classic) NEON_CLASSIC else NEON_GREEN

// ------------------------------------------------------------------------------ piece colours

/** Number of piece colours: 0 = น้ำเงิน, 1 = แดง, 2 = ดำอ่อน, 3 = ทอง. */
internal const val PIECE_COLOR_COUNT = 4

internal val PIECE_COLOR_NAMES = arrayOf("น้ำเงิน", "แดง", "ดำอ่อน", "ทอง")

/** Static edge/halo colour for each piece colour (ground ring under the piece). */
private val PIECE_COLOR_ACCENT = intArrayOf(
    0xFF2F8CFF.toInt(), 0xFFFF3B3B.toInt(), 0xFFB4BEC8.toInt(), 0xFFFFC94D.toInt()
)

/** The piece's own static edge/halo accent colour, used whether or not the chase light is on. */
internal fun pieceAccent(white: Boolean): Int =
    PIECE_COLOR_ACCENT[Prefs.pieceColor(white).coerceIn(0, PIECE_COLOR_COUNT - 1)]

// ------------------------------------------------------------------------------ glow colours

/** The 6 colours selectable in Settings for each side's chase-light. */
internal val GLOW_COLOR_NAMES = arrayOf("น้ำเงิน", "แดง", "เขียว", "ม่วง", "ทอง", "ชมพู")
internal val GLOW_COLORS = intArrayOf(
    0xFF2F8CFF.toInt(), // น้ำเงิน
    0xFFFF3B3B.toInt(), // แดง
    0xFF34D399.toInt(), // เขียว
    0xFFB166FF.toInt(), // ม่วง
    0xFFFFC94D.toInt(), // ทอง
    0xFFFF6FB0.toInt()  // ชมพู
)

internal fun glowColor(idx: Int): Int = GLOW_COLORS[idx.coerceIn(0, GLOW_COLORS.size - 1)]

// ------------------------------------------------------------------------------ settings

/** App settings, saved on the device (SharedPreferences). */
internal object Prefs {
    private var sp: SharedPreferences? = null

    fun init(ctx: Context) {
        sp = ctx.applicationContext.getSharedPreferences("sovereign_settings", Context.MODE_PRIVATE)
    }

    private fun getB(key: String, def: Boolean): Boolean = sp?.getBoolean(key, def) ?: def
    private fun putB(key: String, value: Boolean) {
        sp?.edit()?.putBoolean(key, value)?.apply()
    }
    private fun getI(key: String, def: Int): Int = sp?.getInt(key, def) ?: def
    private fun putI(key: String, value: Int) {
        sp?.edit()?.putInt(key, value)?.apply()
    }

    /** false = เขียวนีออน (กระดานเขียว-ดำ), true = คลาสสิก (กระดานขาว-ดำ). */
    var classicTheme: Boolean
        get() = getB("classic_theme", false)
        set(v) = putB("classic_theme", v)

    /** true = 2.5D perspective camera at the start of a game, false = top-down. */
    var perspective: Boolean
        get() = getB("perspective", false)
        set(v) = putB("perspective", v)

    var hints: Boolean
        get() = getB("hints", true)
        set(v) = putB("hints", v)

    /** Navigation guide: lines from the selected piece to the farthest square it can reach in each direction. */
    var guide: Boolean
        get() = getB("guide", false)
        set(v) = putB("guide", v)

    var shake: Boolean
        get() = getB("shake", true)
        set(v) = putB("shake", v)

    var particles: Boolean
        get() = getB("particles", true)
        set(v) = putB("particles", v)

    var intro: Boolean
        get() = getB("intro", true)
        set(v) = putB("intro", v)

    /** Sound effects on/off. */
    var sound: Boolean
        get() = getB("sound", true)
        set(v) = putB("sound", v)

    /** Sound volume 0..100. */
    var volume: Int
        get() = getI("volume", 80)
        set(v) = putI("volume", v.coerceIn(0, 100))

    /** Per-move timer on/off. When on, a move that is not made in time is played automatically. */
    var timerOn: Boolean
        get() = getB("timer_on", false)
        set(v) = putB("timer_on", v)

    /** Seconds allowed for each move (10 s .. 30 min). */
    var moveSeconds: Int
        get() = getI("move_seconds", 15).coerceIn(TIME_MIN_SEC, TIME_MAX_SEC)
        set(v) = putI("move_seconds", v.coerceIn(TIME_MIN_SEC, TIME_MAX_SEC))

    /** Piece colour (0..3, see [PIECE_COLOR_NAMES]) of the white side (moves first). Default ทอง. */
    var pieceColorWhite: Int
        get() = getI("piece_color_white", 3).coerceIn(0, PIECE_COLOR_COUNT - 1)
        set(v) = putI("piece_color_white", v.coerceIn(0, PIECE_COLOR_COUNT - 1))

    /** Piece colour (0..3) of the black side. Default ดำอ่อน. Never the same as the white side. */
    var pieceColorBlack: Int
        get() = getI("piece_color_black", 2).coerceIn(0, PIECE_COLOR_COUNT - 1)
        set(v) = putI("piece_color_black", v.coerceIn(0, PIECE_COLOR_COUNT - 1))

    fun pieceColor(white: Boolean): Int = if (white) pieceColorWhite else pieceColorBlack

    /** Swaps the colours of the two sides. */
    fun swapPieceColors() {
        val w = pieceColorWhite
        pieceColorWhite = pieceColorBlack
        pieceColorBlack = w
    }

    /** Chase-light (ไฟไล่ตัวหมาก) on/off. */
    var pieceGlow: Boolean
        get() = getB("piece_glow", true)
        set(v) = putB("piece_glow", v)

    /** Chase-light colour index (0..5, see [GLOW_COLORS]) for the black pieces. */
    var glowColorBlack: Int
        get() = getI("glow_color_black", 0).coerceIn(0, GLOW_COLORS.size - 1)
        set(v) = putI("glow_color_black", v.coerceIn(0, GLOW_COLORS.size - 1))

    /** Chase-light colour index (0..5, see [GLOW_COLORS]) for the white pieces. */
    var glowColorWhite: Int
        get() = getI("glow_color_white", 2).coerceIn(0, GLOW_COLORS.size - 1)
        set(v) = putI("glow_color_white", v.coerceIn(0, GLOW_COLORS.size - 1))

    /** false = The Sovereign's own rules (king capture ends the game), true = international chess (FIDE). */
    var fideRules: Boolean
        get() = getB("fide_rules", false)
        set(v) = putB("fide_rules", v)

    fun reset() {
        sp?.edit()?.clear()?.apply()
    }
}

internal const val TIME_MIN_SEC = 10
internal const val TIME_MAX_SEC = 1800

/** Values the time slider snaps to: 10 s up to 30 min. */
internal val TIME_STEPS = intArrayOf(10, 15, 20, 30, 45, 60, 90, 120, 180, 300, 600, 900, 1200, 1800)

internal fun formatSeconds(s: Int): String = when {
    s < 60 -> "$s วินาที"
    s % 60 == 0 -> "${s / 60} นาที"
    else -> "${s / 60}:${(s % 60).toString().padStart(2, '0')} นาที"
}

// ------------------------------------------------------------------------------ helpers

internal fun Context.dp(v: Int): Int = (v * resources.displayMetrics.density + 0.5f).toInt()
internal fun Context.dpf(v: Float): Float = v * resources.displayMetrics.density

internal fun Context.panel(top: Int, bottom: Int, stroke: Int, radiusDp: Int, strokeDp: Float = 1f): GradientDrawable =
    GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(top, bottom)).apply {
        cornerRadius = dpf(radiusDp.toFloat())
        setStroke(max(1, dpf(strokeDp).toInt()), stroke)
    }

/** Small "press" animation for buttons. */
internal fun View.pressFx() {
    setOnTouchListener { v, e ->
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                Sfx.play(Sfx.Id.CLICK)
                v.animate().scaleX(0.96f).scaleY(0.96f).setDuration(80).start()
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL ->
                v.animate().scaleX(1f).scaleY(1f).setDuration(120).start()
        }
        false
    }
}

internal fun Context.neonButton(label: String, accent: Int, primary: Boolean, onClick: () -> Unit): Button =
    Button(this).apply {
        text = label
        isAllCaps = false
        textSize = if (primary) 18f else 16f
        typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
        letterSpacing = 0.05f
        stateListAnimator = null
        setTextColor(if (primary) 0xFF0A0E0F.toInt() else Color.WHITE)
        background = if (primary) {
            panel(accent, lerpColor(accent, 0xFF000000.toInt(), 0.40f), lerpColor(accent, 0xFFFFFFFF.toInt(), 0.5f), 14)
        } else {
            panel(0xFF20292B.toInt(), 0xFF0A0E0F.toInt(), accent, 14)
        }
        setOnClickListener { onClick() }
        pressFx()
    }

// ------------------------------------------------------------------------------ backdrop

/** Animated dark hex-grid background shared by the menu, settings and about screens. */
internal class BackdropView(context: Context) : View(context) {
    var accent: Int = NEON_GREEN
    var running: Boolean = true
        set(value) {
            field = value
            if (value) {
                lastT = 0L
                postInvalidateOnAnimation()
            }
        }

    private class Dot(var x: Float, var y: Float, var speed: Float, var r: Float, var a: Int)

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val hexPath = Path()
    private val dots = ArrayList<Dot>()
    private val rnd = java.util.Random()
    private var base: Bitmap? = null
    private var lastT = 0L

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (w <= 0 || h <= 0) return
        val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(b)
        val wf = w.toFloat()
        val hf = h.toFloat()
        paint.style = Paint.Style.FILL
        paint.shader = LinearGradient(
            0f, 0f, 0f, hf,
            intArrayOf(0xFF0D1314.toInt(), 0xFF020303.toInt(), 0xFF0A0E0F.toInt()), null, Shader.TileMode.CLAMP
        )
        c.drawRect(0f, 0f, wf, hf, paint)
        paint.shader = null

        // faint hexagon grid
        val rad = wf / 6.5f
        val cw = sqrt(3f) * rad
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = max(1f, wf * 0.003f)
        paint.color = 0x16FFFFFF
        val rows = (hf / (1.5f * rad)).toInt() + 2
        val cols = (wf / cw).toInt() + 2
        for (i in -1..rows) for (j in -1..cols) {
            val cx = j * cw + (if (i and 1 != 0) cw / 2f else 0f)
            val cy = i * 1.5f * rad
            hexPath.reset()
            for (k in 0 until 6) {
                val a = (-90f + 60f * k) * PIF / 180f
                val x = cx + rad * cos(a)
                val y = cy + rad * sin(a)
                if (k == 0) hexPath.moveTo(x, y) else hexPath.lineTo(x, y)
            }
            hexPath.close()
            c.drawPath(hexPath, paint)
        }
        base = b

        dots.clear()
        for (i in 0 until 30) {
            dots.add(Dot(rnd.nextFloat() * wf, rnd.nextFloat() * hf, 0.02f + rnd.nextFloat() * 0.05f,
                wf * (0.003f + rnd.nextFloat() * 0.004f), 60 + rnd.nextInt(120)))
        }
    }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return
        val now = SystemClock.uptimeMillis()
        val dt = if (lastT == 0L) 0.016f else ((now - lastT).coerceIn(0L, 50L)) / 1000f
        lastT = now
        val t = now / 1000f

        base?.let { canvas.drawBitmap(it, 0f, 0f, null) }

        // breathing glow behind the logo area
        paint.style = Paint.Style.FILL
        val glowA = (44f + 16f * sin(t * 1.6f)).toInt()
        paint.shader = RadialGradient(
            w / 2f, h * 0.30f, max(w, h) * 0.62f,
            intArrayOf(withAlpha(accent, glowA), withAlpha(accent, 0)), null, Shader.TileMode.CLAMP
        )
        canvas.drawRect(0f, 0f, w, h, paint)

        // slow scan band
        val sy = ((t % 7f) / 7f) * (h * 1.3f) - h * 0.15f
        val bh = h * 0.14f
        paint.shader = LinearGradient(
            0f, sy - bh, 0f, sy + bh,
            intArrayOf(withAlpha(accent, 0), withAlpha(accent, 26), withAlpha(accent, 0)), null, Shader.TileMode.CLAMP
        )
        canvas.drawRect(0f, sy - bh, w, sy + bh, paint)
        paint.shader = null

        // floating sparks
        for (d in dots) {
            d.y -= d.speed * h * dt
            if (d.y < -10f) {
                d.y = h + 10f
                d.x = rnd.nextFloat() * w
            }
            paint.color = withAlpha(accent, d.a)
            canvas.drawCircle(d.x, d.y, d.r, paint)
        }

        if (running) postInvalidateOnAnimation()
    }
}

// ------------------------------------------------------------------------------ logo

/** Game logo, drawn fully in code: neon hexagon plate + chrome crown. p = build-up progress 0..1. */
internal object LogoArt {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val path = Path()
    private val seg = Path()
    private val rect = RectF()

    private fun hex(p: Path, cx: Float, cy: Float, r: Float) {
        p.reset()
        for (i in 0 until 6) {
            val a = (-90f + 60f * i) * PIF / 180f
            val x = cx + r * cos(a)
            val y = cy + r * sin(a)
            if (i == 0) p.moveTo(x, y) else p.lineTo(x, y)
        }
        p.close()
    }

    fun draw(c: Canvas, cx: Float, cy: Float, r: Float, accent: Int, t: Float, p: Float) {
        val core = lerpColor(accent, 0xFFFFFFFF.toInt(), 0.75f)
        val breathe = 0.85f + 0.15f * sin(t * 2.2f)

        // halo
        val haloA = (90f * Ease.clamp01(p * 1.5f) * breathe).toInt()
        paint.style = Paint.Style.FILL
        paint.shader = RadialGradient(
            cx, cy, r * 1.75f,
            intArrayOf(withAlpha(accent, haloA), withAlpha(accent, 0)), null, Shader.TileMode.CLAMP
        )
        c.drawCircle(cx, cy, r * 1.75f, paint)
        paint.shader = null

        // plate
        val plateA = Ease.clamp01((p - 0.35f) / 0.4f)
        hex(path, cx, cy, r)
        if (plateA > 0f) {
            val a = (255f * plateA).toInt()
            paint.style = Paint.Style.FILL
            paint.shader = LinearGradient(
                cx, cy - r, cx, cy + r,
                intArrayOf(withAlpha(0xFF222B2E.toInt(), a), withAlpha(0xFF050708.toInt(), a)),
                null, Shader.TileMode.CLAMP
            )
            c.drawPath(path, paint)
            paint.shader = null
        }

        // outline, drawn progressively
        val frac = Ease.clamp01(p / 0.6f)
        val pm = PathMeasure(path, true)
        seg.reset()
        if (frac > 0f) pm.getSegment(0f, pm.length * frac, seg, true)
        paint.style = Paint.Style.STROKE
        paint.strokeCap = Paint.Cap.ROUND
        paint.strokeJoin = Paint.Join.ROUND
        paint.strokeWidth = r * 0.16f
        paint.color = withAlpha(accent, (42f * breathe).toInt())
        c.drawPath(seg, paint)
        paint.strokeWidth = r * 0.075f
        paint.color = withAlpha(accent, 130)
        c.drawPath(seg, paint)
        paint.strokeWidth = r * 0.028f
        paint.color = core
        c.drawPath(seg, paint)

        // inner hairline hexagon
        if (plateA > 0f) {
            hex(path, cx, cy, r * 0.84f)
            paint.strokeWidth = r * 0.014f
            paint.color = withAlpha(accent, (110f * plateA).toInt())
            c.drawPath(path, paint)
        }

        // rotating scan arcs
        val ringA = Ease.clamp01((p - 0.5f) / 0.4f)
        if (ringA > 0f) {
            val rr = r * 1.17f
            rect.set(cx - rr, cy - rr, cx + rr, cy + rr)
            paint.strokeWidth = r * 0.03f
            paint.color = withAlpha(accent, (200f * ringA).toInt())
            c.drawArc(rect, t * 140f, 70f, false, paint)
            paint.color = withAlpha(accent, (110f * ringA).toInt())
            c.drawArc(rect, t * 140f + 180f, 34f, false, paint)
        }

        // crown
        val cp = Ease.clamp01((p - 0.4f) / 0.5f)
        if (cp > 0f) {
            val a = (255f * Ease.clamp01(cp * 2f)).toInt()
            val s = r * 0.80f * Ease.outBack(cp)
            val ox = cx
            val oy = cy + r * 0.05f

            path.reset()
            path.moveTo(ox - 0.46f * s, oy + 0.30f * s)
            path.lineTo(ox - 0.52f * s, oy - 0.22f * s)
            path.lineTo(ox - 0.26f * s, oy + 0.00f * s)
            path.lineTo(ox, oy - 0.36f * s)
            path.lineTo(ox + 0.26f * s, oy + 0.00f * s)
            path.lineTo(ox + 0.52f * s, oy - 0.22f * s)
            path.lineTo(ox + 0.46f * s, oy + 0.30f * s)
            path.close()
            rect.set(ox - 0.48f * s, oy + 0.36f * s, ox + 0.48f * s, oy + 0.50f * s)
            path.addRoundRect(rect, 0.04f * s, 0.04f * s, Path.Direction.CW)

            paint.style = Paint.Style.FILL
            paint.shader = LinearGradient(
                ox, oy - 0.4f * s, ox, oy + 0.5f * s,
                intArrayOf(
                    withAlpha(0xFFFFFFFF.toInt(), a), withAlpha(0xFFB9C4C7.toInt(), a),
                    withAlpha(0xFF59666A.toInt(), a), withAlpha(0xFFDDE5E7.toInt(), a)
                ),
                floatArrayOf(0f, 0.45f, 0.75f, 1f), Shader.TileMode.CLAMP
            )
            c.drawPath(path, paint)
            paint.shader = null
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = max(1f, s * 0.035f)
            paint.color = withAlpha(accent, a)
            c.drawPath(path, paint)

            // glowing orbs on the three peaks
            paint.style = Paint.Style.FILL
            val px = floatArrayOf(-0.52f, 0f, 0.52f)
            val py = floatArrayOf(-0.27f, -0.41f, -0.27f)
            for (i in 0 until 3) {
                paint.color = withAlpha(accent, (90f * cp * breathe).toInt())
                c.drawCircle(ox + px[i] * s, oy + py[i] * s, s * 0.14f, paint)
                paint.color = withAlpha(core, a)
                c.drawCircle(ox + px[i] * s, oy + py[i] * s, s * 0.065f, paint)
            }
        }
    }
}

/** Static (but gently animated) logo used in the menu and about screens. */
internal class LogoView(context: Context, private val accent: Int) : View(context) {
    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return
        val r = min(w, h) * 0.34f
        LogoArt.draw(canvas, w / 2f, h / 2f, r, accent, SystemClock.uptimeMillis() / 1000f, 1f)
        postInvalidateOnAnimation()
    }
}

// ------------------------------------------------------------------------------ partner marks

internal enum class PartnerMark { TUM, CLAUDE, GITHUB }

/** Small reusable marks for the menu, about page and opening sequence. */
internal class PartnerMarkView(context: Context, private val mark: PartnerMark) : View(context) {
    private val tum: Bitmap? = if (mark == PartnerMark.TUM) try {
        context.assets.open("tum_white.png").use { android.graphics.BitmapFactory.decodeStream(it) }
    } catch (_: Exception) { null } else null

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return
        val radius = min(w, h) * 0.43f
        PartnerMarks.draw(canvas, mark, w / 2f, h / 2f, radius, tum)
    }
}

internal object PartnerMarks {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val path = Path()
    private val claudeColor = 0xFFF1846E.toInt()

    fun draw(canvas: Canvas, mark: PartnerMark, cx: Float, cy: Float, radius: Float, tum: Bitmap? = null) {
        when (mark) {
            PartnerMark.TUM -> drawTum(canvas, tum, cx, cy, radius)
            PartnerMark.CLAUDE -> drawClaude(canvas, cx, cy, radius)
            PartnerMark.GITHUB -> drawGithub(canvas, cx, cy, radius)
        }
    }

    private fun drawTum(canvas: Canvas, bitmap: Bitmap?, cx: Float, cy: Float, radius: Float) {
        if (bitmap == null) return
        val scale = min(radius * 3.2f / bitmap.width, radius * 1.42f / bitmap.height)
        val w = bitmap.width * scale
        val h = bitmap.height * scale
        val dst = RectF(cx - w / 2f, cy - h / 2f, cx + w / 2f, cy + h / 2f)
        paint.style = Paint.Style.FILL
        paint.alpha = 255
        paint.color = Color.WHITE
        canvas.drawBitmap(bitmap, null, dst, paint)
    }

    /** Claude's warm radial burst, drawn as a clean vector-like mark. */
    private fun drawClaude(canvas: Canvas, cx: Float, cy: Float, r: Float) {
        paint.style = Paint.Style.FILL
        paint.color = claudeColor
        for (i in 0 until 12) {
            val a = (-90f + i * 30f) * PIF / 180f
            val ux = cos(a)
            val uy = sin(a)
            val px = -uy
            val py = ux
            val inner = r * 0.19f
            val outer = r * if (i % 2 == 0) 0.98f else 0.78f
            val half = r * if (i % 2 == 0) 0.095f else 0.082f
            path.reset()
            path.moveTo(cx + ux * inner + px * half, cy + uy * inner + py * half)
            path.quadTo(cx + ux * (outer * 0.72f) + px * (half * 0.62f),
                cy + uy * (outer * 0.72f) + py * (half * 0.62f), cx + ux * outer, cy + uy * outer)
            path.quadTo(cx + ux * (outer * 0.72f) - px * (half * 0.62f),
                cy + uy * (outer * 0.72f) - py * (half * 0.62f), cx + ux * inner - px * half, cy + uy * inner - py * half)
            path.close()
            canvas.drawPath(path, paint)
        }
        canvas.drawCircle(cx, cy, r * 0.15f, paint)
    }

    /** Simplified Octocat silhouette that remains legible at small menu sizes. */
    private fun drawGithub(canvas: Canvas, cx: Float, cy: Float, r: Float) {
        paint.style = Paint.Style.FILL
        paint.color = Color.WHITE
        path.reset()
        path.moveTo(cx - r * 0.49f, cy - r * 0.02f)
        path.lineTo(cx - r * 0.60f, cy - r * 0.60f)
        path.lineTo(cx - r * 0.18f, cy - r * 0.39f)
        path.quadTo(cx, cy - r * 0.49f, cx + r * 0.18f, cy - r * 0.39f)
        path.lineTo(cx + r * 0.60f, cy - r * 0.60f)
        path.lineTo(cx + r * 0.49f, cy - r * 0.02f)
        path.quadTo(cx + r * 0.62f, cy + r * 0.48f, cx + r * 0.22f, cy + r * 0.62f)
        path.lineTo(cx + r * 0.17f, cy + r * 0.34f)
        path.quadTo(cx, cy + r * 0.40f, cx - r * 0.17f, cy + r * 0.34f)
        path.lineTo(cx - r * 0.22f, cy + r * 0.62f)
        path.quadTo(cx - r * 0.62f, cy + r * 0.48f, cx - r * 0.49f, cy - r * 0.02f)
        path.close()
        canvas.drawPath(path, paint)
        // Face cut-outs use a near-black tone for good contrast on both dark screens.
        paint.color = 0xFF080C0D.toInt()
        canvas.drawOval(cx - r * 0.24f, cy - r * 0.16f, cx - r * 0.12f, cy - r * 0.02f, paint)
        canvas.drawOval(cx + r * 0.12f, cy - r * 0.16f, cx + r * 0.24f, cy - r * 0.02f, paint)
    }
}

// ------------------------------------------------------------------------------ intro

/**
 * Intro animation shown when the app opens: logo builds up, then the game name,
 * then "developed by" credit. Tap anywhere to skip. Calls [onDone] exactly once.
 */
internal class SplashView(context: Context) : View(context) {
    var onDone: () -> Unit = {}

    private val start = SystemClock.uptimeMillis()
    private val accent = accentOf(Prefs.classicTheme)
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val tp = Paint(Paint.ANTI_ALIAS_FLAG)
    private val tumBitmap: Bitmap? = try {
        context.assets.open("tum_white.png").use { android.graphics.BitmapFactory.decodeStream(it) }
    } catch (_: Exception) { null }
    private var done = false

    init {
        isClickable = true
        setOnClickListener { finish() }
        Sfx.play(Sfx.Id.INTRO)
    }

    fun finish() {
        if (done) return
        done = true
        Sfx.stop(Sfx.Id.INTRO)
        onDone()
    }

    private fun text(
        c: Canvas, s: String, x: Float, y: Float, size: Float, color: Int, alpha: Float,
        spacing: Float, maxW: Float, bold: Boolean, glow: Boolean
    ) {
        if (alpha <= 0f) return
        tp.style = Paint.Style.FILL
        tp.shader = null
        tp.textAlign = Paint.Align.CENTER
        tp.typeface = Typeface.create(if (bold) "sans-serif-black" else "sans-serif-medium", Typeface.BOLD)
        tp.letterSpacing = spacing
        tp.textSize = size
        val wd = tp.measureText(s)
        if (wd > maxW) tp.textSize = size * maxW / wd
        tp.color = withAlpha(color, (255f * alpha).toInt())
        if (glow) tp.setShadowLayer(size * 0.35f, 0f, 0f, withAlpha(accent, (230f * alpha).toInt()))
        else tp.clearShadowLayer()
        c.drawText(s, x, y, tp)
        tp.clearShadowLayer()
    }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return
        val now = SystemClock.uptimeMillis()
        val ms = (now - start).toFloat()
        val t = now / 1000f

        val r = min(w * 0.27f, h * 0.17f)
        val cx = w / 2f
        val cy = h * 0.34f

        // logo
        LogoArt.draw(canvas, cx, cy, r, accent, t, Ease.clamp01(ms / 1600f))

        // shock ring when the logo locks in
        val rp = (ms - 1500f) / 700f
        if (rp in 0f..1f) {
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = r * 0.06f * (1f - rp) + 1f
            paint.color = withAlpha(accent, (200f * (1f - rp)).toInt())
            canvas.drawCircle(cx, cy, r * (1f + 1.4f * Ease.outCubic(rp)), paint)
        }

        // game title
        val ta = Ease.clamp01((ms - 1400f) / 700f)
        val tsp = lerp(0.70f, 0.14f, Ease.outCubic((ms - 1400f) / 1200f))
        val ty = cy + r * 1.75f + (1f - ta) * r * 0.2f
        text(canvas, "THE SOVEREIGN", cx, ty, w * 0.085f, Color.WHITE, ta, tsp, w * 0.88f, true, true)

        // tagline
        val ga = Ease.clamp01((ms - 1900f) / 600f)
        text(canvas, "กระดานหมากรุก 2.5D  •  สองพลัง หนึ่งกระดาน", cx, ty + w * 0.075f,
            w * 0.036f, 0xFFB9C4C7.toInt(), ga, 0.02f, w * 0.88f, false, false)

        // divider that grows from the centre
        val dpx = Ease.outCubic((ms - 2200f) / 600f)
        val dy = h * 0.74f
        if (dpx > 0f) {
            val half = w * 0.30f * dpx
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = max(1f, w * 0.004f)
            paint.strokeCap = Paint.Cap.ROUND
            paint.shader = LinearGradient(
                cx - half, dy, cx + half, dy,
                intArrayOf(withAlpha(accent, 0), accent, withAlpha(accent, 0)), null, Shader.TileMode.CLAMP
            )
            canvas.drawLine(cx - half, dy, cx + half, dy, paint)
            paint.shader = null
        }

        // credit + three partner marks fade in one by one (total intro ≈ 5 seconds)
        val ca = Ease.clamp01((ms - 2450f) / 450f)
        text(canvas, "พัฒนาโดย", cx, dy + w * 0.085f, w * 0.036f, 0xFF8E999B.toInt(), ca, 0.12f, w * 0.8f, false, false)
        val rowY = h * 0.845f
        val markRadius = min(w * 0.055f, h * 0.030f)
        val gap = w * 0.19f
        val marks = arrayOf(PartnerMark.TUM, PartnerMark.CLAUDE, PartnerMark.GITHUB)
        for (i in marks.indices) {
            val alpha = Ease.clamp01((ms - (2850f + i * 330f)) / 480f)
            if (alpha > 0f) {
                val save = canvas.saveLayerAlpha(0f, 0f, w, h, (alpha * 255f).toInt())
                PartnerMarks.draw(canvas, marks[i], cx + (i - 1) * gap, rowY, markRadius, tumBitmap)
                canvas.restoreToCount(save)
            }
        }

        if (ms >= 5000f) {
            post { finish() }
        } else if (!done) {
            postInvalidateOnAnimation()
        }
    }
}
