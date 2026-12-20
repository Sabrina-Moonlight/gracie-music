# Lista v02 — gracie-music: sílabas sincronizadas con el audio

## Proyecto
- App Android de música (Kotlin 2.3.10, Compose, Media3 1.7.1, Hilt 2.60). Repo `gracie-music`, `APP` = `music`.
- `applicationId` com.gracie.graciemusic, minSdk 26, compileSdk 37, flavors `abi` y `variant`.
- Módulos: `app`, `innertube`, `jiosaavn`, `lyricsProvider` (LrcLib, KuGou, BetterLyrics, YouLyPlus, Paxsenix, Unison).
- Letras en `app/src/main/kotlin/com/music/vivi/`:
  - `lyrics/LyricsEntry.kt`: `WordTimestamp(text, startTime, endTime, hasTrailingSpace, ...)`, tiempos en segundos (Double).
  - `lyrics/LyricsUtils.kt` ~431: `parseLyrics` termina con `LyricsSyllables.apply(parsed)`. Solo `Lyrics_v2.kt` llama a `parseLyrics` (líneas ~357 y ~1446 del share sheet).
  - `lyrics/LyricsSyllables.kt`: corta palabras en sílabas con reglas y reparte el tiempo (`splitOne` → `spreadSyllableTime`). Solo toca palabras enteras que el proveedor no partió.
  - `ui/component/Lyrics_v2.kt`: arma `lines` con `remember(...)`. Desfase de letra: `lyricsOffset` (ms) = `song.lyricsOffset + DefaultLyricsOffsetMs`; la letra activa es `posición + lyricsOffset`, así que tiempo de audio = tiempo de letra − offset.
  - Ajustes: `constants/PreferenceKeys.kt`, `ui/screens/settings/AppearanceSettings.kt`, textos en `res/values/`, `values-es/`, `values-es-rUS/` `vivi_strings.xml`.
- Audio: cachés `SimpleCache` (`@PlayerCache` = `filesDir/exoplayer`, `@DownloadCache` = `filesDir/download`), clave = `mediaId` (confirmado en `MusicService.kt` 3480 y `.setCustomCacheKey(song.id)`). El tamaño del archivo está en `song.format.contentLength` (base de datos).
- No hay compilador de Kotlin ni Gradle en el entorno de Claude: nada se compila aquí.

## Hecho
- **v02 `gracie-music-v02-feat-sync-audio.zip` (parte 1):** afina los cortes de sílaba con el volumen de la voz del audio ya guardado en caché.
  - `lyrics/AudioEnvelope.kt` (nuevo): curva de volumen, un valor cada 10 ms, con guardado/lectura en bytes y desfase letra-audio.
  - `lyrics/SyllableBoundaryRefiner.kt` (nuevo): mueve cada corte interior de la palabra a la bajada de volumen más clara cercana. Si no hay bajada clara no mueve nada. Inicio y fin de la palabra no cambian.
  - `lyrics/LyricsAudioEnvelopeStore.kt` (nuevo): lee el audio de la caché (descargas primero, luego canciones oídas) con MediaExtractor/MediaCodec, filtra la banda de la voz (250 Hz–3 kHz), calcula la curva y la guarda en `cacheDir/lyrics_env/<id>.env` (máx. 200 archivos). Si falla guarda `<id>.fail` para no reintentar. Nunca descarga de internet; solo lee si la canción está completa en caché.
  - `di/AudioCacheEntryPoint.kt` (nuevo): acceso a las dos cachés desde la pantalla.
  - `LyricsSyllables.kt`: nueva variable `audioEnvelope`; en `splitOne`, si no es null, pasa los cortes por el refinador. Null = comportamiento de antes.
  - `Lyrics_v2.kt`: carga la curva en segundo plano (reintenta cada 4 s hasta que la canción esté completa en caché), la pone antes de `parseLyrics` y la quita después. Las líneas se rearman cuando llega la curva o cambia el desfase.
  - Ajuste nuevo en Apariencia: «Ajustar sílabas al audio» (`LyricsAudioSyllablesKey`, activado por defecto). Solo actúa si «Dividir palabras en sílabas» está activo y la canción no está excluida.
  - Test nuevo `SyllableBoundaryRefinerTest.kt` (6 pruebas).
- Verificado: ver sección Verificación.

## Pendiente (en orden)
1. Que ella pruebe v02 en el teléfono y cuente si mejora (ver Verificación).
2. Según su resultado: ajustar umbrales (`MIN_PROMINENCE_DB`, `MIN_ABOVE_FLOOR_DB`, ventana) en `SyllableBoundaryRefiner.kt`, o pasar a la **parte 2** (alineación forzada con modelo, descarga de modelos, posible separación de voz). La parte 2 solo si la 1 no convence.
3. Si el rearmado de líneas al llegar la curva se nota (salto de scroll), hacerlo menos brusco.

