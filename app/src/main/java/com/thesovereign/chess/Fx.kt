package com.thesovereign.chess

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin

internal const val PIF = 3.1415927f

internal data class Pt(val x: Float, val y: Float)

internal fun lerp(a: Float, b: Float, t: Float): Float = a + (b - a) * t

internal fun lerpPt(a: Pt, b: Pt, t: Float): Pt = Pt(lerp(a.x, b.x, t), lerp(a.y, b.y, t))

internal fun lerpColor(a: Int, b: Int, t: Float): Int {
    val k = Ease.clamp01(t)
    return Color.argb(
        (Color.alpha(a) + (Color.alpha(b) - Color.alpha(a)) * k).toInt(),
        (Color.red(a) + (Color.red(b) - Color.red(a)) * k).toInt(),
        (Color.green(a) + (Color.green(b) - Color.green(a)) * k).toInt(),
        (Color.blue(a) + (Color.blue(b) - Color.blue(a)) * k).toInt()
    )
}

/** Replace the alpha channel of [color] with [a] (0..255). */
internal fun withAlpha(color: Int, a: Int): Int =
    (color and 0x00FFFFFF) or (a.coerceIn(0, 255) shl 24)

internal object Ease {
    fun clamp01(t: Float): Float = if (t < 0f) 0f else if (t > 1f) 1f else t

    fun inOutCubic(t: Float): Float {
        val x = clamp01(t)
        return if (x < 0.5f) 4f * x * x * x else 1f - (-2f * x + 2f).pow(3) / 2f
    }

    fun outCubic(t: Float): Float {
        val x = 1f - clamp01(t)
        return 1f - x * x * x
    }

    fun outBack(t: Float): Float {
        val c1 = 1.70158f
        val c3 = c1 + 1f
        val x = clamp01(t) - 1f
        return 1f + c3 * x * x * x + c1 * x * x
    }

    fun outBounce(t: Float): Float {
        val n1 = 7.5625f
        val d1 = 2.75f
        var x = clamp01(t)
        return if (x < 1f / d1) {
            n1 * x * x
        } else if (x < 2f / d1) {
            x -= 1.5f / d1
            n1 * x * x + 0.75f
        } else if (x < 2.5f / d1) {
            x -= 2.25f / d1
            n1 * x * x + 0.9375f
        } else {
            x -= 2.625f / d1
            n1 * x * x + 0.984375f
        }
    }
}

internal class Particle {
    var x = 0f
    var y = 0f
    var vx = 0f
    var vy = 0f
    var life = 1f
    var age = 0f
    var size = 3f
    var color = 0
    var gravity = 0f
    var shard = false
    var square = false
    var rot = 0f
    var vr = 0f
}

/** Expanding glow ring that sits on a tile (an ellipse in screen space). */
internal class Ring(
    val x: Float, val y: Float, val rx: Float, val ry: Float,
    val start: Long, val dur: Long, val color: Int, val grow: Float
)

/** Small CPU particle system: neon sparks and metal shards. */
internal class ParticleSystem {
    private val items = ArrayList<Particle>()
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rnd = java.util.Random()

    fun rand(): Float = rnd.nextFloat()

    fun clear() = items.clear()

    fun emit(
        x: Float, y: Float, vx: Float, vy: Float, life: Float, size: Float, color: Int,
        gravity: Float = 0f, shard: Boolean = false, square: Boolean = false
    ) {
        if (items.size > 520) return
        val p = Particle()
        p.x = x; p.y = y; p.vx = vx; p.vy = vy
        p.life = life; p.size = size; p.color = color
        p.gravity = gravity; p.shard = shard; p.square = square
        p.rot = rnd.nextFloat() * 360f
        p.vr = (rnd.nextFloat() - 0.5f) * 900f
        items.add(p)
    }

    fun burst(
        x: Float, y: Float, count: Int, speedMin: Float, speedMax: Float, life: Float,
        size: Float, colors: IntArray, gravity: Float, shard: Boolean
    ) {
        for (i in 0 until count) {
            val ang = rnd.nextFloat() * 2f * PIF
            val sp = speedMin + (speedMax - speedMin) * rnd.nextFloat()
            val col = colors[rnd.nextInt(colors.size)]
            emit(
                x, y, cos(ang) * sp, sin(ang) * sp,
                life * (0.6f + 0.6f * rnd.nextFloat()),
                size * (0.6f + 0.8f * rnd.nextFloat()), col, gravity, shard
            )
        }
    }

    fun update(dt: Float) {
        var i = items.size - 1
        while (i >= 0) {
            val p = items[i]
            p.age += dt
            if (p.age >= p.life) {
                items.removeAt(i)
            } else {
                val drag = (1f - 2.2f * dt).coerceAtLeast(0f)
                p.vx *= drag
                p.vy *= drag
                p.vy += p.gravity * dt
                p.x += p.vx * dt
                p.y += p.vy * dt
                p.rot += p.vr * dt
            }
            i--
        }
    }

    fun draw(canvas: Canvas) {
        paint.style = Paint.Style.FILL
        paint.shader = null
        for (p in items) {
            val k = 1f - p.age / p.life
            val a = (Color.alpha(p.color) * k).toInt()
            if (p.square) {
                canvas.save()
                canvas.translate(p.x, p.y)
                canvas.rotate(p.rot)
                paint.color = withAlpha(p.color, a)
                val q = p.size * (0.5f + 0.5f * k)
                canvas.drawRect(-q, -q, q, q, paint)
                canvas.restore()
            } else if (p.shard) {
                canvas.save()
                canvas.translate(p.x, p.y)
                canvas.rotate(p.rot)
                paint.color = withAlpha(p.color, a)
                canvas.drawRect(-p.size, -p.size * 0.32f, p.size, p.size * 0.32f, paint)
                canvas.restore()
            } else {
                paint.color = withAlpha(p.color, a / 4)
                canvas.drawCircle(p.x, p.y, p.size * 2.4f * k + 1f, paint)
                paint.color = withAlpha(p.color, a)
                canvas.drawCircle(p.x, p.y, p.size * k + 0.5f, paint)
            }
        }
    }
}
