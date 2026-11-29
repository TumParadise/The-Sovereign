package com.thesovereign.chess

import android.app.Activity
import android.app.AlertDialog
import android.graphics.Color
import android.graphics.Typeface
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.Gravity
import android.view.View
import android.view.WindowInsets
import android.view.WindowManager
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import java.util.concurrent.Executors
import java.util.concurrent.Future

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
    private var classicTheme = false
    private var overlay: View? = null
    private var reportView: View? = null     // post-game report (on top of the Game Over window)
    private var lastRecord: GameRecord? = null
    private var promoOverlay: View? = null
    private var setupOverlay: View? = null   // bot-setup window on the menu
    private var setupLevel = 1               // 0 easy, 1 medium, 2 hard (last choice)
    private var setupSide = 0                // 0 white, 1 black, 2 random (last choice)

    // Bot-game configuration and its single offline search worker.
    private var botMode = false
    private var botPlayerWhite = true
    private var botLevel = BotLevel.MEDIUM
    private var botGeneration = 0
    private var botTask: Future<*>? = null
    private val botExecutor = Executors.newSingleThreadExecutor { task ->
        Thread(task, "SovereignBot").apply { isDaemon = true }
    }

    // the per-move clock stands still while a dialog is open or the app is in the background
    private var dialogOpen = false
    private var inBackground = false

    // total play-time clock for the whole game (hours / minutes / seconds since the game started)
    private val clockHandler = Handler(Looper.getMainLooper())
    private var clockView: TextView? = null
    private var elapsedMs = 0L
    private var lastClockTick = 0L
    private val clockTicker = object : Runnable {
        override fun run() {
            tickClock()
            if (screen == Screen.GAME) clockHandler.postDelayed(this, 1000L)
        }
    }

    private fun tickClock() {
        val now = SystemClock.elapsedRealtime()
        // stands still while a dialog is open, the app is in the background or the game is over
        val paused = dialogOpen || inBackground || board?.isGameOver == true
        if (!paused) elapsedMs += now - lastClockTick
        lastClockTick = now
        val total = elapsedMs / 1000L
        val h = total / 3600L
        val m = (total % 3600L) / 60L
        val sec = total % 60L
        clockView?.text = "⏱  เวลาที่เล่น  $h ชั่วโมง  $m นาที  $sec วินาที"
    }

    private fun resetElapsed() {
        elapsedMs = 0L
        lastClockTick = SystemClock.elapsedRealtime()
        tickClock()
    }

    private fun startClock() {
        clockHandler.removeCallbacks(clockTicker)
        resetElapsed()
        clockHandler.postDelayed(clockTicker, 1000L)
    }

    private fun stopClock() {
        clockHandler.removeCallbacks(clockTicker)
        clockView = null
    }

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

    private fun accent(): Int = accentOf(classicTheme)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Prefs.init(this)
        GameHistory.init(this)
        PieceBitmaps.init(this)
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

        classicTheme = Prefs.classicTheme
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
        lastClockTick = SystemClock.elapsedRealtime()
        syncTimerPause()
    }

    override fun onPause() {
        super.onPause()
        inBackground = true
        syncTimerPause()
        Sfx.stopAll()
    }

    override fun onDestroy() {
        stopClock()
        cancelBotWork()
        botExecutor.shutdownNow()
        super.onDestroy()
        Sfx.release()
    }

    @Suppress("DEPRECATION", "OVERRIDE_DEPRECATION")
    override fun onBackPressed() {
        when (screen) {
            Screen.SPLASH -> splash?.finish()
            Screen.GAME -> when {
                promoOverlay != null -> {}   // the promotion choice cannot be skipped
                reportView != null -> dismissReport()
                overlay != null -> showMenu()
                else -> confirmLeaveGame()
            }
            Screen.SETTINGS, Screen.ABOUT -> showMenu()
            Screen.MENU -> if (setupOverlay != null) dismissBotSetup() else super.onBackPressed()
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

    private fun dismissReport() {
        reportView?.let { root.removeView(it) }
        reportView = null
    }

    private fun showReport() {
        val rec = lastRecord ?: return
        dismissReport()
        val v = buildReport(
            rec, GameHistory.previous(rec),
            onBack = { dismissReport() },
            onSwap = {
                lastRecord = GameHistory.swapSeats(rec)
                showReport()
            }
        )
        // keep clear of the camera cut-out, same as the other screens
        v.setPadding(content.paddingLeft, content.paddingTop, content.paddingRight, content.paddingBottom)
        reportView = v
        // added to root (not content) so it sits above the Game Over window
        root.addView(v, FrameLayout.LayoutParams(MATCH, MATCH))
    }

    private fun dismissOverlay() {
        dismissReport()
        overlay?.let { root.removeView(it) }
        overlay = null
        dismissPromo()
        dismissBotSetup()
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
        stopClock()
        cancelBotWork()
        dismissOverlay()
        screen = Screen.MENU
        board = null
        classicTheme = Prefs.classicTheme
        backdrop.accent = accent()
        backdrop.running = true
        backdrop.running = false   // the menu has its own full-screen picture
        show(buildMenu(
            onLocal = { startGame() },
            onBot = { showBotSetup() },
            onSettings = { showSettings(0, true) },
            onAbout = { showAbout() }
        ))
    }

    /** Ask for the bot difficulty and the player's colour before creating a bot game. */
    private fun showBotSetup() {
        if (screen != Screen.MENU || setupOverlay != null) return
        val v = buildBotSetup(
            initialLevel = setupLevel,
            initialSide = setupSide,
            onStart = { lv, sd ->
                setupLevel = lv
                setupSide = sd
                dismissBotSetup()
                botLevel = when (lv) {
                    0 -> BotLevel.EASY
                    2 -> BotLevel.HARD
                    else -> BotLevel.MEDIUM
                }
                botPlayerWhite = when (sd) {
                    1 -> false
                    2 -> java.util.Random().nextBoolean()
                    else -> true
                }
                startGame(botMode = true, playerWhite = botPlayerWhite, level = botLevel)
            },
            onCancel = { dismissBotSetup() }
        )
        setupOverlay = v
        root.addView(v, FrameLayout.LayoutParams(MATCH, MATCH))
    }

    private fun dismissBotSetup() {
        setupOverlay?.let { root.removeView(it) }
        setupOverlay = null
    }

    private fun showSettings(scrollY: Int, fade: Boolean) {
        screen = Screen.SETTINGS
        classicTheme = Prefs.classicTheme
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

    private fun startGame(
        botMode: Boolean = false,
        playerWhite: Boolean = true,
        level: BotLevel = BotLevel.MEDIUM
    ) {
        cancelBotWork()
        this.botMode = botMode
        this.botPlayerWhite = playerWhite
        this.botLevel = level
        dismissOverlay()
        screen = Screen.GAME
        classicTheme = Prefs.classicTheme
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

        val b = ChessBoardView(this, { msg ->
            val icon = if (msg.startsWith("ฝ่ายขาว")) "♙" else "♟"
            st.text = if (botMode) "$icon  $msg  •  บอท ${level.thaiName}" else "$icon  $msg"
        }, botMode, playerWhite)
        b.setBackgroundColor(Color.TRANSPARENT)
        b.showHints = Prefs.hints
        b.showGuide = Prefs.guide
        b.shakeEnabled = Prefs.shake
        b.particlesEnabled = Prefs.particles
        b.glowEnabled = Prefs.pieceGlow
        b.glowColorBlackIdx = Prefs.glowColorBlack
        b.glowColorWhiteIdx = Prefs.glowColorWhite
        b.setThemeInstant(classicTheme)
        b.setTiltInstant(Prefs.perspective)
        b.onGameEnd = { res -> showGameOver(res, st) }
        b.onBotTurnReady = { beginBotTurn(b, playerWhite, level) }
        b.onPromotionNeeded = { white -> showPromotionPicker(white) }
        b.onPromotionClosed = { dismissPromo() }
        // per-move clock from Settings (10 s .. 30 min); off = unlimited thinking time
        b.fideRules = Prefs.fideRules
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
            classicTheme = !classicTheme
            Prefs.classicTheme = classicTheme
            b.setClassicTheme(classicTheme)
            applyGameTheme()
        }
        if (!botMode) addButton(controlsTop, "หมุน 180°") { b.rotateBoard() }
        addButton(controlsTop, "มุมมอง 2.5D/บน") { b.setTopView() }
        addButton(controlsBottom, "เริ่มเกมใหม่") {
            if (botMode) cancelBotWork()
            b.newGame()   // local mode swaps sides; bot mode keeps the player's colour
            resetElapsed()
        }
        addButton(controlsBottom, "ยอมแพ้") { confirmResign(b) }

        val clock = TextView(this).apply {
            textSize = 12f
            maxLines = 1
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            setPadding(dp(10), 0, dp(10), 0)
        }
        clockView = clock

        page.addView(topRow, LinearLayout.LayoutParams(MATCH, WRAP).apply { bottomMargin = dp(4) })
        page.addView(clock, LinearLayout.LayoutParams(MATCH, WRAP).apply { bottomMargin = dp(4) })
        // the board takes the full width of the screen and all remaining height
        page.addView(b, LinearLayout.LayoutParams(MATCH, 0, 1f))
        page.addView(controlsTop, LinearLayout.LayoutParams(MATCH, WRAP))
        page.addView(controlsBottom, LinearLayout.LayoutParams(MATCH, WRAP))

        show(page)
        applyGameTheme()
        startClock()
    }

    private fun sideName(white: Boolean) = if (white) "ฝ่ายขาว" else "ฝ่ายดำ"

    private fun confirmResign(b: ChessBoardView) {
        if (b.isGameOver) return
        val resigningWhite = if (botMode) botPlayerWhite else b.turnIsWhite
        val who = sideName(resigningWhite)
        showPausingDialog(
            AlertDialog.Builder(this)
                .setTitle("ยอมแพ้?")
                .setMessage("$who จะแพ้ทันที")
                .setPositiveButton("ยอมแพ้") { _, _ ->
                    if (botMode) cancelBotWork()
                    b.resign(resigningWhite)
                }
                .setNegativeButton("เล่นต่อ", null)
        )
    }

    /** Shows the Game Over window on top of the board. */
    private fun showGameOver(res: GameResult, st: TextView) {
        if (screen != Screen.GAME || overlay != null) return
        cancelBotWork()
        st.text = "■  จบเกม"
        Sfx.play(if (res.isDraw) Sfx.Id.DRAW else Sfx.Id.LOSE)
        board?.let { b ->
            tickClock()
            lastRecord = GameHistory.record(
                b.moveLog, res, b.fideRules, !botMode, botPlayerWhite, elapsedMs
            )
        }
        val v = buildGameOver(
            res,
            onAgain = {
                cancelBotWork()
                dismissOverlay()
                board?.newGame()   // local mode swaps colours; bot mode keeps the player's colour
                resetElapsed()
            },
            onMenu = { showMenu() },
            onReport = { showReport() }
        )
        overlay = v
        root.addView(v, FrameLayout.LayoutParams(MATCH, MATCH))
    }

    /** Start one offline bot turn after the board animation has settled. */
    private fun beginBotTurn(target: ChessBoardView, playerWhite: Boolean, level: BotLevel) {
        if (!botMode || target !== board || target.isGameOver || target.turnIsWhite == playerWhite) return
        if (botTask?.isDone == false) return
        val snapshot = target.botPositionSnapshot() ?: return
        val token = ++botGeneration
        target.setBotThinking(true)
        status?.text = "บอทกำลังคิด…"
        botTask = botExecutor.submit {
            try {
                // Keep the response human-readable even when the search itself is very fast.
                Thread.sleep(650L)
                val choice = BotEngine.chooseMove(snapshot, level, !playerWhite)
                runOnUiThread {
                    if (token != botGeneration || screen != Screen.GAME || target !== board) return@runOnUiThread
                    botTask = null
                    target.setBotThinking(false)
                    if (choice == null || !target.applyBotMove(choice)) {
                        status?.text = "บอทไม่พบตาเดิน"
                        Toast.makeText(this, "ไม่สามารถคำนวณตาเดินของบอทได้", Toast.LENGTH_SHORT).show()
                    }
                }
            } catch (_: InterruptedException) {
                Thread.currentThread().interrupt()
            } catch (_: Exception) {
                runOnUiThread {
                    if (token == botGeneration && target === board) {
                        botTask = null
                        target.setBotThinking(false)
                        status?.text = "เกิดข้อผิดพลาดในการคิดของบอท"
                    }
                }
            }
        }
    }

    /** Invalidate any pending result so an old search cannot move in a restarted / closed game. */
    private fun cancelBotWork() {
        botGeneration++
        botTask?.cancel(true)
        botTask = null
        board?.setBotThinking(false)
    }

    /** Re-tints the in-game chrome (status bar, buttons) for the current theme. */
    private fun applyGameTheme() {
        val a = accent()
        status?.background = panel(0xFF182022.toInt(), 0xFF080C0D.toInt(), a, 12)
        for (btn in gameButtons) btn.background = panel(0xFF20292B.toInt(), 0xFF0A0E0F.toInt(), a, 10)
        themeButton?.text = if (classicTheme) "ธีม ⚪ คลาสสิก" else "ธีม 🟢 เขียว"
    }
}
