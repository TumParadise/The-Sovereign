package com.thesovereign.chess

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.FrameLayout
import android.widget.ScrollView
import android.widget.SeekBar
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

internal fun Context.buildMenu(
    onLocal: () -> Unit, onBot: () -> Unit, onSettings: () -> Unit, onAbout: () -> Unit
): View {
    val accent = accentOf(Prefs.classicTheme)
    val root = android.widget.FrameLayout(this)

    // Full-screen blue-vs-red chess artwork, cropped to the display.
    val bg = android.widget.ImageView(this).apply {
        scaleType = android.widget.ImageView.ScaleType.CENTER_CROP
        try {
            assets.open("menu_bg.jpg").use { setImageBitmap(android.graphics.BitmapFactory.decodeStream(it)) }
        } catch (_: Exception) {
            setBackgroundColor(0xFF05070A.toInt())
        }
    }
    root.addView(bg, android.widget.FrameLayout.LayoutParams(MATCH, MATCH))
    root.addView(View(this).apply {
        background = android.graphics.drawable.GradientDrawable(
            android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM,
            intArrayOf(0x00000000, 0x00000000, 0x99000000.toInt())
        )
    }, android.widget.FrameLayout.LayoutParams(MATCH, MATCH))

    val col = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.CENTER_HORIZONTAL
        setPadding(dp(28), dp(48), dp(28), dp(14))
    }
    col.addView(TextView(this).apply {
        text = "THE SOVEREIGN"
        textSize = 25f
        setTextColor(accent)
        gravity = Gravity.CENTER
        letterSpacing = 0.10f
        typeface = Typeface.create("sans-serif-black", Typeface.BOLD)
        setShadowLayer(14f, 0f, 0f, withAlpha(accent, 210))
    }, LinearLayout.LayoutParams(MATCH, WRAP))

    // Open area keeps the title clear of the crown artwork; buttons sit a little lower.
    col.addView(View(this), LinearLayout.LayoutParams(MATCH, 0, 1f))
    val bw = min(dp(340), resources.displayMetrics.widthPixels - dp(56))
    fun add(b: Button, first: Boolean = false) {
        col.addView(b, LinearLayout.LayoutParams(bw, dp(52)).apply {
            topMargin = if (first) dp(13) else dp(8)
            gravity = Gravity.CENTER_HORIZONTAL
        })
    }
    add(neonButton("เล่น 2 คนในเครื่องเดียว", accent, true, onLocal), true)
    add(neonButton("เล่นกับบอท (AI)", accent, false, onBot))
    add(neonButton("ตั้งค่า", accent, false, onSettings))
    add(neonButton("เกี่ยวกับแอพ", accent, false, onAbout))

    col.addView(View(this).apply { setBackgroundColor(0x44FFFFFF) },
        LinearLayout.LayoutParams(min(dp(250), bw), dp(1)).apply { topMargin = dp(12) })
    val marks = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER
        setPadding(0, dp(8), 0, dp(1))
        addView(PartnerMarkView(context, PartnerMark.TUM), LinearLayout.LayoutParams(dp(82), dp(42)))
        addView(PartnerMarkView(context, PartnerMark.CLAUDE), LinearLayout.LayoutParams(dp(48), dp(42)).apply {
            leftMargin = dp(12); rightMargin = dp(12)
        })
        addView(PartnerMarkView(context, PartnerMark.GITHUB), LinearLayout.LayoutParams(dp(44), dp(42)))
    }
    col.addView(marks, LinearLayout.LayoutParams(MATCH, WRAP))
    col.addView(TextView(this).apply {
        text = "เวอร์ชัน ${versionName()}"
        textSize = 11f
        setTextColor(0xFFA8B2BA.toInt())
        gravity = Gravity.CENTER
        letterSpacing = 0.06f
        setPadding(0, dp(6), 0, 0)
    }, LinearLayout.LayoutParams(MATCH, WRAP))
    root.addView(col, android.widget.FrameLayout.LayoutParams(MATCH, MATCH))
    return root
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
        setOnCheckedChangeListener { _, v ->
            Sfx.play(Sfx.Id.CLICK)
            onChange(v)
        }
    }
    addView(sw, LinearLayout.LayoutParams(WRAP, WRAP))
}

private fun Context.sliderRow(
    accent: Int, title: String, sub: String, value: Int, onChange: (Int) -> Unit
): LinearLayout = LinearLayout(this).apply {
    orientation = LinearLayout.VERTICAL
    addView(label(title, 15f, Color.WHITE, true))
    addView(label(sub, 11.5f, TEXT_MUTED).apply { setPadding(0, dp(2), 0, dp(6)) })
    val bar = SeekBar(context).apply {
        max = 100
        progress = value
        progressTintList = ColorStateList.valueOf(accent)
        thumbTintList = ColorStateList.valueOf(accent)
        progressBackgroundTintList = ColorStateList.valueOf(0xFF2A3134.toInt())
        setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(s: SeekBar?, p: Int, fromUser: Boolean) {
                if (fromUser) onChange(p)
            }
            override fun onStartTrackingTouch(s: SeekBar?) {}
            override fun onStopTrackingTouch(s: SeekBar?) {
                Sfx.play(Sfx.Id.SELECT)   // preview at the new volume
            }
        })
    }
    addView(bar, LinearLayout.LayoutParams(MATCH, WRAP))
}

