# Lista v03 — gracie-music: sílabas sincronizadas con el audio

## Proyecto
- App Android de música (Kotlin 2.3.10, Compose, Media3 1.7.1, Hilt). Repo `gracie-music`, `APP` = `music`. applicationId com.gracie.graciemusic, minSdk 26, flavors `abi` y `variant`.
- Módulos: `app`, `innertube`, `jiosaavn`, `lyricsProvider`.
- Letras en `app/src/main/kotlin/com/music/vivi/`:
  - `lyrics/LyricsEntry.kt`: `WordTimestamp(text, startTime, endTime, hasTrailingSpace, ...)`, segundos (Double).
  - `lyrics/LyricsUtils.kt`: `parseLyrics` termina con `LyricsSyllables.apply`. En el formato "rich sync" (`<mm:ss.xx> palabra`) el fin de cada palabra = inicio de la siguiente (~línea 506); `trimPausedWordEnd` solo recorta pausas de más de 1,8 s. Pausas más cortas quedan DENTRO de la palabra.
  - `lyrics/LyricsSyllables.kt`: corta palabras en sílabas y reparte tiempo; con `audioEnvelope` != null pasa los cortes por `SyllableBoundaryRefiner`.
  - `lyrics/AudioEnvelope.kt`, `SyllableBoundaryRefiner.kt`, `LyricsAudioEnvelopeStore.kt`: curva de volumen de la voz (cada 10 ms) leída de la caché de audio, guardada en `cacheDir/lyrics_env`.
  - `ui/component/Lyrics_v2.kt`: arma `lines` con `remember(..., activeEnvelope)`. Muchos efectos y listas dependen de la identidad de `lines` (por eso rearmarla reinicia la letra).
  - Ajuste «Ajustar sílabas al audio» (`LyricsAudioSyllablesKey`) en Apariencia.
- Cachés de audio: `@PlayerCache`, `@DownloadCache`, clave = `mediaId`. Tamaño en `song.format.contentLength`.
- El entorno de Claude no tiene Kotlin/Gradle ni red: nada se compila ni se bajan modelos aquí.

## Hecho
- **v02 (`gracie-music-v02-feat-sync-audio.zip`):** parte 1, afinar cortes de sílaba con el audio (ver arriba). Verificado solo con copia en Python.
- **v03 (`gracie-music-v03-fix-reinicio-letra.zip`):** arregla el "reinicio" de la letra.
  - Causa: cuando llegaba la curva de audio (al terminar de guardarse la canción en caché, o al leerla del disco) se rearmaba `lines` en pleno canto y eso reiniciaba efectos, scroll y animaciones.
  - `LyricsAudioEnvelopeStore.kt`: nueva `peek(mediaId)` (curva en memoria, instantánea).
  - `Lyrics_v2.kt`: `audioEnvelope` arranca con `peek` (sin rearmado si ya estaba en memoria); nuevo estado `appliedEnvelope`; `activeEnvelope` sale de él. Un efecto nuevo (tras armar `lines`) aplica la curva nueva solo si: pantalla recién abierta (<1,5 s), canción en pausa, posición <1,5 s, o hueco sin letra activa (>0,8 s hasta la siguiente línea). Si nunca hay momento, se aplica la próxima vez que se abra la canción.
  - Verificado: diff contra original (solo esos cambios), llaves y paréntesis balanceados, `grep` de usos. NO compilado.

## Pendiente (en orden)
1. Que ella pruebe v03 (ver Verificación).
2. **v04 (feat/fix): recortar con el audio el final estirado de las palabras.** Hipótesis fuerte de por qué "se ven mal": en rich sync, una pausa corta (<1,8 s) entre palabras se cuenta como parte de la palabra anterior. Idea: con la curva, si la voz se apaga claramente antes del fin de la palabra, mover el fin al último punto con voz (solo si la bajada es clara; ante la duda no tocar). Probar con audio sintético en Python como en v02. Decidir si aplica a todas las palabras o solo a las partidas en sílabas (lo más útil: todas).
3. **Parte 2 con modelo (alineación forzada):** no se hace a ciegas. Antes necesita decisiones de ella (ver Decisiones). Solo si v04 no convence.

## Hallazgos
- El tiempo "extra" en palabras NO es necesariamente del proveedor: en rich sync lo produce el propio formato (fin = inicio de la siguiente palabra). Otros formatos con fin real (`parseWordTimestamps`, `parts[2]`) sí vienen del proveedor.
- La curva solo existe con la canción COMPLETA en caché; en una canción nueva la mejora llega tarde (ahora sin reinicio, en un momento tranquilo).
- `LyricsSyllables.enabled` / `.audioEnvelope` son variables globales (diseño previo); seguro porque se limpian al terminar `parseLyrics`.
- Nuvio (`gracie-nuvio`, GPL-3.0): Silero VAD + sherpa-onnx con modelo inglés ~74 MB, pensado para diálogo de películas; no fija sílabas. Solo guía, no se copió código.
- Las cadenas del ajuste solo existen en inglés, `es` y `es-rUS`.

## Decisiones y suposiciones
- Un cambio por entrega: v03 solo el reinicio.
- Por qué la parte 2 no va ahora: Claude no puede bajar el modelo, ver sus entradas/salidas ni compilar la librería (sherpa-onnx/onnxruntime no están en `app/build.gradle.kts`), y un modelo de voz sobre canto con instrumental es poco fiable. Para hacerla bien harían falta: (a) idioma(s) a soportar, (b) si acepta una descarga de ~70–300 MB, (c) subir al chat el modelo elegido o el repo de Nuvio para leer su código real.
- Suposición sin confirmar: que el "reinicio" que ella ve sea el rearmado por la curva (encaja con "a veces", en canciones recién guardadas). Si sigue pasando con v03, la causa es otra (p. ej. cambio de `currentLyrics` o de `lyricsOffset`) y hay que pedirle qué hacía en ese momento.

## Verificación
- Hecho en Claude: diff, balance de llaves, `grep`. No se pudo compilar ni probar en teléfono.
- Que pruebe ella: (1) subir v03 y esperar el release; (2) poner una canción que NO tenga guardada, abrir letras y dejarla sonar entera con la pantalla de letras abierta: no debe haber saltos ni reinicios en pleno canto; (3) repetir la misma canción ya completa: las sílabas afinadas deben verse desde el inicio; (4) cerrar y abrir la pantalla de letras a mitad de canción: no debe haber salto raro; (5) si el reinicio sigue, contar en qué momento pasa y qué canción. Si falla la compilación, copiar la línea en rojo.

## Para retomar
- Archivos tocados en v03: `Lyrics_v2.kt` (bloque `audioEnvelope`/`appliedEnvelope` ~294-325 y efecto nuevo ~513), `LyricsAudioEnvelopeStore.kt` (`peek`).
- Trampas: no tocar `claude.md`; cambiar la identidad de `lines` reinicia la letra, evitarlo; los cortes se calculan en tiempo de letra pero se miran en tiempo de audio (`offsetSeconds`).
- Siguiente paso exacto: según su prueba, hacer v04 (recorte del fin de palabra con la curva) en `SyllableBoundaryRefiner.kt`/`LyricsSyllables.kt` con test en Python y test Kotlin nuevo.
