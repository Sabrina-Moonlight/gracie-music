# Lista — gracie-music (sílaba por sílaba, workflow, icono) — acumulativa, vale solo esta

## Proyecto
App de música Android (Kotlin, Compose), paquete `com.music.vivi`. Letras sílaba por sílaba:
- Corte y reparto de tiempo: `app/src/main/kotlin/com/music/vivi/lyrics/LyricsSyllables.kt`. Único punto de entrada: `LyricsSyllables.apply`, llamado desde `LyricsUtils.parseLyrics` (línea ~431). Interruptor en `ui/component/Lyrics_v2.kt` (~356).
- Diccionario inglés (~2090 palabras ya partidas, manda sobre las reglas): `lyrics/LyricsEnglishDict.kt`.
- Dibujo/animación: `ui/component/lyrics/words/*` (Apple, Braccato, Expressive, Simple, WordAnimationUtils). Agrupa trozos por `hasTrailingSpace`.
- El entorno de trabajo no tiene Kotlin: nada se pudo compilar ni ejecutar, solo lectura, trazas a mano y `grep`.

## Hecho
- v01: SOLO INGLÉS (toda palabra/línea con reglas de inglés; canción no inglesa se deja intacta, umbral 2 palabras marcadoras; tildes/ñ/rayas se quitan antes de cortar, misma longitud).
- v02 `gracie-music-v02-feat-acento-any.zip` (incluye v01, mismo archivo): (a) tabla `EN_STRESS_AT` con ~190 palabras donde el acento no es la primera sílaba (for-GET, to-NIGHT, with-OUT, hel-LO, un-der-STAND); (b) palabras en -tion/-sion acentúan la sílaba anterior; (c) any + one/thing/more/body/way/time... se corta an-y-one. Verificado: releído, sin restos de `EN_STRESS_SECOND`, trazas a mano de forget, hello, understand, actions, anyone, anything, anybody.

- v04 `gracie-music-v04-fix-corte-ing.zip` (incluye v01 y v02, mismo archivo): (a) terminación -ing/-in' ahora corta justo antes de "ing" (wish-ing, wash-ing, lov-ing, com-ing, mak-ing, bath-ing; antes salía wi-shing, lo-ving, co-ming); se mantienen run-ning, crum-bling, draw-ing, be-ing, y no-thing/some-thing (compuestas). Motivo: el propio diccionario ya usaba cloth-ing; (b) excepciones rhythm -> rhy-thm y Beyoncé -> be-yon-ce (acento en yon). Verificado: releído el bloque, trazas a mano de wishing, loving, running, being, crumbling, rhythm, beyonce; -ed/-es/y-vocal trazados (loved, needed, tried, played, kissed, boxes, baby, crazy, flying) sin fallos.

- v05 `gracie-music-v05-fix-reglas-diccionario.zip` (incluye v01, v02 y v04; archivos `LyricsSyllables.kt` y `LyricsEnglishDict.kt`). Se probaron ~800 palabras de letras con una copia en Python de las reglas (hecha en el entorno de trabajo, NO es parte del proyecto) y se arreglaron los fallos reales: (a) plural -ings (feel-ings, meet-ings, be-ings; antes fee-lings); (b) -away (get-a-way, hide-a-way, far-a-way; antes ge-taw-ay); (c) -shes/-ches/-sher/-cher (wash-es, dish-es, teach-er, rich-er, push-er; antes wa-shes, ri-cher); (d) "yea" una sola sílaba (antes ye-a); (e) diccionario nuevo `TANDA_EXTRA` (21 palabras): nev-er, e-lev-en, el-e-ment, cre-at-ing, re-al-ized, lone-li-er, busi-ness, ug-ly, deep-ly, cheap-ly, ma-chine, mi-chael, ra-chel, mi-chelle y no-thin' / some-thin' / an-y-thin' / ev-ery-thin'; (f) acento de "eleven" en la 2.ª. Verificado: la copia en Python da lo esperado en todas, y antes/después solo cambian las palabras buscadas (28 cambios, todos mejoras). No compilado.

- v06 `gracie-music-v06-fix-pesos-tiempos.zip` (solo `LyricsSyllables.kt`; incluye todo lo anterior): (a) la última sílaba ya NO pesa x1.2 si es un final flojo de palabra de varias sílabas (`WEAK_TAIL_REGEX`: -er, -y, -le, -en, -ed, -es, -ing, -ly, -ness...), salvo que sea la sílaba acentuada (be-LOW, re-PLY siguen largas); (b) piso por sílaba `MIN_SYLLABLE_SECONDS` 0.04 -> 0.06 s (menos parpadeo; palabras de 2 sílabas de menos de 0.12 s se dejan enteras). Simulación en Python: wa-ter 0.32/0.28, ba-by 0.35/0.26, walk-ing 0.36/0.24, for-get 0.23/0.37, be-low 0.21/0.39. `tailSuspect` y proveedores con sílabas: revisados, sin cambios (la lógica es coherente). No compilado.

- v07 `gracie-music-v07-fix-guion-expressive.zip` (solo `ui/component/lyrics/words/Expressive.kt`): una palabra con guion que llega entera (lo-lo-love, última de la línea o sola) ya no se parte en trozos iguales: el tiempo se reparte según las letras de cada trozo. Revisado sin cambios: `alignSyllablesForFormatting` (busca cada sílaba en orden en el texto; correcto con trozos contiguos), saltos de línea (no hay punto de corte dentro de una palabra sin espacios), máscaras por sílaba (usan posiciones del texto ya medido). Solo Expressive tenía el reparto igual. No compilado.

