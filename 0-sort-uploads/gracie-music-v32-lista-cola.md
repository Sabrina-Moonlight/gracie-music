# Gracie Music: plan para ponerla al día con Vivi Music
Versión v32 · 23 dic 2026 · Partes 1 a 7, 8a, 8b, 8c-1, 8c-2, 8d, 9a, 9b, 9c, 10a, 10b, 10c, 10d, 10e, 10f, 10g y 10h-1 entregadas. **Nada compilado todavía.**

## Proyecto
- App Android de música en Kotlin (Jetpack Compose, Gradle). Fork atrasado de Vivi Music.
- Gracie: paquete `com.gracie.graciemusic`, namespace `com.music.vivi`, versión 9.0.0 (82).
- Referencia: `vivi-music-b7_0_4-r13.zip`, Vivi 7.0.4 (83). Incluye cambios de la futura 84.
- Módulos de Gracie: `app`, `innertube` (YouTube), `jiosaavn`, `lyricsProvider` (letras).
- Módulos que Vivi tiene y Gracie no: `kizzy` (Discord), `lastfm`, `shazamkit`, `spotify`, `artistvideo`, `Motionartwork`.
- Compila con `.github/workflows/release.yml` → `assembleUniversalGmsRelease`. Entrega: ZIP a `0-sort-uploads/`.
- Código: `app/src/main/kotlin/com/music/vivi/`.

## Hecho
**`gracie-music-v01-fix-animacion-lineas.zip`**: vuelve la animación corta de cada línea nueva en letras línea por línea (ella lo pidió).
- Causa: `ui/component/MetroLyrics.kt` exigía tiempos por palabra (`hasRealWordTimings`) para animar. Vivi no lo exige.
- Arreglo: se quitó esa condición; se usan los tiempos cortos inventados que ya existían (0,18 s + 0,03 s por palabra).
- Verificado: diff, sin más usos de la variable, `MetroLyricsLine` solo se llama desde `Lyrics_v2.kt`. **No compilado ni probado en teléfono.**
- Con el estilo de letras "NONE" no hay animación (igual que antes).
- El v3 (parte 9) debe conservar este comportamiento.

**`gracie-music-v02-fix-errores.zip`** (incluye v01):
- `db/DatabaseDao.kt`: `getSongsByIds` y `playlistDuplicates` consultan en bloques de 900 (evita cierre en Android 11 o menos).
- `App.kt`: la red usa Automático por defecto, ya no IPv4 (2 sitios).
- `playback/MusicService.kt`: si Android rechaza la notificación en segundo plano, ya no se cierra la app.
- Álbumes incompletos: `album()`, `albumSongs` y `AlbumPage.kt` ya son iguales a Vivi; no se tocó nada.
- Borrar varias de la cola en aleatorio: en la interfaz de Gracie solo hay borrado de una en una; no se tocó.

**`gracie-music-v03-chore-librerias.zip`** (incluye v01 y v02):
- `gradle/libs.versions.toml`: Kotlin 2.4.21, KSP 2.3.14, Hilt 2.60.1, Ktor 3.6.2, OkHttp 5.5.1 (las mismas de Vivi).
- `app/build.gradle.kts` e `innertube/build.gradle.kts`: OkHttp declarado directo.
- Gradle, plugin de Android y sus propiedades ya eran iguales a Vivi.

**`gracie-music-v04-feat-motor-audio.zip`** (incluye v01 a v03):
- TubeX v1.0.1-beta.1 en lugar de InnerTubeX (versiones, 2 `build.gradle.kts`, `proguard-rules.pro`, `InnerTubeXPlayer.kt`, `YTPlayerUtils.kt`). Se conservó la lógica de Gracie; el objeto sigue llamándose `InnerTubeXPlayer`.
- `SmartDns.kt` nuevo, usado en modo Automático (reproducción, descargas, búsqueda); se calienta al abrir y se reinicia al cambiar la red.
- `InnerTube.kt`: no manda la cookie de sesión si la petición no la pide; si la búsqueda con sesión da 401, reintenta sin sesión.
- Corrección: las versiones del cliente de YouTube de Gracie ya eran iguales a las de Vivi; la comparativa decía lo contrario.

**`gracie-music-v05-feat-jiosaavn.zip`** (incluye v01 a v04):
- Módulo `jiosaavn` de Vivi: `SaavnMatcher`, `SaavnCache`, cliente, cifrado y modelos separados.
- `YTPlayerUtils.kt`: bloque Saavn de Vivi; `di/DatabaseEntryPoint.kt` nuevo.
- Conservado de Gracie: se saltan canciones solo Pro y se pide el tamaño real del archivo (Vivi lo estima).
- El buscador ya no exige título idéntico: puntúa resultados (título, artista, duración, versión, explícito).

**`gracie-music-v06-feat-busqueda.zip`** (incluye v01 a v05):
- `OnlineSearchScreen.kt`: claves únicas y sin repetidos (evita cierres por claves duplicadas).
- `OnlineSearchViewModel.kt`: lectura segura del texto buscado.
- Álbumes: descripción desde Apple Music si YouTube no trae (`AlbumViewModel.kt`, `utils/AppleMusicAboutAlbum.kt` nuevo).
- Se conservaron las sugerencias de Gracie (Apple Music con país) y su pausa de historial.

**`gracie-music-v07-fix-resultados-busqueda.zip`** (incluye v01 a v06):
- `OnlineSearchResult.kt`: no envía la misma búsqueda dos veces; cierra el teclado al buscar y al abrir resultados.
- El arreglo de Android 11 es una versión sencilla (la de Vivi además bloquea la apertura automática de la barra). Si el teclado se reabre solo, traer esa parte.
- Búsqueda por voz: Gracie no la tiene; no se trajo.

**`gracie-music-v08-feat-letras.zip`** (incluye v01 a v07):
- Proveedor Lyricsify (apagado por defecto): `Lyricsify.kt`, `LyricsifyLyricsProvider.kt`, registro, 2 ajustes, `LyricsifyVerifySheet.kt`, textos en inglés y español.
- Animación y proveedores de Gracie sin cambios.

**`gracie-music-v09-feat-importar-enlace.zip`** (incluye v01 a v08), parte 7a:
- Biblioteca: botón «Importar enlace» (primero en la fila de filtros). YouTube Music, Spotify y Apple Music, sin cuenta.
- Nuevos: `utils/PlaylistLinkImporter.kt`, `ui/menu/ImportLinkDialog.kt`. Cambiados: `LibraryMixScreen.kt`, textos (inglés y 2 de español).
- Guardado todo al final en una transacción: cancelar o fallar no deja playlists a medias. Avisa cuántas encontró.

