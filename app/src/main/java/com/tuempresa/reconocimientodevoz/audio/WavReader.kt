package com.tuempresa.reconocimientodevoz.audio

import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.roundToInt

object WavReader {
    private const val TARGET_SAMPLE_RATE = 16_000
    private const val TARGET_SAMPLES = 16_000

    /**
     * Lee WAV PCM16, convierte a mono flotante [-1,1], remuestrea a 16 kHz y ajusta a 16000 muestras.
     */
    fun readWavMono16k(inputStream: InputStream): FloatArray {
        val bytes = inputStream.readBytes()
        require(bytes.size >= 44) { "Archivo WAV demasiado pequeno" }
        require(bytes.toAscii(0, 4) == "RIFF") { "Cabecera WAV invalida (RIFF)" }
        require(bytes.toAscii(8, 12) == "WAVE") { "Cabecera WAV invalida (WAVE)" }

        var channels = 0
        var sampleRate = 0
        var bitsPerSample = 0
        var audioFormat = 0
        var dataOffset = -1
        var dataSize = 0

        var offset = 12
        while (offset + 8 <= bytes.size) {
            val chunkId = bytes.toAscii(offset, offset + 4)
            val chunkSize = bytes.leInt(offset + 4)
            val payloadOffset = offset + 8

            if (payloadOffset + chunkSize > bytes.size || chunkSize < 0) {
                break
            }

            when (chunkId) {
                "fmt " -> {
                    require(chunkSize >= 16) { "Chunk fmt incompleto" }
                    audioFormat = bytes.leShort(payloadOffset).toInt() and 0xFFFF
                    channels = bytes.leShort(payloadOffset + 2).toInt() and 0xFFFF
                    sampleRate = bytes.leInt(payloadOffset + 4)
                    bitsPerSample = bytes.leShort(payloadOffset + 14).toInt() and 0xFFFF
                }
                "data" -> {
                    dataOffset = payloadOffset
                    dataSize = chunkSize
                }
            }

            // Los chunks WAV se alinean a 2 bytes.
            offset = payloadOffset + chunkSize + (chunkSize and 1)
        }

        require(audioFormat == 1) { "Solo se admite WAV PCM sin compresion" }
        require(channels >= 1) { "WAV con canales invalidos" }
        require(sampleRate > 0) { "WAV con sample rate invalido" }
        require(bitsPerSample == 16) { "Solo se admite PCM 16-bit" }
        require(dataOffset >= 0 && dataSize > 0) { "No se encontro chunk de datos WAV" }

        val frameCount = dataSize / (2 * channels)
        require(frameCount > 0) { "WAV sin muestras PCM" }

        val mono = FloatArray(frameCount)
        var cursor = dataOffset
        for (frame in 0 until frameCount) {
            var sum = 0f
            for (channel in 0 until channels) {
                val sample = bytes.leShort(cursor).toFloat() / 32768f
                sum += sample
                cursor += 2
            }
            mono[frame] = (sum / channels).coerceIn(-1f, 1f)
        }

        val resampled = if (sampleRate == TARGET_SAMPLE_RATE) {
            mono
        } else {
            resampleLinear(mono, sampleRate, TARGET_SAMPLE_RATE)
        }

        return fitToTarget(resampled, TARGET_SAMPLES)
    }

    private fun resampleLinear(input: FloatArray, sourceRate: Int, targetRate: Int): FloatArray {
        if (input.isEmpty()) return FloatArray(0)

        val outputLength = ((input.size.toDouble() * targetRate) / sourceRate)
            .roundToInt()
            .coerceAtLeast(1)
        if (outputLength == 1) return floatArrayOf(input.first())

        val output = FloatArray(outputLength)
        for (i in output.indices) {
            val srcPosition = i * (sourceRate.toDouble() / targetRate.toDouble())
            val left = srcPosition.toInt().coerceIn(0, input.lastIndex)
            val right = (left + 1).coerceAtMost(input.lastIndex)
            val frac = (srcPosition - left).toFloat()
            output[i] = input[left] + (input[right] - input[left]) * frac
        }
        return output
    }

    private fun fitToTarget(input: FloatArray, targetSize: Int): FloatArray {
        if (input.size == targetSize) return input

        val output = FloatArray(targetSize)
        val copyLength = minOf(input.size, targetSize)
        input.copyInto(output, endIndex = copyLength)
        return output
    }

    private fun ByteArray.toAscii(start: Int, end: Int): String {
        return String(copyOfRange(start, end), Charsets.US_ASCII)
    }

    private fun ByteArray.leInt(offset: Int): Int {
        return ByteBuffer.wrap(this, offset, 4).order(ByteOrder.LITTLE_ENDIAN).int
    }

    private fun ByteArray.leShort(offset: Int): Short {
        return ByteBuffer.wrap(this, offset, 2).order(ByteOrder.LITTLE_ENDIAN).short
    }
}

