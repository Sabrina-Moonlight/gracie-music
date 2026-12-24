# Lista gracie-music v52

## Pedidos
**P1 (abierto) — Pedido (en simple):**
Gracie Music es una versión atrasada de Vivi Music; los dos cambiaron cosas.
1. Comparar los dos ZIP carpeta por carpeta y archivo por archivo (lo propio de Gracie y lo nuevo de Vivi).
2. Después, poner en Gracie las novedades, interfaces y cambios de Vivi. Analizar primero si algo cambió.
3. Player nuevo de Vivi conservando todas las funciones de su player v2, sus letras y proveedores. Vivi cambió una estrella y unos tres puntos: quiere los de su Gracie.
4. Luego intentará compilar; si hay error avisa y se corrige.
5. Estilos de letra Apple, Expressive, Braccato y Simple como en Metrolist, con interacciones, animaciones y todo lo relacionado; también sus proveedores actualizados. **Pedir Metrolist cuando toque.** Puede haber código nuevo y mejor que el que ya tiene.
6. Escuchar y descargar (streaming y conexiones) como en Metrolist: hoy Vivi no funciona y Metrolist sí. Primero investigar y luego aplicar.
**Resultado final:** compila; novedades de Vivi; player con sus opciones, SU estrella y SUS tres puntos; 4 estilos y proveedores al nivel de Metrolist; suena y descarga como Metrolist.
**Estado:** parcial. 1–3 hechos (falta que compile). 4: esperando su compilación. 5–6 pendientes.

**P5 — Pedido (en simple):** su GitHub tiene archivos distintos al old (antes trabajaba con otra IA, que agregó cosas). Preguntó si subir el old lo restaura; luego pidió: restaurar el old y ponerle encima el v50.
**Resultado final:** GitHub queda igual a old + v50 (con el arreglo de compilación de v51), sin lo agregado por la otra IA.
**Estado:** hecho (ZIP v52); falta que ella lo suba y compile.

Cerrados: P2, P3 y P4 (lo último de Vivi, hecho en v48–v50).

## Proyecto
- Android, Kotlin/Compose, Gradle. namespace `com.music.vivi`. Código: `app/src/main/kotlin/com/music/vivi/` (`K/`).
- Gracie `com.gracie.graciemusic` 9.0.0 (82); Vivi 7.0.5 (84). Conservar identidad, versión, firma e iconos de Gracie.
- Base: `gracie-music-main-old.zip` + último ZIP de entrega. Guía: `vivi-music-7_0_5.zip`.
- DB versión 34, igual en ambos (sin migración).

## Lo propio de Gracie (no perder)
- Player v2 (`Player_v2`, `PlayerV2Landscape`, `Queue_v2`, `BlurWanderDrift`), su estrella (`star_like`/`star_filled_liked`) y tres puntos.
- `Lyrics_v2`, `ui/component/lyrics/words/` (4 estilos ya existen), sílabas, fuente SF Pro, tests.
- Música local, sugerencias Apple Music, widgets, `WelcomeActivity`, `com/dpi/`, `DownloadUtil`, `.github/` y `0-sort-uploads/` (no tocar).

## Hecho
- v02–v47 (sin compilar): base de conexión, Last.fm/ListenBrainz, Discord, Spotify, reconocer canciones, Escuchar juntos, historial/estadísticas, listas de éxitos, búsqueda por voz, traducción y romanización, buscador de Ajustes, player (Canvas, carátulas animadas, video, controles, barras, invitado), Biblioteca, Inicio, artista apaisado, fuente propia, barras esmeriladas, escala en pantallas grandes, Lyricsify, arreglo de claves.
- v48: selección múltiple y exportar en listas automáticas; deslizar en Me gusta.
- v49: efectos en Álbum, listas en línea y Biblioteca.
- v50 `gracie-music-v50-feat-covers-remixes.zip` (incluye todo): sección "Covers y remixes" en Inicio; resumen anual visto se guarda por año.
- v51 `gracie-music-v51-fix-compilacion.zip` (incluye todo): añade `build.gradle.kts` de innertube, lyricsProvider y jiosaavn.

- v52 `gracie-music-v52-fix-restaurar-old.zip`: deja el repo igual a old + v51 (72 archivos repuestos, 212 en DELETE.txt). Ensayado con el script real de Sort Uploads sobre `gracie-music-main.zip`: resultado idéntico.

