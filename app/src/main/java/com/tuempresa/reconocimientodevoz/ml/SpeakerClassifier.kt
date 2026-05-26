package com.tuempresa.reconocimientodevoz.ml

import android.content.Context
import org.tensorflow.lite.Interpreter
import java.io.Closeable
import java.io.FileInputStream
import java.nio.ByteBuffer
import java.nio.channels.FileChannel

class SpeakerClassifier(context: Context) : Closeable {
    private val labels = loadLabels(context)
    private val interpreter = Interpreter(loadModelFile(context), Interpreter.Options())

    init {
        require(labels.isNotEmpty()) { "labels.txt esta vacio" }
    }

    /**
     * Ejecuta inferencia sobre una ventana de 1 segundo (16000 muestras) y devuelve etiquetas ordenadas.
     */
    fun classify(samples: FloatArray): List<Pair<String, Float>> {
        require(samples.size == INPUT_SAMPLES) {
            "Se esperaban $INPUT_SAMPLES muestras y se recibieron ${samples.size}"
        }

        val input = Array(1) { FloatArray(INPUT_SAMPLES) }
        samples.copyInto(input[0])

        val output = Array(1) { FloatArray(labels.size) }
        interpreter.run(input, output)

        return labels.zip(output[0].toList()).sortedByDescending { it.second }
    }

    override fun close() {
        interpreter.close()
    }

    private fun loadLabels(context: Context): List<String> {
        return context.assets.open(LABELS_FILE).bufferedReader().useLines { sequence ->
            sequence.map { it.trim() }.filter { it.isNotEmpty() }.toList()
        }
    }

    private fun loadModelFile(context: Context): ByteBuffer {
        return context.assets.openFd(MODEL_FILE).use { assetFileDescriptor ->
            FileInputStream(assetFileDescriptor.fileDescriptor).channel.use { channel ->
                channel.map(
                    FileChannel.MapMode.READ_ONLY,
                    assetFileDescriptor.startOffset,
                    assetFileDescriptor.declaredLength,
                )
            }
        }
    }

    private companion object {
        private const val MODEL_FILE = "speaker_recognition.tflite"
        private const val LABELS_FILE = "labels.txt"
        private const val INPUT_SAMPLES = 16_000
    }
}
