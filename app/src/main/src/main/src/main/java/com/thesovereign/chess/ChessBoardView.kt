package com.thesovereign.chess

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.view.MotionEvent
import android.view.View
import kotlin.math.min

class ChessBoardView(context: Context, private val onStatus: (String) -> Unit) : View(context) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val board = Array(8) { arrayOfNulls<Piece>(8) }
    private var selected: Pair<Int, Int>? = null
    private var flipped = false
    private var redTheme = false
    private var topView = false
    private var cell = 0f
    private var left = 0f
    private var top = 0f
    private var turnWhite = true

    private data class Piece(val glyph: String, val white: Boolean, val kind: Char)

    init { newGame() }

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

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val size = min(width.toFloat(), height.toFloat() * 0.96f)
        cell = size / 8f
        left = (width - size) / 2f + if (topView) 0f else size * 0.015f
        top = (height - size) / 2f
        val nvidia = 0xFF76B900.toInt()
        val amd = 0xFFED1C24.toInt()
        val light = if (redTheme) 0xFFFFD7D7.toInt() else 0xFFDDE8D4.toInt()
        val dark = if (redTheme) 0xFF8D2028.toInt() else 0xFF24452B.toInt()

        // Soft 2.5D shadow and raised board edge.
        paint.color = 0xFF05080A.toInt()
        canvas.drawRoundRect(RectF(left + 5, top + 9, left + size + 5, top + size + 9), 12f, 12f, paint)
        paint.color = if (redTheme) amd else nvidia
        canvas.drawRoundRect(RectF(left - 4, top - 4, left + size + 4, top + size + 4), 10f, 10f, paint)

        for (vr in 0..7) for (vc in 0..7) {
            val r = if (flipped) 7 - vr else vr
            val c = if (flipped) 7 - vc else vc
            val x = left + vc * cell
            val y = top + vr * cell
            paint.color = if ((r + c) % 2 == 0) light else dark
            canvas.drawRect(x, y, x + cell, y + cell, paint)
            if (selected == Pair(r, c)) {
                paint.color = 0x8878B9FF.toInt()
                canvas.drawRect(x, y, x + cell, y + cell, paint)
            }
            val piece = board[r][c] ?: continue
            paint.color = if (piece.white) 0xFFF7F7F2.toInt() else 0xFF101316.toInt()
            paint.textAlign = Paint.Align.CENTER
            paint.textSize = cell * 0.73f
            paint.setShadowLayer(if (topView) 0f else 2.5f, 1f, 2f, 0xAA000000.toInt())
            canvas.drawText(piece.glyph, x + cell / 2f, y + cell * 0.77f, paint)
            paint.clearShadowLayer()
        }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.action != MotionEvent.ACTION_UP) return true
        val vc = ((event.x - left) / cell).toInt()
        val vr = ((event.y - top) / cell).toInt()
        if (vc !in 0..7 || vr !in 0..7) return true
        val r = if (flipped) 7 - vr else vr
        val c = if (flipped) 7 - vc else vc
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
                // Basic beta promotion: pawn automatically becomes a queen on the last rank.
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
