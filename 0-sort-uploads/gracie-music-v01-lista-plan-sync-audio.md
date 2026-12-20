# Lista v01 — gracie-music: sílabas sincronizadas con el audio

## Proyecto
- App Android de música (Kotlin, Compose, Media3/ExoPlayer, Hilt). Carpeta del repo: `gracie-music`. `APP` = `music`.
- `applicationId` com.gracie.graciemusic, minSdk 26, compileSdk 37, flavors `abi` y `variant` (app/build.gradle.kts).
- Módulos: `app`, `innertube`, `jiosaavn`, `lyricsProvider` (proveedores de letras: LrcLib, KuGou, BetterLyrics, YouLyPlus, Paxsenix, Unison).
- Código propio de letras en `app/src/main/kotlin/com/music/vivi/`:
  - `lyrics/LyricsEntry.kt`: `LyricsEntry(time, text, words)` y `WordTimestamp(text, startTime, endTime, hasTrailingSpace, isBackground, isLineTimed)`. Los tiempos de `WordTimestamp` son Double (segundos, no lo comprobé a fondo: confirmar en el parser antes de usarlo).
  - `lyrics/LyricsUtils.kt` ~línea 431: al terminar de leer la letra llama `LyricsSyllables.apply(parsed)`.
  - `lyrics/LyricsSyllables.kt` (1144 líneas): corta palabras en sílabas con reglas (solo inglés y español) y reparte el tiempo de la palabra según el tamaño de cada sílaba. Esto es "lo que adivina". Solo toca palabras enteras (si el proveedor ya trae sílabas, no las toca). Ya hay test: `app/src/test/.../LyricsSyllablesTest.kt`.
  - `lyrics/LyricsEnglishDict.kt`: diccionario de cortes en inglés (manda sobre las reglas).
  - `ui/component/Lyrics_v2.kt` ~líneas 250-356: lee el ajuste y pone `LyricsSyllables.enabled`.
  - Ajuste actual: `LyricsAutoSyllablesKey` (constants/PreferenceKeys.kt:397), interruptor en `ui/screens/settings/AppearanceSettings.kt` ~líneas 1713-1726. Hay lista `noSyllableSongs` por canción.
  - Animaciones por palabra/sílaba: `ui/component/lyrics/words/` (Apple, Braccato, Expressive, Simple).
- Audio/reproductor: `playback/MusicService.kt`. Dos cachés `SimpleCache` (di/AppModule.kt): `@PlayerCache` (carpeta `filesDir/exoplayer`, tamaño ajustable) y `@DownloadCache` (`filesDir/download`, sin límite). Clave de caché = `mediaId`. Ya existe un `AudioProcessor` propio (`playback/audio/SilenceDetectorAudioProcessor.kt`), así que hay ganchos para leer PCM durante la reproducción.

## Hecho
- Nada entregado todavía. Esta entrega es solo análisis y esta lista. No se tocó código.

## Pendiente (en orden)
1. **Parte 1 (siguiente, ZIP v02, tipo feat):** afinar los cortes de sílaba con el audio, sin modelos ni descargas.
   - Idea: la palabra ya trae inicio y fin. Dentro de esa ventana se mira el audio de la canción (volumen/energía y cambios de sonido) para ubicar dónde suena cada sílaba, usando el conteo de sílabas de `LyricsSyllables`.
   - Se calcula una vez por canción, se guarda, y se aplica sobre las sílabas que ya salen de `LyricsSyllables.apply`.
   - Con interruptor propio en ajustes (apagado = comportamiento actual, igual que ahora).
   - Si no hay audio en caché o falla algo: se queda el reparto actual, sin errores visibles.
   - Criterios de "terminado" a escribir al empezar (ej.: con el interruptor apagado nada cambia; con audio en caché las sílabas cambian de tiempo; sin audio no pasa nada raro).
2. **Parte 2 (solo si la parte 1 no convence):** alineación forzada con modelo (el texto ya se tiene; el modelo ubica palabras y sílabas en el audio). Idealmente separando voz de instrumental, lo cual es pesado en teléfono. Requiere descargar modelos y probar mucho en su teléfono.

## Hallazgos
- **Autosync de Nuvio** (`gracie-nuvio`, carpeta `composeApp/src/androidMain/kotlin/com/nuvio/app/features/player/audiosync/`):
  - Usa Silero VAD (`SileroVad.kt`) para saber dónde hay voz y sherpa-onnx (`asr/SherpaSpeechToText.kt`, `OfflineRecognizer`) para reconocer.
  - El modelo es inglés (zipformer GigaSpeech, int8, ~74 MB, se descarga aparte, no viene en la app). Los tiempos que da son por token (trozo de palabra), aproximados. Mueve subtítulos completos, no fija sílabas.
  - Está pensado para diálogo de películas. No es lo ideal para canto con instrumental.
  - Piezas reutilizables como guía: `AudioSyncDecoder.kt` (decodificar audio), `Fft.kt`, `SileroVad.kt`, `PlaybackAudioTap.kt`, `asr/WordAnchorMatcher.kt`.
  - Licencia GPL-3.0, igual que gracie-music. El plan no dice si se puede copiar: por defecto se usa solo de guía y se escribe código propio.
  - Para la parte 1 no hace falta sherpa ni modelos.
- gracie-music hoy no trae ninguna librería de reconocimiento de voz ni de modelos (busqué onnx, tflite, sherpa en app/build.gradle.kts: nada).
- Hay `LyricsSyllablesTest.kt`: sirve de modelo para probar la lógica nueva con datos de ejemplo.

## Decisiones y suposiciones
- Se empieza por la parte 1 por ser la más barata y segura; la 2 depende del resultado.
- Suposición sin confirmar: que el audio de la canción en reproducción esté en `playerCache` o `downloadCache` bajo la clave `mediaId`. Hay que comprobarlo leyendo `MusicService.kt` (~líneas 3370-3380) y `DownloadUtil.kt` antes de escribir código.
- Suposición sin confirmar: formato del audio de YouTube en caché (probablemente Opus/AAC); decodificar con `MediaExtractor`/`MediaCodec` de Android. Comprobar.
- Sin red en el entorno de Claude: no se pueden bajar modelos ni dependencias aquí.

## Verificación
- Hasta ahora solo lectura de código (estructura, llamadas y dependencias). Nada ejecutado.
- Claude no puede oír ni probar audio real aquí: la calidad del resultado de la parte 1 solo la puede juzgar ella en su teléfono, con canciones conocidas. Pedirle probar: una canción inglesa con letra palabra por palabra, una española, una sin tiempo por palabra, y una sin caché.

## Para retomar
- Primero: leer `MusicService.kt` y `DownloadUtil.kt` para ver cómo sacar el archivo/bytes de la caché por `mediaId`.
- Punto de enganche probable: justo después de `LyricsSyllables.apply` (LyricsUtils.kt ~431) o dentro de `Lyrics_v2.kt` (~353), porque ahí ya se conoce la canción actual.
- Interruptor nuevo: copiar el patrón de `LyricsAutoSyllablesKey` (PreferenceKeys.kt) y `AppearanceSettings.kt`; añadir textos en `strings.xml` (inglés y español).
- Siguiente paso exacto: escribir análisis, plan y criterios de "terminado" en el chat, y entregar `gracie-music-v02-feat-sync-audio.zip` + `gracie-music-v02-lista-sync-audio.md`.