/** Slider that snaps to [TIME_STEPS] (10 s .. 30 min) and shows the chosen time next to the title. */
private fun Context.timeSliderRow(
    accent: Int, seconds: Int, onChange: (Int) -> Unit
): LinearLayout = LinearLayout(this).apply {
    orientation = LinearLayout.VERTICAL
    val head = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
    }
    head.addView(label("เวลาต่อตา", 15f, Color.WHITE, true), LinearLayout.LayoutParams(0, WRAP, 1f))
    val value = label(formatSeconds(seconds), 15f, accent, true, Gravity.END)
    head.addView(value, LinearLayout.LayoutParams(WRAP, WRAP))
    addView(head, LinearLayout.LayoutParams(MATCH, WRAP))
    addView(
        label("ตั้งได้ตั้งแต่ 10 วินาทีถึง 30 นาที  •  หมดเวลาแล้วระบบจะเดินหมากให้เอง", 11.5f, TEXT_MUTED)
            .apply { setPadding(0, dp(2), 0, dp(6)) },
        LinearLayout.LayoutParams(MATCH, WRAP)
    )
    var start = 1
    var best = Int.MAX_VALUE
    for (i in TIME_STEPS.indices) {
        val d = kotlin.math.abs(TIME_STEPS[i] - seconds)
        if (d < best) { best = d; start = i }
    }
    val bar = SeekBar(context).apply {
        max = TIME_STEPS.size - 1
        progress = start
        progressTintList = ColorStateList.valueOf(accent)
        thumbTintList = ColorStateList.valueOf(accent)
        progressBackgroundTintList = ColorStateList.valueOf(0xFF2A3134.toInt())
        setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(s: SeekBar?, p: Int, fromUser: Boolean) {
                val v = TIME_STEPS[p.coerceIn(0, TIME_STEPS.size - 1)]
                value.text = formatSeconds(v)
                if (fromUser) onChange(v)
            }
            override fun onStartTrackingTouch(s: SeekBar?) {}
            override fun onStopTrackingTouch(s: SeekBar?) {
                Sfx.play(Sfx.Id.SELECT)
            }
        })
    }
    addView(bar, LinearLayout.LayoutParams(MATCH, WRAP))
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

/** Row of 6 tappable colour dots, used for the chase-light colour pickers. */
/** Row of the 4 piece colours (King preview). [locked] = colour used by the other side, not selectable. */
private fun Context.pieceColorRow(
    accent: Int, title: String, sub: String, selected: Int, locked: Int, onPick: (Int) -> Unit
): LinearLayout = LinearLayout(this).apply {
    orientation = LinearLayout.VERTICAL
    addView(label(title, 15f, Color.WHITE, true))
    addView(label(sub, 11.5f, TEXT_MUTED).apply { setPadding(0, dp(2), 0, dp(8)) })
    val row = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
    for (i in 0 until PIECE_COLOR_COUNT) {
        val on = i == selected
        val lock = i == locked
        val cell = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(2), dp(6), dp(2), dp(6))
            background = panel(0xFF20292B.toInt(), 0xFF0A0E0F.toInt(),
                if (on) accent else withAlpha(accent, 70), 12, if (on) 2.5f else 1f)
            alpha = if (lock) 0.35f else 1f
            if (!lock) {
                isClickable = true
                setOnClickListener {
                    Sfx.play(Sfx.Id.CLICK)
                    onPick(i)
                }
                pressFx()
            }
        }
        val img = android.widget.ImageView(context).apply {
            setImageBitmap(PieceBitmaps.get(i, 'K'))
            scaleType = android.widget.ImageView.ScaleType.FIT_CENTER
        }
        cell.addView(img, LinearLayout.LayoutParams(MATCH, dp(64)))
        cell.addView(label(PIECE_COLOR_NAMES[i], 12f, if (on) accent else Color.WHITE, on, Gravity.CENTER),
            LinearLayout.LayoutParams(MATCH, WRAP))
        if (lock) {
            cell.addView(label("ถูกใช้แล้ว", 10f, 0xFFFF6B6B.toInt(), false, Gravity.CENTER),
                LinearLayout.LayoutParams(MATCH, WRAP))
        }
        row.addView(cell, LinearLayout.LayoutParams(0, WRAP, 1f).apply { if (i > 0) leftMargin = dp(8) })
    }
    addView(row, LinearLayout.LayoutParams(MATCH, WRAP))
}

