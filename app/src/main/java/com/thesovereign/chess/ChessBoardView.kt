package com.thesovereign.chess

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

private const val PERS_TILT = 0.70f   // vertical squash of the 2.5D camera
private const val PA = 0.80f          // far-edge width factor of the 2.5D camera
private const val PB = 0.20f          // growth of width towards the near edge
private const val SPIN_MS = 750L
private const val INTRO_MS = 2300L

/**
 * Custom-drawn board with cyber-chrome pieces, neon frame and a full animation layer.
 *
 * Rules code (pseudoLegal, pathClear) is unchanged from the beta; 1.6 moved the move execution
 * into performMove() (shared by touch and the per-move timer) and added pawn-promotion choice.
 */
class ChessBoardView(
    context: Context,
    private val onStatus: (String) -> Unit,
    private val botMode: Boolean = false,
    private val playerWhite: Boolean = true
) : View(context) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val path = Path()
    private val path2 = Path()
    private val rect = RectF()
    private val board = Array(8) { arrayOfNulls<Piece>(8) }
    private var selected: Pair<Int, Int>? = null
    private var flipped = false
    private var classicTheme = false
    private var turnWhite = true
    private var botThinking = false
    private var botReadySent = false

    private data class Piece(val glyph: String, val white: Boolean, val kind: Char)

    private class MoveAnim(
        val piece: Piece, val fr: Int, val fc: Int, val tr: Int, val tc: Int,
        val captured: Piece?, val promo: Boolean, val start: Long, val dur: Long
    ) {
        var impacted = false
    }

    private class Dying(val piece: Piece, val r: Int, val c: Int, val start: Long)
    private class Pop(val r: Int, val c: Int, val start: Long)
    private class Item(
        val piece: Piece, val x: Float, val y: Float, val size: Float,
        val lift: Float, val alpha: Float, val glow: Float, val accent: Int
    )

    // ---- animation / effect state -------------------------------------------------------
    private val art = PieceArt()
    private val decor = SciFiDecor()
    private val particles = ParticleSystem()
    private val rings = ArrayList<Ring>()
    private val dying = ArrayList<Dying>()
    private val introLanded = BooleanArray(64)
    private var move: MoveAnim? = null
    private var pop: Pop? = null
    private var lastFrom: Pair<Int, Int>? = null
    private var lastTo: Pair<Int, Int>? = null
    private var introStart = 0L

    private var themeMix = 0f
    private var themeFrom = 0f
    private var themeTarget = 0f
    private var themeStart = -1L

    private var tiltMix = 0f          // 0 = top-down (like the reference), 1 = 2.5D camera
    private var tiltFrom = 0f
    private var tiltTarget = 0f
    private var tiltStart = -1L

    private var spinStart = -1L
    private var spinAngle = 0f
    private var spinC = 1f
    private var spinS = 0f

    private var shakeAmp = 0f
    private var shakeStart = 0L
    private var flashStart = -1L
    private var flashColor = 0

    private var selSeen: Pair<Int, Int>? = null
    private var selStart = 0L
    private var lastFrame = 0L
    private var unitPx = 40f

    // ---- user settings (set from the Settings screen) ------------------------------------
    var showHints = true
    var shakeEnabled = true
    var particlesEnabled = true

    /** Chase-light (ไฟไล่ตัวหมาก) on/off. */
    var glowEnabled: Boolean = true
        set(v) { field = v; chaseSideKey = null; invalidate() }

    /** Chase-light colour index (see [GLOW_COLORS]) for the black / white side. */
    var glowColorBlackIdx: Int = 0
        set(v) { field = v.coerceIn(0, GLOW_COLORS.size - 1); invalidate() }
    var glowColorWhiteIdx: Int = 2
        set(v) { field = v.coerceIn(0, GLOW_COLORS.size - 1); invalidate() }

    // ---- chase light (ไฟไล่ตัวหมากทีละตัวของฝั่งที่ถึงตาเดิน) ------------------------------
    private var chaseOrder: List<IntArray> = emptyList()
    private var chaseSideKey: Boolean? = null
    private var chaseCount = -1
    private var chaseIdx = 0
    private var chaseDir = 1
    private var chaseStepStart = 0L
    private var chaseStepMs = 150L

    private fun buildChaseOrder(white: Boolean): List<IntArray> {
        val list = ArrayList<IntArray>()
        for (r in 0..7) for (c in 0..7) {
            val p = board[r][c] ?: continue
            if (p.white == white) list.add(intArrayOf(r, c))
        }
        // left -> right as the player sees the board (screen column), then top -> bottom
        list.sortWith(
            compareBy(
                { if (flipped) 7 - it[1] else it[1] },
                { if (flipped) 7 - it[0] else it[0] }
            )
        )
        return list
    }

    /** Advances the ping-pong chase index; stops (and resets) while paused by move/promotion/game-end. */
    private fun updateChase(now: Long) {
        if (!glowEnabled || gameOver || promoPending != null || move != null || spinStart >= 0L) {
            chaseSideKey = null
            return
        }
        val order = buildChaseOrder(turnWhite)
        if (chaseSideKey != turnWhite || order.size != chaseCount) {
            chaseOrder = order
            chaseSideKey = turnWhite
            chaseCount = order.size
            chaseIdx = 0
            chaseDir = 1
            chaseStepStart = now
            chaseStepMs = if (order.size > 1) max(120L, (1200f / (2f * (order.size - 1))).toLong()) else 400L
        } else {
            chaseOrder = order
            if (order.size > 1 && now - chaseStepStart >= chaseStepMs) {
                chaseStepStart += chaseStepMs
                chaseIdx += chaseDir
                if (chaseIdx >= order.size - 1) { chaseIdx = order.size - 1; chaseDir = -1 }
                else if (chaseIdx <= 0) { chaseIdx = 0; chaseDir = 1 }
            }
        }
    }

    /** 0..1 chase brightness for the piece on [r],[c]: 1 on the lit piece, fading on the one it just left. */
    private fun chaseWeightFor(r: Int, c: Int, now: Long): Float {
        if (!glowEnabled || chaseSideKey == null) return 0f
        val idx = chaseOrder.indexOfFirst { it[0] == r && it[1] == c }
        if (idx < 0) return 0f
        if (idx == chaseIdx) return (0.85f + 0.15f * sin(now / 90f)).coerceIn(0f, 1f)
        val prevIdx = chaseIdx - chaseDir
        if (idx == prevIdx) {
            val f = Ease.clamp01((now - chaseStepStart).toFloat() / chaseStepMs)
            return (1f - f) * 0.55f
        }
        return 0f
    }

    // ---- game result state ---------------------------------------------------------------
    /** Called (on the UI thread) once the game has ended and the last animation has played. */
    var onGameEnd: ((GameResult) -> Unit)? = null
    private var gameOver = false
    private var plies = 0
    private var pendingResult: GameResult? = null
    private var pendingAt = 0L

    val isGameOver: Boolean get() = gameOver
    val turnIsWhite: Boolean get() = turnWhite
    /** Draw offers are allowed once each side has made at least one move (FIDE 5.2.3). */
    val canOfferDraw: Boolean get() = !gameOver && plies >= 2
    /** true when the white pieces are at the bottom of the screen. */
    fun bottomIsWhite(): Boolean = !flipped

    // ---- per-move timer ------------------------------------------------------------------
    /** Milliseconds allowed for each move; 0 = timer off. Setting it restarts the clock of the current turn. */
    var moveLimitMs: Long = 0L
        set(v) {
            field = max(0L, v)
            remainingMs = field
            lastTickSec = -1
        }

    /** Set by the activity while a dialog is open or the app is in the background: the clock stands still. */
    var timerPaused: Boolean = false

    private var remainingMs = 0L
    private var lastTimerNow = 0L
    private var lastTickSec = -1
    private var autoNoticeStart = -1L
    private val rnd = java.util.Random()

    // ---- pawn promotion ------------------------------------------------------------------
    /** Square of a pawn that reached the last rank and is waiting for the player to pick a piece. */
    private var promoPending: Pair<Int, Int>? = null
    private var promoNotified = false

    /** Called (UI thread) when the player must pick a piece; the argument is true for a white pawn. */
    var onPromotionNeeded: ((Boolean) -> Unit)? = null

    /** Called (UI thread) when the pick is made or cancelled (game over / new game / time out). */
    var onPromotionClosed: (() -> Unit)? = null

    /** Fired once the board is idle and it is the computer's turn. */
    var onBotTurnReady: (() -> Unit)? = null

    val isPromoting: Boolean get() = promoPending != null
    val isBotGame: Boolean get() = botMode
    val humanIsWhite: Boolean get() = playerWhite

    private val whiteGlyphs = mapOf('K' to "♔", 'Q' to "♕", 'R' to "♖", 'B' to "♗", 'N' to "♘", 'P' to "♙")
    private val blackGlyphs = mapOf('K' to "♚", 'Q' to "♛", 'R' to "♜", 'B' to "♝", 'N' to "♞", 'P' to "♟")

    private fun makePiece(kind: Char, white: Boolean): Piece =
        Piece((if (white) whiteGlyphs else blackGlyphs).getValue(kind), white, kind)

    companion object {
        /** Flips every new round so the two sides swap colours. First round: white at the bottom. */
        private var bottomBlack = true
    }

    init {
        isClickable = true
        newGame()
    }

    // ------------------------------------------------------------------- public controls

    fun setClassicTheme(classic: Boolean) {
        classicTheme = classic
        themeFrom = themeMix
        themeTarget = if (classic) 1f else 0f
        themeStart = SystemClock.uptimeMillis()
        invalidate()
    }

    /** Applies the theme immediately, without the colour fade (used when entering the game). */
    fun setThemeInstant(classic: Boolean) {
        classicTheme = classic
        themeMix = if (classic) 1f else 0f
        themeFrom = themeMix
        themeTarget = themeMix
        themeStart = -1L
        invalidate()
    }

    /** Sets the camera immediately: true = 2.5D perspective, false = top-down. */
    fun setTiltInstant(perspective: Boolean) {
        tiltMix = if (perspective) 1f else 0f
        tiltFrom = tiltMix
        tiltTarget = tiltMix
        tiltStart = -1L
        invalidate()
    }

    fun rotateBoard() {
        if (spinStart >= 0L) return
        Sfx.play(Sfx.Id.WHOOSH)
        spinStart = SystemClock.uptimeMillis()
        invalidate()
    }

    /** Toggles between the top-down view and the 2.5D camera (animated). */
    fun setTopView() {
        Sfx.play(Sfx.Id.WHOOSH)
        tiltFrom = tiltMix
        tiltTarget = if (tiltTarget < 0.5f) 1f else 0f
        tiltStart = SystemClock.uptimeMillis()
        invalidate()
    }

    fun newGame() {
        closePromotion()
        for (r in 0..7) for (c in 0..7) board[r][c] = null
        val back = listOf('R', 'N', 'B', 'Q', 'K', 'B', 'N', 'R')
        for (c in 0..7) {
            board[0][c] = Piece(blackGlyphs.getValue(back[c]), false, back[c])
            board[1][c] = Piece(blackGlyphs.getValue('P'), false, 'P')
            board[6][c] = Piece(whiteGlyphs.getValue('P'), true, 'P')
            board[7][c] = Piece(whiteGlyphs.getValue(back[c]), true, back[c])
        }
        selected = null
        turnWhite = true
        // Local games keep swapping the bottom colour. Bot games keep the player's colour fixed.
        gameOver = false
        pendingResult = null
        plies = 0
        remainingMs = moveLimitMs
        lastTimerNow = 0L
        lastTickSec = -1
        autoNoticeStart = -1L
        if (botMode) {
            flipped = !playerWhite
        } else {
            bottomBlack = !bottomBlack
            flipped = bottomBlack
        }
        botThinking = false
        botReadySent = false
        spinStart = -1L
        spinAngle = 0f
        Sfx.play(Sfx.Id.START)
        // visual reset + intro animation
        move = null
        pop = null
        lastFrom = null
        lastTo = null
        dying.clear()
        rings.clear()
        particles.clear()
        chaseSideKey = null
        for (i in 0 until 64) introLanded[i] = false
        introStart = SystemClock.uptimeMillis()
        onStatus(turnMsg())
        invalidate()
    }

    /** Status line: whose turn it is + which colour sits at the bottom of the screen. */
    private fun turnMsg(): String =
        (if (turnWhite) "ฝ่ายขาวถึงตาเดิน" else "ฝ่ายดำถึงตาเดิน") +
            "  •  ล่าง: " + (if (flipped) "ดำ" else "ขาว")

    // ------------------------------------------------------------------- theme colours

    private fun neon(): Int = lerpColor(0xFFA8F01C.toInt(), 0xFF3AA0FF.toInt(), themeMix)
    /** Light squares: lime in the green theme, white in the classic theme. */
    private fun limeTile(): Int = lerpColor(0xFF7DBA1A.toInt(), 0xFFE9E6DC.toInt(), themeMix)
    /** Dark squares: near-black in both themes (a touch lighter for the classic one). */
    private fun darkTile(): Int = lerpColor(0xFF0B0D0D.toInt(), 0xFF1B1C20.toInt(), themeMix)
    private fun captureColor(): Int = 0xFFFF4D4D.toInt()

    // ------------------------------------------------------------------- projection

    /** Board-plane (row, col in squares) -> screen, blending top-down and 2.5D cameras. */
    private fun basePoint(row: Float, col: Float): Pt {
        val w = width.toFloat()
        val h = height.toFloat()
        // the 8 files span the full screen width (edge to edge); the height guard only matters on very short views
        val unit = min(w / 8f, h * 0.96f / 10.15f)
        val tx = w / 2f + (col - 4f) * unit
        val ty = h / 2f + (row - 4f) * unit
        if (tiltMix <= 0.001f) return Pt(tx, ty)
        val u2 = unit
        val d = row / 8f
        val s = PA + PB * d
        val px = w / 2f + (col - 4f) * u2 * s
        val g = (PA * d + PB * d * d / 2f) / (PA + PB / 2f)
        val totalH = PERS_TILT * 8f * u2 * (PA + PB / 2f)
        val top = h / 2f - totalH / 2f + h * 0.03f
        val py = top + totalH * g
        return Pt(lerp(tx, px, tiltMix), lerp(ty, py, tiltMix))
    }

    /** Same as basePoint but rotated about the board centre by the current spin angle. */
    private fun vp(row: Float, col: Float): Pt {
        if (spinAngle == 0f) return basePoint(row, col)
        val dx = col - 4f
        val dy = row - 4f
        val rx = dx * spinC - dy * spinS
        val ry = dx * spinS + dy * spinC
        return basePoint(ry + 4f, rx + 4f)
    }

    private fun tilePath(row: Int, col: Int): Path {
        val a = vp(row.toFloat(), col.toFloat())
        val b = vp(row.toFloat(), col + 1f)
        val c = vp(row + 1f, col + 1f)
        val d = vp(row + 1f, col.toFloat())
        return Path().apply {
            moveTo(a.x, a.y); lineTo(b.x, b.y); lineTo(c.x, c.y); lineTo(d.x, d.y); close()
        }
    }

    /** Pixel centre of a logical (r, c) square; accepts fractional coordinates for animation. */
    private fun tileCenter(rF: Float, cF: Float): Pt {
        val vr = if (flipped) 7f - rF else rF
        val vc = if (flipped) 7f - cF else cF
        return vp(vr + 0.5f, vc + 0.5f)
    }

    private fun tileGeoSize(rF: Float, cF: Float): Float {
        val vr = if (flipped) 7f - rF else rF
        val vc = if (flipped) 7f - cF else cF
        val l = vp(vr + 0.5f, vc)
        val r = vp(vr + 0.5f, vc + 1f)
        val t = vp(vr, vc + 0.5f)
        val b = vp(vr + 1f, vc + 0.5f)
        return max(hypot(r.x - l.x, r.y - l.y), hypot(b.x - t.x, b.y - t.y))
    }

    private fun pieceTilt(): Float = lerp(1f, PERS_TILT, tiltMix)

    private fun addItem(
        list: ArrayList<Item>, p: Piece, rF: Float, cF: Float,
        lift: Float, scale: Float, alpha: Float, glow: Float, dx: Float = 0f,
        accentOverride: Int? = null
    ) {
        val ctr = tileCenter(rF, cF)
        val size = tileGeoSize(rF, cF) * 0.94f * scale
        val acc = accentOverride ?: pieceAccent(p.white)
        list.add(Item(p, ctr.x + dx, ctr.y, size, lift, alpha, glow, acc))
    }

    // ------------------------------------------------------------------- animation step

    private fun step(now: Long, dt: Float) {
        if (themeStart >= 0L) {
            val p = (now - themeStart) / 500f
            if (p >= 1f) { themeMix = themeTarget; themeStart = -1L }
            else themeMix = lerp(themeFrom, themeTarget, Ease.inOutCubic(p))
        }
        if (tiltStart >= 0L) {
            val p = (now - tiltStart) / 700f
            if (p >= 1f) { tiltMix = tiltTarget; tiltStart = -1L }
            else tiltMix = lerp(tiltFrom, tiltTarget, Ease.inOutCubic(p))
        }
        if (spinStart >= 0L) {
            val p = (now - spinStart) / SPIN_MS.toFloat()
            if (p >= 1f) {
                flipped = !flipped
                spinStart = -1L
                spinAngle = 0f
                if (!gameOver) onStatus(turnMsg())
            } else {
                spinAngle = PIF * Ease.inOutCubic(p)
            }
        }
        spinC = cos(spinAngle)
        spinS = sin(spinAngle)
        val a = basePoint(4f, 0f)
        val b = basePoint(4f, 1f)
        unitPx = max(8f, hypot(b.x - a.x, b.y - a.y))

        if (selected != selSeen) {
            selSeen = selected
            selStart = now
        }

        val m = move
        if (m != null) {
            val t = (now - m.start).toFloat() / m.dur
            if (!m.impacted && t >= 0.90f) {
                m.impacted = true
                onImpact(m, now)
            }
            if (t in 0.04f..0.96f) emitTrail(m, t)
            if (t >= 1f) {
                move = null
                if (m.promo) promoEffect(m.tr, m.tc, now)
            }
        }
        val pp = pop
        if (pp != null && now - pp.start > 700L) pop = null

        // a pawn is standing on the last rank: once its move has finished, ask which piece it becomes
        val pend = promoPending
        if (pend != null && move == null && !promoNotified && !gameOver) {
            promoNotified = true
            post {
                val pc = promoPending?.let { board[it.first][it.second] }
                if (pc != null) onPromotionNeeded?.invoke(pc.white)
            }
        }
        stepTimer(now)

        // Wait for the opening / move animation to finish before handing a snapshot to the bot.
        if (botMode && !gameOver && !botThinking && !botReadySent && turnWhite != playerWhite &&
            promoPending == null && move == null && spinStart < 0L && now - introStart >= INTRO_MS) {
            botReadySent = true
            post { onBotTurnReady?.invoke() }
        }

        var i = dying.size - 1
        while (i >= 0) {
            if (now - dying[i].start > 340L) dying.removeAt(i)
            i--
        }
        rings.removeAll { now - it.start > it.dur }
        particles.update(dt)
        updateChase(now)

        val pr = pendingResult
        if (pr != null && now >= pendingAt) {
            pendingResult = null
            post { onGameEnd?.invoke(pr) }
        }
    }

    /** Light show when a pawn becomes a new piece on [r],[c]. */
    private fun promoEffect(r: Int, c: Int, now: Long) {
        Sfx.play(Sfx.Id.PROMOTE)
        pop = Pop(r, c, now)
        val ctr = tileCenter(r.toFloat(), c.toFloat())
        val tl = pieceTilt()
        rings.add(Ring(ctr.x, ctr.y, unitPx * 0.5f, unitPx * 0.5f * tl, now, 650L, neon(), 2.6f))
        rings.add(Ring(ctr.x, ctr.y, unitPx * 0.3f, unitPx * 0.3f * tl, now + 90L, 650L, Color.WHITE, 3.2f))
        particles.burst(ctr.x, ctr.y, 22, unitPx * 1.2f, unitPx * 3.4f, 0.8f, unitPx * 0.07f,
            intArrayOf(neon(), Color.WHITE, neon()), 0f, false)
        flashColor = neon()
        flashStart = now
    }

    // ------------------------------------------------------------------- per-move timer

    private fun resetTurnTimer() {
        remainingMs = moveLimitMs
        lastTickSec = -1
    }

    /** Counts the current turn down; when it reaches zero a random legal move is played. */
    private fun stepTimer(now: Long) {
        val elapsed = if (lastTimerNow == 0L) 0L else (now - lastTimerNow).coerceIn(0L, 250L)
        lastTimerNow = now
        if (moveLimitMs <= 0L || gameOver || timerPaused) return
        // The bot always finishes its turn; the user's per-move clock is stopped on bot turns.
        if (botMode && turnWhite != playerWhite) return
        // the clock waits for the opening animation, the move/turn animations
        if (now - introStart < INTRO_MS || move != null || spinStart >= 0L) return
        remainingMs -= elapsed
        if (remainingMs > 0L) {
            val sec = ((remainingMs + 999L) / 1000L).toInt()
            if (remainingMs <= 5000L && sec != lastTickSec) {
                lastTickSec = sec
                Sfx.play(Sfx.Id.TICK)
            }
        } else {
            remainingMs = 0L
            autoMove(now)
        }
    }

    /** Time is up: the side to move gets a randomly chosen legal move (pawns promote to a queen). */
    private fun autoMove(now: Long) {
        selected = null
        autoNoticeStart = now
        if (promoPending != null) {
            choosePromotion('Q')
            return
        }
        val moves = ArrayList<IntArray>()
        for (r in 0..7) for (c in 0..7) {
            val p = board[r][c] ?: continue
            if (p.white != turnWhite) continue
            for (tr in 0..7) for (tc in 0..7) {
                if (pseudoLegal(p, r, c, tr, tc)) moves.add(intArrayOf(r, c, tr, tc))
            }
        }
        if (moves.isEmpty()) {
            resetTurnTimer()
            return
        }
        val m = moves[rnd.nextInt(moves.size)]
        performMove(m[0], m[1], m[2], m[3], 'Q')
    }

    private fun moveRC(m: MoveAnim, t: Float, out: FloatArray) {
        val e = Ease.inOutCubic(t)
        out[0] = m.fr + (m.tr - m.fr) * e
        out[1] = m.fc + (m.tc - m.fc) * e
    }

    private fun emitTrail(m: MoveAnim, t: Float) {
        val rc = FloatArray(2)
        moveRC(m, t, rc)
        val p = tileCenter(rc[0], rc[1])
        val col = neon()
        for (k in 0 until 2) {
            particles.emit(
                p.x, p.y,
                (particles.rand() - 0.5f) * unitPx * 1.6f, (particles.rand() - 0.5f) * unitPx * 1.6f,
                0.28f + 0.22f * particles.rand(), unitPx * (0.03f + 0.04f * particles.rand()), col
            )
        }
    }

    private fun onImpact(m: MoveAnim, now: Long) {
        val ctr = tileCenter(m.tr.toFloat(), m.tc.toFloat())
        val tl = pieceTilt()
        val cap = m.captured
        val u = unitPx
        rings.add(Ring(ctr.x, ctr.y, u * 0.5f, u * 0.5f * tl, now, 480L, neon(), 1.7f))
        rings.add(Ring(ctr.x, ctr.y, u * 0.3f, u * 0.3f * tl, now + 60L, 700L, withAlpha(neon(), 200), 2.5f))
        particles.burst(ctr.x, ctr.y, 8, u * 0.8f, u * 2.2f, 0.45f, u * 0.05f, intArrayOf(neon(), Color.WHITE), 0f, false)
        shakeStart = now
        shakeAmp = u * 0.07f
        Sfx.play(if (cap != null) Sfx.Id.CAPTURE else Sfx.Id.LAND)
        if (cap != null) {
            dying.add(Dying(cap, m.tr, m.tc, now))
            val cols = if (cap.white)
                intArrayOf(0xFFEFF4F5.toInt(), 0xFFB8C2C5.toInt(), neon())
            else
                intArrayOf(0xFF566166.toInt(), 0xFF1A1F21.toInt(), neon(), neon())
            particles.burst(ctr.x, ctr.y, 30, u * 1.0f, u * 4.2f, 0.85f, u * 0.10f, cols, u * 1.4f, true)
            rings.add(Ring(ctr.x, ctr.y, u * 0.4f, u * 0.4f * tl, now, 520L, captureColor(), 2.8f))
            shakeAmp = u * 0.20f
            flashColor = captureColor()
            flashStart = now
            if (cap.kind == 'K') {
                // the king fell: bigger shake and a pair of extra shock rings
                shakeAmp = u * 0.34f
                rings.add(Ring(ctr.x, ctr.y, u * 0.6f, u * 0.6f * tl, now + 120L, 900L, captureColor(), 3.4f))
                rings.add(Ring(ctr.x, ctr.y, u * 0.9f, u * 0.9f * tl, now + 260L, 1000L, Color.WHITE, 2.4f))
            }
        }
    }

    // ------------------------------------------------------------------- drawing

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        decor.build(w, h)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return
        val now = SystemClock.uptimeMillis()
        val dt = if (lastFrame == 0L) 0.016f else ((now - lastFrame).coerceIn(0L, 50L)) / 1000f
        lastFrame = now
        step(now, dt)
        val time = now / 1000f
        val accent = neon()
        val u = unitPx

        // camera shake
        var sx = 0f
        var sy = 0f
        val sp = (now - shakeStart) / 280f
        if (shakeEnabled && sp in 0f..1f && shakeAmp > 0f) {
            val k = (1f - sp) * shakeAmp
            sx = k * sin(now * 0.09f)
            sy = k * cos(now * 0.113f)
        }
        canvas.save()
        canvas.translate(sx, sy)

        decor.drawBackground(canvas, w, h, accent, time)
        decor.drawFrame(canvas, this::vp, u, accent, time, tiltMix, turnWhite != flipped, turnWhite == flipped)

        drawTiles(canvas, now, time, accent)
        if (showHints) drawHints(canvas, time, accent)
        drawRings(canvas, now)
        drawPieces(canvas, now, time, accent)
        if (particlesEnabled) particles.draw(canvas)
        canvas.restore()

        // full-screen flash on capture / promotion
        if (flashStart >= 0L) {
            val p = (now - flashStart) / 190f
            if (p in 0f..1f) {
                paint.shader = null
                paint.style = Paint.Style.FILL
                paint.color = withAlpha(flashColor, ((1f - p) * 55f).toInt())
                canvas.drawRect(0f, 0f, w, h, paint)
            } else if (p > 1f) flashStart = -1L
        }

        drawClocks(canvas, now, accent)

        // theme tag
        paint.style = Paint.Style.FILL
        paint.shader = null
        paint.color = withAlpha(accent, 190)
        paint.textAlign = Paint.Align.CENTER
        paint.textSize = min(w, h) * .030f
        paint.letterSpacing = 0.18f
        paint.typeface = android.graphics.Typeface.create("sans-serif-condensed", android.graphics.Typeface.BOLD)
        canvas.drawText(if (themeMix > 0.5f) "CLASSIC  •  THEME" else "GREEN  •  THEME", w / 2f, h * .985f, paint)
        paint.letterSpacing = 0f

        postInvalidateOnAnimation()
    }

    // ------------------------------------------------------------------- move clocks

    /** Two clock plates (above and below the frame); only the side to move counts down. */
    private fun drawClocks(canvas: Canvas, now: Long, accent: Int) {
        if (moveLimitMs <= 0L) return
        val u = unitPx
        val h = height.toFloat()
        val pillW = u * 3.6f
        val pillH = u * 0.64f
        val gap = u * 0.20f
        val top = vp(-1.0f, 4f)
        val bot = vp(9.0f, 4f)
        val topY = max(pillH / 2f + 2f, top.y - gap - pillH / 2f)
        val botY = min(h * 0.955f - pillH / 2f, bot.y + gap + pillH / 2f)
        val cx = width / 2f
        drawClock(canvas, cx, topY, pillW, pillH, flipped, now, accent)
        drawClock(canvas, cx, botY, pillW, pillH, !flipped, now, accent)

        // short notice after an automatic move
        if (autoNoticeStart >= 0L) {
            val p = (now - autoNoticeStart) / 1700f
            if (p >= 1f) {
                autoNoticeStart = -1L
            } else {
                val a = (min(1f, (1f - p) * 3f) * 255f).toInt()
                val ctr = vp(4f, 4f)
                paint.style = Paint.Style.FILL
                paint.shader = null
                paint.textAlign = Paint.Align.CENTER
                paint.typeface = android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.BOLD)
                paint.textSize = u * 0.5f
                val msg = "หมดเวลา! เดินให้อัตโนมัติ"
                val tw = paint.measureText(msg)
                rect.set(ctr.x - tw / 2f - u * 0.4f, ctr.y - u * 0.5f, ctr.x + tw / 2f + u * 0.4f, ctr.y + u * 0.4f)
                paint.color = withAlpha(0xFF050808.toInt(), (a * 0.85f).toInt())
                canvas.drawRoundRect(rect, u * 0.25f, u * 0.25f, paint)
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = max(1f, u * 0.03f)
                paint.color = withAlpha(captureColor(), a)
                canvas.drawRoundRect(rect, u * 0.25f, u * 0.25f, paint)
                paint.style = Paint.Style.FILL
                paint.color = withAlpha(Color.WHITE, a)
                canvas.drawText(msg, ctr.x, ctr.y + u * 0.17f, paint)
            }
        }
    }

    private fun drawClock(
        canvas: Canvas, cx: Float, cy: Float, pw: Float, ph: Float,
        white: Boolean, now: Long, accent: Int
    ) {
        val active = !gameOver && turnWhite == white
        val ms = if (active) remainingMs else moveLimitMs
        val secs = ((ms + 999L) / 1000L).toInt()
        val danger = active && remainingMs <= 5000L
        val blink = !danger || (now / 250L) % 2L == 0L
        val ink = if (danger) 0xFFFF4D4D.toInt() else if (active) Color.WHITE else 0xFF8E999B.toInt()

        rect.set(cx - pw / 2f, cy - ph / 2f, cx + pw / 2f, cy + ph / 2f)
        paint.shader = null
        paint.style = Paint.Style.FILL
        paint.color = if (active) 0xFF121A1C.toInt() else 0xFF0A0E0F.toInt()
        canvas.drawRoundRect(rect, ph * 0.3f, ph * 0.3f, paint)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = max(1f, ph * (if (active) 0.07f else 0.04f))
        paint.color = withAlpha(if (danger) 0xFFFF4D4D.toInt() else accent, if (active) 255 else 80)
        canvas.drawRoundRect(rect, ph * 0.3f, ph * 0.3f, paint)

        paint.style = Paint.Style.FILL
        paint.textAlign = Paint.Align.CENTER
        paint.typeface = android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.BOLD)
        paint.letterSpacing = 0f
        paint.textSize = ph * 0.40f
        paint.color = if (active) 0xFFB9C4C7.toInt() else 0xFF5F6B6E.toInt()
        canvas.drawText(if (white) "ฝ่ายขาว" else "ฝ่ายดำ", cx - pw * 0.25f, cy + ph * 0.14f, paint)

        if (blink) {
            paint.textSize = ph * 0.62f
            paint.color = ink
            val label = if (secs >= 60) "${secs / 60}:${(secs % 60).toString().padStart(2, '0')}" else "$secs"
            canvas.drawText(label, cx + pw * 0.24f, cy + ph * 0.22f, paint)
        }

        if (active && moveLimitMs > 0L) {
            val f = Ease.clamp01(remainingMs.toFloat() / moveLimitMs)
            val bh = ph * 0.09f
            val bl = rect.left + ph * 0.3f
            val br = rect.right - ph * 0.3f
            val by = rect.bottom - ph * 0.14f
            paint.color = withAlpha(Color.WHITE, 30)
            canvas.drawRect(bl, by - bh / 2f, br, by + bh / 2f, paint)
            paint.color = if (danger) 0xFFFF4D4D.toInt() else accent
            canvas.drawRect(bl, by - bh / 2f, bl + (br - bl) * f, by + bh / 2f, paint)
        }
    }

    private fun waveBoost(k: Float, now: Long): Float {
        var b = 0f
        val ip = (now - introStart) / 1000f
        if (ip < 1.9f) b = max(b, 1f - abs(k - (ip * 11f - 1f)) / 2.2f)
        val sp = ((now % 8000L) / 8000f) * 22f - 4f
        b = max(b, (1f - abs(k - sp) / 2.0f) * 0.55f)
        return Ease.clamp01(b)
    }

    private fun drawTiles(canvas: Canvas, now: Long, time: Float, accent: Int) {
        val limeC = limeTile()
        val darkC = darkTile()
        val sel = selected
        for (vr in 0..7) for (vc in 0..7) {
            val r = if (flipped) 7 - vr else vr
            val c = if (flipped) 7 - vc else vc
            val a = vp(vr.toFloat(), vc.toFloat())
            val b = vp(vr.toFloat(), vc + 1f)
            val cc = vp(vr + 1f, vc + 1f)
            val d = vp(vr + 1f, vc.toFloat())
            path.reset()
            path.moveTo(a.x, a.y); path.lineTo(b.x, b.y); path.lineTo(cc.x, cc.y); path.lineTo(d.x, d.y)
            path.close()
            val light = (r + c) % 2 == 0

            paint.style = Paint.Style.FILL
            paint.shader = null
            paint.color = if (light) limeC else darkC
            canvas.drawPath(path, paint)

            // upper-half sheen
            val ml = lerpPt(a, d, 0.5f)
            val mr = lerpPt(b, cc, 0.5f)
            path2.reset()
            path2.moveTo(a.x, a.y); path2.lineTo(b.x, b.y); path2.lineTo(mr.x, mr.y); path2.lineTo(ml.x, ml.y)
            path2.close()
            paint.color = Color.argb(if (light) 30 else 12, 255, 255, 255)
            canvas.drawPath(path2, paint)

            // brushed-metal streaks
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = max(1f, unitPx * 0.018f)
            for (i in 0..3) {
                val t0 = 0.12f + 0.22f * i
                val pl = lerpPt(a, d, t0)
                val pr = lerpPt(b, cc, min(0.96f, t0 + 0.12f))
                paint.color = if (light) {
                    if (i % 2 == 0) Color.argb(34, 255, 255, 255) else Color.argb(26, 0, 0, 0)
                } else Color.argb(16, 255, 255, 255)
                canvas.drawLine(pl.x, pl.y, pr.x, pr.y, paint)
            }

            // tile edge
            paint.strokeWidth = max(1f, unitPx * 0.022f)
            paint.color = if (light) Color.argb(110, 0, 0, 0) else withAlpha(accent, 38)
            canvas.drawPath(path, paint)
            paint.style = Paint.Style.FILL

            // last move marker
            val lf = lastFrom
            val lt = lastTo
            if ((lf != null && lf.first == r && lf.second == c) || (lt != null && lt.first == r && lt.second == c)) {
                paint.color = if (light) Color.argb(80, 255, 255, 255)
                else withAlpha(accent, (70 + 25 * sin(time * 4f)).toInt())
                canvas.drawPath(path, paint)
            }

            // wave of light (intro + idle scan)
            val boost = waveBoost((vr + vc).toFloat(), now)
            if (boost > 0.02f) {
                paint.color = if (light) Color.argb((boost * 85f).toInt(), 255, 255, 255)
                else withAlpha(accent, (boost * 110f).toInt())
                canvas.drawPath(path, paint)
            }

            // selected tile
            if (sel != null && sel.first == r && sel.second == c) {
                paint.color = withAlpha(accent, (70 + 35 * sin(time * 6f)).toInt())
                canvas.drawPath(path, paint)
                bracket(canvas, a, b, cc, d, ctrOf(a, b, cc, d), 0.10f, 0.34f, accent, unitPx * 0.06f)
            }
        }
    }

    private fun ctrOf(a: Pt, b: Pt, c: Pt, d: Pt): Pt =
        Pt((a.x + b.x + c.x + d.x) / 4f, (a.y + b.y + c.y + d.y) / 4f)

    private fun bracket(
        canvas: Canvas, a: Pt, b: Pt, c: Pt, d: Pt, ctr: Pt,
        inset: Float, len: Float, color: Int, width: Float
    ) {
        val cs = arrayOf(
            lerpPt(a, ctr, inset), lerpPt(b, ctr, inset), lerpPt(c, ctr, inset), lerpPt(d, ctr, inset)
        )
        paint.style = Paint.Style.STROKE
        paint.strokeCap = Paint.Cap.ROUND
        paint.shader = null
        for (pass in 0..1) {
            paint.strokeWidth = if (pass == 0) width * 2.6f else width
            paint.color = if (pass == 0) withAlpha(color, 70) else withAlpha(color, 255)
            for (i in 0 until 4) {
                val p = cs[i]
                val nx = cs[(i + 1) % 4]
                val pv = cs[(i + 3) % 4]
                canvas.drawLine(p.x, p.y, lerp(p.x, nx.x, len), lerp(p.y, nx.y, len), paint)
                canvas.drawLine(p.x, p.y, lerp(p.x, pv.x, len), lerp(p.y, pv.y, len), paint)
            }
        }
        paint.style = Paint.Style.FILL
    }

    /** Legal-destination markers for the selected piece (uses the existing pseudoLegal rules). */
    private fun drawHints(canvas: Canvas, time: Float, accent: Int) {
        val sel = selected ?: return
        val piece = board[sel.first][sel.second] ?: return
        val capCol = captureColor()
        val pulse = 0.5f + 0.5f * sin(time * 5f)
        for (r in 0..7) for (c in 0..7) {
            if (r == sel.first && c == sel.second) continue
            val target = board[r][c]
            if (target != null && target.white == piece.white) continue
            if (!pseudoLegal(piece, sel.first, sel.second, r, c)) continue
            val vr = if (flipped) 7 - r else r
            val vc = if (flipped) 7 - c else c
            val a = vp(vr.toFloat(), vc.toFloat())
            val b = vp(vr.toFloat(), vc + 1f)
            val cc = vp(vr + 1f, vc + 1f)
            val d = vp(vr + 1f, vc.toFloat())
            val ctr = ctrOf(a, b, cc, d)
            val hw = hypot(b.x - a.x, b.y - a.y) / 2f
            val hh = hypot(d.x - a.x, d.y - a.y) / 2f
            if (target == null) {
                val rx = hw * 0.20f * (1f + 0.18f * pulse)
                val ry = hh * 0.20f * (1f + 0.18f * pulse)
                paint.style = Paint.Style.FILL
                paint.shader = null
                paint.color = withAlpha(accent, 70)
                rect.set(ctr.x - rx * 2.1f, ctr.y - ry * 2.1f, ctr.x + rx * 2.1f, ctr.y + ry * 2.1f)
                canvas.drawOval(rect, paint)
                paint.color = withAlpha(accent, 235)
                rect.set(ctr.x - rx, ctr.y - ry, ctr.x + rx, ctr.y + ry)
                canvas.drawOval(rect, paint)
                paint.color = Color.argb(220, 255, 255, 255)
                rect.set(ctr.x - rx * 0.35f, ctr.y - ry * 0.35f, ctr.x + rx * 0.35f, ctr.y + ry * 0.35f)
                canvas.drawOval(rect, paint)
            } else {
                path.reset()
                path.moveTo(a.x, a.y); path.lineTo(b.x, b.y); path.lineTo(cc.x, cc.y); path.lineTo(d.x, d.y)
                path.close()
                paint.style = Paint.Style.FILL
                paint.color = withAlpha(capCol, (40 + 40 * pulse).toInt())
                canvas.drawPath(path, paint)
                bracket(canvas, a, b, cc, d, ctr, 0.06f + 0.04f * pulse, 0.30f, capCol, unitPx * 0.06f)
            }
        }
    }

    private fun drawRings(canvas: Canvas, now: Long) {
        paint.style = Paint.Style.STROKE
        paint.shader = null
        for (g in rings) {
            val p = (now - g.start).toFloat() / g.dur
            if (p < 0f || p >= 1f) continue
            val e = Ease.outCubic(p)
            val k = 0.35f + g.grow * e
            rect.set(g.x - g.rx * k, g.y - g.ry * k, g.x + g.rx * k, g.y + g.ry * k)
            paint.strokeWidth = unitPx * 0.09f * (1f - p) + 1f
            paint.color = withAlpha(g.color, ((1f - p) * 70f).toInt())
            canvas.drawOval(rect, paint)
            paint.strokeWidth = unitPx * 0.035f * (1f - p) + 1f
            paint.color = withAlpha(g.color, ((1f - p) * 235f).toInt())
            canvas.drawOval(rect, paint)
        }
        paint.style = Paint.Style.FILL
    }

    private fun drawPieces(canvas: Canvas, now: Long, time: Float, accent: Int) {
        val items = ArrayList<Item>(40)
        val mv = move
        val sel = selected
        val introOn = now - introStart < INTRO_MS
        val pp = pop

        for (r in 0..7) for (c in 0..7) {
            val pc = board[r][c] ?: continue
            if (mv != null && mv.tr == r && mv.tc == c) {
                val cap = mv.captured
                if (cap != null && !mv.impacted) addItem(items, cap, r.toFloat(), c.toFloat(), 0f, 1f, 1f, 0f)
                continue
            }
            var lift = 0f
            var scale = 1f
            var alpha = 1f
            var glow = 0f
            if (introOn) {
                val delay = c * 40L + (if (pc.white) 7 - r else r) * 70L
                val p = (now - introStart - delay) / 700f
                if (p < 0f) continue
                if (p < 1f) {
                    lift = (1f - Ease.outBounce(p)) * 2.4f
                    alpha = Ease.clamp01(p * 3f)
                    glow = 1f - p
                    val idx = r * 8 + c
                    if (p >= 0.36f && !introLanded[idx]) {
                        introLanded[idx] = true
                        val ctr = tileCenter(r.toFloat(), c.toFloat())
                        rings.add(Ring(ctr.x, ctr.y, unitPx * 0.35f, unitPx * 0.35f * pieceTilt(), now, 420L, neon(), 1.4f))
                        particles.burst(ctr.x, ctr.y, 4, unitPx * 0.5f, unitPx * 1.4f, 0.4f, unitPx * 0.04f,
                            intArrayOf(neon(), Color.WHITE), 0f, false)
                    }
                }
            }
            if (sel != null && sel.first == r && sel.second == c) {
                val p = Ease.outBack((now - selStart) / 180f)
                lift = 0.16f * p + 0.025f * sin(time * 5f)
                glow = 1f
            }
            if (pp != null && pp.r == r && pp.c == c) {
                val p = (now - pp.start) / 600f
                scale = 0.4f + 0.6f * Ease.outBack(p)
                lift = 0.5f * (1f - Ease.clamp01(p))
                glow = 1f - Ease.clamp01(p)
            }
            var accentOverride: Int? = null
            if (pc.white == turnWhite) {
                val w = chaseWeightFor(r, c, now)
                if (w > 0.01f) {
                    val cc = glowColor(if (pc.white) glowColorWhiteIdx else glowColorBlackIdx)
                    accentOverride = lerpColor(pieceAccent(pc.white), cc, w.coerceIn(0f, 1f))
                    glow = max(glow, w * 0.95f)
                }
            }
            addItem(items, pc, r.toFloat(), c.toFloat(), lift, scale, alpha, glow, 0f, accentOverride)
        }

        // pieces that were just captured: swell, glitch and fade
        for (dy in dying) {
            val p = (now - dy.start) / 320f
            if (p >= 1f) continue
            val jitter = sin((now - dy.start) * 0.09f) * unitPx * 0.06f * (1f - p)
            addItem(items, dy.piece, dy.r.toFloat(), dy.c.toFloat(), 0.25f * p, 1f + 0.35f * p, 1f - p, 1f, jitter)
        }

        // promotion light beam
        if (pp != null) {
            val p = Ease.clamp01((now - pp.start) / 600f)
            val ctr = tileCenter(pp.r.toFloat(), pp.c.toFloat())
            val bw = unitPx * 0.55f * (1f - 0.6f * p)
            val bh = unitPx * 2.6f
            paint.style = Paint.Style.FILL
            paint.shader = LinearGradient(
                0f, ctr.y, 0f, ctr.y - bh,
                withAlpha(Color.WHITE, ((1f - p) * 170f).toInt()), withAlpha(neon(), 0), Shader.TileMode.CLAMP
            )
            canvas.drawRect(ctr.x - bw / 2f, ctr.y - bh, ctr.x + bw / 2f, ctr.y, paint)
            paint.shader = null
        }

        // the moving piece (with afterimages)
        if (mv != null) {
            val t = ((now - mv.start).toFloat() / mv.dur).coerceIn(0f, 1f)
            val knight = mv.piece.kind == 'N'
            val maxLift = if (knight) 0.95f else 0.30f
            val rc = FloatArray(2)
            for (g in 2 downTo 1) {
                val tg = t - 0.07f * g
                if (tg > 0.04f && t < 0.97f) {
                    moveRC(mv, tg, rc)
                    val liftG = sin(PIF * tg) * maxLift
                    addItem(items, mv.piece, rc[0], rc[1], liftG, 1f, if (g == 1) 0.26f else 0.12f, 1f)
                }
            }
            moveRC(mv, t, rc)
            val arc = sin(PIF * t)
            addItem(items, mv.piece, rc[0], rc[1], arc * maxLift, 1f + 0.10f * arc, 1f, 1f)
        }

        items.sortBy { it.y }
        val tilt = pieceTilt()
        // moving piece / ghosts were added last but are sorted by depth with the others.
        for (item in items) {
            art.draw(canvas, item.piece.kind, item.piece.white, item.x, item.y, item.size,
                tilt, item.lift, item.alpha, item.glow, time, item.accent)
        }
    }

    // ------------------------------------------------------------------- touch handling

    private fun findSquare(x: Float, y: Float): Pair<Int, Int>? {
        // Polygon hit testing makes touch selection follow the perspective tiles.
        for (vr in 0..7) for (vc in 0..7) {
            val path = tilePath(vr, vc)
            val bounds = android.graphics.RectF()
            path.computeBounds(bounds, true)
            if (!bounds.contains(x, y)) continue
            val pts = listOf(vp(vr.toFloat(), vc.toFloat()),
                vp(vr.toFloat(), vc + 1f), vp(vr + 1f, vc + 1f),
                vp(vr + 1f, vc.toFloat()))
            var inside = true
            var sign = 0
            for (i in pts.indices) {
                val a = pts[i]
                val b = pts[(i + 1) % pts.size]
                val cross = (b.x - a.x) * (y - a.y) - (b.y - a.y) * (x - a.x)
                if (abs(cross) > 0.5f) {
                    val s = if (cross > 0) 1 else -1
                    if (sign != 0 && sign != s) inside = false
                    sign = s
                }
            }
            if (inside) {
                val r = if (flipped) 7 - vr else vr
                val c = if (flipped) 7 - vc else vc
                return Pair(r, c)
            }
        }
        return null
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.action != MotionEvent.ACTION_UP) return true
        if (gameOver) return true          // game finished: board is locked
        if (spinStart >= 0L) return true   // board is turning; ignore taps
        if (promoPending != null) return true   // waiting for the promotion choice
        if (botThinking || (botMode && turnWhite != playerWhite)) return true
        val square = findSquare(event.x, event.y) ?: return true
        val r = square.first
        val c = square.second
        val target = board[r][c]
        val from = selected
        if (from == null) {
            if (target != null && target.white == turnWhite) {
                selected = Pair(r, c)
                Sfx.play(Sfx.Id.SELECT)
            }
        } else if (from == Pair(r, c)) {
            selected = null
        } else {
            val piece = board[from.first][from.second]
            if (target != null && target.white == turnWhite) {
                selected = Pair(r, c)
                Sfx.play(Sfx.Id.SELECT)
            } else if (piece != null && pseudoLegal(piece, from.first, from.second, r, c)) {
                performMove(from.first, from.second, r, c, null)
            } else {
                selected = null
            }
        }
        invalidate()
        return true
    }

    /**
     * Plays a move that has already been checked with pseudoLegal (used by both touch and the timer).
     * [promoteTo] = piece letter to promote to; null = ask the player when a pawn reaches the last rank.
     */
    private fun performMove(fr: Int, fc: Int, r: Int, c: Int, promoteTo: Char?) {
        val piece = board[fr][fc] ?: return
        val target = board[r][c]
        val reachesEnd = piece.kind == 'P' && (r == 0 || r == 7)
        // taking the king ends the game at once, so there is nothing to choose in that case
        val askPlayer = reachesEnd && promoteTo == null && target?.kind != 'K'
        val direct = reachesEnd && !askPlayer
        val choice = if (promoteTo == 'R' || promoteTo == 'B' || promoteTo == 'N') promoteTo else 'Q'

        board[fr][fc] = null
        board[r][c] = if (direct) makePiece(choice, piece.white) else piece
        // visuals only: animate the move that was just made
        startMoveAnim(piece, fr, fc, r, c, target, direct)
        selected = null
        plies++
        if (askPlayer) {
            // the turn passes after the player has chosen (see choosePromotion)
            promoPending = Pair(r, c)
            promoNotified = false
            return
        }
        endTurn(target)
    }

    /** Hands the move to the other side and checks whether the game is over. */
    private fun endTurn(captured: Piece?) {
        turnWhite = !turnWhite
        botReadySent = false
        resetTurnTimer()
        if (captured != null && captured.kind == 'K') {
            // capturing the king ends the game at once: the owner of that king loses
            finishGame(GameResult(EndKind.KING_CAPTURED, captured.white), 1000L)
        } else {
            onStatus(turnMsg())
            if (insufficientMaterial()) finishGame(GameResult(EndKind.INSUFFICIENT, null), 500L)
            else if (!hasAnyMove(turnWhite)) finishGame(GameResult(EndKind.NO_MOVES, turnWhite), 500L)
        }
    }

    /** The player picked Q / R / B / N for the pawn waiting on the last rank. */
    fun choosePromotion(kind: Char) {
        val pos = promoPending ?: return
        val old = board[pos.first][pos.second]
        val k = if (kind == 'R' || kind == 'B' || kind == 'N') kind else 'Q'
        closePromotion()
        if (old != null) {
            board[pos.first][pos.second] = makePiece(k, old.white)
            promoEffect(pos.first, pos.second, SystemClock.uptimeMillis())
        }
        endTurn(null)
        invalidate()
    }

    private fun closePromotion() {
        if (promoPending == null && !promoNotified) return
        promoPending = null
        promoNotified = false
        post { onPromotionClosed?.invoke() }
    }

    private fun startMoveAnim(piece: Piece, fr: Int, fc: Int, tr: Int, tc: Int, captured: Piece?, promo: Boolean) {
        val dist = max(abs(tr - fr), abs(tc - fc))
        val dur = if (piece.kind == 'N') 560L else (250L + 70L * dist).coerceAtMost(620L)
        Sfx.play(Sfx.Id.SLIDE)
        move = MoveAnim(piece, fr, fc, tr, tc, captured, promo, SystemClock.uptimeMillis(), dur)
        lastFrom = Pair(fr, fc)
        lastTo = Pair(tr, tc)
        pop = null
    }

    // ------------------------------------------------------------------- game end rules

    /** Marks the game as finished; the result is delivered after the last move animation. */
    private fun finishGame(result: GameResult, extraMs: Long) {
        if (gameOver) return
        gameOver = true
        closePromotion()
        selected = null
        val now = SystemClock.uptimeMillis()
        val m = move
        val afterMove = if (m != null) m.start + m.dur + extraMs else now
        pendingResult = result
        pendingAt = max(now + 250L, afterMove)
        invalidate()
    }

    /** The side to move gives up (FIDE 5.1.2). Bot mode may specify the human side instead. */
    fun resign(resigningSideWhite: Boolean? = null) {
        if (gameOver) return
        finishGame(GameResult(EndKind.RESIGN, resigningSideWhite ?: turnWhite), 300L)
    }

    /** Marks the UI as locked while the offline worker searches. */
    fun setBotThinking(thinking: Boolean) {
        botThinking = thinking
        invalidate()
    }

    /** Deep, immutable-enough snapshot for the background search thread. */
    internal fun botPositionSnapshot(): BotPosition? {
        if (!botMode || gameOver || move != null || promoPending != null) return null
        val copy = Array(8) { r -> Array<BotPiece?>(8) { c ->
            board[r][c]?.let { BotPiece(it.white, it.kind) }
        } }
        return BotPosition(copy, turnWhite)
    }

    /** Applies a move returned by BotEngine after validating it against the live board. */
    internal fun applyBotMove(botMove: BotMove): Boolean {
        if (!botMode || gameOver || turnWhite == playerWhite || move != null || promoPending != null) return false
        val piece = board[botMove.fromRow][botMove.fromCol] ?: return false
        if (piece.white != turnWhite || !pseudoLegal(piece, botMove.fromRow, botMove.fromCol, botMove.toRow, botMove.toCol)) return false
        performMove(botMove.fromRow, botMove.fromCol, botMove.toRow, botMove.toCol, botMove.promotion)
        invalidate()
        return true
    }

    /** Both players agreed to a draw (FIDE 5.2.3). */
    fun agreeDraw() {
        if (gameOver) return
        finishGame(GameResult(EndKind.AGREED, null), 300L)
    }

    /** True if [white] has at least one move available. */
    private fun hasAnyMove(white: Boolean): Boolean {
        for (r in 0..7) for (c in 0..7) {
            val p = board[r][c] ?: continue
            if (p.white != white) continue
            for (tr in 0..7) for (tc in 0..7) {
                if (pseudoLegal(p, r, c, tr, tc)) return true
            }
        }
        return false
    }

    /** Each side has exactly 1 piece left (only the two kings): nobody can capture a king, draw at once. */
    private fun insufficientMaterial(): Boolean {
        var whites = 0
        var blacks = 0
        for (r in 0..7) for (c in 0..7) {
            val p = board[r][c] ?: continue
            if (p.white) whites++ else blacks++
        }
        return whites == 1 && blacks == 1
    }

    // ------------------------------------------------------------------- rules (unchanged)

    private fun pseudoLegal(p: Piece, fr: Int, fc: Int, tr: Int, tc: Int): Boolean {
        val dr = tr - fr
        val dc = tc - fc
        if (dr == 0 && dc == 0) return false
        val target = board[tr][tc]
        if (target != null && target.white == p.white) return false
        val adr = kotlin.math.abs(dr)
        val adc = kotlin.math.abs(dc)
        return when (p.kind) {
            'P' -> {
                val dir = if (p.white) -1 else 1
                if (dc == 0 && target == null && dr == dir) true
                else if (dc == 0 && target == null && dr == 2 * dir && fr == if (p.white) 6 else 1)
                    board[fr + dir][fc] == null
                else adc == 1 && dr == dir && target != null
            }
            'N' -> (adr == 2 && adc == 1) || (adr == 1 && adc == 2)
            'K' -> maxOf(adr, adc) == 1
            'B' -> adr == adc && pathClear(fr, fc, tr, tc)
            'R' -> (dr == 0 || dc == 0) && pathClear(fr, fc, tr, tc)
            'Q' -> (adr == adc || dr == 0 || dc == 0) && pathClear(fr, fc, tr, tc)
            else -> false
        }
    }

    private fun pathClear(fr: Int, fc: Int, tr: Int, tc: Int): Boolean {
        val sr = (tr - fr).compareTo(0)
        val sc = (tc - fc).compareTo(0)
        var r = fr + sr
        var c = fc + sc
        while (r != tr || c != tc) {
            if (board[r][c] != null) return false
            r += sr
            c += sc
        }
        return true
    }
}