- v08 `gracie-music-v08-feat-pruebas-silabas.zip` (archivo nuevo `app/src/test/kotlin/com/music/vivi/lyrics/LyricsSyllablesTest.kt`, JUnit 4 como `BiniLyricsProviderTest`): 8 tests con ~30 palabras (-ing, -ings, getaway, -es/-er, anyone/anything, rhythm, beyonce, never, eleven, element, baby, crazy, forget, hello, tonight, water, yea). Las esperadas salen de lo ya verificado en v02-v05 y del diccionario. NO se pudo ejecutar (sin Kotlin): puede fallar alguna palabra por una expectativa mal copiada; el mensaje dice cuál. Se ejecuta con `./gradlew :app:testDebugUnitTest --tests "*LyricsSyllablesTest"` o en el workflow de tests si existe.

- v09 (sin ZIP; archivo suelto `sort_uploads.yml` para `.github/workflows/sort_uploads.yml`, ella lo pega a mano en GitHub): Sort Uploads ahora borra los `.md` con nombre `gracie-*-lista-*.md` que lleguen a `0-sort-uploads/` (4 cambios: contador `listas=0`; caso en el bucle de sueltos con `git rm -q -f`; la condición del commit suma `listas`; mensaje "chore: borrar lista subida" si solo había listas). Una lista sola NO lanza Release (`movidos` no la cuenta). Otros .md desconocidos siguen dando error como antes. Probado en un repo de prueba con el script real: solo lista -> se borra y hace commit chore, `pendientes=0`; lista + otro .md -> la lista se borra, el otro queda pendiente. Falta que ella lo pegue en GitHub y lo pruebe.

- v10 `gracie-music-v10-feat-icono-version-9.zip`: icono nuevo con la foto que ella subió, recortada en círculo (cuadrado 610 px centrado en la cara, máscara circular). Es un icono adaptativo: `drawable/ic_launcher_foreground.webp` (432 px, círculo de 72dp centrado = zona visible, resto transparente) sobre fondo negro (`values/ic_launcher_background.xml` #66302C -> #000000; el fondo "static" ya era negro). También regenerados `mipmap-*/ic_launcher.png`, `ic_launcher_foreground.png`, `ic_launcher_background.png` (5 densidades). Manifiesto, widgets (`@mipmap/ic_launcher`) y `widget_turntable_default_art` usan esos mismos recursos, no hizo falta tocarlos; en el código Kotlin no hay referencias al icono. Versión: `app/build.gradle.kts` versionCode 81 -> 82, versionName "8.0.0" -> "9.0.0" (Release no calcula versión por su cuenta). Verificado: tamaños y transparencia de los PNG/WebP, vista previa del círculo, grep de todos los usos. No compilado ni visto en un teléfono.

## Pendiente (una parte por entrega, en orden)
(Todo lo planeado está hecho; falta que ella pruebe v09 y v10. Si pide más, se añade aquí.)

## Hallazgos (no tocados)
- `mipmap-*/ic_launcher_monochrome.png` y `drawable/ic_launcher_monochrome.webp` son del icono viejo y NO se usan (los XML adaptativos no tienen `<monochrome>`); si quiere icono temático de Android 13, hay que crear una silueta y añadir `<monochrome>`.
- `drawable/ic_launcher_background_v31.xml` (degradado teal) tampoco se usa.
- Vocal doble + una consonante + er (coo-ler, lou-der, lea-der, rea-der) se corta antes de la consonante; se lee bien, no es error grave; se puede mejorar si ella lo pide.
- Sort Uploads: un .md suelto que no sea lista sigue dando error si no existe en el repo (por diseño).
- Código español (ES_WORDS, ES_THREE_LETTER, ramas `es`) sin uso: limpiar luego.
- `Lyrics_v2.kt` ~1446 vuelve a llamar `parseLyrics` sin fijar antes `LyricsSyllables.enabled` (el ~356 sí).
- Canciones cuyo proveedor no trae tiempo por palabra no reciben sílabas (por diseño).

## Decisiones y suposiciones
- Usuaria solo escucha inglés; canciones no inglesas quedan intactas.
- Tabla de acento: índice 1 = segunda sílaba, 2 = tercera; si la palabra se corta en menos sílabas, se ignora.
- Número de entrega v02 por seguir v01 (si ya hay otro número, renombrar).

## Verificación
- Hecho: lectura, trazas a mano, revisión de usos. No compilado.
- Ella debe probar (v06): compilar; ver que "water", "baby", "walking" no se quedan largos en la última sílaba y que no hay parpadeo en palabras rápidas. Antes (v02): compilar; en una canción inglesa con letras por palabra, ver que "forget", "tonight", "hello" sostienen la segunda sílaba, y que "anyone" se ilumina en 3 trozos (an-y-one). Si falla la compilación, copiar la línea en rojo.

## Para retomar
Siguiente paso exacto: esperar su prueba de v09 (workflow) y v10 (icono/versión). Si ella reporta tests fallidos de `LyricsSyllablesTest`, corregir la expectativa o la regla primero. Las partes 6 y 7 van al final; para la 7 pedirle antes la imagen del icono. Truco: para probar reglas sin compilador se hizo una copia en Python de `syllableCuts` (inglés) y se corrió sobre listas de palabras; si hace falta, rehacerla leyendo el Kotlin.