private fun Context.colorPickerRow(
    title: String, sub: String, selected: Int, onPick: (Int) -> Unit
): LinearLayout = LinearLayout(this).apply {
    orientation = LinearLayout.VERTICAL
    addView(label(title, 15f, Color.WHITE, true))
    addView(label(sub, 11.5f, TEXT_MUTED).apply { setPadding(0, dp(2), 0, dp(8)) })
    val row = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
    for (i in GLOW_COLORS.indices) {
        val col = GLOW_COLORS[i]
        val on = i == selected
        val dot = LinearLayout(context).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(col)
                setStroke(if (on) dp(3) else dp(1), if (on) Color.WHITE else withAlpha(col, 150))
            }
            setOnClickListener {
                Sfx.play(Sfx.Id.CLICK)
                onPick(i)
            }
            pressFx()
        }
        row.addView(dot, LinearLayout.LayoutParams(dp(34), dp(34)).apply {
            if (i > 0) leftMargin = dp(10)
        })
    }
    addView(row, LinearLayout.LayoutParams(MATCH, WRAP).apply { setPadding(0, 0, 0, dp(2)) })
}

/**
 * Settings page. [onRefresh] is called with the current scroll position whenever a setting
 * changes that needs the page to be redrawn (e.g. the colour theme).
 */
