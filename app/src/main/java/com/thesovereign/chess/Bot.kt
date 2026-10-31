package com.thesovereign.chess

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import java.util.Random

/** Difficulty choices shown before a bot game starts. */
internal enum class BotLevel(val thaiName: String) {
    EASY("ง่าย"), MEDIUM("กลาง"), HARD("ยาก")
}

/** Immutable piece/position snapshot passed from the UI thread to the search worker. */
internal data class BotPiece(val white: Boolean, val kind: Char)
internal data class BotMove(
    val fromRow: Int,
    val fromCol: Int,
    val toRow: Int,
    val toCol: Int,
    val promotion: Char = 'Q'
)
internal data class BotPosition(
    val squares: Array<Array<BotPiece?>>,
    val whiteToMove: Boolean,
    /** true = international (FIDE) rules: check, castling, en passant. */
    val fide: Boolean = false,
    /** white O-O, white O-O-O, black O-O, black O-O-O */
    val castle: BooleanArray = BooleanArray(4),
    val epRow: Int = -1,
    val epCol: Int = -1
)

/**
 * Small offline engine. Own rules: no check/checkmate, castling or en-passant; a king capture wins
 * immediately. With [BotPosition.fide] it plays international chess (check, checkmate, castling, en passant).
 */
internal object BotEngine {
    private const val INF = 1_000_000
    private const val WIN = 100_000
    private val random = Random()
    private val pieceValues = mapOf('P' to 100, 'N' to 320, 'B' to 335, 'R' to 500, 'Q' to 900, 'K' to 0)

    fun chooseMove(
        start: BotPosition,
        level: BotLevel,
        botWhite: Boolean,
        maxSearchMs: Long = 900L
    ): BotMove? {
        if (start.whiteToMove != botWhite) return null
        val rootMoves = genMoves(start)
        if (rootMoves.isEmpty()) return null
        if (level == BotLevel.EASY) {
            val captures = rootMoves.filter { start.squares[it.toRow][it.toCol] != null }
            val candidates = captures.ifEmpty { rootMoves }
            return candidates[random.nextInt(candidates.size)]
        }

        val fallback = ordered(start, rootMoves).first()
        val deadline = System.nanoTime() + maxSearchMs.coerceAtLeast(50L) * 1_000_000L
        var best = fallback
        val depths = if (level == BotLevel.MEDIUM) 2..2 else 3..4
        for (depth in depths) {
            try {
                best = rootSearch(start, depth, botWhite, deadline)
            } catch (_: SearchStopped) {
                break
            }
        }
        return best
    }

    private class SearchStopped : RuntimeException()

    private fun stopped(deadline: Long) {
        if (Thread.currentThread().isInterrupted || System.nanoTime() >= deadline) throw SearchStopped()
    }

    private fun rootSearch(pos: BotPosition, depth: Int, botWhite: Boolean, deadline: Long): BotMove {
        val candidates = ordered(pos, genMoves(pos))
        var alpha = -INF
        var beta = INF
        var bestScore = -INF
        var bestMove = candidates.first()
        for (move in candidates) {
            stopped(deadline)
            val next = apply(pos, move)
            val score = search(next, depth - 1, alpha, beta, botWhite, deadline, 1)
            if (score > bestScore) {
                bestScore = score
                bestMove = move
            }
            alpha = max(alpha, bestScore)
        }
        return bestMove
    }

    private fun search(
        pos: BotPosition,
        depth: Int,
        alphaIn: Int,
        betaIn: Int,
        botWhite: Boolean,
        deadline: Long,
        ply: Int
    ): Int {
        stopped(deadline)
        if (pos.fide) {
            if (deadPosition(pos)) return 0
        } else {
            val ownKing = hasKing(pos, botWhite)
            val enemyKing = hasKing(pos, !botWhite)
            if (!ownKing) return -WIN + ply
            if (!enemyKing) return WIN - ply
            // The live board ends immediately when only the two kings remain.
            if (onlyKings(pos)) return 0
        }
        if (depth <= 0) return evaluate(pos, botWhite)

        val candidates = ordered(pos, genMoves(pos))
        if (candidates.isEmpty()) {
            if (!pos.fide) return 0 // no moves is a draw in The Sovereign
            val k = findKing(pos, pos.whiteToMove)
            val checked = k != null && attacked(pos.squares, k.first, k.second, !pos.whiteToMove)
            if (!checked) return 0  // stalemate
            return if (pos.whiteToMove == botWhite) -WIN + ply else WIN - ply  // checkmate
        }
        val maximizing = pos.whiteToMove == botWhite
        var alpha = alphaIn
        var beta = betaIn
        if (maximizing) {
            var best = -INF
            for (move in candidates) {
                val value = search(apply(pos, move), depth - 1, alpha, beta, botWhite, deadline, ply + 1)
                best = max(best, value)
                alpha = max(alpha, best)
                if (beta <= alpha) break
            }
            return best
        } else {
            var best = INF
            for (move in candidates) {
                val value = search(apply(pos, move), depth - 1, alpha, beta, botWhite, deadline, ply + 1)
                best = min(best, value)
                beta = min(beta, best)
                if (beta <= alpha) break
            }
            return best
        }
    }

