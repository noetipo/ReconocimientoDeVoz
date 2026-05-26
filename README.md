# Reconocimiento de Orador en Android (TFLite + Compose)

Aplicacion Android nativa en Kotlin/Jetpack Compose para clasificar cual de 5 oradores se parece mas al audio de entrada.

## Archivos requeridos del modelo

Coloca estos archivos en `app/src/main/assets/`:

- `speaker_recognition.tflite` (modelo TFLite)
- `labels.txt` (5 lineas, una por clase, en orden de salida)

La prueba por archivo usa WAV reales del dataset en `app/src/main/assets/audios_prueba/`:

- `Benjamin_Netanyau__0.wav`
- `Jens_Stoltenberg__0.wav`
- `Julia_Gillard__0.wav`
- `Magaret_Tarcher__0.wav`
- `Nelson_Mandela__0.wav`

## Dependencias clave

Se usa TensorFlow Lite solo con ops builtin:

- `org.tensorflow:tensorflow-lite:2.16.1`

Solo se mantiene esa dependencia porque el modelo fue reexportado sin Flex.

## Como compilar

```bash
./gradlew :app:assembleDebug
```

## Que valida cada prueba

1. **Prueba 1 - Archivo (limpia)**
   - Selecciona un `.wav` (PCM16, mono idealmente 16 kHz).
   - La app normaliza y ajusta la señal a `[1, 16000]` en `[-1, 1]`.
   - Sirve para validar que la exportacion TFLite y el preprocesado interno del grafo coinciden con Python.

2. **Prueba 2 - Microfono (en vivo)**
   - Graba 1 segundo con `AudioRecord` (16 kHz, mono, PCM16).
   - Convierte `short` a `float` con division entre `32768f`.
   - Sirve para evaluar robustez en condiciones reales con ruido ambiente.

En ambos modos se muestra:

- orador predicho
- confianza (%)
- las 5 probabilidades ordenadas