**`gracie-music-v10-feat-inicio-rapido.zip`** (incluye v01 a v09), parte 7b, solo `viewmodels/HomeViewModel.kt`:
- Las lecturas locales del Inicio van en paralelo.
- `YouTube.home()` se pide primero; las recomendaciones esperan a que llegue (máximo 2 s).
- Vivi carga el Inicio casi igual que Gracie: no había mejora que copiar. La ganancia esperada es pequeña y no está medida.

**`gracie-music-v11-feat-accesos-biblioteca.zip`** (incluye v01 a v10), parte 7c-1:
- Nuevo `ui/component/LibraryQuickAccess.kt`: tarjetas Me gusta, Descargado, Mi Top y En caché, insertadas en `LibraryMixScreen.kt` (filtros Todo y Playlists, sin búsqueda).
- Las pantallas y los interruptores de Ajustes ya existían, pero no había cómo abrirlas desde la app.
- Suposición: no las quitó a propósito. Si fue así, borrar el bloque `quick_access`.
- Diseño propio y más simple que el de Vivi; icono de estrella de ella para Me gusta.

**`gracie-music-v12-feat-biblioteca-filas.zip`** (incluye v01 a v11), parte 7c-2:
- Fila propia con «Crear lista de reproducción» (usa `CreatePlaylistDialog`) e «Importar enlace» (salió de la fila de filtros).
- En «Todo» con cuadrícula: filas deslizables de Playlists, Álbumes y Artistas con total (tocar = filtrar). Nuevo `ui/component/LibraryCategoryRow.kt`.
- En vista de lista, filtros y búsqueda: todo como antes. En las filas, el orden elegido se aplica dentro de cada una.

**`gracie-music-v13-feat-buscar-ajustes.zip`** (incluye v01 a v12), parte 8a:
- Buscador en Ajustes (ignora acentos y mayúsculas). Nuevo `ui/screens/settings/SettingsSearch.kt` (141 entradas sacadas de las pantallas de Gracie); cambia `SettingsScreen.kt` y textos.
- Cada resultado abre la pantalla que contiene la opción, sin saltar a la opción exacta.
- Al añadir un ajuste nuevo, sumarlo en `SettingsSearch.kt`. No incluye las opciones internas de JioSaavn ni SponsorBlock.

**`gracie-music-v14-feat-album-horizontal.zip`** (incluye v01 a v13), parte 8b-1:
- `ui/screens/AlbumScreen.kt`: con ancho ≥600 dp y en horizontal, cabecera a la izquierda (42 %) y canciones a la derecha. En vertical, igual que antes. El contenido de la cabecera no cambió, solo se movió a `albumHeader`.
- Tablet en vertical sigue en una columna.

**`gracie-music-v15-feat-playlist-horizontal.zip`** (incluye v01 a v14), parte 8b-2:
- `LocalPlaylistScreen.kt` y `OnlinePlaylistScreen.kt`: dos columnas como el álbum. Al buscar, una columna.
- En la playlist propia, `headerItems` (reordenar y barra de desplazamiento) es 1 en dos columnas y 2 en una.
- Me gusta, Descargado, Top y Caché no se tocaron: su cabecera son solo dos botones.

**`gracie-music-v16-feat-artista-horizontal.zip`** (incluye v01 a v15), parte 8b-3:
- `ui/screens/artist/ArtistScreen.kt`: dos columnas en horizontal; los botones flotantes siguen abajo a la derecha. Vertical igual.

**`gracie-music-v17-feat-barra-desenfocada.zip`** (incluye v01 a v16), parte 8c-1:
- Ajustes → Apariencia → «Barra inferior desenfocada» (apagada por defecto). Solo la barra normal en vertical.
- `MainActivity.kt`, `AppNavigation.kt`, `AppearanceSettings.kt`, `PreferenceKeys.kt`, `SettingsSearch.kt`, textos, `haze-blur` 2.1.0 (igual que Vivi).

**`gracie-music-v18-feat-mini-desenfocado.zip`** (incluye v01 a v17), parte 8c-2:
- Ajustes → Apariencia → «Mini reproductor desenfocado» (apagado por defecto), en los 3 diseños. Encendido, desactiva el estilo de fondo del mini.
- `MiniPlayer.kt`, `AppleMiniPlayer.kt`, `MainActivity.kt` (`LocalNavHazeState`), Ajustes y textos.

**`gracie-music-v19-feat-densidad-directa.zip`** (incluye v01 a v18), parte 8d:
- La densidad se aplica al momento (recrea la pantalla, no cierra la app): `com/dpi/DensityScaler.kt`, `DensityConfiguration.kt`, `AppearanceSettings.kt`. Se quitó el aviso de reinicio y sus 2 textos.
- No se usó el método de Vivi (`LocalDensity`): no escalaría diálogos ni menús emergentes.
- Extra: `MainActivity.kt` ya no repite el enlace de apertura al recrear la pantalla (también al girar).

**`gracie-music-v20-feat-reproductor-v3.zip`** (incluye v01 a v19), parte 9a:
- Opción «Apple player v3 (experimental)» en Ajustes → Apariencia → Player. Archivo nuevo `ui/player/Player_v3.kt`; `UsePlayerV3Key` (solo cuenta con `UsePlayerV2Key`).
- Decisión: parte de su `Player_v2` (todas sus funciones) con las medidas del «Apple player» de Vivi (`classic_player`, `!useNewPlayerDesign`): botones ⭐/⋮ pequeños, título que se desliza, botones de salto y play más pequeños, iconos de volumen de Vivi, fila inferior sin círculos. No se copiaron las 5234 líneas de Vivi.
- No traído: animación de los botones de salto de Vivi (`OldPlayerTransportAnimations.kt`).
- Horizontal: usa `PlayerV2Landscape` (parte 9b). `Player_v2.kt` sin cambios.
- Ojo: un arreglo en `Player_v2.kt` hay que repetirlo en `Player_v3.kt`.

