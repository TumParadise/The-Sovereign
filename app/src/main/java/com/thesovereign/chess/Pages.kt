package com.thesovereign.chess

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView
import kotlin.math.min

private const val TEXT_DIM = 0xFFB9C4C7.toInt()
private const val TEXT_MUTED = 0xFF8E999B.toInt()

private fun Context.versionName(): String =
    try {
        packageManager.getPackageInfo(packageName, 0).versionName ?: "1.x"
    } catch (e: Exception) {
        "1.x"
    }

private fun Context.label(
    text: String, sizeSp: Float, color: Int, bold: Boolean = false, gravity: Int = Gravity.START
): TextView = TextView(this).apply {
    this.text = text
    textSize = sizeSp
    setTextColor(color)
    this.gravity = gravity
    typeface = Typeface.create(if (bold) "sans-serif-medium" else "sans-serif", if (bold) Typeface.BOLD else Typeface.NORMAL)
}

/** Section heading with a glowing accent bar, e.g. "ตั้งค่า" groups. */
private fun Context.sectionTitle(text: String, accent: Int): LinearLayout =
    LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(dp(4), dp(18), 0, dp(8))
        val bar = View(context).apply { background = panel(accent, lerpColor(accent, Color.BLACK, 0.4f), accent, 2, 0.5f) }
        addView(bar, LinearLayout.LayoutParams(dp(4), dp(18)).apply { rightMargin = dp(10) })
        addView(TextView(context).apply {
            this.text = text
            textSize = 14f
            letterSpacing = 0.08f
            setTextColor(accent)
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            setShadowLayer(8f, 0f, 0f, withAlpha(accent, 160))
        })
    }

private fun Context.card(accent: Int): LinearLayout =
    LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(16), dp(12), dp(16), dp(12))
        background = panel(0xFF182022.toInt(), 0xFF080C0D.toInt(), withAlpha(accent, 120), 14)
    }

private fun Context.divider(): View =
    View(this).apply { setBackgroundColor(0x22FFFFFF) }

private fun LinearLayout.addDivider(ctx: Context) {
    addView(ctx.divider(), LinearLayout.LayoutParams(MATCH, 1).apply {
        topMargin = ctx.dp(10); bottomMargin = ctx.dp(10)
    })
}

/** Top bar: back button + page title. */
private fun Context.header(title: String, accent: Int, onBack: () -> Unit): LinearLayout =
    LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(dp(12), dp(8), dp(12), dp(4))
        val back = Button(context).apply {
            text = "‹  กลับ"
            isAllCaps = false
            textSize = 14f
            stateListAnimator = null
            minWidth = 0
            minimumWidth = 0
            setPadding(dp(14), 0, dp(14), 0)
            setTextColor(Color.WHITE)
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            background = panel(0xFF20292B.toInt(), 0xFF0A0E0F.toInt(), accent, 12)
            setOnClickListener { onBack() }
            pressFx()
        }
        addView(back, LinearLayout.LayoutParams(WRAP, dp(40)))
        addView(TextView(context).apply {
            text = title
            textSize = 20f
            letterSpacing = 0.06f
            setTextColor(Color.WHITE)
            typeface = Typeface.create("sans-serif-black", Typeface.BOLD)
            setShadowLayer(10f, 0f, 0f, accent)
            gravity = Gravity.CENTER
        }, LinearLayout.LayoutParams(0, WRAP, 1f))
        // invisible spacer so the title stays centred
        addView(View(context), LinearLayout.LayoutParams(dp(70), 1))
    }

// ------------------------------------------------------------------------------ main menu