    private fun evaluate(pos: BotPosition, botWhite: Boolean): Int {
        var score = 0
        for (r in 0..7) for (c in 0..7) {
            val p = pos.squares[r][c] ?: continue
            val sign = if (p.white == botWhite) 1 else -1
            val material = pieceValues[p.kind] ?: 0
            val center = (3.5f - abs(r - 3.5f)) + (3.5f - abs(c - 3.5f))
            val positional = when (p.kind) {
                'P' -> {
                    val advance = if (p.white) 6 - r else r - 1
                    advance * 7 + (center * 2f).toInt()
                }
                'N' -> (center * 9f).toInt()
                'B' -> (center * 6f).toInt()
                'Q' -> (center * 3f).toInt()
                'R' -> (center * 2f).toInt()
                'K' -> (-center * 3f).toInt()
                else -> 0
            }
            score += sign * (material + positional)
        }
        if (!pos.fide) {
            // In this variant a king can be captured directly, so avoid leaving it exposed.
            val king = findKing(pos, botWhite)
            if (king != null && isSquareAttacked(pos, king.first, king.second, !botWhite)) score -= 1_400
            val enemyKing = findKing(pos, !botWhite)
            if (enemyKing != null && isSquareAttacked(pos, enemyKing.first, enemyKing.second, botWhite)) score += 1_400
        }
        return score
    }

    private fun movePriority(pos: BotPosition, move: BotMove): Int {
        val target = pos.squares[move.toRow][move.toCol]
        val mover = pos.squares[move.fromRow][move.fromCol]
        if (target?.kind == 'K') return 100_000
        val capture = if (target == null) 0 else (pieceValues[target.kind] ?: 0) * 10 - (mover?.kind?.let { pieceValues[it] } ?: 0)
        val promotion = if (mover?.kind == 'P' && (move.toRow == 0 || move.toRow == 7)) 800 else 0
        val center = (3 - abs(move.toRow * 2 - 7)) + (3 - abs(move.toCol * 2 - 7))
        return capture + promotion + center
    }

    private fun ordered(pos: BotPosition, candidates: List<BotMove>): List<BotMove> =
        candidates.sortedByDescending { movePriority(pos, it) }

    private fun moves(pos: BotPosition): List<BotMove> {
        val out = ArrayList<BotMove>(48)
        for (r in 0..7) for (c in 0..7) {
            val piece = pos.squares[r][c] ?: continue
            if (piece.white != pos.whiteToMove) continue
            for (tr in 0..7) for (tc in 0..7) {
                if (pseudoLegal(pos.squares, piece, r, c, tr, tc)) {
                    out.add(BotMove(r, c, tr, tc, 'Q'))
                }
            }
        }
        return out
    }