**`gracie-music-v21-feat-reproductor-horizontal.zip`** (incluye v01 a v20), parte 9b:
- Nuevo `ui/player/PlayerV3Landscape.kt`: copia de `PlayerV2Landscape` con medidas del «Apple player» de Vivi (rayita para bajar, ⭐/⋮ pequeños, título que se desliza, botones de salto y play pequeños, iconos de volumen de Vivi, botones de abajo sin círculo). Carátula al tamaño disponible (antes fija de 215 dp).
- Estrella, tres puntos, Cast, Bluetooth, letras, cola y mezcla: mismo código que el horizontal actual.
- `Player_v3.kt`: usa el archivo nuevo y le pasa su estado; al girar se conservan letras/cola, se guarda al reabrir y en letras la pantalla no se apaga.
- `Player_v2.kt` y `PlayerV2Landscape.kt` sin cambios. Un arreglo en el horizontal actual hay que repetirlo en el del v3.

**`gracie-music-v22-feat-cola-reproductor.zip`** (incluye v01 a v21), parte 9c:
- Nuevo `ui/player/Queue_v3.kt`: copia de `Queue_v2` con el aspecto de la cola de Vivi (botones redondeados de 44 dp, iconos `shuffle`/`repeat`/`timer`, título más pequeño, canciones pasadas atenuadas). Se respetan los estilos de botón Primary/Tertiary y se conservan «Reproduciendo desde» y los filtros de radio.
- `Player_v3.kt` y `PlayerV3Landscape.kt` usan `QueueV3`. `Queue_v2.kt` sin cambios.
- Letras: sin cambios (son las de ella, con el ⋮ pequeño ya puesto en 9a/9b).

**`gracie-music-v23-feat-modo-reparacion.zip`** (incluye v01 a v22), parte 10a:
- Ajustes → «Modo reparación» (y en su buscador). Nuevos: `RepairScreen.kt`, `utils/DiagnosticLogCollector.kt`, `handyman.xml`, `strings_repair.xml` (en, es, es-rUS).
- Limpia enlaces, caché de canciones, datos de audio e imágenes. Guarda informe en Descargas/graciemusic/repairtool.
- Decisión: a diferencia de Vivi NO borra letras ni historial de búsqueda (se perderían letras editadas/guardadas). Las cookies se ocultan en el informe.
- `CrashHandler.kt`: al cerrarse sola la app guarda `crashlog-*.txt` en la misma carpeta (la pantalla de error ya existía).

**`gracie-music-v24-feat-historial.zip`** (incluye v01 a v23), parte 10b:
- Tarjeta «Historial» en Biblioteca (junto a Me gusta, etc.). Nuevos: `HistoryScreen.kt`, `HistoryViewModel.kt`, `HistorySource.kt`, ruta `history`, `strings_history.xml`, `cloud_off_listentogether.xml`.
- Historial del teléfono (ya se venía guardando) y, con sesión, el de YouTube. Buscar, seleccionar, borrar y aleatorio.
- Cambio respecto a Vivi: el selector teléfono/en línea son dos botones redondos simples (Gracie no tiene `ExpressiveConnectedButtonGroup`).

**`gracie-music-v25-feat-estadisticas.zip`** (incluye v01 a v24), parte 10c:
- Tarjeta «Estadísticas» en Biblioteca. Nuevos: `StatsScreen.kt`, `StatsViewModel.kt`, `StatPeriod.kt`, `StatsComponents.kt` (rejillas y filtros), ruta `stats`, `strings_stats.xml`.
- Canciones, artistas y álbumes más escuchados por periodo, con aleatorio.
- Sin traer: los dos botones de arriba de Vivi (resumen de escucha y «Wrapped»).

**`gracie-music-v26-feat-lastfm.zip`** (incluye v01 a v25), parte 10d:
- Ajustes → Last.fm (y en su buscador). Registro de canciones (más de 30 s, a la mitad o a los 4 min), «sonando ahora», me gusta y cola sin internet.
- Nuevos: módulo `lastfm` (de Vivi, sin ListenBrainz), `utils/ScrobbleManager.kt` (propio), `LastFmSession.kt`, `ScrobbleCache.kt`, `FavoriteCache.kt`, `LastFmSettings.kt`, `lastfm.xml`, `strings_lastfm.xml`. Cambian `MusicService.kt`, `SyncUtils.kt`, ajustes, rutas, `settings.gradle.kts`, `app/build.gradle.kts`.
- Claves: cada persona pega la suya en la pantalla (no se usó la clave de Vivi, no hacen falta secretos en GitHub).

**`gracie-music-v27-feat-listenbrainz.zip`** (incluye v01 a v26), parte 10e:
- Ajustes → ListenBrainz (y en su buscador): token de usuario, registro, «sonando ahora», me gusta y cola sin internet.
- Nuevos: `lastfm/.../listenbrainz/ListenBrainz.kt`, `ListenBrainzSettings.kt`, icono y textos. Reutiliza textos y componentes de `LastFmSettings.kt`.
- Extra: al cerrar sesión (Last.fm y ListenBrainz) se borra lo pendiente, para que no se envíe a otra cuenta.

**`gracie-music-v28-feat-discord.zip`** (incluye v01 a v27), parte 10f:
- Ajustes → Discord (y en su buscador): iniciar sesión, interruptor (apagado por defecto), aviso de riesgo, canción en el perfil, cerrar sesión.
- Carátula y botón solo si ella pone su propio «Application ID» (no se usó el de Vivi).
- Nuevos: módulo `kizzy` (de Vivi), `DiscordPresence.kt` (propio), `DiscordSettings.kt`, `DiscordLoginScreen.kt`, `SuperProperties.kt`, icono y textos.
- Extra en `DiscordWebSocket.kt`: espera la confirmación antes de enviar y ya no escribe el token en el registro al reanudar.

**`gracie-music-v29-feat-portadas-animadas.zip`** (incluye v01 a v28), parte 10g-1:
- Ajustes → Apariencia → «Portadas animadas» (apagado). Solo en Apple player v3 (vertical y horizontal).
- Nuevos: módulo `Motionartwork` (Apple Music y Tidal; sin el servidor de Vivi), `ui/player/AnimatedCover.kt`, textos. Cambian `Player_v3.kt`, `PlayerV3Landscape.kt`, ajustes.
- Solo si coinciden título, artistas y álbum (mismo criterio que Vivi).

**`gracie-music-v30-feat-video-artista.zip`** (incluye v01 a v29), parte 10g-2:
- Página del artista: vídeo de fondo (Apple Music). Usa el interruptor que ya existía en Ajustes → Contenido (encendido por defecto).
- Nuevo `AppleMusicArtistBackgroundProvider.kt` en el módulo `Motionartwork`; `ArtistScreen.kt` y `AnimatedCover.kt` (vídeo reutilizable, sin deformar).
- Extra: «Ahorro de datos» ahora también apaga las portadas animadas.