internal fun Context.buildMenu(onStart: () -> Unit, onSettings: () -> Unit, onAbout: () -> Unit): View {
    val accent = accentOf(Prefs.redTheme)
    val col = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.CENTER_HORIZONTAL
        setPadding(dp(28), dp(8), dp(28), dp(14))
    }

    col.addView(LogoView(this, accent), LinearLayout.LayoutParams(MATCH, 0, 1f))

    col.addView(TextView(this).apply {
        text = "THE SOVEREIGN"
        textSize = 28f
        setTextColor(Color.WHITE)
        gravity = Gravity.CENTER
        letterSpacing = 0.14f
        typeface = Typeface.create("sans-serif-black", Typeface.BOLD)
        setShadowLayer(14f, 0f, 0f, accent)
    }, LinearLayout.LayoutParams(MATCH, WRAP))
    col.addView(TextView(this).apply {
        text = "กระดานหมากรุก 2.5D  •  สองพลัง หนึ่งกระดาน"
        textSize = 12f
        setTextColor(TEXT_DIM)
        gravity = Gravity.CENTER
        setPadding(0, dp(4), 0, dp(22))
    }, LinearLayout.LayoutParams(MATCH, WRAP))

    val bw = min(dp(340), resources.displayMetrics.widthPixels - dp(56))
    fun add(b: Button) {
        col.addView(b, LinearLayout.LayoutParams(bw, dp(56)).apply {
            topMargin = dp(10)
            gravity = Gravity.CENTER_HORIZONTAL
        })
    }
    add(neonButton("▶   เริ่มเกม", accent, true, onStart))
    add(neonButton("ตั้งค่า", accent, false, onSettings))
    add(neonButton("เกี่ยวกับแอพ", accent, false, onAbout))

    col.addView(TextView(this).apply {
        text = "v${versionName()}   •   Tum & Claude"
        textSize = 10f
        setTextColor(TEXT_MUTED)
        gravity = Gravity.CENTER
        letterSpacing = 0.08f
        setPadding(0, dp(18), 0, 0)
    }, LinearLayout.LayoutParams(MATCH, WRAP))
    return col
}

// ------------------------------------------------------------------------------ settings

private fun Context.switchRow(
    accent: Int, title: String, sub: String, checked: Boolean, onChange: (Boolean) -> Unit
): LinearLayout = LinearLayout(this).apply {
    orientation = LinearLayout.HORIZONTAL
    gravity = Gravity.CENTER_VERTICAL
    val texts = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        addView(label(title, 15f, Color.WHITE, true))
        addView(label(sub, 11.5f, TEXT_MUTED).apply { setPadding(0, dp(2), 0, 0) })
    }
    addView(texts, LinearLayout.LayoutParams(0, WRAP, 1f).apply { rightMargin = dp(10) })
    val sw = Switch(context).apply {
        isChecked = checked
        val states = arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf())
        thumbTintList = ColorStateList(states, intArrayOf(accent, TEXT_MUTED))
        trackTintList = ColorStateList(states, intArrayOf(withAlpha(accent, 110), 0xFF2A3134.toInt()))
        setOnCheckedChangeListener { _, v -> onChange(v) }
    }
    addView(sw, LinearLayout.LayoutParams(WRAP, WRAP))
}

/** Two-option segmented selector. */
private fun Context.segmented(
    accent: Int, title: String, sub: String, options: List<String>, selected: Int, onPick: (Int) -> Unit
): LinearLayout = LinearLayout(this).apply {
    orientation = LinearLayout.VERTICAL
    addView(label(title, 15f, Color.WHITE, true))
    addView(label(sub, 11.5f, TEXT_MUTED).apply { setPadding(0, dp(2), 0, dp(10)) })
    val row = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
    options.forEachIndexed { i, name ->
        val on = i == selected
        val chip = TextView(context).apply {
            text = name
            textSize = 14f
            gravity = Gravity.CENTER
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            setTextColor(if (on) 0xFF0A0E0F.toInt() else Color.WHITE)
            background = if (on) {
                panel(accent, lerpColor(accent, Color.BLACK, 0.4f), lerpColor(accent, Color.WHITE, 0.5f), 10)
            } else {
                panel(0xFF20292B.toInt(), 0xFF0A0E0F.toInt(), withAlpha(accent, 90), 10)
            }
            setOnClickListener { onPick(i) }
            pressFx()
        }
        row.addView(chip, LinearLayout.LayoutParams(0, dp(42), 1f).apply {
            leftMargin = dp(3); rightMargin = dp(3)
        })
    }
    addView(row, LinearLayout.LayoutParams(MATCH, WRAP))
}

/**
 * Settings page. [onRefresh] is called with the current scroll position whenever a setting
 * changes that needs the page to be redrawn (e.g. the colour theme).
 */
