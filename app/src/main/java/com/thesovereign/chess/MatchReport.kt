package com.thesovereign.chess

import android.content.Context
import android.content.SharedPreferences
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.view.View
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale
import kotlin.math.max
import kotlin.math.sqrt

/** One move that was played: who moved, how long they thought, and how the move came about. */
internal data class MoveRec(
    val white: Boolean,
    /** Thinking time in ms (0 for bot moves and for moves played automatically). */
    val thinkMs: Long,
    /** Played by the system because the per-move timer ran out. */
    val auto: Boolean,
    /** Played by the offline bot. */
    val bot: Boolean,
    val capture: Boolean
)

/** A finished game, as stored in the history. */
internal data class GameRecord(
    val endedAt: Long,
    val durationMs: Long,
    val local: Boolean,
    val fide: Boolean,
    val kind: String,
    /** -1 = none, 0 = black, 1 = white (the side stored in [GameResult.side]). */
    val side: Int,
    /** Local games: Player 01 played White. Bot games: the human played White. */
    val p1White: Boolean,
    val moves: List<MoveRec>
) {
    fun result(): GameResult = GameResult(
        EndKind.valueOf(kind),
        when (side) { 1 -> true; 0 -> false; else -> null }
    )
}

/** Small offline history of the last games (SharedPreferences, JSON). */
internal object GameHistory {
    private const val MAX_GAMES = 40
    private const val MIN_MOVES_TO_SAVE = 2
    private var sp: SharedPreferences? = null

    fun init(ctx: Context) {
        sp = ctx.applicationContext.getSharedPreferences("sovereign_history", Context.MODE_PRIVATE)
    }

    /** Whether Player 01 plays White in the next local game (colours alternate game by game). */
    private var p1WhiteNext: Boolean
        get() = sp?.getBoolean("p1_white_next", true) ?: true
        set(v) { sp?.edit()?.putBoolean("p1_white_next", v)?.apply() }

    private fun encode(r: GameRecord): JSONObject = JSONObject().apply {
        put("e", r.endedAt); put("d", r.durationMs); put("l", r.local); put("f", r.fide)
        put("k", r.kind); put("s", r.side); put("p", r.p1White)
        val arr = JSONArray()
        for (m in r.moves) {
            val flags = (if (m.white) 1 else 0) or (if (m.auto) 2 else 0) or
                (if (m.bot) 4 else 0) or (if (m.capture) 8 else 0)
            arr.put(JSONArray().put(m.thinkMs).put(flags))
        }
        put("m", arr)
    }

    private fun decode(o: JSONObject): GameRecord {
        val arr = o.getJSONArray("m")
        val moves = ArrayList<MoveRec>(arr.length())
        for (i in 0 until arr.length()) {
            val a = arr.getJSONArray(i)
            val f = a.getInt(1)
            moves.add(MoveRec(f and 1 != 0, a.getLong(0), f and 2 != 0, f and 4 != 0, f and 8 != 0))
        }
        return GameRecord(
            o.getLong("e"), o.getLong("d"), o.getBoolean("l"), o.getBoolean("f"),
            o.getString("k"), o.getInt("s"), o.getBoolean("p"), moves
        )
    }

    private fun load(): MutableList<GameRecord> {
        val out = ArrayList<GameRecord>()
        try {
            val arr = JSONArray(sp?.getString("games", "[]") ?: "[]")
            for (i in 0 until arr.length()) out.add(decode(arr.getJSONObject(i)))
        } catch (_: Exception) {
        }
        return out
    }

    private fun save(list: List<GameRecord>) {
        try {
            val arr = JSONArray()
            for (r in list.takeLast(MAX_GAMES)) arr.put(encode(r))
            sp?.edit()?.putString("games", arr.toString())?.apply()
        } catch (_: Exception) {
        }
    }

    /** Builds the record of the game that just ended and stores it (games with almost no moves are not kept). */
    fun record(
        moves: List<MoveRec>, res: GameResult, fide: Boolean, local: Boolean,
        humanWhite: Boolean, durationMs: Long
    ): GameRecord {
        val p1White = if (local) p1WhiteNext else humanWhite
        val rec = GameRecord(
            System.currentTimeMillis(), durationMs, local, fide, res.kind.name,
            when (res.side) { true -> 1; false -> 0; null -> -1 }, p1White, moves.toList()
        )
        if (moves.size >= MIN_MOVES_TO_SAVE) {
            val list = load()
            list.add(rec)
            save(list)
            if (local) p1WhiteNext = !p1White
        }
        return rec
    }

    /** Earlier games played in the same mode (local or bot), oldest first. */
    fun previous(rec: GameRecord): List<GameRecord> =
        load().filter { it.endedAt != rec.endedAt && it.local == rec.local }

    /** The players sat the other way round: swap who counts as Player 01 / 02 for this game. */
    fun swapSeats(rec: GameRecord): GameRecord {
        val swapped = rec.copy(p1White = !rec.p1White)
        val list = load()
        val i = list.indexOfFirst { it.endedAt == rec.endedAt }
        if (i >= 0) {
            list[i] = swapped
            save(list)
            if (rec.local) p1WhiteNext = rec.p1White   // the next game continues from the corrected seats
        }
        return swapped
    }
}

