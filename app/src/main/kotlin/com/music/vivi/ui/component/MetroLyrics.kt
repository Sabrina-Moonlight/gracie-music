/**
 * vivimusic Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 *
 * Linea de letra: usa el motor de estilos por palabra de Metrolist
 * (ver ui/component/lyrics/words/).
 */
package com.music.vivi.ui.component

import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Animatable
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.drawText
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.Player
import com.music.vivi.LocalPlayerConnection
import com.music.vivi.constants.LyricsAnimationStyleKey
import com.music.vivi.constants.LyricsRomanizeAsMainKey
import com.music.vivi.lyrics.LyricsEntry
import com.music.vivi.lyrics.WordTimestamp
import com.music.vivi.ui.component.lyrics.words.LyricsAnimationStyle
import com.music.vivi.ui.component.lyrics.words.WordLevelLyrics
import com.music.vivi.ui.screens.settings.LyricsPosition
import com.music.vivi.utils.rememberPreference
import kotlinx.coroutines.flow.MutableStateFlow

/** Posicion del reproductor que avanza suave entre lecturas (se lee cuando el motor la pide). */
private class LyricsPlayerClock(private val player: Player) {
    private var lastPos = player.currentPosition
    private var lastTime = android.os.SystemClock.elapsedRealtime()

    fun now(): Long {
        val t = android.os.SystemClock.elapsedRealtime()
        val pos = player.currentPosition
        val playing = player.isPlaying
        if (pos != lastPos || !playing) {
            lastPos = pos
            lastTime = t
        }
        return lastPos + if (playing) t - lastTime else 0L
    }
}

/** Parte "lo-lo-love" en "lo-", "lo-", "love" (sin espacio entre ellas) repartiendo el tiempo. */
private fun splitHyphenWords(words: List<WordTimestamp>): List<WordTimestamp> =
    words.flatMap { word ->
        val text = word.text
        val firstHyphen = text.indexOf('-')
        if (text.length < 2 || firstHyphen == -1 || firstHyphen == text.lastIndex) return@flatMap listOf(word)
        val segments = mutableListOf<String>()
        var start = 0
        for (i in text.indices) {
            if (text[i] == '-') {
                segments.add(text.substring(start, i + 1))
                start = i + 1
            }
        }
        if (start < text.length) segments.add(text.substring(start))
        if (segments.size < 2) return@flatMap listOf(word)
        val segmentDuration = (word.endTime - word.startTime) / segments.size
        segments.mapIndexed { index, segment ->
            word.copy(
                text = segment,
                startTime = word.startTime + index * segmentDuration,
                endTime = word.startTime + (index + 1) * segmentDuration,
                hasTrailingSpace = if (index == segments.lastIndex) word.hasTrailingSpace else false
            )
        }
    }

/**
 * La voz de fondo llega como "(palabra" ... "palabra)". El texto que se muestra ya no lleva los
 * paréntesis, así que se quitan también de las palabras con tiempo; si no, la primera y la última
 * no coinciden con el texto y nunca se iluminan.
 */
private fun stripBackgroundParens(words: List<WordTimestamp>): List<WordTimestamp> =
    words.mapIndexedNotNull { i, w ->
        var t = w.text
        if (i == 0) t = t.removePrefix("(")
        if (i == words.lastIndex) t = t.removeSuffix(")")
        when {
            t.isEmpty() -> null
            t == w.text -> w
            else -> w.copy(text = t)
        }
    }

/**
 * Pinta en [color] la parte ya recorrida del texto, renglón por renglón y en orden de lectura,
 * con el borde suave. [progress] va de 0 a 1 para todo el texto.
 */
private fun DrawScope.drawLineSweep(layout: TextLayoutResult, progress: Float, color: Color) {
    val edge = 48.dp.toPx()
    val lines = 0 until layout.lineCount
    val total = lines.sumOf { (layout.getLineRight(it) - layout.getLineLeft(it)).toDouble() }.toFloat() + edge
    var remaining = total * progress
    for (line in lines) {
        if (remaining <= 0f) break
        val left = layout.getLineLeft(line)
        val right = layout.getLineRight(line)
        val front = left + remaining
        clipRect(left = left, top = layout.getLineTop(line), right = right, bottom = layout.getLineBottom(line)) {
            drawText(
                textLayoutResult = layout,
                brush = Brush.horizontalGradient(
                    colors = listOf(color, color.copy(alpha = 0f)),
                    startX = front - edge,
                    endX = front,
                ),
            )
        }
        remaining -= right - left
    }
}

