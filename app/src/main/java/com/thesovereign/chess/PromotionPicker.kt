package com.thesovereign.chess

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Typeface
import android.os.SystemClock
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import kotlin.math.min

/** One selectable piece in the promotion window, drawn with the same code as the board pieces. */
internal class PiecePickView(
    context: Context,
    private val kind: Char,
    private val white: Boolean,
    private val accent: Int
) : View(context) {
    private val art = PieceArt()

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return
        val size = min(w, h) * 0.86f
        art.draw(
            canvas, kind, white, w / 2f, h / 2f + size * 0.30f, size,
            1f, 0f, 1f, 0f, SystemClock.uptimeMillis() / 1000f, accent
        )
        postInvalidateOnAnimation()
    }
}

/**
 * Full-screen dim layer with a neon window that asks which piece a pawn on the last rank becomes.
 * [white] = colour of the promoting pawn. [onPick] gets 'Q', 'R', 'B' or 'N' (called once).
 * The window has no cancel button: the player has to choose.
 */
internal fun Context.buildPromotionPicker(white: Boolean, onPick: (Char) -> Unit): View {
    val accent = accentOf(Prefs.classicTheme)
    val pieceAcc = pieceAccent(white)
    val layer = FrameLayout(this).apply {
        setBackgroundColor(0xB3020303.toInt())
        isClickable = true      // swallow touches so the board underneath is locked
    }

    val screenW = resources.displayMetrics.widthPixels
    val cardW = min(dp(380), screenW - dp(24))
    val pad = dp(16)
    val gapPx = dp(8)
    val cellW = (cardW - 2 * pad - 3 * gapPx) / 4

    val card = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.CENTER_HORIZONTAL
        setPadding(pad, dp(18), pad, dp(16))
        background = panel(0xFF1A2326.toInt(), 0xFF060909.toInt(), accent, 18, 1.5f)
    }

    card.addView(TextView(this).apply {
        text = "เบี้ยเดินถึงขอบฝั่งตรงข้าม!"
        textSize = 18f
        setTextColor(Color.WHITE)
        gravity = Gravity.CENTER
        typeface = Typeface.create("sans-serif-black", Typeface.BOLD)
        setShadowLayer(12f, 0f, 0f, accent)
    }, LinearLayout.LayoutParams(MATCH, WRAP))
    card.addView(TextView(this).apply {
        text = "เลือกตัวที่จะเปลี่ยนเป็น"
        textSize = 13f
        setTextColor(0xFFB9C4C7.toInt())
        gravity = Gravity.CENTER
        setPadding(0, dp(4), 0, dp(14))
    }, LinearLayout.LayoutParams(MATCH, WRAP))

    val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
    val kinds = charArrayOf('Q', 'R', 'B', 'N')
    val names = arrayOf("ควีน", "เรือ", "บิชอป", "ม้า")
    var picked = false
    for (i in kinds.indices) {
        val cell = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(2), dp(6), dp(2), dp(8))
            background = panel(0xFF20292B.toInt(), 0xFF0A0E0F.toInt(), withAlpha(accent, 150), 12)
            isClickable = true
            setOnClickListener {
                if (picked) return@setOnClickListener
                picked = true
                onPick(kinds[i])
            }
            pressFx()
        }
        cell.addView(PiecePickView(this, kinds[i], white, pieceAcc), LinearLayout.LayoutParams(cellW - dp(4), cellW - dp(4)))
        cell.addView(TextView(this).apply {
            text = names[i]
            textSize = 13f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
        }, LinearLayout.LayoutParams(WRAP, WRAP))
        row.addView(cell, LinearLayout.LayoutParams(cellW, WRAP).apply {
            if (i > 0) leftMargin = gapPx
        })
    }
    card.addView(row, LinearLayout.LayoutParams(MATCH, WRAP))
    layer.addView(card, FrameLayout.LayoutParams(cardW, WRAP, Gravity.CENTER))

    // entrance: dim fades in, window pops
    layer.alpha = 0f
    layer.animate().alpha(1f).setDuration(200).start()
    card.scaleX = 0.85f
    card.scaleY = 0.85f
    card.animate().scaleX(1f).scaleY(1f).setDuration(300)
        .setInterpolator(android.view.animation.OvershootInterpolator(1.3f)).start()
    return layer
}
