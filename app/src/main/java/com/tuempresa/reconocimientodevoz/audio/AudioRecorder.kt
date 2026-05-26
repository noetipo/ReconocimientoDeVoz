package com.tuempresa.reconocimientodevoz.audio

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder

object AudioRecorder {
    private const val SAMPLE_RATE = 16_000
    private const val TARGET_SAMPLES = 16_000

    /**
     * Graba exactamente 1 segundo de audio mono a 16 kHz y lo normaliza a [-1, 1].
     */
    @SuppressLint("MissingPermission")
    fun recordOneSecond16kMono(): FloatArray {
        val minBufferSizeBytes = AudioRecord.getMinBufferSize(
            SAMPLE_RATE,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
        )

        require(minBufferSizeBytes > 0) {
            "No se pudo inicializar AudioRecord (buffer invalido)"
        }

        val audioRecord = AudioRecord(
            MediaRecorder.AudioSource.MIC,
            SAMPLE_RATE,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
            minBufferSizeBytes,
        )

        require(audioRecord.state == AudioRecord.STATE_INITIALIZED) {
            "AudioRecord no pudo inicializarse"
        }

        val shortBuffer = ShortArray((minBufferSizeBytes / 2).coerceAtLeast(1024))
        val output = FloatArray(TARGET_SAMPLES)
        var totalRead = 0

        try {
            audioRecord.startRecording()

            while (totalRead < TARGET_SAMPLES) {
                val toRead = minOf(shortBuffer.size, TARGET_SAMPLES - totalRead)
                val read = audioRecord.read(shortBuffer, 0, toRead, AudioRecord.READ_BLOCKING)
                if (read <= 0) {
                    error("Error de lectura de microfono: codigo $read")
                }

                for (i in 0 until read) {
                    output[totalRead + i] = (shortBuffer[i] / 32768f).coerceIn(-1f, 1f)
                }
                totalRead += read
            }
        } finally {
            audioRecord.stop()
            audioRecord.release()
        }

        return output
    }
}