@Composable
fun MetroLyricsLine(
    entry: LyricsEntry,
    nextEntryTime: Long?,
    effectivePlaybackPosition: Long,
    lyricsOffset: Long = 0L,
    isSynced: Boolean,
    isActive: Boolean,
    distanceFromCurrent: Int,
    lyricsTextPosition: LyricsPosition,
    textColor: Color,
    showRomanized: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    isSelected: Boolean,
    isSelectionModeActive: Boolean,
    isAutoScrollActive: Boolean,
    expressiveAccent: Color,
    bgVisible: Boolean = true,
    bgInstantCollapse: Boolean = false,
    isPlusLighter: Boolean = false,
    modifier: Modifier = Modifier
) {
    val (romanizeAsMain) = rememberPreference(LyricsRomanizeAsMainKey, false)
    val animationStyleName by rememberPreference(LyricsAnimationStyleKey, LyricsAnimationStyle.Default.name)
    val animationStyle = remember(animationStyleName) { LyricsAnimationStyle.fromString(animationStyleName) }
    val textMeasurer = rememberTextMeasurer()
    val playerConnection = LocalPlayerConnection.current
    val isPlaying by (playerConnection?.isPlaying ?: remember { MutableStateFlow(true) }).collectAsState()
    val latestPosition by rememberUpdatedState(effectivePlaybackPosition)
    val clock = remember(playerConnection) { playerConnection?.let { LyricsPlayerClock(it.player) } }
    // Se lee latestPosition (estado de Compose) para que Apple/Simple recalculen la palabra activa
    // en cada cuadro: sin eso, el reloj directo del reproductor no avisa de cambios y la sílaba
    // activa nunca se actualizaba. El reloj sigue dando la posición suave.
    val positionProvider: () -> Long = {
        val stateBased = latestPosition
        clock?.now()?.plus(lyricsOffset) ?: stateBased
    }
    
    val romanizedTextState by entry.romanizedTextFlow.collectAsState()
    val isRomanizedAvailable = romanizedTextState != null
    val translatedText by entry.translatedTextFlow.collectAsState()
    
    val mainTextRaw = if (showRomanized && romanizeAsMain && isRomanizedAvailable) romanizedTextState else entry.text
    val subTextRaw = if (showRomanized && romanizeAsMain && isRomanizedAvailable) entry.text else if (showRomanized) romanizedTextState else null
    
    val mainText = if (entry.isBackground) mainTextRaw?.removePrefix("(")?.removeSuffix(")") ?: "" else mainTextRaw ?: ""
    val subText = if (entry.isBackground) subTextRaw?.removePrefix("(")?.removeSuffix(")") else subTextRaw

    // Plus lighter: las líneas apagadas son más tenues porque la mezcla las aclara.
    val unlitAlpha = if (isPlusLighter) 0.2f else 0.3f
    val focusedAlpha = unlitAlpha
    val activeAlpha = 1f
    
    val targetAlpha = when {
        !isSynced || (isSelectionModeActive && isSelected) -> 1f
        entry.isBackground || isActive -> activeAlpha
        isAutoScrollActive && distanceFromCurrent >= 0 -> {
            when (distanceFromCurrent) {
                0 -> focusedAlpha
                1, 2 -> 0.2f
                3 -> 0.15f
                4 -> 0.1f
                else -> 0.08f
            }
        }
        // Al deslizar para leer, las líneas se ven más claras (como en Metrolist).
        else -> if (isPlusLighter) 0.2f else 0.35f
    }

    // Letra línea por línea (sin tiempo por palabra) y, con Expressive, el "salto" al entrar.
    val isByLine = isSynced && !entry.isBackground && entry.words.isNullOrEmpty()
    val usePopIn = isByLine && animationStyle == LyricsAnimationStyle.EXPRESSIVE

    val animatedAlpha by animateFloatAsState(
        targetValue = targetAlpha,
        // Al avanzar la canción el brillo cambia al ritmo de la subida; al deslizar, rápido
        animationSpec = tween(
            durationMillis = when {
                !isAutoScrollActive -> 300
                usePopIn -> if (isActive) 330 else 500
                else -> 750
            }
        ),
        label = "lineAlpha"
    )

    // Tamaño según la distancia a la línea que suena (como en Metrolist). Al deslizar, todas completas.
    // Tamaño de línea como Metrolist: siempre activado, sin interruptor en Ajustes
    val lineScaleEnabled = true
    val lineScale by animateFloatAsState(
        targetValue = if (!lineScaleEnabled || !isSynced || isActive || !isAutoScrollActive || isSelectionModeActive) 1f
        else if (usePopIn) 0.95f
        else when (distanceFromCurrent) {
            0, 1 -> 0.97f
            2, 3 -> 0.93f
            4 -> 0.90f
            else -> 0.85f
        },
        animationSpec = tween(durationMillis = if (usePopIn) 166 else 800),
        label = "lineScale"
    )

    // Letra línea por línea: al empezar a sonar, el blanco la llena de izquierda a derecha en un instante.
    // Se decide al componer (no después) para que no se vea un cuadro entero en blanco antes de la pasada.
    val wasActive = remember(entry) { booleanArrayOf(isActive) }
    // Con Expressive, además, la línea que entra se encoge un poco y vuelve a su tamaño con un resorte.
    val (sweep, popIn) = remember(entry, isActive) {
        val justStarted = isActive && !wasActive[0]
        wasActive[0] = isActive
        Animatable(if (justStarted && isByLine) 0f else 1f) to
            Animatable(if (justStarted && usePopIn) 0.96f else 1f)
    }
    LaunchedEffect(sweep) {
        if (sweep.value < 1f) sweep.animateTo(1f, tween(durationMillis = 280, easing = FastOutSlowInEasing))
    }
    LaunchedEffect(popIn) {
        if (popIn.value < 1f) {
            popIn.animateTo(
                1f,
                spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMedium)
            )
        }
    }
    var textLayout by remember(entry) { mutableStateOf<TextLayoutResult?>(null) }

    val lyricsTextSize = 36f
    val lyricsLineSpacing = 1.3f

    val itemModifier = modifier
        .fillMaxWidth()
        .clip(RoundedCornerShape(16.dp))
        .combinedClickable(
            enabled = true,
            onClick = onClick,
            onLongClick = onLongClick
        )
        .background(
            if (isSelected && isSelectionModeActive)
                MaterialTheme.colorScheme.primary.copy(alpha = 0.2f)
            else Color.Transparent
        )
        .padding(
            start = 24.dp,
            end = 24.dp,
            top = if (entry.isBackground) 0.dp else (8 * lyricsLineSpacing).dp,
            bottom = if (entry.isBackground) 2.dp else (8 * lyricsLineSpacing).dp
        )

    val agentAlignment = when {
        entry.isBackground -> Alignment.CenterHorizontally
        entry.agent == "v1" -> Alignment.Start
        entry.agent == "v2" -> Alignment.End
        entry.agent == "v1000" -> Alignment.CenterHorizontally
        else -> when (lyricsTextPosition) {
            LyricsPosition.LEFT -> Alignment.Start
            LyricsPosition.CENTER -> Alignment.CenterHorizontally
            LyricsPosition.RIGHT -> Alignment.End
        }
    }

    val agentTextAlign = when {
        entry.isBackground -> TextAlign.Center
        entry.agent == "v1" -> TextAlign.Left
        entry.agent == "v2" -> TextAlign.Right
        entry.agent == "v1000" -> TextAlign.Center
        else -> when (lyricsTextPosition) {
            LyricsPosition.LEFT -> TextAlign.Left
            LyricsPosition.CENTER -> TextAlign.Center
            LyricsPosition.RIGHT -> TextAlign.Right
        }
    }

    val lyricStyle = TextStyle(
        fontSize = if (entry.isBackground) (lyricsTextSize * 0.7f).sp else lyricsTextSize.sp,
        fontWeight = FontWeight.Bold,
        fontStyle = if (entry.isBackground) FontStyle.Italic else FontStyle.Normal,
        lineHeight = if (entry.isBackground) (lyricsTextSize * 0.7f * lyricsLineSpacing).sp else (lyricsTextSize * lyricsLineSpacing).sp,
        letterSpacing = (-0.5).sp,
        textAlign = agentTextAlign,
        platformStyle = PlatformTextStyle(includeFontPadding = false),
        lineHeightStyle = LineHeightStyle(
            alignment = LineHeightStyle.Alignment.Center,
            trim = LineHeightStyle.Trim.Both
        )
    )

    @Composable
    fun LyricContent() {
        Column(
            modifier = itemModifier.graphicsLayer {
                scaleX = lineScale * popIn.value
                scaleY = lineScale * popIn.value
                // Cada línea se encoge hacia su lado, para que no se mueva de su margen.
                transformOrigin = TransformOrigin(
                    when (agentTextAlign) {
                        TextAlign.Right -> 1f
                        TextAlign.Center -> 0.5f
                        else -> 0f
                    },
                    0.5f
                )
            },
            horizontalAlignment = agentAlignment
        ) {
            val wordList = entry.words
            // Letra "por línea": el proveedor no trae tiempo por palabra. No se inventan palabras:
            // la línea se resalta entera, sin animación palabra por palabra.
            val hasRealWordTimings = !wordList.isNullOrEmpty()
            val baseWords: List<WordTimestamp> = if (wordList != null && wordList.isNotEmpty() && (!showRomanized || !romanizeAsMain || !isRomanizedAvailable || mainText == entry.text)) {
                wordList.mapIndexed { idx, word ->
                    WordTimestamp(
                        text = word.text,
                        startTime = word.startTime,
                        endTime = word.endTime,
                        hasTrailingSpace = word.hasTrailingSpace,
                        isBackground = entry.isBackground
                    )
                }
            } else {
                remember(mainText, entry.time) {
                    val words = mainText.split(Regex("\\s+")).filter { it.isNotBlank() }
                    val wordDurationSec = 0.18
                    val wordStaggerSec = 0.03
                    val startTimeSec = entry.time / 1000.0
                    words.mapIndexed { idx, wordText ->
                        WordTimestamp(
                            text = wordText,
                            startTime = startTimeSec + (idx * wordStaggerSec),
                            endTime = startTimeSec + (idx * wordStaggerSec) + wordDurationSec,
                            hasTrailingSpace = idx < words.size - 1,
                            isBackground = entry.isBackground
                        )
                    }
                }
            }
            // Palabras con guion ("lo-lo-love") se parten en silabas para el rebote de Expressive.
            val effectiveWords = remember(baseWords) {
                splitHyphenWords(if (entry.isBackground) stripBackgroundParens(baseWords) else baseWords)
            }
            val lineEndMs = remember(effectiveWords) {
                effectiveWords.maxOfOrNull { (it.endTime * 1000).toLong() }
            }

            val baseLineColor = expressiveAccent.copy(alpha = if (entry.isBackground) focusedAlpha else animatedAlpha)
            
            val lineColorValue = if (isActive) expressiveAccent.copy(alpha = 1f) else baseLineColor
            if (isSynced && hasRealWordTimings && animationStyle != LyricsAnimationStyle.NONE && effectiveWords.isNotEmpty() &&
                (isActive || distanceFromCurrent <= 3) && mainText.isNotEmpty()
            ) {
                WordLevelLyrics(
                    mainText = mainText,
                    words = effectiveWords,
                    isActiveLine = isActive,
                    positionProvider = positionProvider,
                    adjustedEndTimeMs = lineEndMs,
                    lyricStyle = lyricStyle,
                    lineColor = { lineColorValue },
                    expressiveAccent = expressiveAccent,
                    isBackground = entry.isBackground,
                    focusedAlpha = { focusedAlpha },
                    alignment = agentTextAlign,
                    textMeasurer = textMeasurer,
                    isPlaying = isPlaying,
                    animationStyle = animationStyle
                )
            } else {
                val sweeping = sweep.value < 1f
                Text(
                    text = mainText,
                    style = lyricStyle.copy(
                        color = when {
                            sweeping -> expressiveAccent.copy(alpha = unlitAlpha)
                            isActive -> expressiveAccent
                            else -> baseLineColor
                        }
                    ),
                    onTextLayout = { textLayout = it },
                    modifier = Modifier
                        .fillMaxWidth()
                        .drawWithContent {
                            drawContent()
                            val layout = textLayout
                            if (layout != null && sweep.value < 1f) drawLineSweep(layout, sweep.value, expressiveAccent)
                        }
                )
            }

            if (subText != null) {
                Text(
                    text = subText,
                    fontSize = 18.sp,
                    color = baseLineColor.copy(alpha = 0.6f),
                    textAlign = agentTextAlign,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(top = 2.dp).fillMaxWidth(),
                    lineHeight = (18 * lyricsLineSpacing.coerceAtMost(1.3f)).sp
                )
            }

            translatedText?.takeIf { it.isNotBlank() && it != mainText }?.let { translation ->
                Text(
                    text = translation,
                    fontSize = 18.sp,
                    color = baseLineColor.copy(alpha = 0.6f),
                    textAlign = agentTextAlign,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.padding(top = 2.dp).fillMaxWidth(),
                    lineHeight = (18 * lyricsLineSpacing.coerceAtMost(1.3f)).sp
                )
            }

        }
    }

    if (entry.isBackground) {
        AnimatedVisibility(
            visible = bgVisible,
            enter = fadeIn(tween(durationMillis = 250, delayMillis = 100)),
            exit = if (bgInstantCollapse) ExitTransition.None else fadeOut(tween(250))
        ) {
            LyricContent()
        }
    } else {
        LyricContent()
    }
}