/** Numbers about one player's moves in one game. */
internal class SideStats(moves: List<MoveRec>) {
    val count = moves.size
    val auto = moves.count { it.auto }
    val captures = moves.count { it.capture }
    /** Thinking times of moves the player really chose (not bot, not played by the timer). */
    private val timed = moves.withIndex().filter { !it.value.auto && !it.value.bot }
    val timedCount = timed.size
    val enough = timedCount >= MIN_TIMED
    val avgMs: Long = if (timed.isEmpty()) 0L else timed.sumOf { it.value.thinkMs } / timed.size
    private val longest = timed.maxByOrNull { it.value.thinkMs }
    private val shortest = timed.minByOrNull { it.value.thinkMs }
    val maxMs = longest?.value?.thinkMs ?: 0L
    val maxNo = (longest?.index ?: 0) + 1
    val minMs = shortest?.value?.thinkMs ?: 0L
    val minNo = (shortest?.index ?: 0) + 1
    val fastShare: Float =
        if (timed.isEmpty()) 0f else timed.count { it.value.thinkMs < FAST_MS } / timed.size.toFloat()
    /** Spread of the thinking times relative to their average (high = very uneven). */
    val variation: Float = if (timed.size < 2 || avgMs <= 0L) 0f else {
        val mean = avgMs.toDouble()
        val v = timed.sumOf { (it.value.thinkMs - mean) * (it.value.thinkMs - mean) } / timed.size
        (sqrt(v) / mean).toFloat()
    }

    companion object {
        const val MIN_TIMED = 3
        const val FAST_MS = 3000L
    }
}

/** What the same player did in earlier games of the same mode. */
internal class HistorySummary(val games: Int, val avgMs: Long, val fastShare: Float, val timedMoves: Int) {
    val enough: Boolean get() = games >= 2 && timedMoves >= 10
}

/** [pick] decides which moves of a past game belong to the player we are looking at. */
internal fun summarizeHistory(past: List<GameRecord>, pick: (GameRecord) -> (MoveRec) -> Boolean): HistorySummary {
    var games = 0
    var sum = 0L
    var n = 0
    var fast = 0
    for (g in past) {
        val mine = g.moves.filter(pick(g)).filter { !it.auto && !it.bot }
        if (mine.size < SideStats.MIN_TIMED) continue
        games++
        for (m in mine) {
            sum += m.thinkMs
            n++
            if (m.thinkMs < SideStats.FAST_MS) fast++
        }
    }
    return HistorySummary(games, if (n == 0) 0L else sum / n, if (n == 0) 0f else fast / n.toFloat(), n)
}

internal fun fmtMs(ms: Long): String {
    val s = ms / 1000.0
    if (s < 60.0) return String.format(Locale.US, "%.1f วินาที", s)
    val total = ms / 1000L
    val h = total / 3600L
    val m = (total % 3600L) / 60L
    val sec = total % 60L
    return if (h > 0) "$h ชม. $m นาที" else "$m นาที $sec วินาที"
}

/** Bar chart: one bar per move, height = thinking time. */
internal class ThinkGraphView(
    context: Context,
    private val moves: List<MoveRec>,
    private val accent: Int
) : View(context) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val dim = 0xFF8E999B.toInt()

    override fun onDraw(canvas: Canvas) {
        val n = moves.size
        val w = width.toFloat()
        val h = height.toFloat()
        val d = resources.displayMetrics.density
        val left = 6f * d
        val right = 6f * d
        val top = 18f * d
        val bottom = 18f * d
        val plotW = w - left - right
        val plotH = h - top - bottom
        if (n == 0 || plotW <= 0f || plotH <= 0f) return

        val maxMs = max(1000L, moves.filter { !it.bot }.maxOfOrNull { it.thinkMs } ?: 1000L)
        // baseline
        paint.style = Paint.Style.FILL
        paint.color = 0x33FFFFFF
        canvas.drawRect(left, top + plotH, left + plotW, top + plotH + 1f * d, paint)

        val slot = plotW / n
        val barW = (slot * 0.72f).coerceIn(1.5f * d, 14f * d)
        for ((i, m) in moves.withIndex()) {
            val cx = left + slot * (i + 0.5f)
            if (m.bot) {
                paint.color = 0x55FFFFFF
                canvas.drawCircle(cx, top + plotH - 2f * d, 1.5f * d, paint)
                continue
            }
            val bh = (plotH * (m.thinkMs.toFloat() / maxMs)).coerceAtLeast(2f * d)
            paint.color = if (m.white) 0xFFE9E6DC.toInt() else accent
            canvas.drawRect(cx - barW / 2f, top + plotH - bh, cx + barW / 2f, top + plotH, paint)
            if (m.auto) {
                paint.color = 0xFFFF4D4D.toInt()
                canvas.drawRect(cx - barW / 2f, top + plotH - bh, cx + barW / 2f, top + plotH - bh + 3f * d, paint)
            }
        }

        paint.color = dim
        paint.textSize = 11f * d
        paint.textAlign = Paint.Align.LEFT
        canvas.drawText("สูงสุด " + fmtMs(maxMs), left, 12f * d, paint)
        canvas.drawText("ตาแรก", left, h - 4f * d, paint)
        paint.textAlign = Paint.Align.RIGHT
        canvas.drawText("ตาที่ $n", w - right, h - 4f * d, paint)
    }
}
