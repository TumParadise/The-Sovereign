package com.thesovereign.chess

/** Ways a game can end. */
enum class EndKind { KING_CAPTURED, RESIGN, NO_MOVES, INSUFFICIENT, AGREED }

/**
 * Result of a finished game. [side] is the colour (true = white) the result is about:
 * the loser for KING_CAPTURED / RESIGN, the stuck player for NO_MOVES, otherwise null.
 */
class GameResult(val kind: EndKind, val side: Boolean?) {
    val isDraw: Boolean
        get() = kind == EndKind.NO_MOVES || kind == EndKind.INSUFFICIENT || kind == EndKind.AGREED

    val loserWhite: Boolean?
        get() = if (isDraw) null else side
}