## Hallazgos
- **Autosync de Nuvio** (`gracie-nuvio`, `composeApp/src/androidMain/.../player/audiosync/`): Silero VAD + sherpa-onnx con modelo inglés (~74 MB). Mueve subtítulos completos, no fija sílabas, y es para diálogo de películas. Piezas de guía: `AudioSyncDecoder.kt`, `SileroVad.kt`, `asr/WordAnchorMatcher.kt`. GPL-3.0 (igual que gracie-music); no se copió código.
- Limitación de v02: solo se afina cuando la canción está **completa** en caché (descargada, o ya escuchada entera). En una canción nueva, se afinará cuando termine de guardarse; mientras tanto se ve como antes.
- Limitación de v02: si los tiempos de palabra del proveedor van desfasados del audio, las bajadas que encuentre pueden ser de otra sílaba. El refinador solo mira dentro de la ventana de cada palabra y exige una bajada clara.
- Limitación: con música fuerte, la voz no está separada del instrumental; por eso el umbral es estricto y ante la duda no se mueve nada.
- `LyricsSyllables.enabled` y `.audioEnvelope` son variables globales (el diseño ya era así); funciona porque se leen en el mismo hilo y `audioEnvelope` se limpia siempre al terminar de leer la letra.
- Las cadenas del ajuste solo existen en inglés, `es` y `es-rUS` (igual que el ajuste de sílabas ya existente).

## Decisiones y suposiciones
- Refinar solo palabras que cortan nuestras reglas; las que el proveedor ya trae por sílabas conservan sus tiempos reales.
- Ajuste activado por defecto para que ella pueda probar; se apaga desde Apariencia.
- Suposición sin confirmar en dispositivo: que MediaExtractor/MediaCodec lean el audio de YouTube que hay en caché (Opus/WebM o AAC/M4A) a través de un `MediaDataSource` propio sobre `CacheDataSource` de solo lectura. El código está escrito según la API de Android/Media3 pero no se pudo compilar ni ejecutar aquí.
- Suposición sin confirmar: que `song.format.contentLength` coincide con el tamaño total del audio en caché (el propio `MusicService` lo usa igual en `markCachedIfFullyDownloaded`).

## Verificación
- Hecho en Claude: relectura de cada archivo y diff contra el original (solo los cambios previstos); revisión de llaves y paréntesis; XML de textos válido; `grep` de usos (`audioEnvelope`, `parseLyrics`, claves de ajuste); copia exacta del algoritmo en Python probada con audio sintético (bajadas reales → cortes en 1.255 y 1.735 con verdad en 1.25 y 1.75; nota sostenida, solo ruido → no se mueve; desfase de letra aplicado; palabra rápida de 5 sílabas → orden y 0,06 s mínimos); los escenarios del test de Kotlin también pasan en esa copia.
- **No verificado:** compilación de Kotlin, ejecución del test de Kotlin, decodificación real en teléfono, calidad con canciones reales.
- Que pruebe ella: (1) subir v02 y esperar el release; (2) Ajustes → Apariencia: debe salir «Ajustar sílabas al audio» activado; (3) tomar una canción inglesa que traiga tiempo por palabra y que ya tenga **descargada o escuchada completa**; abrir letras y comparar con el interruptor encendido y apagado; (4) probar una canción española y una sin caché (debe verse igual que antes); (5) si algo se ve peor, apagar el interruptor y contar qué canción fue. Si falla la compilación, copiar la línea en rojo.

## Para retomar
- Archivos tocados en v02: `LyricsSyllables.kt` (variable `audioEnvelope` y `splitOne`), `Lyrics_v2.kt` (bloque tras `showRomanized`, y el `remember` de `lines`), `AppearanceSettings.kt` (nuevo ítem tras el de sílabas), `PreferenceKeys.kt`, 3 `vivi_strings.xml`, más los 4 archivos nuevos y el test.
- Trampas: no tocar `claude.md`; los cortes se calculan en tiempo de letra pero se miran en tiempo de audio (`offsetSeconds` en `AudioEnvelope`); `LyricsAudioEnvelopeStore` es `@OptIn(UnstableApi::class)`; el ZIP lleva rutas completas desde la raíz del repo y no lleva la lista.
- Siguiente paso exacto: esperar el resultado de su prueba de v02; si falla algo, arreglarlo en v03 (`fix`); si funciona pero no convence, decidir con ella entre afinar umbrales o empezar la parte 2.