**`gracie-music-v31-feat-video-musical.zip`** (incluye v01 a v30), parte 10h:
- Ajustes → Apariencia → «Vídeo musical (experimental)» (apagado). Solo Apple player v3, vertical y horizontal.
- Nuevo `ui/player/MusicVideoCover.kt`; `YouTube.musicVideoCounterpart` (de Vivi). Cambian los dos v3, ajustes, buscador, «Ahorro de datos» y textos.
- Decisión propia: reproductor de vídeo mudo aparte que sigue el tiempo de la canción (480p). `MusicService` no se toca. Solo videoclip oficial enlazado por YouTube o canciones que ya son vídeo; sin búsqueda aproximada como Vivi.
- Diferencia: si el videoclip tiene intro o montaje distinto, los labios no coincidirán con el audio.

**`gracie-music-v32-fix-cola.zip`** (incluye v01 a v31), arreglos de las notas de Vivi 81, 82 y 84 en `MusicService.kt`:
- Al empezar un álbum o lista desde una canción se quitan restos de la cola anterior antes de rellenar.
- Al quitar el aleatorio, lo ya oído se mueve delante y lo no oído queda pendiente (`reorderQueueAfterShuffleDisable`, de Vivi).
- Cola trabada (82): el respaldo `startRadioSeamlessly` ya estaba; lectura de la cola igual que Vivi. No se tocó.
- Sin revisar de esas notas: fallo de sincronizar al añadir canciones a una playlist con sesión (81) y álbumes que no cargan (82; v02 ya comparó álbumes).

## Parte 10: elegido por ella (una entrega cada una)
1. [x] 10a modo reparación (v23).
2. [x] 10b historial (v24).
3. [x] 10c estadísticas (v25).
4. [x] 10d Last.fm (v26).
5. [x] 10e ListenBrainz (v27).
6. [x] 10f Discord (v28).
7. [ ] 10g portadas animadas: [x] 10g-1 álbum (v29) · [x] 10g-2 vídeo del artista (v30).
8. [x] 10h modo vídeo, versión sencilla (v31): vídeo aparte sin tocar `MusicService`.

## Lo que encontré
- 448 archivos Kotlin existen en las dos; 160 son distintos.
- La base de datos es idéntica (versión 34). Actualizar no debería borrar tu biblioteca.
- Tu base parece ser Vivi número **80**: tienes InnerTubeX 0.11.6 (llegó en la 80) y no tienes los cambios de la 81. Es una deducción, no está confirmada. Además ya tienes algunas cosas más nuevas (LrcCx, letras KRC y LRCLIB palabra por palabra).
- Idiomas: Gracie tiene inglés y español; Vivi muchos más.

## Decisiones
- Regla de ella: en cada pantalla, comparar código con código, traer lo nuevo y **conservar sus cambios y arreglos**.
- No reemplazar Gracie por Vivi: perderías tus cambios. Se trae por partes.
- Se puede copiar código de Vivi cuando convenga (no lo prohibiste).
- Lo que quitaste **no vuelve** salvo que lo pidas.
- Tus letras, tu pestaña Local y tu widget de notificación **se conservan**.

## Paso 0 (opcional, aún sin recibir): conseguir tu base original
Con esa copia puedo saber con certeza qué cambiaste tú y qué cambió Vivi. Sin ella hay que adivinar archivo por archivo (más tokens y más riesgo).
1. Abre tu repositorio de Gracie en GitHub.
2. En la página principal, pulsa donde dice "N commits" (el número con un reloj).
3. Ve hasta el final de la lista (botón "Older") al commit más antiguo.
4. En ese commit, pulsa el icono `<>` ("Browse the repository at this point").
5. Pulsa **Code → Download ZIP** y súbelo al chat junto con esta lista.

Si ese primer commit está vacío o incompleto, dímelo y seguimos sin él.

## Pendiente (en orden, una entrega por parte)
El número de parte no es el del ZIP: la parte 1 será el ZIP v02, y cada entrega siguiente suma uno.

| # | Entrega | Qué se hace | Riesgo | Terminado cuando |
|---|---|---|---|---|
| 1 (HECHA, v02) | fix-errores | Errores que Vivi ya arregló, sin cambiar librerías: consulta grande que puede cerrar la app, IPv4 forzado al abrir. Revisar además: volumen que baja con normalización, cierre al borrar de la cola en aleatorio, cierre de la notificación en segundo plano, álbumes incompletos | Bajo | Compila; cada error revisado con su caso |
| 2 (HECHA, v03) | chore-librerias | Subir versiones (Kotlin 2.3.10→2.4.21, KSP, Hilt, Ktor, OkHttp) | Medio | Compila y la app abre |
| 3 (HECHA, v04) | feat-motor-audio | Cambiar InnerTubeX por TubeX, traer SmartDns y la versión nueva del cliente de YouTube | Alto | Suenan canciones normales, con sesión iniciada y descargadas |
| 4 (HECHA, v05) | feat-jiosaavn | Mejor búsqueda de la canción correcta, 320 kbps, caché | Medio-bajo | Suena la canción correcta |
| 5 (HECHA, v06-v07) | feat-busqueda | Búsqueda y álbumes al día; sugerencias nuevas en lugar de las viejas (Apple Music) | Medio | Buscar y abrir álbumes funciona |
| 6 (HECHA, v08) | feat-letras | Lyricsify y mejoras de proveedores, sin tocar tu animación (incluida la de línea por línea de v01) | Medio | Tus pruebas de letras pasan; las letras cargan |
| 7 (7a HECHA, v09) | feat-inicio-biblioteca | 7a importar por enlace (hecha). 7b inicio (hecha, v10). 7c hecha (v11, v12) | Medio-alto | Playlists y biblioteca correctas |
| 8 | feat-pantallas | Buscador en Ajustes, pantallas en horizontal/tablet, desenfoque en barras, densidad sin reiniciar | Medio | Se ve bien vertical y horizontal |
| 9 | feat-apple-player-v3 | Opción nueva en Ajustes: "Apple player v3 (experimental)", al lado de las actuales | Alto | La eliges y la pruebas; las otras funcionan igual que antes |
| 10 | feat-extras | Solo lo que elijas de "Cosas que quitaste" | Según cuál | Por definir |
| 11 (la última) | chore-quitar-viejo | Borrar tu reproductor actual y dejar solo el v3. **Solo cuando ella confirme que el v3 está igual que el original** | Medio | Queda solo el v3, sin ajustes ni código sueltos |

