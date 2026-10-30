package com.thesovereign.chess

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * Sound effects, synthesised in code (no audio files, no permissions, no licensing issues).
 * Every effect is rendered once into a small PCM buffer and played through AudioTrack.
 */
internal object Sfx {
    enum class Id { CLICK, SELECT, SLIDE, LAND, CAPTURE, PROMOTE, START, WHOOSH, INTRO, LOSE, DRAW, TICK }

    private const val SR = 22050
    private val pool = HashMap<Id, Array<AudioTrack>>()
    private val next = HashMap<Id, Int>()
    private var started = false

    /** Call once at app start. INTRO and CLICK are built immediately, the rest in the background. */
    fun init() {
        if (started) return
        started = true
        build(Id.INTRO)
        build(Id.CLICK)
        Thread {
            for (id in Id.values()) build(id)
        }.start()
    }

    private fun build(id: Id) {
        synchronized(pool) { if (pool.containsKey(id)) return }
        try {
            val pcm = render(id)
            val copies = when (id) {
                Id.CLICK, Id.LAND, Id.SELECT, Id.SLIDE, Id.TICK -> 3
                else -> 2
            }
            val arr = Array(copies) { makeTrack(pcm) }
            synchronized(pool) { pool[id] = arr }
        } catch (e: Throwable) {
            // sound is optional: never crash the game because of it
        }
    }

