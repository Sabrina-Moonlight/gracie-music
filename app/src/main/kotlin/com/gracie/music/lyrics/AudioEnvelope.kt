/**
 * Gracie Music Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.gracie.music.lyrics

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Volumen de la canción en la banda de la voz, un valor cada [frameSeconds] (en decibelios).
 * El cuadro 0 empieza en el segundo 0 de la canción, igual que el tiempo de la letra.
 */
class AudioEnvelope(
    val frameSeconds: Double,
    val levels: FloatArray,
    /** Tiempo del audio = tiempo de la letra + este valor (el desfase que el usuario puso a la letra, en segundos). */
    val offsetSeconds: Double = 0.0,
) {
    val size: Int get() = levels.size

    /** La misma curva, leída con otro desfase entre letra y audio. */
    fun shifted(offsetSeconds: Double): AudioEnvelope = AudioEnvelope(frameSeconds, levels, offsetSeconds)

    /** Niveles suavizados (media de unos 50 ms): quitan el temblor y dejan las bajadas reales. */
    val smooth: FloatArray by lazy { smoothed(levels) }

    /** Nivel típico del silencio de esta canción (el 5 % más bajo). */
    val floorDb: Float by lazy { percentile(levels, 0.05f) }

    /** Guarda la curva en bytes (un byte por cuadro) junto con el tamaño del audio del que salió. */
    fun toBytes(contentLength: Long): ByteArray {
        val bytes = ByteArrayOutputStream(levels.size + 32)
        DataOutputStream(bytes).use { out ->
            out.writeInt(MAGIC)
            out.writeInt(VERSION)
            out.writeLong(contentLength)
            out.writeInt((frameSeconds * 1000.0).roundToInt())
            out.writeInt(levels.size)
            for (v in levels) {
                out.writeByte(((v + DB_OFFSET) * 2f).roundToInt().coerceIn(0, 255))
            }
        }
        return bytes.toByteArray()
    }

    companion object {
        private const val MAGIC = 0x4C454E56 // "LENV"
        private const val VERSION = 1
        private const val DB_OFFSET = 100f
        private const val SMOOTH_RADIUS = 2

        /** Lee lo guardado. Null si está dañado o es de otro audio (otro tamaño). */
        fun fromBytes(data: ByteArray, contentLength: Long): AudioEnvelope? {
            return try {
                DataInputStream(ByteArrayInputStream(data)).use { input ->
                    if (input.readInt() != MAGIC) return null
                    if (input.readInt() != VERSION) return null
                    if (input.readLong() != contentLength) return null
                    val frameMs = input.readInt()
                    val count = input.readInt()
                    if (frameMs <= 0 || count <= 0 || count > 2_000_000) return null
                    val levels = FloatArray(count)
                    for (i in 0 until count) {
                        levels[i] = input.readUnsignedByte() / 2f - DB_OFFSET
                    }
                    AudioEnvelope(frameMs / 1000.0, levels)
                }
            } catch (e: Exception) {
                null
            }
        }

        private fun smoothed(src: FloatArray): FloatArray {
            val n = src.size
            val out = FloatArray(n)
            if (n == 0) return out
            val prefix = DoubleArray(n + 1)
            for (i in 0 until n) prefix[i + 1] = prefix[i] + src[i]
            for (i in 0 until n) {
                val a = max(0, i - SMOOTH_RADIUS)
                val b = min(n - 1, i + SMOOTH_RADIUS)
                out[i] = ((prefix[b + 1] - prefix[a]) / (b - a + 1)).toFloat()
            }
            return out
        }

        private fun percentile(src: FloatArray, p: Float): Float {
            if (src.isEmpty()) return -DB_OFFSET
            val sorted = src.copyOf()
            sorted.sort()
            return sorted[(sorted.size * p).toInt().coerceIn(0, sorted.size - 1)]
        }
    }
}