Las partes 2, 3, 7 y 9 pueden necesitar dividirse en más de una entrega.

## Decisiones que necesito de ti
1. **Reproductor: ya decidido** (ver abajo).
2. **Cosas que quitaste.** ¿Quieres recuperar alguna? Si no dices nada, ninguna vuelve.

## Reproductor (pedido de ella)
**Quiere:** el diseño del reproductor de Vivi de hoy, **conservando** su icono de estrella, su icono de tres puntos y todas sus funciones actuales.

**Confirmado:** el diseño a traer es el "Apple player" de Vivi.

**Ojo con los nombres en Gracie** (Ajustes → Apariencia → Player): hay tres opciones.
- "Apple Music v17" (`Player_v2.kt`, activa por defecto): la de la estrella. **Se toma como "su reproductor actual".**
- "Apple player" (el antiguo de `Player.kt`, usa corazón).
- "M3e player".

**Lo que se conserva** (visto en `ui/player/Player_v2.kt` y `PlayerV2Landscape.kt`):
- Estrella `star_like` / `star_filled_liked` (Vivi usa `star_apple`, más pequeña).
- Tres puntos `more_horiz` / `more_vert` (Vivi usa `ellipsis_horizontal`).
- En la vista de letras los tres puntos abren el menú de letras; en las demás, el menú de la canción.
- Tus letras y "mantener controles" en letras.
- Recordar cómo estaba el reproductor al volver a abrir.
- Chromecast y panel de salida de audio.
- Antes de editar: repasar uno por uno cola, ajustes de carátula y gestos.

**Cómo hacerlo:**
- v3 va en archivos propios (copia), partiendo del `Player.kt` de Vivi (5234 líneas), sin video, fondos de Spotify ni portadas animadas.
- No modificar el reproductor actual. Si el v3 necesita cambiar algo compartido (letras, menús, cola), comprobar que el actual sigue igual.
- Ella arregló errores y añadió cosas al actual: antes de escribir el v3, leer `Player_v2`, `PlayerV2Landscape` y `Queue_v2` completos, anotar cada función y arreglo en una lista de control y marcarla una por una.
- Dividir en 9a (vertical), 9b (horizontal) y 9c (letras y cola).
- La opción se guarda con `UsePlayerV2Key` y `UseNewPlayerDesignKey`; ver `AppearanceSettings.kt` (líneas 196-430).

**Sin decidir:** si al final se borran también "Apple player" (antiguo) y "M3e player". Preguntar en la parte 11.

## Comparativa: Gracie vs Vivi
"Mejor" es mi opinión leyendo el código y las notas de Vivi. No probé ninguna app en un teléfono.

### A. Cosas al día que conviene traer
| Tema | Tu Gracie | Vivi actual | Mejor | Consejo |
|---|---|---|---|---|
| Motor de audio | InnerTubeX | TubeX (nuevo) | Vivi, según sus notas | Traer |
| Conexión IPv4/IPv6 | Al abrir usa IPv4 | Automático + SmartDns | Vivi | Traer |
| Cliente de búsqueda YouTube | Igual que Vivi | Igual | Empate | Nada que traer |
| Listas y cachés muy grandes (Android 11 o menos) | Consultas sin dividir | Divididas en bloques | Vivi | Traer |
| JioSaavn | Simple | Compara y puntúa resultados, 320 kbps | Vivi | Traer |
| Proveedores de letras | Buenos | Además Lyricsify | Vivi | Traer |
| Sugerencias de búsqueda | Apple Music con país | Listas de éxitos y lanzamientos de YouTube | Gusto | No traer sin que ella lo pida |
| Buscador en Ajustes | No | Sí | Vivi | Traer |
| Importar playlist por enlace | No | Spotify, YouTube Music, Apple Music | Vivi | Traer |
| Horizontal y tablet | Básico | Dos columnas | Vivi | Traer |
| Desenfoque en barras y mini reproductor | No | Sí | Gusto | Opcional |
| Barra flotante | La anterior | Rediseñada | Gusto | Opcional |
| Iconos de app (iOS, Navidad) | No | Sí | Gusto | Opcional |
| Idiomas | Inglés y español | Muchos | Gracie, si solo usas esos | No traer |

### B. Lo tuyo (se conserva)
| Tema | Tu Gracie | Vivi actual | Mejor | Consejo |
|---|---|---|---|---|
| Animación de letras | Varios estilos, sílabas, sincronía con el audio, desenfoque, precarga, tamaño e interlineado | Menos opciones de ajuste | Gracie en control; Vivi tiene duetos e indicador instrumental | Conservar la tuya; mirar esos dos detalles |
| Música del teléfono (pestaña Local) | Sí | No | Gracie | Conservar |
| Widget de notificación | Sí | No | Gracie | Conservar |
| Última letra y canción guardadas | Sí | No encontré lo mismo | Gracie | Conservar |
| Pantalla de bienvenida | La antigua | Asistente nuevo | Vivi, pero casi no se ve | Opcional |
| Reproductor | V1 y V2 | Uno unificado | Diseño: Vivi; iconos y funciones: Gracie | Traer el diseño, conservar lo tuyo |

### C. Cosas que Vivi tiene y Gracie no (no vuelven salvo que las pidas)
| Función | Para qué sirve | ¿Vale la pena? |
|---|---|---|
| Historial y estadísticas | Ver qué escuchas | Sí, si te interesa; es útil |
| Explorar y listas de éxitos | Descubrir música | Puede ser |
| Actualizador dentro de la app | Avisar versiones nuevas | Solo si apunta a TU repositorio |
| Reconocer canciones | Como Shazam; pide micrófono | Puede ser |
| Modo reparación y registro de errores | Ayuda cuando algo falla | Útil para reportarme fallos |
| Traducción de letras con IA | Necesita una clave | Solo si la usarías |
| Spotify (importar, fondos animados) | Integración | Solo si usas Spotify |
| Discord, Last.fm, ListenBrainz | Mostrar o registrar lo que oyes | Solo si usas esas cuentas |
| Escuchar juntos y comentarios en grupo | Salas compartidas | Solo si la usarías |
| Portadas animadas y modo video | Visual; gasta datos y batería | Gusto |
| Anuncios y "Acerca de" de Vivi | Mensajes del autor de Vivi | No |
| Pantallas separadas de biblioteca, Top y Caché | Listas aparte | Revisar en la parte 7 |