    private fun makeTrack(pcm: ShortArray): AudioTrack {
        val t = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_GAME)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(SR)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build()
            )
            .setBufferSizeInBytes(pcm.size * 2)
            .setTransferMode(AudioTrack.MODE_STATIC)
            .build()
        t.write(pcm, 0, pcm.size)
        return t
    }

    fun play(id: Id) {
        if (!Prefs.sound) return
        val arr = synchronized(pool) { pool[id] } ?: return
        val i = synchronized(next) {
            val n = (next[id] ?: 0) % arr.size
            next[id] = n + 1
            n
        }
        try {
            val t = arr[i]
            t.setVolume((Prefs.volume / 100f).coerceIn(0f, 1f))
            t.stop()
            t.reloadStaticData()
            t.play()
        } catch (e: Throwable) {
        }
    }

    fun stop(id: Id) {
        val arr = synchronized(pool) { pool[id] } ?: return
        for (t in arr) try { t.stop() } catch (e: Throwable) {}
    }

    fun stopAll() {
        val all = synchronized(pool) { pool.values.toList() }
        for (arr in all) for (t in arr) try { t.stop() } catch (e: Throwable) {}
    }

    fun release() {
        val all = synchronized(pool) { val l = pool.values.toList(); pool.clear(); l }
        for (arr in all) for (t in arr) try { t.release() } catch (e: Throwable) {}
        started = false
    }

    // ------------------------------------------------------------------ synthesis

    private fun buf(sec: Float) = FloatArray((sec * SR).toInt())

    /**
     * Adds a pitched tone. decay >= 0: exponential fade-out; decay < 0: swell that grows to the end.
     * harm = amount of 2nd harmonic (brighter / more metallic).
     */
    private fun tone(
        b: FloatArray, start: Float, dur: Float, f0: Float, f1: Float, amp: Float,
        decay: Float, harm: Float = 0f
    ) {
        val s0 = (start * SR).toInt()
        val n = (dur * SR).toInt()
        var ph = 0.0
        for (i in 0 until n) {
            val idx = s0 + i
            if (idx < 0 || idx >= b.size) continue
            val k = i.toFloat() / n
            val f = f0 + (f1 - f0) * k
            ph += 2.0 * PI * f / SR
            var env = if (decay >= 0f) exp(-decay * k) else exp(decay * (1f - k))
            env *= min(1f, i / (0.004f * SR))
            if (decay >= 0f) env *= min(1f, (1f - k) * 20f)
            val v = sin(ph).toFloat() + harm * sin(2.0 * ph).toFloat()
            b[idx] += amp * env * v
        }
    }

    /** Adds filtered noise. shape: 0 = decaying burst, 1 = bell (whoosh), 2 = rising. */
    private fun noise(
        b: FloatArray, start: Float, dur: Float, amp: Float, decay: Float,
        lp0: Float, lp1: Float, shape: Int
    ) {
        val rnd = java.util.Random(7L + (start * 1000).toLong())
        val s0 = (start * SR).toInt()
        val n = (dur * SR).toInt()
        var y = 0f
        for (i in 0 until n) {
            val idx = s0 + i
            if (idx < 0 || idx >= b.size) continue
            val k = i.toFloat() / n
            val a = lp0 + (lp1 - lp0) * k
            y += a * ((rnd.nextFloat() * 2f - 1f) - y)
            val env = when (shape) {
                0 -> exp(-decay * k)
                1 -> sin(PI * k).toFloat()
                else -> k * k
            }
            b[idx] += amp * env * y * 2.2f * min(1f, (1f - k) * 20f)
        }
    }

    /** Short impact "tok" used for landings. */
    private fun thud(b: FloatArray, at: Float, amp: Float, f: Float) {
        tone(b, at, 0.2f, f * 2.2f, f, amp, 6f)
        noise(b, at, 0.02f, amp * 0.6f, 3f, 0.6f, 0.6f, 0)
    }

    private fun finish(b: FloatArray): ShortArray {
        var peak = 0.0001f
        for (v in b) peak = max(peak, abs(v))
        val g = if (peak > 0.92f) 0.92f / peak else 1f
        return ShortArray(b.size) { (b[it] * g * 32767f).toInt().coerceIn(-32767, 32767).toShort() }
    }

    private fun render(id: Id): ShortArray = when (id) {
        Id.CLICK -> {
            val b = buf(0.08f)
            tone(b, 0f, 0.07f, 1500f, 2200f, 0.45f, 5f)
            tone(b, 0f, 0.05f, 3000f, 3000f, 0.12f, 8f)
            finish(b)
        }
        Id.TICK -> {
            val b = buf(0.07f)
            tone(b, 0f, 0.06f, 1800f, 1700f, 0.40f, 6f)
            tone(b, 0f, 0.04f, 900f, 900f, 0.15f, 8f)
            finish(b)
        }
        Id.SELECT -> {
            val b = buf(0.14f)
            tone(b, 0f, 0.12f, 620f, 1000f, 0.45f, 4f, 0.2f)
            finish(b)
        }
        Id.SLIDE -> {
            val b = buf(0.32f)
            noise(b, 0f, 0.30f, 0.30f, 0f, 0.05f, 0.35f, 1)
            tone(b, 0f, 0.30f, 220f, 420f, 0.10f, 2f)
            finish(b)
        }
        Id.LAND -> {
            val b = buf(0.24f)
            tone(b, 0f, 0.20f, 190f, 80f, 0.8f, 6f)
            noise(b, 0f, 0.02f, 0.5f, 3f, 0.6f, 0.6f, 0)
            tone(b, 0f, 0.15f, 950f, 900f, 0.10f, 7f)
            finish(b)
        }
        Id.CAPTURE -> {
            val b = buf(0.75f)
            tone(b, 0f, 0.45f, 140f, 45f, 0.9f, 5f)
            noise(b, 0f, 0.50f, 0.55f, 4.5f, 0.7f, 0.25f, 0)
            tone(b, 0.01f, 0.50f, 1850f, 1800f, 0.13f, 5f)
            tone(b, 0.01f, 0.45f, 2650f, 2600f, 0.09f, 6f)
            tone(b, 0.08f, 0.35f, 900f, 500f, 0.18f, 5f, 0.5f)
            finish(b)
        }
        Id.PROMOTE -> {
            val b = buf(0.8f)
            val notes = floatArrayOf(523f, 659f, 784f, 1047f)
            for (i in notes.indices) tone(b, i * 0.09f, 0.35f, notes[i], notes[i], 0.32f, 3f, 0.3f)
            tone(b, 0.27f, 0.45f, 2093f, 2093f, 0.10f, 3f)
            finish(b)
        }
        Id.START -> {
            val b = buf(1.7f)
            noise(b, 0f, 0.7f, 0.28f, 0f, 0.03f, 0.5f, 1)
            tone(b, 0f, 0.7f, 150f, 700f, 0.15f, 0f)
            val at = floatArrayOf(0.55f, 0.75f, 0.90f, 1.05f, 1.20f)
            val ff = floatArrayOf(110f, 130f, 120f, 140f, 125f)
            for (i in at.indices) thud(b, at[i], 0.42f - i * 0.04f, ff[i])
            finish(b)
        }
        Id.WHOOSH -> {
            val b = buf(0.5f)
            noise(b, 0f, 0.48f, 0.42f, 0f, 0.04f, 0.45f, 1)
            tone(b, 0f, 0.48f, 300f, 900f, 0.07f, 1f)
            finish(b)
        }
        Id.INTRO -> {
            val b = buf(3.8f)
            // rising sweep while the logo draws itself
            tone(b, 0f, 1.5f, 90f, 1000f, 0.30f, -3.5f, 0.4f)
            noise(b, 0f, 1.5f, 0.20f, 0f, 0.04f, 0.5f, 2)
            // impact when the title appears
            thud(b, 1.5f, 0.9f, 70f)
            tone(b, 1.5f, 0.9f, 60f, 40f, 0.6f, 3f)
            noise(b, 1.5f, 0.4f, 0.45f, 5f, 0.5f, 0.2f, 0)
            tone(b, 1.5f, 1.2f, 880f, 880f, 0.16f, 3f)
            tone(b, 1.5f, 1.2f, 1320f, 1320f, 0.12f, 3f)
            // soft chime for the developer credit
            tone(b, 2.75f, 0.9f, 1320f, 1320f, 0.20f, 4f)
            tone(b, 2.80f, 0.9f, 1760f, 1760f, 0.16f, 4f)
            tone(b, 2.75f, 0.9f, 660f, 660f, 0.14f, 4f)
            finish(b)
        }
        Id.LOSE -> {
            val b = buf(1.5f)
            val notes = floatArrayOf(392f, 330f, 262f, 196f)
            for (i in notes.indices) tone(b, i * 0.28f, 0.5f, notes[i], notes[i], 0.38f, 3f, 0.5f)
            tone(b, 0.84f, 0.6f, 110f, 50f, 0.6f, 4f)
            finish(b)
        }
        Id.DRAW -> {
            val b = buf(1.1f)
            tone(b, 0f, 0.5f, 440f, 440f, 0.32f, 3f, 0.2f)
            tone(b, 0f, 0.5f, 660f, 660f, 0.14f, 3f)
            tone(b, 0.35f, 0.6f, 392f, 370f, 0.32f, 3.5f, 0.2f)
            finish(b)
        }
    }
}
