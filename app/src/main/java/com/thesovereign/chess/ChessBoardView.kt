package com.thesovereign.chess

import android.content.Context
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.view.MotionEvent
import android.view.View
import kotlin.math.abs
import kotlin.math.min

/**
 * Custom-drawn 2.5D board. The perspective is rendered in Canvas so no external
 * assets or game-engine dependency is required. The board rules remain beta.
 */
class ChessBoardView(context: Context, private val onStatus: (String) -> Unit) : View(context) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val board = Array(8) { arrayOfNulls<Piece>(8) }
    private var selected: Pair<Int, Int>? = null
    private var flipped = false
    private var redTheme = false
    private var topView = false
    private var turnWhite = true

    private data class Piece(val glyph: String, val white: Boolean, val kind: Char)
    private data class Pt(val x: Float, val y: Float)

    init {
        isClickable = true
        newGame()
    }

    fun setRedTheme(red: Boolean) { redTheme = red; invalidate() }
    fun rotateBoard() { flipped = !flipped; invalidate() }
    fun setTopView() { topView = !topView; invalidate() }

    fun newGame() {
        for (r in 0..7) for (c in 0..7) board[r][c] = null
        val back = listOf('R','N','B','Q','K','B','N','R')
        val whiteGlyphs = mapOf('K' to "♔", 'Q' to "♕", 'R' to "♖", 'B' to "♗", 'N' to "♘", 'P' to "♙")
        val blackGlyphs = mapOf('K' to "♚", 'Q' to "♛", 'R' to "♜", 'B' to "♝", 'N' to "♞", 'P' to "♟")
        for (c in 0..7) {
            board[0][c] = Piece(blackGlyphs.getValue(back[c]), false, back[c])
            board[1][c] = Piece(blackGlyphs.getValue('P'), false, 'P')
            board[6][c] = Piece(whiteGlyphs.getValue('P'), true, 'P')
            board[7][c] = Piece(whiteGlyphs.getValue(back[c]), true, back[c])
        }
        selected = null
        turnWhite = true
        onStatus("ฝ่ายขาวถึงตาเดิน")
        invalidate()
    }

    private fun accent(): Int = if (redTheme) 0xFFED1C24.toInt() else 0xFF76B900.toInt()
    private fun boardLight(): Int = if (redTheme) 0xFFE9B8BB.toInt() else 0xFFDCE9D1.toInt()
    private fun boardDark(): Int = if (redTheme) 0xFF68131B.toInt() else 0xFF172B1B.toInt()

    private fun point(row: Float, col: Float): Pt {
        val w = width.toFloat()
        val h = height.toFloat()
        if (topView) {
            val side = min(w * 0.88f, h * 0.78f)
            val x0 = (w - side) / 2f
            val y0 = (h - side) / 2f
            return Pt(x0 + side * col / 8f, y0 + side * row / 8f)
        }
        val boardW = min(w * 0.94f, h * 1.08f)
        val yTop = h * 0.12f
        val yBottom = h * 0.82f
        val depth = row / 8f
        val rowScale = 0.70f + depth * 0.30f
        val cellW = boardW / 8f
        val x = w / 2f + (col - 4f) * cellW * rowScale + (col / 8f - 0.5f) * cellW * 0.12f
        val y = yTop + (yBottom - yTop) * (row / 8f) + h * 0.025f * depth
        return Pt(x, y)
    }

    private fun tilePath(row: Int, col: Int): Path {
        val a = point(row.toFloat(), col.toFloat())
        val b = point(row.toFloat(), col + 1f)
        val c = point(row + 1f, col + 1f)
        val d = point(row + 1f, col.toFloat())
        return Path().apply {
            moveTo(a.x, a.y); lineTo(b.x, b.y); lineTo(c.x, c.y); lineTo(d.x, d.y); close()
        }
    }

    private fun center(row: Int, col: Int): Pt {
        val a = point(row + 0.5f, col + 0.5f)
        return a
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return
        val accent = accent()

        // Deep background panel and ambient glow.
        paint.shader = LinearGradient(0f, 0f, w, h,
            intArrayOf(0xFF10191B.toInt(), 0xFF050708.toInt(), 0xFF101014.toInt()),
            null, Shader.TileMode.CLAMP)
        canvas.drawRoundRect(RectF(2f, 2f, w - 2f, h - 2f), 22f, 22f, paint)
        paint.shader = null
        paint.color = accent
        paint.alpha = 35
        canvas.drawCircle(w / 2f, h * 0.5f, min(w, h) * 0.46f, paint)
        paint.alpha = 255

        // Board shadow, raised metallic plinth and illuminated edge.
        val corners = listOf(point(0f, 0f), point(0f, 8f), point(8f, 8f), point(8f, 0f))
        val base = Path().apply {
            moveTo(corners[0].x - 7f, corners[0].y + 8f)
            lineTo(corners[1].x + 7f, corners[1].y + 8f)
            lineTo(corners[2].x + 9f, corners[2].y + 17f)
            lineTo(corners[3].x - 9f, corners[3].y + 17f)
            close()
        }
        paint.setShadowLayer(18f, 0f, 10f, 0xCC000000.toInt())
        paint.color = 0xFF030405.toInt()
        canvas.drawPath(base, paint)
        paint.clearShadowLayer()
        paint.shader = LinearGradient(0f, h * .2f, w, h,
            intArrayOf(accent, 0xFF25282B.toInt(), accent), null, Shader.TileMode.CLAMP)
        canvas.drawPath(base, paint)
        paint.shader = null

        val frame = Path().apply {
            moveTo(corners[0].x - 3f, corners[0].y - 3f)
            lineTo(corners[1].x + 3f, corners[1].y - 3f)
            lineTo(corners[2].x + 3f, corners[2].y + 3f)
            lineTo(corners[3].x - 3f, corners[3].y + 3f)
            close()
        }
        paint.color = accent
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 3.5f
        paint.setShadowLayer(10f, 0f, 0f, accent)
        canvas.drawPath(frame, paint)
        paint.clearShadowLayer()
        paint.style = Paint.Style.FILL

        // Individual tiles use gradients and bevel highlights for a 2.5D surface.
        for (vr in 0..7) for (vc in 0..7) {
            val r = if (flipped) 7 - vr else vr
            val c = if (flipped) 7 - vc else vc
            val path = tilePath(vr, vc)
            val light = (r + c) % 2 == 0
            val topColor = if (light) boardLight() else boardDark()
            val bottomColor = if (light) 0xFF87958A.toInt() else 0xFF080D0A.toInt()
            paint.shader = LinearGradient(0f, point(vr + 0.5f, vc + 0.5f).y,
                0f, point(vr + 1f, vc + 0.5f).y,
                intArrayOf(topColor, bottomColor), null, Shader.TileMode.CLAMP)
            canvas.drawPath(path, paint)
            paint.shader = null
            paint.color = 0x55FFFFFF.toInt()
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 0.7f
            canvas.drawPath(path, paint)
            paint.style = Paint.Style.FILL

            if (selected == Pair(r, c)) {
                paint.color = 0x8878DFFF.toInt()
                canvas.drawPath(path, paint)
                paint.color = 0xFFB9F5FF.toInt()
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = 2f
                canvas.drawPath(path, paint)
                paint.style = Paint.Style.FILL
            }
            val piece = board[r][c] ?: continue
            val p = center(vr, vc)
            val perspectiveScale = if (topView) 1f else 0.70f + (vr / 7f) * 0.30f
            val tileWidth = abs(point(vr + .5f, vc + 1f).x - point(vr + .5f, vc.toFloat()).x)
            val pieceSize = tileWidth * 0.77f * perspectiveScale

            // Elliptical pedestal and cast shadow beneath each chess piece.
            paint.color = 0xAA000000.toInt()
            canvas.drawOval(RectF(p.x - pieceSize * .34f + 2f, p.y - pieceSize * .02f + 4f,
                p.x + pieceSize * .34f + 2f, p.y + pieceSize * .18f + 4f), paint)
            paint.shader = LinearGradient(p.x - pieceSize * .35f, p.y, p.x + pieceSize * .35f, p.y,
                intArrayOf(accent, 0xFF17191B.toInt(), accent), null, Shader.TileMode.CLAMP)
            canvas.drawOval(RectF(p.x - pieceSize * .34f, p.y - pieceSize * .05f,
                p.x + pieceSize * .34f, p.y + pieceSize * .15f), paint)
            paint.shader = null

            // Glossy metallic glyph body with a dark outline and colored highlight.
            paint.textAlign = Paint.Align.CENTER
            paint.textSize = pieceSize
            paint.typeface = android.graphics.Typeface.create("serif", android.graphics.Typeface.BOLD)
            paint.color = 0xFF000000.toInt()
            paint.setShadowLayer(5f, 1f, 4f, 0xCC000000.toInt())
            canvas.drawText(piece.glyph, p.x + 1.5f, p.y + pieceSize * .34f + 2f, paint)
            paint.clearShadowLayer()
            paint.color = if (piece.white) 0xFFF8FAF5.toInt() else 0xFF111416.toInt()
            canvas.drawText(piece.glyph, p.x, p.y + pieceSize * .32f, paint)
            paint.color = if (piece.white) accent else 0xFFFF5258.toInt()
            paint.textSize = pieceSize * .30f
            canvas.drawText("◆", p.x, p.y + pieceSize * .38f, paint)
        }

        // Small theme badge integrated into the lower edge of the board.
        paint.color = 0xDD050708.toInt()
        canvas.drawRoundRect(RectF(w * .36f, h * .89f, w * .64f, h * .96f), 9f, 9f, paint)
        paint.color = accent
        paint.textAlign = Paint.Align.CENTER
        paint.textSize = min(w, h) * .035f
        paint.typeface = android.graphics.Typeface.create("sans-serif-condensed", android.graphics.Typeface.BOLD)
        canvas.drawText(if (redTheme) "AMD • RED THEME" else "NVIDIA • GREEN THEME",
            w / 2f, h * .935f, paint)
    }

    private fun findSquare(x: Float, y: Float): Pair<Int, Int>? {
        // Polygon hit testing makes touch selection follow the perspective tiles.
        for (vr in 0..7) for (vc in 0..7) {
            val path = tilePath(vr, vc)
            val bounds = android.graphics.RectF()
            path.computeBounds(bounds, true)
            if (!bounds.contains(x, y)) continue
            val pts = listOf(point(vr.toFloat(), vc.toFloat()),
                point(vr.toFloat(), vc + 1f), point(vr + 1f, vc + 1f),
                point(vr + 1f, vc.toFloat()))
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
        val square = findSquare(event.x, event.y) ?: return true
        val r = square.first
        val c = square.second
        val target = board[r][c]
        val from = selected
        if (from == null) {
            if (target != null && target.white == turnWhite) selected = Pair(r, c)
        } else if (from == Pair(r, c)) {
            selected = null
        } else {
            val piece = board[from.first][from.second]
            if (target != null && target.white == turnWhite) {
                selected = Pair(r, c)
            } else if (piece != null && pseudoLegal(piece, from.first, from.second, r, c)) {
                board[r][c] = piece
                board[from.first][from.second] = null
                if (piece.kind == 'P' && (r == 0 || r == 7)) {
                    board[r][c] = Piece(if (piece.white) "♕" else "♛", piece.white, 'Q')
                }
                turnWhite = !turnWhite
                selected = null
                onStatus(if (turnWhite) "ฝ่ายขาวถึงตาเดิน" else "ฝ่ายดำถึงตาเดิน")
            } else {
                selected = null
            }
        }
        invalidate()
        return true
    }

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