## Hallazgos (vistos, no tocados)
- Portadas animadas: no salen con el fondo «Apple Music» (esa carátula la dibuja `Player.kt`), no se guardan en el teléfono (se vuelven a descargar) y dependen de páginas de Apple y Tidal que pueden cambiar.
- Discord: usar el token de la cuenta personal va contra sus normas (riesgo para la cuenta). Algunos archivos de `kizzy` traen un aviso de derechos del autor original; se dejaron tal cual, como en Vivi.
- Discord: no se trajeron botones ni textos personalizables. Tras una reconexión, la canción reaparece al siguiente cambio de reproducción. El token se guarda en los ajustes (entra en las copias de seguridad).
- ListenBrainz: un me gusta que falla (sin internet o canción no encontrada en su catálogo) no se reintenta. No se trajo la opción de servidor propio.
- Last.fm: mientras se transmite por Chromecast no se registran canciones (el reproductor del teléfono está en pausa).
- Last.fm: el me gusta se envía desde los botones que ya llaman a `syncUtils.likeSong`; no se revisó que todos los menús lo hagan.
- Gracie tiene la ruta `wrapped`; no se enlazó desde Estadísticas. Vivi tiene además «resumen de escucha» e historial detallado, no portados. Solo si ella los pide.
- La cola de Vivi tiene además: «Deshacer» al borrar, selección múltiple (mantener pulsado) y «Contenido similar» al final. Son funciones nuevas, no diseño; requieren portar ayudas como `restoreMediaItem`. Solo si ella lo pide.
- `PlayerV2Landscape.kt` (reproductor actual): usa su propio estado; al girar con letras o cola abiertas vuelve a la carátula, y en letras horizontales no mantiene la pantalla encendida por sí mismo. En v3 ya está resuelto. No tocado porque el plan dice no modificar el actual.
- Volumen que baja con normalización (nota Vivi 83): Gracie normaliza de otra forma (solo `LoudnessEnhancer`); no se confirmó el fallo y no se tocó. Si ella lo nota, investigar `setupLoudnessEnhancer`.
- Notas de Vivi 81, 82 y 84 sin revisar en Gracie: canciones viejas mezcladas al abrir un álbum, posible cierre al leer la cola de YouTube, quitar aleatorio marca canciones como escuchadas. Revisar en partes 3 y 5.

- Importar enlace: Spotify se lee de su página incrustada, que suele dar como máximo 100 canciones (no confirmado aquí). Spotify y Apple dependen del formato de sus páginas; si cambia, saldrá el aviso de error.
- Importar Spotify/Apple toma la primera coincidencia de YouTube por canción; puede elegir otra versión.
- Los enlaces cortos `spotify.link` no se admiten. Si se gira el teléfono y la pantalla se recrea, se pierde la importación en curso (no se guarda nada).

- Idea para que el Inicio aparezca al instante: guardar en el teléfono la última página de YouTube y mostrarla mientras llega la nueva. Vivi no lo hace; requiere serializar `HomePage`. Solo si ella lo pide.

- `CreatePlaylistDialog.kt`: con «sincronizar» activado, lanza la creación en el alcance del propio diálogo; si el diálogo se cierra antes de que YouTube responda, podría cancelarse. Código anterior, no confirmado, no tocado.

## Verificación de la comparativa inicial
- Hecho: comparé archivos, ajustes, permisos, librerías, módulos y base de datos de los dos ZIP, y leí las notas de Vivi 81 a 84.
- No hecho: no comparé línea por línea los 160 archivos distintos (se hace en cada parte), no compilé ni probé nada.

## Verificación v02
- Hecho: diff de cada archivo contra el original, rutas del ZIP, mismas versiones de media3 (1.7.1) y Room (2.8.4) que Vivi, que usa el mismo código.
- No hecho: no compilado ni probado.
- Probar al compilar: canciones abren y suenan con Wi-Fi y datos; descargas/caché abre; añadir canciones repetidas a una playlist avisa; con la app en segundo plano la notificación sigue; letra línea por línea se anima.

## Verificación v03
- Hecho: el archivo de versiones se lee sin errores, diff de los 3 archivos, rutas del ZIP.
- No hecho: **no compilado** (sin internet aquí). Es el cambio con más riesgo de fallar al compilar.
- Riesgos: tu código propio con Kotlin 2.4; InnerTubeX 0.11.6 con Ktor 3.6.2 (se reemplaza en parte 3).
- Si falla: pedir la línea en rojo. Probar: la app abre, busca y suena.

## Verificación v04
- Hecho: sin referencias a InnerTubeX viejo, archivo de versiones legible, diffs; fuera de los nombres de paquete, las llamadas al motor coinciden con las de Vivi.
- No hecho: no compilado ni probado.
- Probar: canción normal, con sesión iniciada, descargada, calidad alta/baja, cambiar de Wi-Fi a datos, buscar con sesión.
- Sin traer (ideas de Vivi): detección de Premium al precalentar y calidad automática adaptada a la red (`NetworkStreamingProfile.kt`).

## Verificación v05
- Hecho: llamadas a `SaavnService` existen, llaves del bloque equilibradas, diffs.
- No hecho: no compilado ni probado.
- Probar con JioSaavn activado: canción normal, versión remix/en vivo, explícita, una que no exista (debe sonar desde YouTube), descarga completa.

## Parte 5: corrección y pendiente
- La comparativa estaba al revés: la pantalla de búsqueda de Vivi muestra éxitos y lanzamientos (es "Explorar", de las cosas quitadas). No se trajo.
- 5b hecha en v07.
- `AlbumScreen.kt` y menús de álbum: casi todo es diseño; va con la parte 8.
## Verificación v06
- Hecho: diffs y llaves equilibradas. No compilado ni probado.
- Probar: buscar, escribir algo repetido en el historial, abrir un álbum sin descripción.

## Verificación v07
- Hecho: diff, imports añadidos, llaves equilibradas. No compilado ni probado.
- Probar: buscar desde los resultados, cambiar de pestaña, volver atrás; que el teclado no reaparezca.

## Verificación v08
- Hecho: llaves y paréntesis equilibrados, XML válido. No compilado ni probado.
- Probar: Ajustes → Contenido → Lyricsify, tocar la i, verificar, activar, pedir una letra.
- Sin traer: cambios de Vivi en los otros proveedores (mezclados con arreglos de Gracie; requiere la base original o comparar uno a uno).

## Verificación v09
- Hecho: firmas de base de datos, `completed()`, `toMediaMetadata`, ruta `local_playlist/{playlistId}`; XML válido; llaves equilibradas; detección de enlaces simulada en Python (válidos, texto con enlace, vacío, otra web); contenido del ZIP.
- No hecho: no compilado; no probado con enlaces reales (sin internet en las herramientas de código).
- Probar: un enlace de cada servicio, una playlist larga, cancelar a la mitad, un enlace inventado, abrir la playlist creada.