internal fun Context.buildSettings(
    initialScrollY: Int, onBack: () -> Unit, onRefresh: (Int) -> Unit
): View {
    val accent = accentOf(Prefs.redTheme)
    val page = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
    page.addView(header("ตั้งค่า", accent, onBack), LinearLayout.LayoutParams(MATCH, WRAP))

    val scroll = ScrollView(this).apply { isVerticalScrollBarEnabled = false }
    val body = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(16), dp(4), dp(16), dp(24))
    }
    scroll.addView(body, android.widget.FrameLayout.LayoutParams(MATCH, WRAP))
    page.addView(scroll, LinearLayout.LayoutParams(MATCH, 0, 1f))
    val refresh = { onRefresh(scroll.scrollY) }

    // ---- theme & view
    body.addView(sectionTitle("ธีมและมุมมอง", accent))
    val c1 = card(accent)
    c1.addView(segmented(accent, "สีธีมนีออน", "เลือกโทนสีของทั้งเกม",
        listOf("เขียว 🟢", "แดง 🔴"), if (Prefs.redTheme) 1 else 0) { i ->
        Prefs.redTheme = (i == 1)
        refresh()
    })
    c1.addDivider(this)
    c1.addView(segmented(accent, "มุมมองกระดานตอนเริ่มเกม", "ปรับสลับได้ระหว่างเล่นด้วยปุ่มในเกม",
        listOf("มองจากด้านบน", "2.5D เอียง"), if (Prefs.perspective) 1 else 0) { i ->
        Prefs.perspective = (i == 1)
        refresh()
    })
    body.addView(c1, LinearLayout.LayoutParams(MATCH, WRAP))

    // ---- effects
    body.addView(sectionTitle("เอฟเฟกต์", accent))
    val c2 = card(accent)
    c2.addView(switchRow(accent, "แสดงช่องที่เดินได้", "จุดเรืองแสง และกรอบสีบอกช่องที่กินหมากได้", Prefs.hints) { Prefs.hints = it })
    c2.addDivider(this)
    c2.addView(switchRow(accent, "กล้องสั่น", "สั่นเบา ๆ ตอนลงจอดและตอนกินหมาก", Prefs.shake) { Prefs.shake = it })
    c2.addDivider(this)
    c2.addView(switchRow(accent, "ประกายและเศษอนุภาค", "ปิดเพื่อให้เครื่องช้าลื่นขึ้น", Prefs.particles) { Prefs.particles = it })
    body.addView(c2, LinearLayout.LayoutParams(MATCH, WRAP))

    // ---- general
    body.addView(sectionTitle("ทั่วไป", accent))
    val c3 = card(accent)
    c3.addView(switchRow(accent, "แสดงอินโทรตอนเปิดแอพ", "โลโก้และชื่อผู้พัฒนาตอนเริ่มแอพ (แตะข้ามได้)", Prefs.intro) { Prefs.intro = it })
    body.addView(c3, LinearLayout.LayoutParams(MATCH, WRAP))

    val reset = neonButton("คืนค่าเริ่มต้นทั้งหมด", accent, false) {
        Prefs.reset()
        refresh()
    }.apply { textSize = 14f }
    body.addView(reset, LinearLayout.LayoutParams(MATCH, dp(48)).apply { topMargin = dp(22) })

    scroll.post { scroll.scrollTo(0, initialScrollY) }
    return page
}

// ------------------------------------------------------------------------------ about

private fun Context.kv(key: String, value: String): LinearLayout = LinearLayout(this).apply {
    orientation = LinearLayout.HORIZONTAL
    setPadding(0, dp(3), 0, dp(3))
    addView(label(key, 13f, TEXT_MUTED), LinearLayout.LayoutParams(dp(92), WRAP))
    addView(label(value, 13f, Color.WHITE), LinearLayout.LayoutParams(0, WRAP, 1f))
}

