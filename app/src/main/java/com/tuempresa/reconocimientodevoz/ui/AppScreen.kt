package com.tuempresa.reconocimientodevoz.ui

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.tuempresa.reconocimientodevoz.audio.AudioRecorder
import com.tuempresa.reconocimientodevoz.audio.WavReader
import com.tuempresa.reconocimientodevoz.ml.SpeakerClassifier
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val SPEAKER_MAP = linkedMapOf(
    "Benjamin_Netanyau" to "Benjamin Netanyahu",
    "Jens_Stoltenberg" to "Jens Stoltenberg",
    "Julia_Gillard" to "Julia Gillard",
    "Magaret_Tarcher" to "Margaret Thatcher",
    "Nelson_Mandela" to "Nelson Mandela",
)

private data class ExampleClip(
    val buttonLabel: String,
    val fileName: String,
)

private val EXAMPLE_CLIPS = SPEAKER_MAP.map { (prefix, readableName) ->
    ExampleClip(
        buttonLabel = readableName.substringBefore(" "),
        fileName = "${prefix}__0.wav",
    )
}

private enum class InputMode {
    FILE,
    MICROPHONE,
}

private data class ClassificationUi(
    val source: String,
    val rankedResults: List<Pair<String, Float>>,
    val expectedSpeaker: String,
    val isCorrect: Boolean?,
)