## Verificación v10
- Hecho: diff, llaves equilibradas, imports, ZIP contiene todo v09. No compilado ni medido.
- Probar: abrir la app con y sin internet, tirar para refrescar, comprobar que salen todas las secciones.

## Verificación v11
- Hecho: rutas existen en `NavigationBuilder.kt`, iconos y textos existen, llaves equilibradas, ZIP contiene todo v10. No compilado ni probado.
- Probar: abrir cada tarjeta; ocultarlas en Ajustes; filtro Artistas y búsqueda no las muestran.

## Verificación v12
- Hecho: llaves equilibradas, icono y texto existentes, ZIP contiene todo v11. No compilado ni probado.
- Probar: crear playlist (con y sin sincronizar), importar, las filas en «Todo», cambiar a vista de lista, buscar.

## Verificación v13
- Hecho: todos los textos usados existen, iconos existen, XML válido, llaves equilibradas, ZIP contiene todo v12. No compilado ni probado.
- Probar: buscar «letra», «cancion» sin acento, algo inexistente; abrir un resultado y volver atrás (el texto se conserva).

## Verificación v14
- Hecho: llaves equilibradas, imports, cabecera sin dependencias de la lista, ZIP contiene todo v13. No compilado ni probado.
- Probar: álbum en vertical y horizontal, girar con un álbum abierto, seleccionar canciones en horizontal.

## Verificación v15
- Hecho: llaves equilibradas, usos de `headerItems`, ZIP contiene todo v14. No compilado ni probado.
- Probar en horizontal y vertical: reordenar una canción (¿se mueve la correcta?), barra de desplazamiento, buscar, seleccionar, playlist de YouTube con «cargar más».

## Verificación v16
- Hecho: llaves equilibradas, imports, ZIP contiene todo v15. No compilado ni probado.
- Probar: artista en vertical y horizontal, botón biblioteca/en línea, girar la pantalla.

## Verificación v17
- Hecho: llaves y paréntesis, XML y archivo de versiones válidos, imports revisados, ZIP trae todo v16 más 3 archivos. No compilado ni probado.
- Probar: encender y apagar; deslizar una lista larga; abrir y cerrar el reproductor; tema negro puro; barra delgada; horizontal (sin efecto). En Android 11 o menos puede verse solo un tinte, sin difuminado.
- Pendiente 8c-3 (opcional): barra superior y barra flotante.

## Verificación v18
- Hecho: llaves y paréntesis (ignorando textos), XML válido, ZIP trae todo v17. No compilado ni probado.
- Probar: los 3 diseños de mini reproductor, con y sin barra desenfocada, horizontal, barra flotante, deslizar para cambiar de canción, tema negro puro.

## Verificación v19
- Hecho: llaves y paréntesis, XML, imports, sin usos de los textos borrados, ZIP trae todo v18. No compilado ni probado.
- Probar: cambiar densidad con música sonando; volver a 100 %; cerrar y abrir; abrir un diálogo y un menú; abrir un enlace de YouTube Music y girar el teléfono (no debe repetirse); abrir otro enlace con la app abierta.

## Lista de control del reproductor v3 (9a, vertical)
Sacada de `ui/player/Player_v2.kt` (leído entero). Marcar una por una al escribir el v3.
- [ ] (9b hecha; falta probar en teléfono) Entrada: `Player.kt` (~línea 1206) llama `PlayerV2` si `usePlayerV2`. En horizontal `PlayerV2` delega en `PlayerV2Landscape`.
- [ ] Estados COVER / LYRICS / QUEUE; se guardan (`LastPlayerInternalStateKey`) y se restauran una vez (`PlayerRestore` + `LastPlayerExpandedKey`). Atrás vuelve a COVER.
- [ ] `PlayerV2Backdrop.lyricsOpen/queueOpen`: avisa al fondo dibujado en `Player.kt` (líneas ~688) y se limpia al salir. El v3 necesita lo mismo.
- [ ] Letras: controles se ocultan (1,5 s; 2 s tras tocar), esperan el fin de la línea (máx. 12 s); `LyricsKeepControlsKey` los deja fijos.
- [ ] Cast: posición, duración, play/pausa, saltos, volumen y búsqueda; ignora la posición remota 1,5 s tras buscar a mano.
- [ ] Posición cada 100 ms; si la cola se está restaurando usa la duración de los datos de la canción.
- [ ] Volumen del sistema con receptor de cambios; barra que engorda al tocar (igual la de tiempo, sin bolita).
- [ ] Fondo y colores: `PlayerBackgroundStyleKey` (DEFAULT usa colores del tema; el resto blanco). Con APPLE_MUSIC la carátula grande la dibuja `Player.kt`.
- [ ] Carátula: ocultar (`HidePlayerThumbnailKey`), recortar, sombra y su altura, degradado inferior, deslizar para cambiar, mezcla en crossfade (`Blendingimage`, también textos de la canción saliente).
- [ ] Pantalla encendida en letras, o al sonar con `KeepScreenOn`.
- [ ] Animaciones compartidas carátula/título/artista/botones; tocar título abre álbum y artista abre artista (cierra el reproductor).
- [ ] Estrella `star_like`/`star_filled_liked` (me gusta). Tres puntos `more_horiz` (carátula) / `more_vert` (cabecera): en letras `LyricsMenu` + ajuste de desfase; si no `OldPlayerMenu` + detalles.
- [ ] Abajo: letras, centro (nombre Bluetooth → panel de salida; si no, Cast si está activado; si no, panel de salida), cola.
- [ ] `LyricsV2` (con `onActiveLineChange`, visibilidad de controles) y `QueueV2` (con visibilidad de controles).
- [x] 9b: `PlayerV2Landscape.kt` leído (desde la función) y adaptado.
- [x] 9c: `Queue_v2.kt` leído y adaptado en `Queue_v3.kt`.

## Verificación v20
- Hecho: diff v2/v3 revisado, llaves y paréntesis, `when` de opciones completos, ZIP trae todo v19. No compilado ni probado; las medidas no se han visto en pantalla.
- Probar: elegir v3 y volver a los otros; letras, cola, Cast, Bluetooth, título largo, pantalla pequeña (que no se corte la fila de abajo).