internal fun Context.buildSettings(
    initialScrollY: Int, onBack: () -> Unit, onRefresh: (Int) -> Unit
): View {
    val accent = accentOf(Prefs.classicTheme)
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

    // ---- game rules
    body.addView(sectionTitle("กติกาเกม", accent))
    val cr = card(accent)
    cr.addView(segmented(accent, "เลือกกติกา", "สลับกติกาทั้งเกมได้ทันที มีผลตอนเริ่มเกมใหม่",
        listOf("กติกาเดิม", "หมากรุกสากล"), if (Prefs.fideRules) 1 else 0) { i ->
        Prefs.fideRules = (i == 1)
        refresh()
    })
    cr.addDivider(this)
    val ruleRows = listOf(
        "กินคิง = จบเกมทันที" to true,
        "ระบบรุก / รุกจน" to false,
        "คิงห้ามเดินเข้าช่องที่ถูกโจมตี" to false,
        "เข้าป้อม (Castling)" to false,
        "เก็บเบี้ยผ่าน (En passant)" to false
    )
    ruleRows.forEach { (title, inOriginal) ->
        val has = if (Prefs.fideRules) !inOriginal else inOriginal
        cr.addView(LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(7), 0, dp(7))
            addView(label(title, 14f, Color.WHITE), LinearLayout.LayoutParams(0, WRAP, 1f))
            addView(label(if (has) "มี" else "ไม่มี", 14f, if (has) accent else TEXT_MUTED, has))
        }, LinearLayout.LayoutParams(MATCH, WRAP))
    }
    body.addView(cr, LinearLayout.LayoutParams(MATCH, WRAP))

    // ---- theme & view
    body.addView(sectionTitle("ธีมและมุมมอง", accent))
    val c1 = card(accent)
    c1.addView(segmented(accent, "ธีมกระดาน", "เขียวนีออน หรือคลาสสิก (กระดานขาว-ดำ) เอฟเฟกต์เหมือนเดิมทุกธีม",
        listOf("เขียว 🟢", "คลาสสิก ⚪"), if (Prefs.classicTheme) 1 else 0) { i ->
        Prefs.classicTheme = (i == 1)
        refresh()
    })
    c1.addDivider(this)
    c1.addView(segmented(accent, "มุมมองกระดานตอนเริ่มเกม", "ปรับสลับได้ระหว่างเล่นด้วยปุ่มในเกม",
        listOf("มองจากด้านบน", "2.5D เอียง"), if (Prefs.perspective) 1 else 0) { i ->
        Prefs.perspective = (i == 1)
        refresh()
    })
    body.addView(c1, LinearLayout.LayoutParams(MATCH, WRAP))

    // ---- time limit
    body.addView(sectionTitle("เวลา", accent))
    val ct = card(accent)
    ct.addView(switchRow(accent, "จำกัดเวลาต่อตา", "เปิดนาฬิกานับถอยหลังให้ผู้เล่นแต่ละตา (มีผลตอนเริ่มเกมใหม่)", Prefs.timerOn) { Prefs.timerOn = it })
    ct.addDivider(this)
    ct.addView(timeSliderRow(accent, Prefs.moveSeconds) { Prefs.moveSeconds = it })
    body.addView(ct, LinearLayout.LayoutParams(MATCH, WRAP))

    // ---- effects
    body.addView(sectionTitle("เอฟเฟกต์", accent))
    val c2 = card(accent)
    c2.addView(switchRow(accent, "แสดงช่องที่เดินได้", "จุดเรืองแสง และกรอบสีบอกช่องที่กินหมากได้", Prefs.hints) { Prefs.hints = it })
    c2.addDivider(this)
    c2.addView(switchRow(accent, "ระบบนำทางการเล่น", "เส้นลูกศรชี้ทางที่ตัวหมากเดินได้จนสุดในแต่ละทิศ", Prefs.guide) { Prefs.guide = it })
    c2.addDivider(this)
    c2.addView(switchRow(accent, "กล้องสั่น", "สั่นเบา ๆ ตอนลงจอดและตอนกินหมาก", Prefs.shake) { Prefs.shake = it })
    c2.addDivider(this)
    c2.addView(switchRow(accent, "ประกายและเศษอนุภาค", "ปิดเพื่อให้เครื่องช้าลื่นขึ้น", Prefs.particles) { Prefs.particles = it })
    body.addView(c2, LinearLayout.LayoutParams(MATCH, WRAP))

    // ---- piece set & chase light
    body.addView(sectionTitle("ชุดหมากและไฟเรืองแสง", accent))
    val cp = card(accent)
    cp.addView(pieceColorRow(accent, "สีหมากฝั่งขาว (เดินก่อน)", "ฝั่งเดียวกันใช้สีเดียวกันทั้งหมด สองฝั่งห้ามสีซ้ำ",
        Prefs.pieceColorWhite, Prefs.pieceColorBlack) { i ->
        Prefs.pieceColorWhite = i
        refresh()
    })
    cp.addDivider(this)
    cp.addView(pieceColorRow(accent, "สีหมากฝั่งดำ", "สีที่อีกฝั่งใช้อยู่จะถูกล็อกไว้",
        Prefs.pieceColorBlack, Prefs.pieceColorWhite) { i ->
        Prefs.pieceColorBlack = i
        refresh()
    })
    cp.addDivider(this)
    cp.addView(neonButton("สลับสีสองฝั่ง", accent, false) {
        Prefs.swapPieceColors()
        refresh()
    }.apply { textSize = 14f }, LinearLayout.LayoutParams(MATCH, dp(46)).apply {
        topMargin = dp(4)
        bottomMargin = dp(8)
    })
    cp.addDivider(this)
    cp.addView(switchRow(accent, "ไฟไล่ตัวหมาก", "ไล่แสงทีละตัวของฝั่งที่ถึงตาเดิน จากซ้ายไปขวาแล้ววนกลับ", Prefs.pieceGlow) {
        Prefs.pieceGlow = it
    })
    cp.addDivider(this)
    cp.addView(colorPickerRow("สีไฟฝั่งดำ", "สีไฟไล่สำหรับตัวหมากฝั่งดำ", Prefs.glowColorBlack) { i ->
        Prefs.glowColorBlack = i
        refresh()
    })
    cp.addDivider(this)
    cp.addView(colorPickerRow("สีไฟฝั่งขาว", "สีไฟไล่สำหรับตัวหมากฝั่งขาว", Prefs.glowColorWhite) { i ->
        Prefs.glowColorWhite = i
        refresh()
    })
    body.addView(cp, LinearLayout.LayoutParams(MATCH, WRAP))

    // ---- sound
    body.addView(sectionTitle("เสียง", accent))
    val cs = card(accent)
    cs.addView(switchRow(accent, "เสียงเอฟเฟกต์", "เสียงเมนู เดินหมาก กินหมาก และจบเกม", Prefs.sound) { Prefs.sound = it })
    cs.addDivider(this)
    cs.addView(sliderRow(accent, "ความดังเสียง", "ใช้ร่วมกับปุ่มปรับเสียงข้างเครื่อง", Prefs.volume) { Prefs.volume = it })
    body.addView(cs, LinearLayout.LayoutParams(MATCH, WRAP))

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
    val accent = accentOf(Prefs.classicTheme)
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
        "เกมหมากรุกสไตล์ไซไฟนีออน บนกระดาน 2.5D ตัวหมากแกะสลัก 4 สี พร้อมแอนิเมชั่นและเอฟเฟกต์แสง " +
            "เล่น 2 คนในเครื่องเดียวหรือเล่นกับบอทออฟไลน์ 3 ระดับ เกมนี้ไม่มีระบบรุกและกินคิงแล้วชนะทันที " +
            "เลือกธีมและสีตัวหมากได้จากหน้าตั้งค่า", 13.5f, Color.WHITE))
    body.addView(c1, LinearLayout.LayoutParams(MATCH, WRAP))

    // what's new
    body.addView(sectionTitle("มีอะไรใหม่ในรุ่น ${versionName()}", accent))
    val cn = card(accent)
    cn.addView(label(
        "• เอฟเฟคหมากสกินใหม่ในโหมดกติกาเดิม: เบี้ยมีเส้นแสงและแสงพุ่งตอนเลื่อนขั้น, เรือทิ้งรอยแสงบนช่องที่ผ่าน, ม้ามีประกายไฟฟ้า, บิชอปมีลำแสงเฉียงและประกายกากบาท, ควีนมีวงแหวนพลังงาน 3 ชั้น\n" +
            "• คิงมีมงกุฎนีออนลอยเหนือหัว และเมื่อโดนกินจะเกิด Shockwave แล้วหมากทั้งกระดานสลายเป็นผุยผงก่อนขึ้น GAME OVER\n" +
            "• เอฟเฟคชุดนี้ปิดได้ด้วยสวิตช์ \"ประกายและเศษอนุภาค\" ในตั้งค่า และไม่มีในโหมดหมากรุกสากล\n" +
            "• กติกา ตรรกะ และบอทเหมือนรุ่น 2.0 ทุกอย่าง", 13f, Color.WHITE))
    body.addView(cn, LinearLayout.LayoutParams(MATCH, WRAP))

    // 2. creator, development assistant and source/build hosting
    body.addView(sectionTitle("ผู้พัฒนาและผู้ร่วมสร้าง", accent))
    val c3 = card(accent)
    fun partnerRow(mark: PartnerMark, heading: String, detail: String) {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(7), 0, dp(7))
        }
        row.addView(PartnerMarkView(this, mark), LinearLayout.LayoutParams(dp(82), dp(62)))
        val copy = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        copy.addView(label(heading, 14f, Color.WHITE, true))
        copy.addView(label(detail, 12f, TEXT_DIM).apply { setPadding(0, dp(4), 0, 0) })
        row.addView(copy, LinearLayout.LayoutParams(0, WRAP, 1f).apply { leftMargin = dp(12) })
        c3.addView(row, LinearLayout.LayoutParams(MATCH, WRAP))
    }
    partnerRow(PartnerMark.TUM, "เจ้าของโปรเจกต์ • ผู้สร้าง", "กำหนดแนวคิดและทิศทางของเกม ออกแบบหน้าจอ และทดสอบ")
    c3.addDivider(this)
    partnerRow(PartnerMark.CLAUDE, "ผู้ช่วยพัฒนา (AI โดย Anthropic)", "ช่วยเขียนโค้ด ระบบกราฟิก และแอนิเมชั่น")
    c3.addDivider(this)
    partnerRow(PartnerMark.GITHUB, "ที่เก็บโค้ดและ build", "เก็บซอร์สโค้ดและ workflow สำหรับสร้างไฟล์ APK อัตโนมัติ")
    body.addView(c3, LinearLayout.LayoutParams(MATCH, WRAP))

    // 3. tech
    body.addView(sectionTitle("ข้อมูลทางเทคนิค", accent))
    val c4 = card(accent)
    c4.addView(kv("แพลตฟอร์ม", "Android"))
    c4.addView(kv("ภาษา", "Kotlin"))
    c4.addView(kv("กราฟิก", "กระดานและเอฟเฟกต์วาดด้วยโค้ด (Android Canvas) ตัวหมากเป็นภาพแกะสลัก 4 สี"))
    c4.addView(kv("เวอร์ชัน", versionName()))
    c4.addView(kv("สถานะ", "รุ่นทดลอง กำลังพัฒนาต่อเนื่อง"))
    body.addView(c4, LinearLayout.LayoutParams(MATCH, WRAP))

    body.addView(label("สร้างด้วยความตั้งใจโดย Tum, Claude และ GitHub", 11f, TEXT_MUTED, false, Gravity.CENTER).apply {
        letterSpacing = 0.06f
        setPadding(0, dp(22), 0, 0)
    }, LinearLayout.LayoutParams(MATCH, WRAP))
    return page
}

