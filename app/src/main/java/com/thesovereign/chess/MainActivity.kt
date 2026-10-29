package com.thesovereign.chess

import android.app.Activity
import android.os.Bundle
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView

class MainActivity : Activity() {
    private lateinit var board: ChessBoardView
    private lateinit var status: TextView
    private lateinit var title: TextView
    private lateinit var themeButton: Button
    private val buttons = ArrayList<Button>()
    private var redTheme = false

    private fun accent(): Int = if (redTheme) 0xFFFF3340.toInt() else 0xFFA8F01C.toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Color.rgb(3, 5, 6)
        window.navigationBarColor = Color.rgb(3, 5, 6)
        window.decorView.systemUiVisibility = 0

        val page = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(10), dp(12), dp(8))
            background = gradient(0xFF0D1314.toInt(), 0xFF020303.toInt(), 0xFF0A0E0F.toInt(), 0)
        }

        val brand = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(4), dp(4), dp(4), dp(5))
        }
        title = TextView(this).apply {
            text = "THE SOVEREIGN"
            textSize = 25f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            letterSpacing = 0.14f
            typeface = Typeface.create("sans-serif-black", Typeface.BOLD)
        }
        val subtitle = TextView(this).apply {
            text = "กระดานหมากรุก 2.5D  •  สองพลัง หนึ่งกระดาน"
            textSize = 11f
            setTextColor(0xFFB9C2C4.toInt())
            gravity = Gravity.CENTER
            setPadding(0, dp(3), 0, dp(6))
        }
        brand.addView(title)
        brand.addView(subtitle)

        status = TextView(this).apply {
            text = "♙  ฝ่ายขาวถึงตาเดิน"
            textSize = 14f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            setPadding(dp(10), dp(8), dp(10), dp(8))
        }

        board = ChessBoardView(this) { msg ->
            status.text = if (msg.contains("ขาว")) "♙  $msg" else "♟  $msg"
        }
        board.setBackgroundColor(Color.TRANSPARENT)

        val controlsTop = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        val controlsBottom = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }

        fun button(label: String, action: () -> Unit) = Button(this).apply {
            text = label
            isAllCaps = false
            textSize = 12f
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            setTextColor(Color.WHITE)
            setPadding(dp(2), 0, dp(2), 0)
            setOnClickListener { action() }
        }

        fun addButton(row: LinearLayout, label: String, action: () -> Unit): Button {
            val b = button(label, action)
            buttons.add(b)
            row.addView(b, LinearLayout.LayoutParams(0, dp(43), 1f).apply {
                setMargins(dp(3), dp(3), dp(3), dp(3))
            })
            return b
        }

        themeButton = addButton(controlsTop, "ธีม NVIDIA 🟢") {
            redTheme = !redTheme
            board.setRedTheme(redTheme)
            applyTheme()
        }
        addButton(controlsTop, "หมุนกระดาน 180°") { board.rotateBoard() }
        addButton(controlsBottom, "มุมมอง 2.5D / บน") { board.setTopView() }
        addButton(controlsBottom, "เริ่มเกมใหม่") {
            board.newGame()
            status.text = "♙  ฝ่ายขาวถึงตาเดิน"
        }

        val footer = TextView(this).apply {
            text = "NVIDIA GREEN  /  AMD RED   •   รุ่นทดลอง"
            textSize = 9f
            setTextColor(0xFF8E999B.toInt())
            gravity = Gravity.CENTER
            setPadding(0, dp(3), 0, 0)
            letterSpacing = 0.08f
        }

        page.addView(brand)
        page.addView(status, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = dp(4) })
        page.addView(board, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f
        ))
        page.addView(controlsTop)
        page.addView(controlsBottom)
        page.addView(footer)
        setContentView(page)
        applyTheme()
    }

    /** Re-tints the chrome (title glow, status bar, buttons) for the current theme. */
    private fun applyTheme() {
        val a = accent()
        title.setShadowLayer(10f, 0f, 0f, a)
        status.background = gradient(0xFF182022.toInt(), 0xFF080C0D.toInt(), a, 12)
        for (b in buttons) b.background = gradient(0xFF20292B.toInt(), 0xFF0A0E0F.toInt(), a, 10)
        themeButton.text = if (redTheme) "ธีม AMD 🔴" else "ธีม NVIDIA 🟢"
    }

    private fun gradient(top: Int, bottom: Int, stroke: Int, radiusDp: Int): GradientDrawable =
        GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(top, bottom)).apply {
            cornerRadius = dp(radiusDp).toFloat()
            setStroke(dp(1), stroke)
        }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
}