## Verificación v21
- Hecho: diff entre el horizontal actual y el del v3 revisado, llaves y paréntesis equilibrados, iconos `apple_volume_*` existen, ZIP trae todo v20 más 1 archivo. No compilado ni probado; las medidas no se han visto en pantalla.
- Probar con v3 en horizontal: girar con letras y con cola abiertas; atrás; rayita de arriba; estrella y tres puntos (carátula y letras); título largo; teléfono pequeño (que no se corte el volumen); fondo Apple Music.

## Verificación v22
- Hecho: diff cola actual/v3, llaves y paréntesis, iconos existen, solo el v3 llama a `QueueV3`, ZIP trae todo v21 más 1 archivo. No compilado ni probado.
- Probar en v3 (vertical y horizontal): los 4 botones, temporizador con cuenta atrás, candado + ordenar y deslizar para borrar, canciones pasadas atenuadas, filtros de radio; que la cola del reproductor actual siga igual.

## Verificación v23
- Hecho: textos, iconos e imports comprobados, XML válido, llaves equilibradas, funciones de limpieza ya existían en Gracie, material3 y coil iguales a Vivi. No compilado ni probado.
- Probar: Ajustes → Modo reparación → Iniciar; que aparezca el informe en Descargas/graciemusic/repairtool; luego reproducir una canción y abrir una descargada.

## Verificación v24
- Hecho: textos, iconos, imports y firmas de menús/filas comprobados, sin textos duplicados, llaves equilibradas. No compilado ni probado.
- Probar: Biblioteca → Historial; escuchar una canción más de 30 s y ver que sale en «Hoy»; buscar; mantener pulsado para seleccionar; borrar desde ⋮; botón en línea con sesión.

## Verificación v25
- Hecho: consultas de base de datos ya existían, textos (sin duplicados), iconos, imports y llaves. No compilado ni probado.
- Probar: Biblioteca → Estadísticas; cambiar Continuo/Semanas/Meses/Años; tocar canción, artista y álbum; mantener pulsado; sin nada escuchado.

## Verificación v26
- Hecho: llaves y paréntesis, XML válido, ZIP trae todo v25 más lo nuevo. No compilado ni probado; no se probó contra Last.fm (sin internet aquí).
- Probar: crear la clave en last.fm/api/account/create (en «Application name» cualquier nombre), pegarla, iniciar sesión; escuchar media canción y verla en el perfil; pausar y seguir; repetir una; activar «sonando ahora» y me gusta; escuchar sin internet y reconectar; con crossfade activado; cerrar sesión.

## Verificación v27
- Hecho: llaves y paréntesis, XML válido, ZIP trae todo v26 más 5 archivos. No compilado ni probado.
- Probar: pegar token bueno y malo; escuchar media canción con solo ListenBrainz, solo Last.fm y ambos; sin internet y reconectar; me gusta; cerrar sesión.

## Verificación v28
- Hecho: llaves y paréntesis, XML válido, ZIP trae todo v27 más lo nuevo. No compilado ni probado.
- Probar: iniciar sesión, activar, ver la canción en Discord desde otro aparato; pausar (desaparece), adelantar, cambiar de canción, con crossfade; con y sin Application ID; desactivar; cerrar sesión y volver a entrar.

## Verificación v29
- Hecho: llaves y paréntesis, XML válido, ZIP trae todo v28 más lo nuevo. No compilado ni probado; no se comprobó que Apple y Tidal respondan.
- Probar: con v3 activar la opción y poner un álbum popular; pausar; cambiar de canción; girar; letras y volver; bloquear el teléfono; desactivar.

## Verificación v30
- Hecho: llaves y paréntesis, XML válido, ZIP trae todo v29 más lo nuevo. No compilado ni probado; no se comprobó que Apple responda.
- Probar: abrir un artista muy famoso (vertical y horizontal), bajar y subir la página, bloquear el teléfono, apagar el interruptor, activar y quitar «Ahorro de datos».

## Para retomar
- Subir: esta lista, `claude.md`, el ZIP de Gracie, el ZIP de Vivi y **el último ZIP de cambios**.
- `gracie-music-main-old.zip` (21 dic) es el proyecto sin ningún cambio nuestro: sirve de base para aplicar encima el último ZIP.
- Último ZIP: `gracie-music-v32-fix-cola.zip` (acumula v01 a v31). Próximo: v33.
- Siguiente paso exacto: que compile v32 y corregir errores. No empezar más funciones antes. Después: parte 11 (quitar reproductor viejo) solo cuando ella confirme que el v3 está igual.
- Trampas: comparar con `diff --strip-trailing-cr`; hay archivos con CRLF. `usePlayerV2` es `true` por defecto. Un arreglo en `Player_v2`, `PlayerV2Landscape` o `Queue_v2` hay que repetirlo en su copia v3.

## Revisión previa a compilar (23 dic, sin cambios de código, sigue siendo v30)
- Hecho sobre el proyecto original + ZIP v30: XML válidos y sin textos repetidos; todas las referencias `R.*` existen; alias de `libs.versions.toml` y módulos declarados existen; configuración de los módulos igual (SDK 37/26, Java 21, desugaring).
- Imports propios, redeclaraciones y argumentos con nombre: se revisaron con un script sencillo; los avisos que salieron son limitaciones del script (genéricos, constructores, funciones de librería, llamadas anidadas), no se comprobaron todos uno por uno.
- No se encontró ningún error. **No se comprobaron tipos ni APIs de librerías**: no hay compilador ni internet aquí.
- El punto con más riesgo sigue siendo v03 (subida de librerías).
- Siguiente paso: ella compila v30 y manda la línea en rojo si falla. 10h espera una compilación correcta.

## Verificación v31
- Hecho: llaves y paréntesis de los archivos nuevos, textos e iconos, XML válido, ZIP trae todo v30 más 5 archivos. No compilado ni probado.
- Sin confirmar: `TubeX.resolveVideoStream` se usa igual que en Vivi (misma versión de la librería), pero no se pudo ver la librería.
- Probar (v3): activar; canción popular con videoclip; pausar, adelantar, cambiar de canción, girar, bloquear el teléfono; canción sin videoclip; con Cast; «Ahorro de datos».

## Verificación v32
- Hecho: diff de `MusicService.kt`, llaves y paréntesis, la función que usa (`getCurrentShuffleOrderIndices`) existe, ZIP trae todo v31. No compilado ni probado.
- Probar: poner un álbum tocando una canción del medio (sin canciones ajenas); con aleatorio oír 3 canciones, quitarlo y ver que las no oídas siguen en la cola; repetir con crossfade.