    private fun apply(pos: BotPosition, move: BotMove): BotPosition {
        val next = Array(8) { r -> Array<BotPiece?>(8) { c -> pos.squares[r][c] } }
        val piece = next[move.fromRow][move.fromCol]
        val target = next[move.toRow][move.toCol]
        next[move.fromRow][move.fromCol] = null
        next[move.toRow][move.toCol] = if (piece?.kind == 'P' && (move.toRow == 0 || move.toRow == 7)) {
            BotPiece(piece.white, 'Q')
        } else piece
        if (!pos.fide) return BotPosition(next, !pos.whiteToMove)

        val rights = pos.castle.copyOf()
        var epR = -1
        var epC = -1
        if (piece != null) {
            if (piece.kind == 'P') {
                if (move.toCol != move.fromCol && target == null) next[move.fromRow][move.toCol] = null // en passant
                if (abs(move.toRow - move.fromRow) == 2) {
                    epR = (move.fromRow + move.toRow) / 2
                    epC = move.fromCol
                }
            }
            if (piece.kind == 'K') {
                val base = if (piece.white) 0 else 2
                rights[base] = false
                rights[base + 1] = false
                if (abs(move.toCol - move.fromCol) == 2) {
                    val row = move.toRow
                    if (move.toCol == 6) {
                        next[row][5] = next[row][7]
                        next[row][7] = null
                    } else {
                        next[row][3] = next[row][0]
                        next[row][0] = null
                    }
                }
            }
        }
        for ((r, c) in listOf(move.fromRow to move.fromCol, move.toRow to move.toCol)) {
            when {
                r == 7 && c == 7 -> rights[0] = false
                r == 7 && c == 0 -> rights[1] = false
                r == 0 && c == 7 -> rights[2] = false
                r == 0 && c == 0 -> rights[3] = false
            }
        }
        return BotPosition(next, !pos.whiteToMove, true, rights, epR, epC)
    }

    /** All moves of the side to move under the rules the position was created with. */
    private fun genMoves(pos: BotPosition): List<BotMove> = if (pos.fide) fideMoves(pos) else moves(pos)

    /** International rules: pseudo-legal moves + castling + en passant, minus moves that leave the own king in check. */
    private fun fideMoves(pos: BotPosition): List<BotMove> {
        val out = ArrayList<BotMove>(48)
        val white = pos.whiteToMove
        for (r in 0..7) for (c in 0..7) {
            val piece = pos.squares[r][c] ?: continue
            if (piece.white != white) continue
            for (tr in 0..7) for (tc in 0..7) {
                if (!(pseudoLegal(pos.squares, piece, r, c, tr, tc) || fideSpecial(pos, piece, r, c, tr, tc))) continue
                val move = BotMove(r, c, tr, tc, 'Q')
                val next = apply(pos, move)
                val king = findKing(next, white) ?: continue
                if (!attacked(next.squares, king.first, king.second, !white)) out.add(move)
            }
        }
        return out
    }

    private fun fideSpecial(pos: BotPosition, piece: BotPiece, fr: Int, fc: Int, tr: Int, tc: Int): Boolean {
        val board = pos.squares
        val dr = tr - fr
        val dc = tc - fc
        if (piece.kind == 'P') {
            val dir = if (piece.white) -1 else 1
            if (pos.epRow < 0 || tr != pos.epRow || tc != pos.epCol || dr != dir || abs(dc) != 1) return false
            val victim = board[fr][tc]
            return board[tr][tc] == null && victim != null && victim.kind == 'P' && victim.white != piece.white
        }
        if (piece.kind == 'K' && dr == 0 && abs(dc) == 2) {
            val home = if (piece.white) 7 else 0
            if (fr != home || fc != 4) return false
            val base = if (piece.white) 0 else 2
            val kingSide = dc > 0
            if (!pos.castle[if (kingSide) base else base + 1]) return false
            val rook = board[home][if (kingSide) 7 else 0]
            if (rook == null || rook.kind != 'R' || rook.white != piece.white) return false
            val between = if (kingSide) intArrayOf(5, 6) else intArrayOf(1, 2, 3)
            for (c in between) if (board[home][c] != null) return false
            val passing = if (kingSide) intArrayOf(4, 5, 6) else intArrayOf(4, 3, 2)
            for (c in passing) if (attacked(board, home, c, !piece.white)) return false
            return true
        }
        return false
    }

    private val knightSteps = arrayOf(
        intArrayOf(1, 2), intArrayOf(2, 1), intArrayOf(-1, 2), intArrayOf(-2, 1),
        intArrayOf(1, -2), intArrayOf(2, -1), intArrayOf(-1, -2), intArrayOf(-2, -1)
    )

