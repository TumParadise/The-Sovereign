package com.thesovereign.chess

import android.app.Activity
import android.os.Bundle
import android.graphics.Color
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView

class MainActivity : Activity() {
    private lateinit var board: ChessBoardView
    private lateinit var status: TextView
    private var redTheme = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Color.rgb(15, 20, 25)
        window.navigationBarColor = Color.rgb(15, 20, 25)
        window.decorView.systemUiVisibility = 0

        val page = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(14), dp(12), dp(12))
            setBackgroundColor(Color.rgb(15, 20, 25))
        }
        val title = TextView(this).apply {
            text = "THE SOVEREIGN"
            textSize = 23f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            letterSpacing = 0.16f
        }
        val subtitle = TextView(this).apply {
            text = "เบต้า 1.1  •  เล่น 2 คนบนเครื่องเดียว"
            textSize = 11f
            setTextColor(Color.LTGRAY)
            gravity = Gravity.CENTER
            setPadding(0, dp(4), 0, dp(12))
        }
        status = TextView(this).apply {
            text = "ฝ่ายขาวถึงตาเดิน"
            textSize = 15f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            setPadding(0, dp(8), 0, dp(8))
        }
        board = ChessBoardView(this) { msg -> status.text = msg }
        val buttons = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        fun button(label: String, action: () -> Unit) = Button(this).apply {
            text = label
            isAllCaps = false
            setOnClickListener { action() }
        }
        buttons.addView(button("เปลี่ยนธีมสี") {
            redTheme = !redTheme
            board.setRedTheme(redTheme)
        }, LinearLayout.LayoutParams(0, dp(48), 1f))
        buttons.addView(button("หมุนกระดาน") { board.rotateBoard() },
            LinearLayout.LayoutParams(0, dp(48), 1f))
        buttons.addView(button("มุมมองด้านบน") { board.setTopView() },
            LinearLayout.LayoutParams(0, dp(48), 1f))
        buttons.addView(button("เริ่มเกมใหม่") {
            board.newGame()
            status.text = "ฝ่ายขาวถึงตาเดิน"
        }, LinearLayout.LayoutParams(0, dp(48), 1f))

        page.addView(title)
        page.addView(subtitle)
        page.addView(status)
        page.addView(board, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f
        ))
        page.addView(buttons)
        val signature = TextView(this).apply {
            text = "พัฒนาโดย Tum  •  The Sovereign"
            textSize = 10f
            setTextColor(0xFFB7B9BB.toInt())
            gravity = Gravity.CENTER
            setPadding(0, dp(5), 0, 0)
        }
        page.addView(signature)
        setContentView(page)
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
}