internal fun Context.buildAbout(onBack: () -> Unit): View {
    val accent = accentOf(Prefs.redTheme)
    val page = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
    page.addView(header("เกี่ยวกับแอพ", accent, onBack), LinearLayout.LayoutParams(MATCH, WRAP))

    val scroll = ScrollView(this).apply { isVerticalScrollBarEnabled = false }
    val body = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(16), dp(0), dp(16), dp(28))
    }
    scroll.addView(body, android.widget.FrameLayout.LayoutParams(MATCH, WRAP))
    page.addView(scroll, LinearLayout.LayoutParams(MATCH, 0, 1f))

    // logo + name
    body.addView(LogoView(this, accent), LinearLayout.LayoutParams(MATCH, dp(170)))
    body.addView(TextView(this).apply {
        text = "THE SOVEREIGN"
        textSize = 24f
        setTextColor(Color.WHITE)
        gravity = Gravity.CENTER
        letterSpacing = 0.14f
        typeface = Typeface.create("sans-serif-black", Typeface.BOLD)
        setShadowLayer(12f, 0f, 0f, accent)
    }, LinearLayout.LayoutParams(MATCH, WRAP))
    body.addView(TextView(this).apply {
        text = "เวอร์ชัน ${versionName()}  •  รุ่นทดลอง (Beta)"
        textSize = 12f
        setTextColor(TEXT_DIM)
        gravity = Gravity.CENTER
        setPadding(0, dp(4), 0, dp(4))
    }, LinearLayout.LayoutParams(MATCH, WRAP))

    // 1. about the game
    body.addView(sectionTitle("เกี่ยวกับเกม", accent))
    val c1 = card(accent)
    c1.addView(label(
        "เกมหมากรุกสไตล์ไซไฟนีออน บนกระดาน 2.5D ตัวหมากโครเมียมเงาและดำเงา " +
            "พร้อมแอนิเมชั่นการเดิน การกินหมาก และเอฟเฟกต์แสงเรืองทั้งกระดาน " +
            "เลือกได้ทั้งธีมเขียวและธีมแดง", 13.5f, Color.WHITE))
    body.addView(c1, LinearLayout.LayoutParams(MATCH, WRAP))

    // 2. creator
    body.addView(sectionTitle("ผู้สร้างและเจ้าของโปรเจกต์", accent))
    val c2 = card(accent)
    c2.addView(label("Tum", 26f, accent, true).apply {
        setShadowLayer(10f, 0f, 0f, withAlpha(accent, 170))
    })
    c2.addView(label("เจ้าของโปรเจกต์  •  ผู้สร้าง", 13f, TEXT_DIM).apply { setPadding(0, dp(2), 0, 0) })
    body.addView(c2, LinearLayout.LayoutParams(MATCH, WRAP))

    // 3. developers
    body.addView(sectionTitle("ผู้พัฒนาและผู้ร่วมสร้าง", accent))
    val c3 = card(accent)
    c3.addView(label("[ Tum & Claude ]", 22f, Color.WHITE, true, Gravity.CENTER).apply {
        letterSpacing = 0.06f
        setShadowLayer(10f, 0f, 0f, accent)
        setPadding(0, dp(2), 0, dp(6))
    })
    c3.addDivider(this)
    c3.addView(kv("Tum", "กำหนดแนวคิดและทิศทางของเกม ออกแบบหน้าตา ทดสอบ และเป็นเจ้าของโปรเจกต์"))
    c3.addView(kv("Claude", "ผู้ช่วยพัฒนา (AI โดย Anthropic) เขียนโค้ด ระบบกราฟิก และแอนิเมชั่น"))
    body.addView(c3, LinearLayout.LayoutParams(MATCH, WRAP))

    // 4. tech
    body.addView(sectionTitle("ข้อมูลทางเทคนิค", accent))
    val c4 = card(accent)
    c4.addView(kv("แพลตฟอร์ม", "Android"))
    c4.addView(kv("ภาษา", "Kotlin"))
    c4.addView(kv("กราฟิก", "วาดทั้งหมดด้วยโค้ด (Android Canvas) ไม่ใช้ไฟล์ภาพภายนอก"))
    c4.addView(kv("สถานะ", "รุ่นทดลอง กำลังพัฒนาต่อเนื่อง"))
    body.addView(c4, LinearLayout.LayoutParams(MATCH, WRAP))

    body.addView(label("สร้างด้วยความตั้งใจโดย Tum & Claude", 11f, TEXT_MUTED, false, Gravity.CENTER).apply {
        letterSpacing = 0.06f
        setPadding(0, dp(22), 0, 0)
    }, LinearLayout.LayoutParams(MATCH, WRAP))
    return page
}