// ------------------------------------------------------------------------------ game over

private fun sideName(white: Boolean): String = if (white) "ฝ่ายขาว" else "ฝ่ายดำ"

/** Short reason + rule reference shown on the Game Over window. */
private fun reasonOf(res: GameResult): Pair<String, String> {
    val who = sideName(res.side ?: true)
    return when (res.kind) {
        EndKind.KING_CAPTURED -> Pair(
            "คิงของ$who ถูกกิน",
            "กติกาเฉพาะของเกมนี้: เมื่อคิงถูกกิน ฝ่ายนั้นแพ้ทันที เพราะเกมนี้ไม่มีระบบรุก " +
                "(ต่างจากหมากรุกสากล FIDE ที่จบเกมด้วยการรุกจน ข้อ 5.1.1)"
        )
        EndKind.RESIGN -> Pair(
            "$who ยอมแพ้",
            "อ้างอิงกติกาหมากรุกสากล FIDE ข้อ 5.1.2: ผู้เล่นที่ประกาศยอมแพ้เป็นฝ่ายแพ้ และเกมจบทันที"
        )
        EndKind.NO_MOVES -> Pair(
            "$who ไม่มีทางเดินที่ทำได้",
            "อ้างอิงหลักการข้อ 5.2.1 (Stalemate) ของ FIDE: ฝ่ายที่ถึงตาเดินไม่มีทางเดินที่ถูกกติกา เกมจึงเสมอ"
        )
        EndKind.INSUFFICIENT -> Pair(
            "เหลือหมากฝั่งละ 1 ตัวเท่ากัน",
            "เหลือเพียงคิงฝ่ายละ 1 ตัว ไม่มีฝ่ายใดกินคิงได้ เกมจึงเสมอทันที (หลักการเดียวกับ Dead position ข้อ 5.2.2 ของ FIDE)"
        )
        EndKind.CHECKMATE -> Pair(
            "คิงของ$who ถูกรุกจน",
            "อ้างอิงกติกาหมากรุกสากล FIDE ข้อ 5.1.1: คิงถูกรุกและไม่มีทางแก้ได้ ฝ่ายที่รุกจนเป็นฝ่ายชนะ"
        )
        EndKind.DEAD_POSITION -> Pair(
            "หมากเหลือไม่พอที่จะรุกจน",
            "อ้างอิงกติกา FIDE ข้อ 5.2.2 (Dead position): ไม่มีทางที่ฝ่ายใดจะรุกจนได้อีก เกมจึงเสมอ"
        )
        EndKind.AGREED -> Pair(
            "ทั้งสองฝ่ายตกลงเสมอ",
            "อ้างอิงกติกาหมากรุกสากล FIDE ข้อ 5.2.3: ผู้เล่นทั้งสองฝ่ายตกลงเสมอระหว่างเกม เกมจบทันที"
        )
    }
}