## Pendiente (en orden)
1. Que suba SOLO v52 (no junto a v50/v51) y compile. Si falla, pedir la línea en rojo.
2. No empezar Metrolist hasta que compile.
3. Estilos y proveedores de Metrolist (pedir ZIP).
4. Reproducción/descarga de Metrolist + jiosaavn (`adaptiveNetworkStreaming`). Gracie ya usa `innertubex` de Metrolist; NO cambiar a `tubex`.
5. Solo si ella lo pide: romanizar malayalam/"todo" (envía la letra a un servicio de internet); Escuchar juntos en la barra superior (ajuste); "Sobre la lista" en listas automáticas; asistente inicial, actualizador, anuncios y "Acerca de" (son de Vivi).

## Hallazgos
- Lo que había en GitHub antes de v52 (incluido lo de la otra IA) se recupera del historial de GitHub o de `gracie-music-main.zip`.
- Exportar "guardar" en Android 9 o menor deja el archivo en la carpeta de la app aunque diga que se guardó (igual en Vivi y en listas propias).
- Deslizar "Me gusta" sin sesión de YouTube no hace nada ni avisa.
- Artistas del subfiltro "Biblioteca" pueden salir sin foto hasta abrirlos.
- `ShowArtistVideoKey` no hace nada (Vivi lo quitó): preguntar si se borra.
- Vista previa de fuentes con texto fijo en inglés que ya no es cierto.
- Canvas puede mostrar otra versión de la canción; el ocultado a 4 s no está en apaisado ni en el player clásico.
- Video: YouTube puede dar 403; la letra puede desfasarse con intro; en sala o Cast el audio de video no se quita solo.
- Escuchar juntos usa el servidor de Vivi; botones de notificación no revisados para invitado.
- Claves de Last.fm son las de Vivi (decisión de ella). ID de Discord y botón 2 apuntan a Vivi.
- Spotify al importar lee la página pública: quizá solo ~100 canciones (sin comprobar).
- `NetworkConnectivityObserver.networkStatus` es un Channel: no añadir un segundo colector.

## Decisiones y suposiciones
- v50: la tarjeta del resumen anual solo sale en diciembre (Gracie tenía fecha fija ya vencida; la de Vivi sale todo el año y en enero mostraría un año vacío).
- v50: "Covers y remixes" respeta ocultar explícitas y ocultar videos (con videos ocultos puede salir más corta).
- Quiere todas las novedades de Vivi; analizar antes de tocar; conservar lo de Gracie ante la duda.
- v49: botones de 36 dp como en Vivi (antes 48). Artistas y Álbumes no llevan "Colección" porque ya muestran la cantidad.
- v48: exportar y descargar actúan sobre la lista completa, no sobre la búsqueda. Gracie ya tenía el exportador; se reutilizó.

## Verificación
- v52 (sin compilar): recursos, librerías de gradle y módulos de old + v51 sin faltantes.
- Fallo reportado (compilación v50): `Unresolved reference okhttp/tubex` en innertube. v51: todas las referencias `libs.*` de los gradle del ZIP/base existen en el toml; sin compilar.
- v48–v50 (estática, sin compilar): diff, imports, textos, llaves; ZIP v50 con los mismos 324 archivos que v49.
- Probar v50: en Inicio ver "Covers y remixes" (reproducir todo, tocar, mantener pulsada, deslizar para actualizar); la tarjeta del resumen anual, abrirla, cerrarla y ver que no vuelve.
- Probar v49: abrir un álbum y una lista en línea (botones sobre la portada, bajar, buscar, seleccionar); en Biblioteca > Todo cambiar el orden; pasar a vista de lista.
- Probar v48: en Me gusta mantener pulsada una canción, marcar todo, abrir ⋮; "atrás" cierra la selección; exportar (guardar y compartir); deslizar hacia abajo con sesión iniciada.
- Al compilar, probar sobre todo: abrir, buscar, reproducir, letras, player v2 y Biblioteca.
- Ojo: Gracie forzaba IPv4; ahora elige `SmartDns`. Si falla la carga con Wi‑Fi, mirar ahí.

## Para retomar
- Siguiente: esperar compilación; luego pedir ZIP de Metrolist (estilos y proveedores). Base = original + ZIP v51 (lo mismo que deja v52).
- Trampas: no copiar Vivi encima; dos enums `LyricsAnimationStyle` distintos; declarar (no solo importar) cada clave nueva; todo control nuevo de reproducción debe respetar `rememberIsListenTogetherGuest()`; una opción nueva de Ajustes va también en `SettingsSearch.kt`; los `strings.xml` pueden tener CRLF.
- Archivos de v50: `HomeScreen.kt`, `HomeViewModel.kt`, `PreferenceKeys.kt`, `strings.xml` (values, es, es-rUS).
