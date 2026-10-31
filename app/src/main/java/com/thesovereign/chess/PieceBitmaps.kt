package com.thesovereign.chess

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory

/**
 * Loads the carved chess-piece images from assets/pieces/<colour>_<kind>.png
 * (colour = navy / ruby / black / gold, kind = K Q R B N P). Bitmaps are cached after first use.
 */
internal object PieceBitmaps {
    private val colorKeys = arrayOf("navy", "ruby", "black", "gold")
    private val kinds = "KQRBNP"
    private val cache = arrayOfNulls<Bitmap>(colorKeys.size * kinds.length)
    private var appCtx: Context? = null
    private const val TARGET = 224

    fun init(ctx: Context) {
        appCtx = ctx.applicationContext
    }

    /** Image of [kind] ('K','Q','R','B','N','P') in colour index [color] (0..3); null if missing. */
    fun get(color: Int, kind: Char): Bitmap? {
        val ci = color.coerceIn(0, colorKeys.size - 1)
        val ki = kinds.indexOf(kind)
        if (ki < 0) return null
        val idx = ci * kinds.length + ki
        cache[idx]?.let { return it }
        val ctx = appCtx ?: return null
        return try {
            val raw = ctx.assets.open("pieces/${colorKeys[ci]}_$kind.png").use { BitmapFactory.decodeStream(it) }
            // pre-shrink once (smooth) so drawing at tile size does not shimmer
            val bmp = if (raw.width > TARGET) Bitmap.createScaledBitmap(raw, TARGET, TARGET, true) else raw
            if (bmp !== raw) raw.recycle()
            cache[idx] = bmp
            bmp
        } catch (e: Exception) {
            null
        }
    }
}