/** Full-screen dim layer with a neon "GAME OVER" window in the centre. */
internal fun Context.buildGameOver(
    res: GameResult, onAgain: () -> Unit, onMenu: () -> Unit, onReport: (() -> Unit)? = null
): View {
    val accent = accentOf(Prefs.classicTheme)
    val loser = res.loserWhite
    val (reason, ref) = reasonOf(res)

    val layer = FrameLayout(this).apply {
        setBackgroundColor(0xCC020303.toInt())
        isClickable = true      // swallow touches so the board underneath is locked
    }

    val cardW = min(dp(340), resources.displayMetrics.widthPixels - dp(40))
    val card = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.CENTER_HORIZONTAL
        setPadding(dp(20), dp(20), dp(20), dp(18))
        background = panel(0xFF1A2326.toInt(), 0xFF060909.toInt(), accent, 18, 1.5f)
    }

    card.addView(label("GAME OVER", 26f, Color.WHITE, true, Gravity.CENTER).apply {
        letterSpacing = 0.16f
        typeface = Typeface.create("sans-serif-black", Typeface.BOLD)
        setShadowLayer(14f, 0f, 0f, accent)
    }, LinearLayout.LayoutParams(MATCH, WRAP))

    // fallen king icon
    val glyph = when (loser) {
        true -> "♔"
        false -> "♚"
        null -> "♔ ♚"
    }
    val icon = label(glyph, 58f, accent, false, Gravity.CENTER).apply {
        setShadowLayer(18f, 0f, 0f, withAlpha(accent, 200))
        setPadding(0, dp(8), 0, dp(2))
    }
    card.addView(icon, LinearLayout.LayoutParams(MATCH, WRAP))

    val headline = when (loser) {
        true -> "ฝ่ายขาวแพ้"
        false -> "ฝ่ายดำแพ้"
        null -> "เสมอ"
    }
    card.addView(label(headline, 28f, Color.WHITE, true, Gravity.CENTER).apply {
        setShadowLayer(10f, 0f, 0f, accent)
    }, LinearLayout.LayoutParams(MATCH, WRAP))

    card.addView(View(this).apply { setBackgroundColor(withAlpha(accent, 90)) },
        LinearLayout.LayoutParams(MATCH, 1).apply { topMargin = dp(14); bottomMargin = dp(12) })

    card.addView(label("เหตุผล", 11f, accent, true).apply { letterSpacing = 0.1f },
        LinearLayout.LayoutParams(MATCH, WRAP))
    card.addView(label(reason, 15f, Color.WHITE, true).apply { setPadding(0, dp(2), 0, dp(10)) },
        LinearLayout.LayoutParams(MATCH, WRAP))
    card.addView(label("อ้างอิงกติกา", 11f, accent, true).apply { letterSpacing = 0.1f },
        LinearLayout.LayoutParams(MATCH, WRAP))
    card.addView(label(ref, 12f, TEXT_DIM).apply { setPadding(0, dp(2), 0, dp(14)) },
        LinearLayout.LayoutParams(MATCH, WRAP))

    card.addView(neonButton("เล่นอีกครั้ง (สลับสี)", accent, true, onAgain),
        LinearLayout.LayoutParams(MATCH, dp(52)))
    if (onReport != null) {
        card.addView(neonButton("ดูรายงานหลังเกม", accent, false, onReport),
            LinearLayout.LayoutParams(MATCH, dp(48)).apply { topMargin = dp(8) })
    }
    card.addView(neonButton("กลับเมนูหลัก", accent, false, onMenu),
        LinearLayout.LayoutParams(MATCH, dp(48)).apply { topMargin = dp(8) })

    layer.addView(card, FrameLayout.LayoutParams(cardW, WRAP, Gravity.CENTER))

    // entrance animation: dim fades in, card pops, the king topples over
    layer.alpha = 0f
    layer.animate().alpha(1f).setDuration(250).start()
    card.scaleX = 0.8f
    card.scaleY = 0.8f
    card.animate().scaleX(1f).scaleY(1f).setDuration(380)
        .setInterpolator(android.view.animation.OvershootInterpolator(1.4f)).start()
    if (loser != null) {
        icon.post {
            icon.pivotX = icon.width / 2f
            icon.pivotY = icon.height.toFloat()
            icon.animate().rotation(if (loser) -78f else 78f).setStartDelay(450).setDuration(520)
                .setInterpolator(android.view.animation.BounceInterpolator()).start()
        }
    }
    return layer
}