private fun expectedSpeakerFromFileName(fileName: String): String {
    val prefix = fileName.substringBefore("__")
    return SPEAKER_MAP[prefix] ?: "Desconocido"
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var selectedMode by remember { mutableStateOf(InputMode.FILE) }
    var isLoading by remember { mutableStateOf(false) }
    var statusMessage by remember { mutableStateOf<String?>(null) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var result by remember { mutableStateOf<ClassificationUi?>(null) }

    val classifierInit = remember {
        runCatching { SpeakerClassifier(context) }
    }
    val classifier = classifierInit.getOrNull()

    DisposableEffect(classifier) {
        onDispose {
            classifier?.close()
        }
    }

    fun launchInference(source: String, samples: FloatArray, expectedSpeaker: String = "Desconocido") {
        if (classifier == null) {
            errorMessage = "No se pudo cargar el modelo TFLite. Verifica app/src/main/assets/speaker_recognition.tflite"
            return
        }

        scope.launch {
            isLoading = true
            statusMessage = "Ejecutando inferencia..."
            errorMessage = null
            result = null

            runCatching {
                withContext(Dispatchers.Default) {
                    classifier.classify(samples)
                }
            }.onSuccess { ranked ->
                val predictedSpeaker = ranked.firstOrNull()?.first
                val isCorrect = if (expectedSpeaker == "Desconocido" || predictedSpeaker == null) {
                    null
                } else {
                    expectedSpeaker == predictedSpeaker
                }
                result = ClassificationUi(
                    source = source,
                    rankedResults = ranked,
                    expectedSpeaker = expectedSpeaker,
                    isCorrect = isCorrect,
                )
                statusMessage = "Inferencia completada"
            }.onFailure { ex ->
                errorMessage = ex.message ?: "Error desconocido al ejecutar el modelo"
                statusMessage = null
            }

            isLoading = false
        }
    }

    fun runFromUri(uri: Uri) {
        scope.launch {
            isLoading = true
            statusMessage = "Leyendo WAV..."
            errorMessage = null
            result = null

            val samples = runCatching {
                withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)?.use { input ->
                        WavReader.readWavMono16k(input)
                    } ?: error("No se pudo abrir el archivo seleccionado")
                }
            }

            isLoading = false

            samples.onSuccess {
                val fileName = uri.lastPathSegment?.substringAfterLast('/') ?: "archivo_desconocido"
                launchInference(
                    source = "Archivo seleccionado",
                    samples = it,
                    expectedSpeaker = expectedSpeakerFromFileName(fileName),
                )
            }.onFailure { ex ->
                errorMessage = ex.message ?: "Archivo WAV invalido"
            }
        }
    }

    fun runFromAsset(fileName: String) {
        scope.launch {
            isLoading = true
            statusMessage = "Leyendo ejemplo desde assets..."
            errorMessage = null
            result = null

            val samples = runCatching {
                withContext(Dispatchers.IO) {
                    context.assets.open("audios_prueba/$fileName").use { input ->
                        WavReader.readWavMono16k(input)
                    }
                }
            }

            isLoading = false

            samples.onSuccess {
                launchInference(
                    source = "Ejemplo: $fileName",
                    samples = it,
                    expectedSpeaker = expectedSpeakerFromFileName(fileName),
                )
            }.onFailure { ex ->
                errorMessage = ex.message ?: "No se pudo leer el ejemplo WAV"
            }
        }
    }

    fun runFromMicrophone() {
        scope.launch {
            isLoading = true
            statusMessage = "Grabando 1 segundo..."
            errorMessage = null
            result = null

            val recorded = runCatching {
                withContext(Dispatchers.IO) {
                    AudioRecorder.recordOneSecond16kMono()
                }
            }

            isLoading = false

            recorded.onSuccess {
                launchInference(source = "Microfono (1s)", samples = it)
            }.onFailure { ex ->
                errorMessage = ex.message ?: "No se pudo grabar audio"
            }
        }
    }

    val filePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent(),
    ) { uri ->
        if (uri != null) {
            runFromUri(uri)
        }
    }

    val hasMicPermission = remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.RECORD_AUDIO,
            ) == PackageManager.PERMISSION_GRANTED,
        )
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        hasMicPermission.value = granted
        if (!granted) {
            errorMessage = "Permiso de microfono denegado"
            return@rememberLauncherForActivityResult
        }

        runFromMicrophone()
    }
    Scaffold(modifier = Modifier.fillMaxSize()) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = "Reconocimiento de orador (5 clases)",
                style = MaterialTheme.typography.headlineSmall,
            )
            Text(
                text = "El modelo predice entre Netanyahu, Stoltenberg, Gillard, Thatcher y Mandela.",
                style = MaterialTheme.typography.bodyMedium,
            )

            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                SegmentedButton(
                    selected = selectedMode == InputMode.FILE,
                    onClick = { selectedMode = InputMode.FILE },
                    shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                    label = { Text("Archivo") },
                )
                SegmentedButton(
                    selected = selectedMode == InputMode.MICROPHONE,
                    onClick = { selectedMode = InputMode.MICROPHONE },
                    shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                    label = { Text("Microfono") },
                )
            }

            if (selectedMode == InputMode.FILE) {
                Text(
                    text = "Prueba 1 (limpia): valida el flujo de WAV -> modelo TFLite.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Button(
                    onClick = { filePickerLauncher.launch("audio/*") },
                    enabled = !isLoading,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("Seleccionar WAV")
                }
                Text(
                    text = "Ejemplos del dataset (clip __0.wav por orador):",
                    style = MaterialTheme.typography.bodySmall,
                )
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    EXAMPLE_CLIPS.forEach { clip ->
                        Button(
                            onClick = { runFromAsset(clip.fileName) },
                            enabled = !isLoading,
                        ) {
                            Text(
                                text = clip.buttonLabel,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            } else {
                Text(
                    text = "Prueba 2 (en vivo): graba 1 segundo para evaluar robustez real.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Button(
                    onClick = {
                        val granted = ContextCompat.checkSelfPermission(
                            context,
                            Manifest.permission.RECORD_AUDIO,
                        ) == PackageManager.PERMISSION_GRANTED

                        hasMicPermission.value = granted

                        if (granted) {
                            runFromMicrophone()
                        } else {
                            permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                        }
                    },
                    enabled = !isLoading,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("Grabar 1 segundo y clasificar")
                }
                if (!hasMicPermission.value) {
                    Text(
                        text = "Se pedira permiso de microfono al iniciar la prueba.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }

            classifierInit.exceptionOrNull()?.let {
                Text(
                    text = "Error al inicializar modelo: ${it.message}",
                    color = MaterialTheme.colorScheme.error,
                )
            }

            if (isLoading) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
                    Text(statusMessage ?: "Procesando...")
                }
            }

            errorMessage?.let { message ->
                Text(text = message, color = MaterialTheme.colorScheme.error)
            }

            result?.let { ui ->
                ResultCard(ui)
            }
        }
    }
}

@Composable
private fun ResultCard(ui: ClassificationUi) {
    Surface(
        tonalElevation = 2.dp,
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            val best = ui.rankedResults.firstOrNull()
            Text(text = ui.source, style = MaterialTheme.typography.labelLarge)
            if (best != null) {
                Text(
                    text = "Orador esperado: ${ui.expectedSpeaker}",
                    style = MaterialTheme.typography.bodyLarge,
                )
                Text(
                    text = "Orador predicho: ${best.first}",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = "Confianza: ${"%.2f".format(best.second * 100f)}%",
                    style = MaterialTheme.typography.bodyLarge,
                )
                when (ui.isCorrect) {
                    true -> {
                        Text(
                            text = "Resultado: ✓ Correcto",
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    false -> {
                        Text(
                            text = "Resultado: ✗ Incorrecto",
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                    null -> {
                        Text(
                            text = "Resultado: sin referencia esperada",
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }
            }

            HorizontalDivider()
            Text(text = "Probabilidades (ordenadas)", style = MaterialTheme.typography.titleSmall)

            ui.rankedResults.forEachIndexed { index, (label, probability) ->
                val isWinner = index == 0
                Text(
                    text = "$label - ${"%.2f".format(probability * 100f)}%",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = if (isWinner) FontWeight.SemiBold else FontWeight.Normal,
                )
                LinearProgressIndicator(
                    progress = { probability.coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(modifier = Modifier.height(2.dp))
            }
        }
    }
}