    /** True if a piece of [byWhite] attacks (r, c); the square may be empty. */
    private fun attacked(board: Array<Array<BotPiece?>>, r: Int, c: Int, byWhite: Boolean): Boolean {
        val pr = if (byWhite) r + 1 else r - 1
        if (pr in 0..7) for (dc in intArrayOf(-1, 1)) {
            val pc = c + dc
            if (pc in 0..7) {
                val q = board[pr][pc]
                if (q != null && q.white == byWhite && q.kind == 'P') return true
            }
        }
        for (d in knightSteps) {
            val rr = r + d[0]
            val cc = c + d[1]
            if (rr in 0..7 && cc in 0..7) {
                val q = board[rr][cc]
                if (q != null && q.white == byWhite && q.kind == 'N') return true
            }
        }
        for (dr in -1..1) for (dc in -1..1) {
            if (dr == 0 && dc == 0) continue
            var rr = r + dr
            var cc = c + dc
            var first = true
            while (rr in 0..7 && cc in 0..7) {
                val q = board[rr][cc]
                if (q != null) {
                    if (q.white == byWhite) {
                        val diag = dr != 0 && dc != 0
                        if (q.kind == 'Q' || (diag && q.kind == 'B') || (!diag && q.kind == 'R') ||
                            (first && q.kind == 'K')) return true
                    }
                    break
                }
                first = false
                rr += dr
                cc += dc
            }
        }
        return false
    }

    /** No sequence of legal moves can lead to checkmate (K vs K, K+minor vs K, same-colour bishops). */
    private fun deadPosition(pos: BotPosition): Boolean {
        var knights = 0
        var bishops = 0
        var other = 0
        val parity = HashSet<Int>()
        for (r in 0..7) for (c in 0..7) {
            val p = pos.squares[r][c] ?: continue
            when (p.kind) {
                'K' -> {}
                'N' -> knights++
                'B' -> {
                    bishops++
                    parity.add((r + c) % 2)
                }
                else -> other++
            }
        }
        if (other > 0) return false
        if (knights == 0 && bishops <= 1) return true
        if (knights == 1 && bishops == 0) return true
        return knights == 0 && parity.size == 1
    }

    private fun pseudoLegal(
        board: Array<Array<BotPiece?>>, piece: BotPiece,
        fr: Int, fc: Int, tr: Int, tc: Int
    ): Boolean {
        val dr = tr - fr
        val dc = tc - fc
        if (dr == 0 && dc == 0) return false
        val target = board[tr][tc]
        if (target != null && target.white == piece.white) return false
        val adr = abs(dr)
        val adc = abs(dc)
        return when (piece.kind) {
            'P' -> {
                val dir = if (piece.white) -1 else 1
                if (dc == 0 && target == null && dr == dir) true
                else if (dc == 0 && target == null && dr == 2 * dir && fr == if (piece.white) 6 else 1)
                    board[fr + dir][fc] == null
                else adc == 1 && dr == dir && target != null
            }
            'N' -> (adr == 2 && adc == 1) || (adr == 1 && adc == 2)
            'K' -> max(adr, adc) == 1
            'B' -> adr == adc && pathClear(board, fr, fc, tr, tc)
            'R' -> (dr == 0 || dc == 0) && pathClear(board, fr, fc, tr, tc)
            'Q' -> (adr == adc || dr == 0 || dc == 0) && pathClear(board, fr, fc, tr, tc)
            else -> false
        }
    }

    private fun pathClear(board: Array<Array<BotPiece?>>, fr: Int, fc: Int, tr: Int, tc: Int): Boolean {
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

    private fun isSquareAttacked(pos: BotPosition, r: Int, c: Int, byWhite: Boolean): Boolean {
        for (fr in 0..7) for (fc in 0..7) {
            val piece = pos.squares[fr][fc] ?: continue
            if (piece.white == byWhite && pseudoLegal(pos.squares, piece, fr, fc, r, c)) return true
        }
        return false
    }

    private fun hasKing(pos: BotPosition, white: Boolean): Boolean = findKing(pos, white) != null

    private fun findKing(pos: BotPosition, white: Boolean): Pair<Int, Int>? {
        for (r in 0..7) for (c in 0..7) {
            val piece = pos.squares[r][c]
            if (piece?.white == white && piece.kind == 'K') return r to c
        }
        return null
    }

    private fun onlyKings(pos: BotPosition): Boolean {
        var count = 0
        for (r in 0..7) for (c in 0..7) {
            val piece = pos.squares[r][c] ?: continue
            count++
            if (piece.kind != 'K') return false
        }
        return count == 2
    }
}