// ------------------------------------------------------------------------------ post-game report

private fun seatName(rec: GameRecord, white: Boolean): String {
    val colour = if (white) "ขาว" else "ดำ"
    val who = if (rec.local) {
        if (white == rec.p1White) "Player 01" else "Player 02"
    } else {
        if (white == rec.p1White) "คุณ" else "บอท"
    }
    return "$who ($colour)"
}

private fun pct(x: Float): String = Math.round(x * 100f).toString() + "%"

/** Plain observations about the thinking time, each backed by a number from the game. */
private fun timeNotes(st: SideStats, hist: HistorySummary): List<String> {
    val out = ArrayList<String>()
    if (hist.enough) {
        val diff = (st.avgMs - hist.avgMs).toFloat() / hist.avgMs.coerceAtLeast(1L)
        val base = "ปกติของคุณเฉลี่ย " + fmtMs(hist.avgMs) + " (จาก ${hist.games} เกมก่อนหน้า)"
        out.add(
            when {
                diff > 0.25f -> "เกมนี้คิดนานกว่าปกติราว " + pct(diff) + " — $base"
                diff < -0.25f -> "เกมนี้คิดเร็วกว่าปกติราว " + pct(-diff) + " — $base"
                else -> "เวลาคิดใกล้เคียงปกติ — $base"
            }
        )
        if (st.fastShare - hist.fastShare > 0.2f) {
            out.add("ตัดสินใจเร็วมาก (ไม่ถึง 3 วินาที) " + pct(st.fastShare) + " ของตา สูงกว่าปกติ (" + pct(hist.fastShare) + ")")
        }
    } else {
        out.add("ยังไม่มีประวัติพอเทียบ (ต้องมีเกมก่อนหน้าอย่างน้อย 2 เกม)")
    }
    if (st.timedCount >= 5 && st.avgMs > 0L && st.maxMs > st.avgMs * 3) {
        out.add("ตาที่ ${st.maxNo} ใช้เวลานาน (" + fmtMs(st.maxMs) + ") ประมาณ " +
            Math.round(st.maxMs.toFloat() / st.avgMs) + " เท่าของค่าเฉลี่ยเกมนี้")
    }
    if (st.timedCount >= 8 && st.variation > 1.0f) {
        out.add("เวลาคิดแกว่งมาก บางตาเร็วมาก บางตานานมาก ลองแบ่งเวลาให้สม่ำเสมอขึ้น")
    }
    return out
}

private fun Context.statRow(key: String, value: String): LinearLayout = LinearLayout(this).apply {
    orientation = LinearLayout.HORIZONTAL
    setPadding(0, dp(3), 0, dp(3))
    addView(label(key, 13f, TEXT_MUTED), LinearLayout.LayoutParams(0, WRAP, 1f))
    addView(label(value, 13f, Color.WHITE, true, Gravity.END), LinearLayout.LayoutParams(0, WRAP, 1.2f))
}

