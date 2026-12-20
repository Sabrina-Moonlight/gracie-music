/**
 * vivimusic Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.music.vivi.lyrics.voice

import android.content.Context
import com.k2fsa.sherpa.onnx.FeatureConfig
import com.k2fsa.sherpa.onnx.OfflineModelConfig
import com.k2fsa.sherpa.onnx.OfflineRecognizer
import com.k2fsa.sherpa.onnx.OfflineRecognizerConfig
import com.k2fsa.sherpa.onnx.OfflineTransducerModelConfig
import kotlinx.coroutines.ensureActive
import java.io.File
import kotlin.coroutines.coroutineContext

/**
 * Escucha una cancion ya decodificada (16 kHz mono) con el modelo de voz y devuelve las palabras
 * oidas con su inicio en segundos. Misma configuracion que la prueba (VoiceProbe), pero con un solo
 * hilo de calculo para ser amable con la bateria y la musica. Quien la llame debe estar en un hilo
 * de prioridad baja; lanza CancellationException si se cancela.
 */
internal object VoiceListener {
    private const val CHUNK_SECONDS = 20

    suspend fun listen(context: Context, samples: FloatArray, numThreads: Int = 1): List<TimedWord> {
        val dir = VoiceModel.directory(context)
        val recognizer = OfflineRecognizer(
            config = OfflineRecognizerConfig(
                featConfig = FeatureConfig(sampleRate = VoicePcmDecoder.TARGET_RATE, featureDim = 80),
                modelConfig = OfflineModelConfig(
                    transducer = OfflineTransducerModelConfig(
                        encoder = File(dir, VoiceModel.ENCODER).absolutePath,
                        decoder = File(dir, VoiceModel.DECODER).absolutePath,
                        joiner = File(dir, VoiceModel.JOINER).absolutePath,
                    ),
                    tokens = File(dir, VoiceModel.TOKENS).absolutePath,
                    numThreads = numThreads,
                    modelType = "transducer",
                ),
                decodingMethod = "greedy_search",
            ),
        )
        val heard = ArrayList<TimedWord>()
        try {
            val chunk = CHUNK_SECONDS * VoicePcmDecoder.TARGET_RATE
            var pos = 0
            while (pos < samples.size) {
                coroutineContext.ensureActive()
                val end = minOf(samples.size, pos + chunk)
                if (end - pos >= VoicePcmDecoder.TARGET_RATE / 4) {
                    val offset = pos.toDouble() / VoicePcmDecoder.TARGET_RATE
                    val stream = recognizer.createStream()
                    try {
                        stream.acceptWaveform(samples.copyOfRange(pos, end), VoicePcmDecoder.TARGET_RATE)
                        recognizer.decode(stream)
                        val result = recognizer.getResult(stream)
                        heard += VoiceProbe.mergeTokens(result.tokens, result.timestamps, offset)
                    } finally {
                        stream.release()
                    }
                }
                pos = end
            }
        } finally {
            recognizer.release()
        }
        return heard
    }
}
