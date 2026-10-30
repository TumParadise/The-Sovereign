package com.thesovereign.chess

import android.app.Activity
import android.app.AlertDialog
import android.graphics.Color
import android.graphics.Typeface
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.WindowInsets
import android.view.WindowManager
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast

class MainActivity : Activity() {
    private enum class Screen { SPLASH, MENU, GAME, SETTINGS, ABOUT }

    private lateinit var root: FrameLayout
    private lateinit var content: FrameLayout
    private lateinit var backdrop: BackdropView
    private var splash: SplashView? = null
    private var screen = Screen.SPLASH

    // game-page widgets (valid while screen == GAME)
    private var board: ChessBoardView? = null
    private var status: TextView? = null
    private var themeButton: Button? = null
    private val gameButtons = ArrayList<Button>()
    private var redTheme = false
    private var overlay: View? = null
    private var promoOverlay: View? = null

    // the per-move clock stands still while a dialog is open or the app is in the background
    private var dialogOpen = false
    private var inBackground = false

    private fun syncTimerPause() {
        board?.timerPaused = dialogOpen || inBackground
    }

    /** Shows [builder] as a dialog and pauses the move clock until it is closed. */
    private fun showPausingDialog(builder: AlertDialog.Builder) {
        dialogOpen = true
        syncTimerPause()
        builder.setOnDismissListener {
            dialogOpen = false
            syncTimerPause()
        }
        builder.show()
    }

    private fun accent(): Int = accentOf(redTheme)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Prefs.init(this)
        Sfx.init()

