package com.thesovereign.chess

import android.app.Activity
import android.app.AlertDialog
import android.os.Bundle
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

class MainActivity : Activity() {
    private lateinit var root: LinearLayout
    private var redTheme = true
    private var board: ChessBoardView? = null
    private var status: TextView? = null

    private val bg = Color.rgb(9, 10, 13)
    private val panel = Color.rgb(22, 23, 29)
    private val red = Color.rgb(237, 28, 36)
    private val muted = Color.rgb(185, 188, 197)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = bg
        window.navigationBarColor = bg
        window.decorView.systemUiVisibility = 0
        showHome()
    }

    private fun showHome() {
        board = null
        root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(22), dp(14), dp(22), dp(12))
            setBackgroundColor(bg)
        }

        val scroll = ScrollView(this).apply { isFillViewport = true }
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
        }
        val logo = ImageView(this).apply {
            setImageResource(R.drawable.the_sovereign_logo)
            scaleType = ImageView.ScaleType.FIT_CENTER
            contentDescription = "ตราสัญลักษณ์ The Sovereign"
        }
        content.addView(logo, LinearLayout.LayoutParams(-1, dp(255)))
        content.addView(label("THE SOVEREIGN", 27f, Color.WHITE, true).apply {
            letterSpacing = 0.14f
        })
        content.addView(label("เกมหมากรุกสากล • เบต้า 1.2", 13f, muted).apply {
            setPadding(0, dp(5), 0, dp(10))
        })
        // Preserve the original dual NVIDIA-green / AMD-red identity.
        val brandLine = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, dp(20))
        }
        brandLine.addView(label("NVIDIA", 12f, Color.rgb(118, 185, 0), true),
            LinearLayout.LayoutParams(-2, -2).apply { marginEnd = dp(14) })
        brandLine.addView(label("•", 12f, muted, true))
        brandLine.addView(label("AMD", 12f, Color.rgb(237, 28, 36), true),
            LinearLayout.LayoutParams(-2, -2).apply { marginStart = dp(14) })
        content.addView(brandLine)

        val play = actionButton("เริ่มเล่น", true) { showGame() }
        content.addView(play, matchWidth(dp(54)).apply { bottomMargin = dp(10) })
        content.addView(actionButton("ตั้งค่า", false) { showSettings() },
            matchWidth(dp(50)).apply { bottomMargin = dp(10) })
        content.addView(actionButton("วิธีเล่น", false) { showHowToPlay() },
            matchWidth(dp(50)).apply { bottomMargin = dp(10) })
        content.addView(actionButton("เกี่ยวกับผู้พัฒนา", false) { showAbout() },
            matchWidth(dp(50)).apply { bottomMargin = dp(16) })
        content.addView(label("เวอร์ชัน 1.2 Beta", 12f, red, true))
        content.addView(label("พัฒนาโดย Tum", 11f, muted).apply {
            setPadding(0, dp(4), 0, dp(12))
        })
        scroll.addView(content)
        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        setContentView(root)
    }

    private fun showGame() {
        root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(10), dp(12), dp(10))
            setBackgroundColor(bg)
        }
        val topBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        topBar.addView(actionButton("‹ กลับ", false) { showHome() },
            LinearLayout.LayoutParams(dp(94), dp(42)))
        topBar.addView(label("THE SOVEREIGN", 19f, Color.WHITE, true).apply {
            gravity = Gravity.CENTER
            letterSpacing = 0.08f
        }, LinearLayout.LayoutParams(0, -2, 1f))
        topBar.addView(View(this), LinearLayout.LayoutParams(dp(40), dp(1)))
        root.addView(topBar)
        root.addView(label("เบต้า 1.2 • เล่นสองคนบนเครื่องเดียว", 10f, muted).apply {
            setPadding(0, dp(4), 0, dp(8))
        })
        status = label("ฝ่ายขาวถึงตาเดิน", 15f, Color.WHITE, true).apply {
            gravity = Gravity.CENTER
            setPadding(0, dp(8), 0, dp(8))
        }
        root.addView(status)
        board = ChessBoardView(this) { msg -> status?.text = msg }.also {
            it.setRedTheme(redTheme)
        }
        root.addView(board, LinearLayout.LayoutParams(-1, 0, 1f))

        val controls = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        controls.addView(actionButton("NVIDIA / AMD", false) {
            redTheme = !redTheme
            board?.setRedTheme(redTheme)
        }, equalButton())
        controls.addView(actionButton("หมุนกระดาน", false) { board?.rotateBoard() }, equalButton())
        controls.addView(actionButton("มุมมองบน", false) { board?.setTopView() }, equalButton())
        controls.addView(actionButton("เกมใหม่", true) {
            board?.newGame()
            status?.text = "ฝ่ายขาวถึงตาเดิน"
        }, equalButton())
        root.addView(controls)
        root.addView(label("พัฒนาโดย Tum", 10f, muted).apply {
            gravity = Gravity.CENTER
            setPadding(0, dp(7), 0, 0)
        })
        setContentView(root)
    }

    private fun showSettings() {
        val options = arrayOf("AMD — ธีมสีดำ–แดง", "NVIDIA — ธีมสีเขียว")
        AlertDialog.Builder(this)
            .setTitle("ตั้งค่าเกม")
            .setItems(options) { _, which ->
                redTheme = which == 0
                board?.setRedTheme(redTheme)
                AlertDialog.Builder(this)
                    .setMessage(if (redTheme) "เลือกธีม AMD สีดำ–แดงแล้ว" else "เลือกธีม NVIDIA สีเขียวแล้ว")
                    .setPositiveButton("ตกลง", null)
                    .show()
            }
            .setNegativeButton("ปิด", null)
            .show()
    }

    private fun showHowToPlay() {
        AlertDialog.Builder(this)
            .setTitle("วิธีเล่นเบื้องต้น")
            .setMessage("• แตะตัวหมากที่ต้องการเดิน\n• แตะช่องปลายทางเพื่อย้ายตัวหมาก\n• ผู้เล่นสลับกันเดิน ฝ่ายขาวเริ่มก่อน\n• ใช้ปุ่มหมุนกระดานเพื่อสลับมุมมอง\n\nหมายเหตุ: รุ่นเบต้านี้ยังอยู่ระหว่างพัฒนากติกาหมากรุกให้ครบถ้วน")
            .setPositiveButton("เข้าใจแล้ว", null)
            .show()
    }

    private fun showAbout() {
        AlertDialog.Builder(this)
            .setTitle("เกี่ยวกับ The Sovereign")
            .setMessage("The Sovereign\nเกมหมากรุกสากลสำหรับผู้เล่นสองคนบนอุปกรณ์เดียว\nเอกลักษณ์สี NVIDIA เขียว / AMD แดง\n\nเวอร์ชัน 1.2 Beta\nผู้พัฒนา: Tum\n\nขณะนี้อยู่ระหว่างปรับปรุงกราฟิก หน้าจอ และระบบเมนู")
            .setPositiveButton("ปิด", null)
            .show()
    }

    private fun label(textValue: String, size: Float, color: Int, bold: Boolean = false) =
        TextView(this).apply {
            text = textValue
            textSize = size
            setTextColor(color)
            gravity = Gravity.CENTER
            if (bold) setTypeface(typeface, Typeface.BOLD)
        }

    private fun actionButton(textValue: String, primary: Boolean, action: () -> Unit) =
        Button(this).apply {
            text = textValue
            textSize = 13f
            isAllCaps = false
            setTextColor(if (primary) Color.WHITE else Color.rgb(240, 240, 243))
            background = rounded(if (primary) red else panel, dp(12), if (primary) red else Color.rgb(65, 66, 75))
            stateListAnimator = null
            setOnClickListener { action() }
        }

    private fun rounded(color: Int, radius: Int, stroke: Int) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = radius.toFloat()
        setStroke(dp(1), stroke)
    }

    private fun matchWidth(height: Int) = LinearLayout.LayoutParams(-1, height)
    private fun equalButton() = LinearLayout.LayoutParams(0, dp(48), 1f).apply {
        marginStart = dp(2); marginEnd = dp(2)
    }
    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
}
