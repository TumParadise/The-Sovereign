package com.thesovereign.chess

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import kotlin.math.min

private const val BS_MUTED = 0xFF8E999B.toInt()

private class SetupLevel(val name: String, val desc: String, val bars: Int)

private fun Context.setupText(
    text: String, sizeSp: Float, color: Int, bold: Boolean = false, gravity: Int = Gravity.START
): TextView = TextView(this).apply {
    this.text = text
    textSize = sizeSp
    setTextColor(color)
    this.gravity = gravity
    typeface = Typeface.create(if (bold) "sans-serif-medium" else "sans-serif", if (bold) Typeface.BOLD else Typeface.NORMAL)
}

/**
 * "Play against the bot" window in the same neon style as the Game Over window.
 * [initialLevel] 0 = easy, 1 = medium, 2 = hard. [initialSide] 0 = white, 1 = black, 2 = random.
 * [onStart] gets the chosen level and side; [onCancel] closes the window.
 */
internal fun Context.buildBotSetup(
    initialLevel: Int,
    initialSide: Int,
    onStart: (level: Int, side: Int) -> Unit,
    onCancel: () -> Unit
): View {
    val accent = accentOf(Prefs.classicTheme)
    var level = initialLevel.coerceIn(0, 2)
    var side = initialSide.coerceIn(0, 2)

    val layer = FrameLayout(this).apply {
        setBackgroundColor(0xCC020303.toInt())
        isClickable = true      // swallow touches so the menu underneath is locked
    }
    val scroll = ScrollView(this).apply {
        isFillViewport = true
        isVerticalScrollBarEnabled = false
    }
    val holder = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.CENTER
        setPadding(dp(12), dp(16), dp(12), dp(16))
    }
    val cardW = min(dp(360), resources.displayMetrics.widthPixels - dp(24))
    val card = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(20), dp(20), dp(20), dp(18))
        background = panel(0xFF1A2326.toInt(), 0xFF060909.toInt(), accent, 18, 1.5f)
    }

    card.addView(setupText("เล่นกับบอท (AI)", 24f, Color.WHITE, true, Gravity.CENTER).apply {
        letterSpacing = 0.06f
        typeface = Typeface.create("sans-serif-black", Typeface.BOLD)
        setShadowLayer(14f, 0f, 0f, accent)
    }, LinearLayout.LayoutParams(MATCH, WRAP))
    card.addView(View(this).apply { setBackgroundColor(withAlpha(accent, 90)) },
        LinearLayout.LayoutParams(MATCH, 1).apply { topMargin = dp(12); bottomMargin = dp(12) })

    // ---- difficulty
    card.addView(setupText("ระดับบอท", 11f, accent, true).apply { letterSpacing = 0.1f },
        LinearLayout.LayoutParams(MATCH, WRAP))

    val levels = listOf(
        SetupLevel("ง่าย", "เดินสุ่ม ชอบกินหมากเมื่อมีโอกาส", 1),
        SetupLevel("กลาง", "คิดล่วงหน้า 2 ตา เล่นสู้ได้พอดี", 2),
        SetupLevel("ยาก", "คิดล่วงหน้า 3–4 ตา ใช้เวลาคิดนานกว่า", 3)
    )
    val rows = ArrayList<LinearLayout>()
    val barSets = ArrayList<List<View>>()

    fun styleLevels() {
        rows.forEachIndexed { i, row ->
            val on = i == level
            row.background = if (on) {
                panel(withAlpha(accent, 60), withAlpha(accent, 25), accent, 12, 1.5f)
            } else {
                panel(0xFF20292B.toInt(), 0xFF0A0E0F.toInt(), withAlpha(accent, 70), 12)
            }
            barSets[i].forEachIndexed { b, v ->
                val filled = b < levels[i].bars
                v.background = GradientDrawable().apply {
                    cornerRadius = dpf(2f)
                    setColor(if (filled) (if (on) accent else 0xFF7A878B.toInt()) else 0xFF2A3134.toInt())
                }
            }
        }
    }

    levels.forEachIndexed { i, lv ->
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(16), dp(10), dp(16), dp(10))
            minimumHeight = dp(64)
            val texts = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                addView(setupText(lv.name, 17f, Color.WHITE, true))
                addView(setupText(lv.desc, 12f, BS_MUTED).apply { setPadding(0, dp(2), 0, 0) })
            }
            addView(texts, LinearLayout.LayoutParams(0, WRAP, 1f).apply { rightMargin = dp(10) })
            val bars = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.BOTTOM
            }
            val vs = ArrayList<View>()
            for (b in 0..2) {
                val v = View(context)
                vs.add(v)
                bars.addView(v, LinearLayout.LayoutParams(dp(6), dp(10 + b * 5)).apply { leftMargin = dp(3) })
            }
            barSets.add(vs)
            addView(bars, LinearLayout.LayoutParams(WRAP, WRAP))
            setOnClickListener {
                level = i
                styleLevels()
            }
            pressFx()
        }
        rows.add(row)
        card.addView(row, LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = dp(8) })
    }

    // ---- side
    card.addView(setupText("ฝั่งที่เล่น", 11f, accent, true).apply { letterSpacing = 0.1f },
        LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = dp(16) })

    val chips = ArrayList<TextView>()
    fun styleSides() {
        chips.forEachIndexed { i, tv ->
            val on = i == side
            tv.setTextColor(if (on) 0xFF0A0E0F.toInt() else Color.WHITE)
            tv.background = if (on) {
                panel(accent, lerpColor(accent, Color.BLACK, 0.4f), lerpColor(accent, Color.WHITE, 0.5f), 10)
            } else {
                panel(0xFF20292B.toInt(), 0xFF0A0E0F.toInt(), withAlpha(accent, 90), 10)
            }
        }
    }
    val sideRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
    listOf("ขาว", "ดำ", "สุ่ม").forEachIndexed { i, name ->
        val chip = TextView(this).apply {
            text = name
            textSize = 15f
            gravity = Gravity.CENTER
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            setOnClickListener {
                side = i
                styleSides()
            }
            pressFx()
        }
        chips.add(chip)
        sideRow.addView(chip, LinearLayout.LayoutParams(0, dp(46), 1f).apply {
            leftMargin = dp(3); rightMargin = dp(3)
        })
    }
    card.addView(sideRow, LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = dp(8) })

    // ---- buttons
    card.addView(neonButton("เริ่มเกม", accent, true) { onStart(level, side) },
        LinearLayout.LayoutParams(MATCH, dp(52)).apply { topMargin = dp(18) })
    card.addView(neonButton("ยกเลิก", accent, false) { onCancel() },
        LinearLayout.LayoutParams(MATCH, dp(48)).apply { topMargin = dp(8) })

    styleLevels()
    styleSides()

    holder.addView(card, LinearLayout.LayoutParams(cardW, WRAP))
    scroll.addView(holder, FrameLayout.LayoutParams(MATCH, WRAP))
    layer.addView(scroll, FrameLayout.LayoutParams(MATCH, MATCH))

    // entrance: dim fades in, card pops
    layer.alpha = 0f
    card.scaleX = 0.92f
    card.scaleY = 0.92f
    layer.animate().alpha(1f).setDuration(200).start()
    card.animate().scaleX(1f).scaleY(1f).setDuration(260).start()
    return layer
}