/** Full-screen report shown after a game: summary, thinking time per player and a time-per-move graph. */
internal fun Context.buildReport(
    rec: GameRecord, past: List<GameRecord>, onBack: () -> Unit, onSwap: () -> Unit
): View {
    val accent = accentOf(Prefs.classicTheme)
    val res = rec.result()
    val page = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setBackgroundColor(0xFF050808.toInt())
        isClickable = true      // swallow touches so the board underneath is locked
    }
    page.addView(header("รายงานหลังเกม", accent, onBack), LinearLayout.LayoutParams(MATCH, WRAP))

    val scroll = ScrollView(this)
    val body = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(14), 0, dp(14), dp(28))
    }
    scroll.addView(body, android.view.ViewGroup.LayoutParams(MATCH, WRAP))
    page.addView(scroll, LinearLayout.LayoutParams(MATCH, 0, 1f))

    // ---- summary
    body.addView(sectionTitle("สรุปเกม", accent))
    val c1 = card(accent)
    val loser = res.loserWhite
    val headline = if (loser == null) "เสมอ" else seatName(rec, !loser) + " ชนะ"
    c1.addView(label(headline, 20f, Color.WHITE, true).apply { setShadowLayer(8f, 0f, 0f, accent) })
    c1.addView(label(reasonOf(res).first, 13f, TEXT_DIM).apply { setPadding(0, dp(2), 0, dp(8)) })
    c1.addDivider(this)
    val whiteMoves = rec.moves.filter { it.white }
    val blackMoves = rec.moves.filter { !it.white }
    c1.addView(statRow("กติกา", if (rec.fide) "หมากรุกสากล" else "กติกาเดิม"))
    c1.addView(statRow("ระยะเวลาเกม", fmtMs(rec.durationMs)))
    c1.addView(statRow("จำนวนตาทั้งหมด", rec.moves.size.toString()))
    c1.addView(statRow("ตาของฝ่ายขาว / ดำ", "${whiteMoves.size} / ${blackMoves.size}"))
    body.addView(c1, LinearLayout.LayoutParams(MATCH, WRAP))

    // ---- one card per player (a bot game only reports the human)
    val seats = if (rec.local) listOf(true, false) else listOf(rec.p1White)
    for (white in seats) {
        val mine = if (white) whiteMoves else blackMoves
        val st = SideStats(mine)
        val hist = summarizeHistory(past) { g ->
            val seatWhite = if (white == rec.p1White) g.p1White else !g.p1White
            val f: (MoveRec) -> Boolean = { it.white == seatWhite }
            f
        }
        body.addView(sectionTitle(seatName(rec, white), accent))
        val c = card(accent)
        c.addView(statRow("จำนวนตา", st.count.toString()))
        c.addView(statRow("กินหมาก", st.captures.toString() + " ครั้ง"))
        if (st.auto > 0) c.addView(statRow("ระบบเดินให้ (หมดเวลา)", st.auto.toString() + " ตา"))
        if (st.enough) {
            c.addView(statRow("เวลาคิดเฉลี่ยต่อตา", fmtMs(st.avgMs)))
            c.addView(statRow("ตาที่คิดนานสุด", "ตาที่ ${st.maxNo} • " + fmtMs(st.maxMs)))
            c.addView(statRow("ตาที่ตัดสินใจเร็วสุด", "ตาที่ ${st.minNo} • " + fmtMs(st.minMs)))
            val notes = timeNotes(st, hist)
            if (notes.isNotEmpty()) {
                c.addDivider(this)
                for (n in notes) c.addView(label("•  $n", 12.5f, TEXT_DIM).apply { setPadding(0, dp(2), 0, dp(2)) })
            }
        } else {
            c.addView(label("ข้อมูลไม่พอสำหรับวิเคราะห์เวลาคิด (ต้องมีอย่างน้อย ${SideStats.MIN_TIMED} ตาที่ผู้เล่นเดินเอง)",
                12.5f, TEXT_MUTED).apply { setPadding(0, dp(4), 0, 0) })
        }
        body.addView(c, LinearLayout.LayoutParams(MATCH, WRAP))
    }

    // ---- graph
    body.addView(sectionTitle("กราฟเวลาคิดต่อตา", accent))
    val cg = card(accent)
    if (rec.moves.isEmpty()) {
        cg.addView(label("ยังไม่มีการเดิน", 13f, TEXT_MUTED))
    } else {
        cg.addView(ThinkGraphView(this, rec.moves, accent), LinearLayout.LayoutParams(MATCH, dp(150)))
        cg.addView(label("▮ ฝ่ายขาว   ▮ ฝ่ายดำ   (แถบแดงด้านบน = ระบบเดินให้เมื่อหมดเวลา, จุด = ตาของบอท)", 11f, TEXT_MUTED)
            .apply { setPadding(0, dp(6), 0, 0) })
    }
    body.addView(cg, LinearLayout.LayoutParams(MATCH, WRAP))

    body.addView(label(
        "เวลาคิดเป็นสัญญาณประกอบเท่านั้น คิดนานไม่ได้แปลว่าเก่งกว่า และคิดเร็วไม่ได้แปลว่าแย่กว่า " +
            "การเทียบกับเกมก่อนหน้าใช้ข้อมูลที่เก็บไว้ในเครื่องนี้เท่านั้น",
        11.5f, TEXT_MUTED
    ).apply { setPadding(dp(4), dp(14), dp(4), dp(8)) })

    if (rec.local) {
        body.addView(neonButton("สลับว่าใครเป็น Player 01 ↔ 02", accent, false, onSwap),
            LinearLayout.LayoutParams(MATCH, dp(46)).apply { topMargin = dp(6) })
        body.addView(label("ระบบสมมติว่าผู้เล่นสลับสีกันทุกเกม ถ้าเกมนี้นั่งสลับกัน กดปุ่มด้านบนเพื่อแก้",
            11.5f, TEXT_MUTED).apply { setPadding(dp(4), dp(6), dp(4), 0) })
    }
    return page
}