        // Full screen: no status bar / navigation bar covering the game, draw under the camera notch.
        window.addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN)
        if (Build.VERSION.SDK_INT >= 28) {
            val lp = window.attributes
            lp.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            window.attributes = lp
        }
        window.statusBarColor = Color.TRANSPARENT
        window.navigationBarColor = Color.TRANSPARENT

        root = FrameLayout(this).apply { setBackgroundColor(Color.rgb(2, 3, 3)) }
        backdrop = BackdropView(this)
        root.addView(backdrop, FrameLayout.LayoutParams(MATCH, MATCH))
        content = FrameLayout(this)
        root.addView(content, FrameLayout.LayoutParams(MATCH, MATCH))

        // keep content clear of the camera cut-out only (bars are hidden)
        root.setOnApplyWindowInsetsListener { _, insets ->
            applySafeArea(insets)
            insets
        }
        setContentView(root)
        hideSystemUi()

        redTheme = Prefs.redTheme
        backdrop.accent = accent()
        if (Prefs.intro) showSplash() else showMenu()
    }

    private fun applySafeArea(insets: WindowInsets) {
        var l = 0
        var t = 0
        var r = 0
        var b = 0
        if (Build.VERSION.SDK_INT >= 28) {
            insets.displayCutout?.let {
                l = it.safeInsetLeft
                t = it.safeInsetTop
                r = it.safeInsetRight
                b = it.safeInsetBottom
            }
        }
        content.setPadding(l, t, r, b)
    }

    @Suppress("DEPRECATION")
    private fun hideSystemUi() {
        window.decorView.systemUiVisibility = (
            View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                or View.SYSTEM_UI_FLAG_FULLSCREEN
                or View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
            )
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) hideSystemUi()
    }

    override fun onResume() {
        super.onResume()
        hideSystemUi()
        inBackground = false
        syncTimerPause()
    }

    override fun onPause() {
        super.onPause()
        inBackground = true
        syncTimerPause()
        Sfx.stopAll()
    }

    override fun onDestroy() {
        super.onDestroy()
        Sfx.release()
    }

    @Suppress("DEPRECATION", "OVERRIDE_DEPRECATION")
    override fun onBackPressed() {
        when (screen) {
            Screen.SPLASH -> splash?.finish()
            Screen.GAME -> when {
                promoOverlay != null -> {}   // the promotion choice cannot be skipped
                overlay != null -> showMenu()
                else -> confirmLeaveGame()
            }
            Screen.SETTINGS, Screen.ABOUT -> showMenu()
            Screen.MENU -> super.onBackPressed()
        }
    }

    // ------------------------------------------------------------------ screen switching

    private fun show(v: View, fade: Boolean = true) {
        content.removeAllViews()
        content.addView(v, FrameLayout.LayoutParams(MATCH, MATCH))
        if (fade) {
            v.alpha = 0f
            v.animate().alpha(1f).setDuration(260).start()
        }
    }

    private fun showSplash() {
        screen = Screen.SPLASH
        backdrop.running = true
        val sv = SplashView(this)
        splash = sv
        sv.onDone = {
            showMenu()
            sv.animate().alpha(0f).setDuration(380).withEndAction {
                root.removeView(sv)
                if (splash === sv) splash = null
            }.start()
        }
        root.addView(sv, FrameLayout.LayoutParams(MATCH, MATCH))
    }

    private fun dismissOverlay() {
        overlay?.let { root.removeView(it) }
        overlay = null
        dismissPromo()
    }

    private fun dismissPromo() {
        promoOverlay?.let { root.removeView(it) }
        promoOverlay = null
    }

    /** Pawn reached the last rank: ask which piece it becomes. */
    private fun showPromotionPicker(white: Boolean) {
        if (screen != Screen.GAME || promoOverlay != null || overlay != null) return
        val v = buildPromotionPicker(white) { kind -> board?.choosePromotion(kind) }
        promoOverlay = v
        root.addView(v, FrameLayout.LayoutParams(MATCH, MATCH))
    }

    private fun showMenu() {
        dismissOverlay()
        screen = Screen.MENU
        board = null
        redTheme = Prefs.redTheme
        backdrop.accent = accent()
        backdrop.running = true
        show(buildMenu(
            onStart = { startGame() },
            onSettings = { showSettings(0, true) },
            onAbout = { showAbout() }
        ))
    }

    private fun showSettings(scrollY: Int, fade: Boolean) {
        screen = Screen.SETTINGS
        redTheme = Prefs.redTheme
        backdrop.accent = accent()
        backdrop.running = true
        show(buildSettings(scrollY, onBack = { showMenu() }, onRefresh = { y -> showSettings(y, false) }), fade)
    }

    private fun showAbout() {
        screen = Screen.ABOUT
        backdrop.running = true
        show(buildAbout { showMenu() })
    }

    private fun confirmLeaveGame() {
        showPausingDialog(
            AlertDialog.Builder(this)
                .setTitle("กลับสู่เมนูหลัก?")
                .setMessage("เกมที่กำลังเล่นอยู่จะไม่ถูกบันทึก")
                .setPositiveButton("กลับเมนู") { _, _ -> showMenu() }
                .setNegativeButton("เล่นต่อ", null)
        )
    }

    // ------------------------------------------------------------------ game page

    private fun startGame() {
        dismissOverlay()
        screen = Screen.GAME
        redTheme = Prefs.redTheme
        backdrop.running = false
        gameButtons.clear()

        val page = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(6), 0, dp(8))
        }

        // top bar: back-to-menu + turn status
        val topRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(8), 0, dp(8), 0)
        }
        val menuBtn = Button(this).apply {
            text = "‹ เมนู"
            isAllCaps = false
            textSize = 13f
            stateListAnimator = null
            minWidth = 0
            minimumWidth = 0
            setPadding(dp(12), 0, dp(12), 0)
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            setTextColor(Color.WHITE)
            setOnClickListener { confirmLeaveGame() }
            pressFx()
        }
        gameButtons.add(menuBtn)

        val st = TextView(this).apply {
            text = "♙  ฝ่ายขาวถึงตาเดิน"
            textSize = 13f
            maxLines = 1
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            setPadding(dp(10), 0, dp(10), 0)
        }
        status = st
        topRow.addView(menuBtn, LinearLayout.LayoutParams(WRAP, dp(40)))
        topRow.addView(st, LinearLayout.LayoutParams(0, dp(40), 1f).apply { leftMargin = dp(8) })

        val b = ChessBoardView(this) { msg ->
            st.text = if (msg.startsWith("ฝ่ายขาว")) "♙  $msg" else "♟  $msg"
        }
        b.setBackgroundColor(Color.TRANSPARENT)
        b.showHints = Prefs.hints
        b.shakeEnabled = Prefs.shake
        b.particlesEnabled = Prefs.particles
        b.pieceSet = Prefs.pieceSet
        b.glowEnabled = Prefs.pieceGlow
        b.glowColorBlackIdx = Prefs.glowColorBlack
        b.glowColorWhiteIdx = Prefs.glowColorWhite
        b.setThemeInstant(redTheme)
        b.setTiltInstant(Prefs.perspective)
        b.onGameEnd = { res -> showGameOver(res, st) }
        b.onPromotionNeeded = { white -> showPromotionPicker(white) }
        b.onPromotionClosed = { dismissPromo() }
        // per-move clock from Settings (10 s .. 30 min); off = unlimited thinking time
        b.moveLimitMs = if (Prefs.timerOn) Prefs.moveSeconds * 1000L else 0L
        board = b
        dialogOpen = false
        syncTimerPause()

        val controlsTop = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(dp(8), 0, dp(8), 0)
        }
        val controlsBottom = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(dp(8), 0, dp(8), 0)
        }

        fun addButton(row: LinearLayout, label: String, action: () -> Unit): Button {
            val btn = Button(this).apply {
                text = label
                isAllCaps = false
                textSize = 11.5f
                maxLines = 1
                stateListAnimator = null
                typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
                setTextColor(Color.WHITE)
                setPadding(dp(2), 0, dp(2), 0)
                setOnClickListener { action() }
                pressFx()
            }
            gameButtons.add(btn)
            row.addView(btn, LinearLayout.LayoutParams(0, dp(43), 1f).apply {
                setMargins(dp(3), dp(3), dp(3), dp(3))
            })
            return btn
        }

        themeButton = addButton(controlsTop, "") {
            redTheme = !redTheme
            Prefs.redTheme = redTheme
            b.setRedTheme(redTheme)
            applyGameTheme()
        }
        addButton(controlsTop, "หมุน 180°") { b.rotateBoard() }
        addButton(controlsTop, "มุมมอง 2.5D/บน") { b.setTopView() }
        addButton(controlsBottom, "เริ่มเกมใหม่") { b.newGame() }   // colours swap each new round
        addButton(controlsBottom, "ขอเสมอ") { offerDraw(b) }
        addButton(controlsBottom, "ยอมแพ้") { confirmResign(b) }

        page.addView(topRow, LinearLayout.LayoutParams(MATCH, WRAP).apply { bottomMargin = dp(4) })
        // the board takes the full width of the screen and all remaining height
        page.addView(b, LinearLayout.LayoutParams(MATCH, 0, 1f))
        page.addView(controlsTop, LinearLayout.LayoutParams(MATCH, WRAP))
        page.addView(controlsBottom, LinearLayout.LayoutParams(MATCH, WRAP))

        show(page)
        applyGameTheme()
    }

    private fun sideName(white: Boolean) = if (white) "ฝ่ายขาว" else "ฝ่ายดำ"

    private fun confirmResign(b: ChessBoardView) {
        if (b.isGameOver) return
        val who = sideName(b.turnIsWhite)
        showPausingDialog(
            AlertDialog.Builder(this)
                .setTitle("ยอมแพ้?")
                .setMessage("$who (ฝ่ายที่ถึงตาเดิน) จะแพ้ทันที")
                .setPositiveButton("ยอมแพ้") { _, _ -> b.resign() }
                .setNegativeButton("เล่นต่อ", null)
        )
    }

    private fun offerDraw(b: ChessBoardView) {
        if (b.isGameOver) return
        if (!b.canOfferDraw) {
            Toast.makeText(this, "ขอเสมอได้หลังจากแต่ละฝ่ายเดินอย่างน้อย 1 ตา", Toast.LENGTH_SHORT).show()
            return
        }
        val asking = sideName(b.turnIsWhite)
        val answering = sideName(!b.turnIsWhite)
        showPausingDialog(
            AlertDialog.Builder(this)
                .setTitle("$asking ขอเสมอ")
                .setMessage("$answering ยอมรับข้อเสนอเสมอหรือไม่?")
                .setPositiveButton("ยอมรับเสมอ") { _, _ -> b.agreeDraw() }
                .setNegativeButton("ปฏิเสธ", null)
        )
    }

    /** Shows the Game Over window on top of the board. */
    private fun showGameOver(res: GameResult, st: TextView) {
        if (screen != Screen.GAME || overlay != null) return
        st.text = "■  จบเกม"
        Sfx.play(if (res.isDraw) Sfx.Id.DRAW else Sfx.Id.LOSE)
        val v = buildGameOver(
            res,
            currentSet = Prefs.pieceSet,
            onSetChange = { i ->
                Prefs.pieceSet = i
                board?.pieceSet = i
                board?.flashPieceSetChange()
            },
            onAgain = {
                dismissOverlay()
                board?.newGame()   // swaps colours
            },
            onMenu = { showMenu() }
        )
        overlay = v
        root.addView(v, FrameLayout.LayoutParams(MATCH, MATCH))
    }

    /** Re-tints the in-game chrome (status bar, buttons) for the current theme. */
    private fun applyGameTheme() {
        val a = accent()
        status?.background = panel(0xFF182022.toInt(), 0xFF080C0D.toInt(), a, 12)
        for (btn in gameButtons) btn.background = panel(0xFF20292B.toInt(), 0xFF0A0E0F.toInt(), a, 10)
        themeButton?.text = if (redTheme) "ธีมสี 🔴 แดง" else "ธีมสี 🟢 เขียว"
    }
}
