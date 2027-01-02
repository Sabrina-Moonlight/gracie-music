/**
 * Gracie Music Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */
package com.gracie.music.ui.component

import com.gracie.music.ui.player.rememberIsListenTogetherGuest
import android.annotation.SuppressLint
import android.app.Activity
import android.view.WindowManager
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.material3.ContainedLoadingIndicator
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier

import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import android.widget.Toast
import com.gracie.music.LocalDatabase
import com.gracie.music.LocalPlayerConnection
import com.gracie.music.utils.rememberPreference
import com.gracie.music.constants.*
import androidx.compose.foundation.shape.RoundedCornerShape
import com.gracie.music.R
import com.gracie.music.db.entities.LyricsEntity
import com.gracie.music.db.entities.LyricsEntity.Companion.LYRICS_NOT_FOUND
import com.gracie.music.lyrics.LyricsEntry
import com.gracie.music.lyrics.AudioEnvelope
import com.gracie.music.lyrics.AudioEnvelopeLoad
import com.gracie.music.lyrics.LyricsAudioEnvelopeStore
import com.gracie.music.lyrics.LyricsUtils
import com.gracie.music.models.MediaMetadata
import com.gracie.music.ui.component.MetroLyricsLine
import com.gracie.music.ui.screens.settings.LyricsPosition
import dagger.hilt.android.EntryPointAccessors
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.gestures.awaitVerticalTouchSlopOrCancellation
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.zIndex
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import android.content.Intent
import android.text.Layout
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.clickable
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import com.gracie.music.localmedia.isLocalMediaId
import com.gracie.music.utils.ComposeToImage
import com.gracie.music.ui.component.LyricsImageCard
import com.gracie.music.ui.component.LyricsBackgroundStyle

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.verticalDrag
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.animation.core.exponentialDecay
import androidx.compose.animation.core.AnimationState
import androidx.compose.animation.core.animateDecay
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.Animatable
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.sp
import com.gracie.music.ui.utils.fadingEdge
import com.gracie.music.ui.component.lyrics.IntervalIndicator
import com.gracie.music.ui.component.lyrics.lyricsProgressiveBlur
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlin.math.roundToInt

// Fraction of the player height (from the top) where the active lyric line sits.
private const val LYRICS_ANCHOR_RATIO = 0.40f
// Higher position used while the player controls are visible, so lyrics stay readable.
private const val LYRICS_ANCHOR_RATIO_CONTROLS_VISIBLE = 0.28f
private val LYRICS_ITEM_FALLBACK_HEIGHT_DP = 68.dp
private val LYRICS_ITEM_GAP_DP = 16.dp
// Tiempo que sigue visible una letra secundaria después de que termina (ms).
private const val LYRICS_BG_LINGER_MS = 300L

@Composable
private fun rememberLingerVisible(visible: Boolean, lingerMs: Long): Boolean {
    var shown by remember { mutableStateOf(visible) }
    LaunchedEffect(visible) {
        if (visible) shown = true else {
            kotlinx.coroutines.delay(lingerMs)
            shown = false
        }
    }
    return visible || shown
}
private val LYRICS_FADE_TOP_DP = 130.dp
private val LYRICS_FADE_BOTTOM_DP = 160.dp
private const val LYRICS_STAGGER_DELAY_PER_DISTANCE = 20
private const val LYRICS_STAGGER_DELAY_MAX_MS = 200
// Misma curva de subida que Metrolist: arranca suave y frena muy despacio
private val LyricsGlideEasing = androidx.compose.animation.core.CubicBezierEasing(0.41f, 0f, 0.12f, 0.99f)
private val INSTRUMENTAL_REGEX = Regex("^[.\\s…~♪\\-—•*·]+$")

private fun String.isInstrumentalPlaceholder(): Boolean {
    val trimmed = this.trim()
    return trimmed.isEmpty() || INSTRUMENTAL_REGEX.matches(trimmed)
}

/**
 * Línea que debe mostrar la pantalla en un instante. Si hay una línea sonando, la principal de
 * mayor número. En un hueco sin cantar: la más cercana entre la anterior ya terminada y la
 * siguiente por cantar. Nunca devuelve la 0 solo por estar en un hueco.
 */
private fun lineForPosition(lines: List<LyricsEntry>, effectivePos: Long, byRealTiming: Boolean): Int {
    if (lines.isEmpty()) return 0
    val active = LyricsUtils.findActiveLineIndices(lines, effectivePos, byRealTiming)
    val activeMain = active.filter { lines.getOrNull(it)?.isBackground == false }.maxOrNull() ?: active.maxOrNull()
    if (activeMain != null) return activeMain
    val before = lines.indices.lastOrNull { !lines[it].isBackground && lines[it].time <= effectivePos } ?: -1
    val next = (0 until lines.size).firstOrNull { i ->
        val l = lines[i]
        l.time > effectivePos && !l.isBackground && l.text.isNotBlank() && !l.text.isInstrumentalPlaceholder()
    }
    return when {
        before == -1 -> next ?: 0
        next == null -> before
        else -> {
            val b = lines[before]
            val beforeEnd = b.words?.lastOrNull()?.let { (it.endTime * 1000).toLong() } ?: b.time
            if (effectivePos - beforeEnd <= lines[next].time - effectivePos) before else next
        }
    }
}

sealed class LyricsListItemV2 {
    data class Line(val index: Int, val entry: LyricsEntry) : LyricsListItemV2()
    data class Indicator(
        val afterLineIndex: Int,
        val gapMs: Long,
        val gapStartMs: Long,
        val gapEndMs: Long
    ) : LyricsListItemV2()
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class)
@SuppressLint("UnusedBoxWithConstraintsScope")
@Composable
fun LyricsV2(
    mediaMetadata: MediaMetadata?,
    showLyrics: Boolean,
    positionProvider: () -> Long,
    sliderPositionProvider: () -> Long? = { null },
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(0.dp),
    playerCoordinates: LayoutCoordinates? = null,
    onControlsVisibilityChange: (Boolean) -> Unit = {},
    controlsVisible: Boolean = false,
    // Avisa de la línea principal que suena (índice + 1, 0 = ninguna) cada vez que cambia.
    onActiveLineChange: (Int) -> Unit = {}
) {
    if (!showLyrics) return

    val playerConnection = LocalPlayerConnection.current ?: return

    var isSelectionModeActive by remember { mutableStateOf(false) }
    val selectedIndices = remember { mutableStateListOf<Int>() }
    var showShareSheet by remember { mutableStateOf(false) }
    val haptic = LocalHapticFeedback.current

    val toggleSelection: (Int) -> Unit = { index ->
        if (selectedIndices.contains(index)) {
            selectedIndices.remove(index)
            if (selectedIndices.isEmpty()) {
                isSelectionModeActive = false
                onControlsVisibilityChange(true)
            }
        } else {
            selectedIndices.add(index)
        }
    }

    val startSelection: (Int) -> Unit = { index ->
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        if (!isSelectionModeActive) {
            isSelectionModeActive = true
            selectedIndices.clear()
            selectedIndices.add(index)
            onControlsVisibilityChange(false)
        } else {
            toggleSelection(index)
        }
    }

    val exitSelection: () -> Unit = {
        isSelectionModeActive = false
        selectedIndices.clear()
        onControlsVisibilityChange(true)
    }

    BackHandler(enabled = isSelectionModeActive) {
        exitSelection()
    }

    LaunchedEffect(mediaMetadata?.id) {
        if (isSelectionModeActive) {
            exitSelection()
        }
    }
    val cacheContext = LocalContext.current
    // Empieza con la letra guardada de la última canción: así no sale el círculo de carga al abrir la app.
    val currentLyrics by playerConnection.currentLyrics.collectAsState(
        initial = remember { com.gracie.music.lyrics.LastLyricsCache.lyricsFor(cacheContext, mediaMetadata?.id) }
    )
    
    val isGuest = rememberIsListenTogetherGuest()

    val scrollLyrics by rememberPreference(LyricsScrollKey, true)
    val lyricsClickToSeek by rememberPreference(LyricsClickKey, true)
    val lyricsByRealTiming by rememberPreference(com.gracie.music.constants.LyricsActiveByRealTimingKey, true)
    val lyricsProgressiveBlur by rememberPreference(com.gracie.music.constants.LyricsProgressiveBlurKey, false)
    val lyricsAutoSyllables by rememberPreference(com.gracie.music.constants.LyricsAutoSyllablesKey, true)
    val noSyllableSongs by rememberPreference(com.gracie.music.constants.LyricsNoSyllableSongsKey, emptySet<String>())
    // Apagado en esta canción desde el menú de tres puntos de la letra.
    val syllablesOffForSong = mediaMetadata?.id?.let { it in noSyllableSongs } ?: false
    val lyricsPlusLighterPref by rememberPreference(com.gracie.music.constants.LyricsPlusLighterKey, false)
    
    val romanizeJapaneseLyrics by rememberPreference(LyricsRomanizeJapaneseKey, true)
    val romanizeKoreanLyrics by rememberPreference(LyricsRomanizeKoreanKey, true)
    val romanizeRussianLyrics by rememberPreference(LyricsRomanizeRussianKey, true)
    val romanizeUkrainianLyrics by rememberPreference(LyricsRomanizeUkrainianKey, true)
    val romanizeSerbianLyrics by rememberPreference(LyricsRomanizeSerbianKey, true)
    val romanizeBulgarianLyrics by rememberPreference(LyricsRomanizeBulgarianKey, true)
    val romanizeBelarusianLyrics by rememberPreference(LyricsRomanizeBelarusianKey, true)
    val romanizeKyrgyzLyrics by rememberPreference(LyricsRomanizeKyrgyzKey, true)
    val romanizeMacedonianLyrics by rememberPreference(LyricsRomanizeMacedonianKey, true)
    val romanizeCyrillicByLine by rememberPreference(LyricsRomanizeCyrillicByLineKey, false)
    val romanizeAsMain by rememberPreference(LyricsRomanizeAsMainKey, false)
    val romanizeChineseLyrics by rememberPreference(LyricsRomanizeChineseKey, true)
    val romanizeHindiLyrics by rememberPreference(LyricsRomanizeHindiKey, true)
    val romanizePunjabiLyrics by rememberPreference(LyricsRomanizePunjabiKey, true)
    val romanizeArabicLyrics by rememberPreference(com.gracie.music.constants.LyricsRomanizeArabicKey, true)
    val romanizeUrduLyrics by rememberPreference(com.gracie.music.constants.LyricsRomanizeUrduKey, true)

    val chosenPlayerBackground by com.gracie.music.utils.rememberEnumPreference(
        key = com.gracie.music.constants.PlayerBackgroundStyleKey,
        defaultValue = com.gracie.music.constants.PlayerBackgroundStyle.GRADIENT
    )
    val playerBackground = com.gracie.music.ui.player.canvasAwareBackground(chosenPlayerBackground)

    val isPlusLighter = lyricsPlusLighterPref &&
        playerBackground != com.gracie.music.constants.PlayerBackgroundStyle.DEFAULT

    val adaptivePrimary =
        if (playerBackground == com.gracie.music.constants.PlayerBackgroundStyle.DEFAULT) MaterialTheme.colorScheme.onSurface else Color.White
    val lyrics = remember(currentLyrics) { currentLyrics?.lyrics?.trim() }
    val context = LocalContext.current
    val database = LocalDatabase.current
    val coroutineScope = rememberCoroutineScope()
    val currentSong by playerConnection.currentSong.collectAsState(initial = null)
    val globalLyricsOffset by rememberPreference(com.gracie.music.constants.LyricsGlobalOffsetKey, 0)
    // Como Metrolist: ajuste de la canción + ajuste global.
    // Es un estado "vivo": los bucles de sincronía leen siempre el valor actual, no el que había
    // al arrancar (el ajuste de la canción llega de la base de datos un momento después).
    val lyricsOffset by rememberUpdatedState(
        (currentSong?.song?.lyricsOffset ?: 0).toLong() + DefaultLyricsOffsetMs + globalLyricsOffset
    )
    val showRomanized = currentSong?.song?.romanizeLyrics ?: true

    // Ajuste de sílabas con el audio: se saca el volumen de la voz de la canción si ya está completa en caché
    val lyricsAudioSyllables by rememberPreference(com.gracie.music.constants.LyricsAudioSyllablesKey, true)
    var audioEnvelope by remember(mediaMetadata?.id) {
        mutableStateOf<AudioEnvelope?>(mediaMetadata?.id?.let { LyricsAudioEnvelopeStore.peek(it) })
    }
    // La curva que ya se usó para armar las líneas. Cambiarla rearma toda la letra (se nota como un
    // reinicio), así que cuando llega una curva nueva se espera a un momento tranquilo para aplicarla.
    var appliedEnvelope by remember(mediaMetadata?.id) { mutableStateOf(audioEnvelope) }
    val envelopeScreenOpenedAt = remember(mediaMetadata?.id) { System.currentTimeMillis() }
    LaunchedEffect(mediaMetadata?.id, lyricsAudioSyllables, lyricsAutoSyllables, syllablesOffForSong) {
        val songId = mediaMetadata?.id
        if (songId == null || !lyricsAudioSyllables || !lyricsAutoSyllables || syllablesOffForSong) return@LaunchedEffect
        while (isActive) {
            val length = try {
                database.song(songId).first()?.format?.contentLength
            } catch (e: Exception) {
                null
            }
            when (val result = LyricsAudioEnvelopeStore.load(context, songId, length)) {
                is AudioEnvelopeLoad.Ready -> {
                    audioEnvelope = result.envelope
                    return@LaunchedEffect
                }
                is AudioEnvelopeLoad.Failed -> return@LaunchedEffect
                is AudioEnvelopeLoad.NotReady -> delay(4000)
            }
        }
    }
    val activeEnvelope = remember(appliedEnvelope, lyricsOffset, lyricsAudioSyllables, lyricsAutoSyllables, syllablesOffForSong) {
        if (lyricsAudioSyllables && lyricsAutoSyllables && !syllablesOffForSong) {
            appliedEnvelope?.shifted(-lyricsOffset / 1000.0)
        } else {
            null
        }
    }

    // Keep screen on while lyrics are visible and music plays (en pausa la pantalla se apaga sola)
    val keepAwake by playerConnection.isPlaying.collectAsState()
    DisposableEffect(showLyrics, keepAwake) {
        val activity = context as? Activity
        if (showLyrics && keepAwake) {
            activity?.window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        onDispose {
            activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    LaunchedEffect(currentLyrics, mediaMetadata?.id) {
        val entry = currentLyrics
        val meta = mediaMetadata
        if (entry != null && meta != null && entry.id == meta.id) {
            com.gracie.music.lyrics.LastLyricsCache.save(cacheContext, entry.id, entry.lyrics, entry.provider, meta.thumbnailUrl)
        }
    }

    LaunchedEffect(mediaMetadata?.id, currentLyrics) {
        if (mediaMetadata != null && currentLyrics == null) {
            delay(500)
            coroutineScope.launch(Dispatchers.IO) {
                try {
                    val entryPoint = EntryPointAccessors.fromApplication(
                        context.applicationContext,
                        com.gracie.music.di.LyricsHelperEntryPoint::class.java
                    )
                    val lyricsHelper = entryPoint.lyricsHelper()
                    val fetchedLyricsWithProvider = lyricsHelper.getLyrics(mediaMetadata)
                    database.query {
                        upsert(
                            LyricsEntity(
                                mediaMetadata.id,
                                fetchedLyricsWithProvider.lyrics,
                                fetchedLyricsWithProvider.provider
                            )
                        )
                    }
                } catch (e: Exception) {
                    // Handle error silently
                }
            }
        }
    }

    // La letra se arma fuera del hilo de la pantalla: partir en sílabas toda la canción ahí congelaba
    // la app al abrir las letras o cambiar de canción. Se guarda junto al texto del que salió para no
    // mostrar las líneas de otra canción; si solo cambia un ajuste, se ven las anteriores mientras tanto.
    var builtLines by remember { mutableStateOf<Pair<String, List<LyricsEntry>>?>(null) }
    LaunchedEffect(lyrics, coroutineScope, lyricsAutoSyllables, syllablesOffForSong, activeEnvelope) {
        if (lyrics == null || lyrics == LYRICS_NOT_FOUND) return@LaunchedEffect
        builtLines = lyrics to withContext(Dispatchers.Default) {
                  try {
                    if (lyrics.startsWith("[")) {
                        val parsedLines = LyricsUtils.parseLyrics(
                            lyrics,
                            lyricsAutoSyllables && !syllablesOffForSong,
                            activeEnvelope
                        )

                        val isUrduSong = LyricsUtils.isUrduSong(lyrics)
                        val isRussianLyrics = romanizeRussianLyrics && !romanizeCyrillicByLine && LyricsUtils.isRussian(lyrics)
                        val isUkrainianLyrics = romanizeUkrainianLyrics && !romanizeCyrillicByLine && LyricsUtils.isUkrainian(lyrics)
                        val isSerbianLyrics = romanizeSerbianLyrics && !romanizeCyrillicByLine && LyricsUtils.isSerbian(lyrics)
                        val isBulgarianLyrics = romanizeBulgarianLyrics && !romanizeCyrillicByLine && LyricsUtils.isBulgarian(lyrics)
                        val isBelarusianLyrics = romanizeBelarusianLyrics && !romanizeCyrillicByLine && LyricsUtils.isBelarusian(lyrics)
                        val isKyrgyzLyrics = romanizeKyrgyzLyrics && !romanizeCyrillicByLine && LyricsUtils.isKyrgyz(lyrics)
                        val isMacedonianLyrics = romanizeMacedonianLyrics && !romanizeCyrillicByLine && LyricsUtils.isMacedonian(lyrics)

                        parsedLines.map { entry ->
                            val cleanText = if (entry.text.isInstrumentalPlaceholder()) "" else entry.text
                            val newEntry = LyricsEntry(entry.time, cleanText, entry.words, agent = entry.agent, isBackground = entry.isBackground)

                            if (romanizeJapaneseLyrics && LyricsUtils.isJapanese(entry.text) && !LyricsUtils.isChinese(entry.text)) {
                                coroutineScope.launch(Dispatchers.Default) { newEntry.romanizedTextFlow.value = LyricsUtils.romanizeJapanese(entry.text) }
                            }
                            if (romanizeKoreanLyrics && LyricsUtils.isKorean(entry.text)) {
                                coroutineScope.launch(Dispatchers.Default) { newEntry.romanizedTextFlow.value = LyricsUtils.romanizeKorean(entry.text) }
                            }
                            if (romanizeRussianLyrics && (if (romanizeCyrillicByLine) LyricsUtils.isRussian(entry.text) else isRussianLyrics)) {
                                coroutineScope.launch(Dispatchers.Default) { newEntry.romanizedTextFlow.value = LyricsUtils.romanizeCyrillic(entry.text) }
                            }
                            else if (romanizeUkrainianLyrics && (if (romanizeCyrillicByLine) LyricsUtils.isUkrainian(entry.text) else isUkrainianLyrics)) {
                                coroutineScope.launch(Dispatchers.Default) { newEntry.romanizedTextFlow.value = LyricsUtils.romanizeCyrillic(entry.text) }
                            }
                            else if (romanizeSerbianLyrics && (if (romanizeCyrillicByLine) LyricsUtils.isSerbian(entry.text) else isSerbianLyrics)) {
                                coroutineScope.launch(Dispatchers.Default) { newEntry.romanizedTextFlow.value = LyricsUtils.romanizeCyrillic(entry.text) }
                            }
                            else if (romanizeBulgarianLyrics && (if (romanizeCyrillicByLine) LyricsUtils.isBulgarian(entry.text) else isBulgarianLyrics)) {
                                coroutineScope.launch(Dispatchers.Default) { newEntry.romanizedTextFlow.value = LyricsUtils.romanizeCyrillic(entry.text) }
                            }
                            else if (romanizeBelarusianLyrics && (if (romanizeCyrillicByLine) LyricsUtils.isBelarusian(entry.text) else isBelarusianLyrics)) {
                                coroutineScope.launch(Dispatchers.Default) { newEntry.romanizedTextFlow.value = LyricsUtils.romanizeCyrillic(entry.text) }
                            }
                            else if (romanizeKyrgyzLyrics && (if (romanizeCyrillicByLine) LyricsUtils.isKyrgyz(entry.text) else isKyrgyzLyrics)) {
                                coroutineScope.launch(Dispatchers.Default) { newEntry.romanizedTextFlow.value = LyricsUtils.romanizeCyrillic(entry.text) }
                            }
                            else if (romanizeMacedonianLyrics && (if (romanizeCyrillicByLine) LyricsUtils.isMacedonian(entry.text) else isMacedonianLyrics)) {
                                coroutineScope.launch(Dispatchers.Default) { newEntry.romanizedTextFlow.value = LyricsUtils.romanizeCyrillic(entry.text) }
                            }
                            else if (romanizeChineseLyrics && LyricsUtils.isChinese(entry.text)) {
                                coroutineScope.launch(Dispatchers.Default) { newEntry.romanizedTextFlow.value = LyricsUtils.romanizeChinese(entry.text) }
                            }
                            else if (romanizeHindiLyrics && LyricsUtils.isHindi(entry.text)) {
                                coroutineScope.launch(Dispatchers.Default) { newEntry.romanizedTextFlow.value = LyricsUtils.romanizeHindi(entry.text) }
                            }
                            else if (romanizePunjabiLyrics && LyricsUtils.isPunjabi(entry.text)) {
                                coroutineScope.launch(Dispatchers.Default) { newEntry.romanizedTextFlow.value = LyricsUtils.romanizePunjabi(entry.text) }
                            }
                            else if (LyricsUtils.hasArabicScript(entry.text)) {
                                coroutineScope.launch(Dispatchers.Default) {
                                    newEntry.romanizedTextFlow.value = LyricsUtils.romanizeArabicScript(
                                        entry.text, isUrduSong, romanizeArabicLyrics, romanizeUrduLyrics
                                    )
                                }
                            }
                            newEntry
                        }.let {
                            listOf(LyricsEntry.HEAD_LYRICS_ENTRY) + it
                        }
                    } else {
                        val isUrduSong = LyricsUtils.isUrduSong(lyrics)
                        val isRussianLyrics = romanizeRussianLyrics && !romanizeCyrillicByLine && LyricsUtils.isRussian(lyrics)
                        val isUkrainianLyrics = romanizeUkrainianLyrics && !romanizeCyrillicByLine && LyricsUtils.isUkrainian(lyrics)
                        val isSerbianLyrics = romanizeSerbianLyrics && !romanizeCyrillicByLine && LyricsUtils.isSerbian(lyrics)
                        val isBulgarianLyrics = romanizeBulgarianLyrics && !romanizeCyrillicByLine && LyricsUtils.isBulgarian(lyrics)
                        val isBelarusianLyrics = romanizeBelarusianLyrics && !romanizeCyrillicByLine && LyricsUtils.isBelarusian(lyrics)
                        val isKyrgyzLyrics = romanizeKyrgyzLyrics && !romanizeCyrillicByLine && LyricsUtils.isKyrgyz(lyrics)
                        val isMacedonianLyrics = romanizeMacedonianLyrics && !romanizeCyrillicByLine && LyricsUtils.isMacedonian(lyrics)

                        lyrics.split("\n").mapIndexed { index, line ->
                            val cleanText = if (line.isInstrumentalPlaceholder()) "" else line
                            val newEntry = LyricsEntry(index * 100L, cleanText, emptyList())

                            if (romanizeJapaneseLyrics && LyricsUtils.isJapanese(line) && !LyricsUtils.isChinese(line)) {
                                coroutineScope.launch(Dispatchers.Default) { newEntry.romanizedTextFlow.value = LyricsUtils.romanizeJapanese(line) }
                            }
                            if (romanizeKoreanLyrics && LyricsUtils.isKorean(line)) {
                                coroutineScope.launch(Dispatchers.Default) { newEntry.romanizedTextFlow.value = LyricsUtils.romanizeKorean(line) }
                            }
                            if (romanizeRussianLyrics && (if (romanizeCyrillicByLine) LyricsUtils.isRussian(line) else isRussianLyrics)) {
                                coroutineScope.launch(Dispatchers.Default) { newEntry.romanizedTextFlow.value = LyricsUtils.romanizeCyrillic(line) }
                            }
                            else if (romanizeUkrainianLyrics && (if (romanizeCyrillicByLine) LyricsUtils.isUkrainian(line) else isUkrainianLyrics)) {
                                coroutineScope.launch(Dispatchers.Default) { newEntry.romanizedTextFlow.value = LyricsUtils.romanizeCyrillic(line) }
                            }
                            else if (romanizeSerbianLyrics && (if (romanizeCyrillicByLine) LyricsUtils.isSerbian(line) else isSerbianLyrics)) {
                                coroutineScope.launch(Dispatchers.Default) { newEntry.romanizedTextFlow.value = LyricsUtils.romanizeCyrillic(line) }
                            }
                            else if (romanizeBulgarianLyrics && (if (romanizeCyrillicByLine) LyricsUtils.isBulgarian(line) else isBulgarianLyrics)) {
                                coroutineScope.launch(Dispatchers.Default) { newEntry.romanizedTextFlow.value = LyricsUtils.romanizeCyrillic(line) }
                            }
                            else if (romanizeBelarusianLyrics && (if (romanizeCyrillicByLine) LyricsUtils.isBelarusian(line) else isBelarusianLyrics)) {
                                coroutineScope.launch(Dispatchers.Default) { newEntry.romanizedTextFlow.value = LyricsUtils.romanizeCyrillic(line) }
                            }
                            else if (romanizeKyrgyzLyrics && (if (romanizeCyrillicByLine) LyricsUtils.isKyrgyz(line) else isKyrgyzLyrics)) {
                                coroutineScope.launch(Dispatchers.Default) { newEntry.romanizedTextFlow.value = LyricsUtils.romanizeCyrillic(line) }
                            }
                            else if (romanizeMacedonianLyrics && (if (romanizeCyrillicByLine) LyricsUtils.isMacedonian(line) else isMacedonianLyrics)) {
                                coroutineScope.launch(Dispatchers.Default) { newEntry.romanizedTextFlow.value = LyricsUtils.romanizeCyrillic(line) }
                            }
                            else if (romanizeChineseLyrics && LyricsUtils.isChinese(line)) {
                                coroutineScope.launch(Dispatchers.Default) { newEntry.romanizedTextFlow.value = LyricsUtils.romanizeChinese(line) }
                            }
                            else if (romanizeHindiLyrics && LyricsUtils.isHindi(line)) {
                                coroutineScope.launch(Dispatchers.Default) { newEntry.romanizedTextFlow.value = LyricsUtils.romanizeHindi(line) }
                            }
                            else if (romanizePunjabiLyrics && LyricsUtils.isPunjabi(line)) {
                                coroutineScope.launch(Dispatchers.Default) { newEntry.romanizedTextFlow.value = LyricsUtils.romanizePunjabi(line) }
                            }
                            else if (LyricsUtils.hasArabicScript(line)) {
                                coroutineScope.launch(Dispatchers.Default) {
                                    newEntry.romanizedTextFlow.value = LyricsUtils.romanizeArabicScript(
                                        line, isUrduSong, romanizeArabicLyrics, romanizeUrduLyrics
                                    )
                                }
                            }
                            newEntry
                        }
                    }
                  } catch (e: Exception) {
                      com.gracie.music.utils.reportException(e)
                      emptyList()
                  }
        }
    }
    val lines = builtLines?.takeIf { it.first == lyrics }?.second

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        when {
            lyrics == null -> {
                ContainedLoadingIndicator()
            }

            lyrics == LYRICS_NOT_FOUND -> {
                Text(
                    text = stringResource(R.string.lyrics_not_found),
                    style = MaterialTheme.typography.bodyLarge,
                    color = adaptivePrimary.copy(alpha = 0.5f)
                )
            }

            lines == null -> Unit // armándose (una fracción de segundo)

            else -> {
                // Aplica la curva de audio nueva sin que se note: solo en pausa, al abrir la pantalla,
                // al empezar la canción o en un hueco sin letra. Si no hay momento, queda para la próxima vez.
                LaunchedEffect(audioEnvelope, lines) {
                    val env = audioEnvelope
                    if (env == null || env === appliedEnvelope) return@LaunchedEffect
                    while (isActive) {
                        val player = playerConnection.player
                        val pos = player.currentPosition + lyricsOffset
                        val justOpened = System.currentTimeMillis() - envelopeScreenOpenedAt < 1500L
                        val nextStart = lines.firstOrNull { it.time > pos }?.time
                        val inGap = LyricsUtils.findActiveLineIndices(lines, pos, lyricsByRealTiming).isEmpty() &&
                            (nextStart == null || nextStart - pos > 800L)
                        if (justOpened || !player.isPlaying || pos < 1500L || inGap) {
                            appliedEnvelope = env
                            return@LaunchedEffect
                        }
                        delay(250)
                    }
                }

                LyricsTranslationEffects(lines, currentLyrics, mediaMetadata?.id.orEmpty())

                val isLyricsProviderShown = currentLyrics?.provider != null && currentLyrics?.provider != "Unknown"

                // Unison pide que su crédito enlace a la página de la canción en su sitio
                val uriHandler = LocalUriHandler.current
                val isUnisonLyrics = currentLyrics?.provider == "Unison"
                val providerCreditLink = if (isUnisonLyrics) {
                    Modifier.clickable {
                        val id = mediaMetadata?.id.orEmpty()
                        val page = if (id.isBlank() || id.isLocalMediaId()) "" else "song/$id"
                        runCatching { uriHandler.openUri("https://unison.betterlyrics.org/$page") }
                    }
                } else {
                    Modifier
                }

                // If plain text (not synced), render selectable list
                if (lines.isNotEmpty() && lines.all { it.time == 0L }) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(
                                top = 32.dp,
                                bottom = if (isSelectionModeActive) 140.dp else 120.dp,
                                start = 24.dp,
                                end = 24.dp
                            )
                        ) {
                            if (isLyricsProviderShown) {
                                item {
                                    Text(
                                        text = stringResource(R.string.lyrics_from_provider, currentLyrics?.provider.toString()),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = adaptivePrimary.copy(alpha = 0.6f),
                                        fontWeight = FontWeight.Medium,
                                        textAlign = TextAlign.Center,
                                        textDecoration = if (isUnisonLyrics) TextDecoration.Underline else null,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(bottom = 12.dp)
                                            .then(providerCreditLink)
                                    )
                                }
                            }
                            items(lines.size) { index ->
                                val lineText = lines[index].text
                                if (lineText.isBlank() || lineText.isInstrumentalPlaceholder()) return@items
                                val isSelected = selectedIndices.contains(index)
                                val translated by lines[index].translatedTextFlow.collectAsState()
                                Text(
                                    text = listOfNotNull(lineText, translated?.takeIf { it.isNotBlank() }).joinToString("\n"),
                                    style = MaterialTheme.typography.headlineSmall,
                                    color = if (isSelected && isSelectionModeActive) MaterialTheme.colorScheme.primary else adaptivePrimary,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 4.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .combinedClickable(
                                            onClick = {
                                                if (isSelectionModeActive) {
                                                    toggleSelection(index)
                                                }
                                            },
                                            onLongClick = {
                                                startSelection(index)
                                            }
                                        )
                                        .background(
                                            if (isSelected && isSelectionModeActive)
                                                MaterialTheme.colorScheme.primary.copy(alpha = 0.2f)
                                            else Color.Transparent
                                        )
                                        .padding(horizontal = 16.dp, vertical = 8.dp),
                                    fontWeight = FontWeight.Bold,
                                    textAlign = TextAlign.Start
                                )
                            }
                        }

                        LyricsSelectionFloatingBox(
                            visible = isSelectionModeActive,
                            selectedCount = selectedIndices.size,
                            onCancel = exitSelection,
                            onShare = {
                                if (selectedIndices.isNotEmpty()) {
                                    showShareSheet = true
                                }
                            },
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .padding(bottom = 24.dp)
                                .zIndex(10f)
                        )
                    }

                    if (showShareSheet && mediaMetadata != null) {
                        val selectedLyricsText = selectedIndices.sorted()
                            .mapNotNull { lines.getOrNull(it)?.text }
                            .joinToString("\n")

                        LyricsShareBottomSheet(
                            mediaMetadata = mediaMetadata,
                            lyrics = selectedLyricsText,
                            onDismissRequest = {
                                showShareSheet = false
                            }
                        )
                    }
                    return
                }

                val initialPos = remember { Snapshot.withoutReadObservation { positionProvider() } }
                val initialActiveLine = remember(lines, initialPos, lyricsOffset) {
                    lineForPosition(lines, initialPos + lyricsOffset, lyricsByRealTiming)
                }
                var currentPlaybackPosition by remember { mutableLongStateOf(initialPos) }
                var currentLineIndex by remember { mutableIntStateOf(initialActiveLine) }
                // Cada línea lee la posición solo si la necesita (la que se está animando)
                val linePosition = remember<() -> Long> { { currentPlaybackPosition + lyricsOffset } }
                var activeLineIndices by remember {
                    mutableStateOf(if (lines.isNotEmpty()) LyricsUtils.findActiveLineIndices(lines, initialPos + lyricsOffset, lyricsByRealTiming) else emptySet())
                }
                LaunchedEffect(lines) {
                    snapshotFlow {
                        (activeLineIndices.filter { lines.getOrNull(it)?.isBackground == false }.maxOrNull() ?: -1) + 1
                    }.collect { onActiveLineChange(it) }
                }
                // After tapping a lyric line: time of the tap (0 = not waiting) and the
                // position we jumped to. Lines stay unlit until the sound really advances.
                var awaitingSeekSince by remember { mutableLongStateOf(0L) }
                var awaitingSeekTarget by remember { mutableLongStateOf(0L) }
                var deferredCurrentLineIndex by rememberSaveable { mutableIntStateOf(initialActiveLine) }
                var scrollTargetIndex by rememberSaveable { mutableIntStateOf(initialActiveLine) }
                var previousScrollActiveIndices by remember { mutableStateOf(emptySet<Int>()) }
                var lastMainMaxSeen by remember(lyrics, lines) { mutableIntStateOf(initialActiveLine) }
                var isSeeking by remember { mutableStateOf(false) }
                var isAutoScrollEnabled by rememberSaveable { mutableStateOf(scrollLyrics) }

                val mergedLyricsList = remember(lines) {
                    val result = mutableListOf<LyricsListItemV2>()
                    if (lines.isEmpty()) return@remember result

                    lines.forEachIndexed { i, entry ->
                        val isPlaceholder = entry.text.isBlank() || entry.text.isInstrumentalPlaceholder()
                        if (!isPlaceholder) {
                            result.add(LyricsListItemV2.Line(i, entry))
                        }
                        if (i < lines.size - 1) {
                            val nextStart = lines[i + 1].time
                            val currentEnd = if (!entry.words.isNullOrEmpty()) {
                                (entry.words.last().endTime * 1000).toLong()
                            } else if (isPlaceholder) {
                                entry.time
                            } else {
                                val estimatedDuration = (entry.text.length * 200L).coerceIn(2000L, 4500L)
                                if (nextStart - entry.time > estimatedDuration + 4000L) {
                                    entry.time + estimatedDuration
                                } else {
                                    null
                                }
                            }

                            if (currentEnd != null && currentEnd < nextStart) {
                                val gap = nextStart - currentEnd
                                if (gap > 4000L) {
                                    result.add(
                                        LyricsListItemV2.Indicator(
                                            afterLineIndex = i,
                                            gapMs = gap,
                                            gapStartMs = currentEnd,
                                            gapEndMs = nextStart
                                        )
                                    )
                                }
                            }
                        }
                    }
                    // Intro largo (p. ej. tras quitar créditos): círculo de espera desde el inicio
                    // de la canción hasta la primera letra real.
                    val firstItem = result.firstOrNull() as? LyricsListItemV2.Line
                    if (firstItem != null && firstItem.entry.time > 4000L) {
                        result.add(
                            0,
                            LyricsListItemV2.Indicator(
                                afterLineIndex = -1,
                                gapMs = firstItem.entry.time,
                                gapStartMs = 0L,
                                gapEndMs = firstItem.entry.time
                            )
                        )
                    }
                    result
                }

                val activeListIndex by remember(mergedLyricsList) {
                    derivedStateOf {
                        val activeIndicatorIndex = mergedLyricsList.indexOfFirst {
                            it is LyricsListItemV2.Indicator &&
                                currentPlaybackPosition >= it.gapStartMs &&
                                currentPlaybackPosition <= it.gapEndMs - 650L
                        }
                        if (activeIndicatorIndex != -1) {
                            activeIndicatorIndex
                        } else {
                            val exact = mergedLyricsList.indexOfFirst {
                                (it is LyricsListItemV2.Line && it.index == deferredCurrentLineIndex) ||
                                (it is LyricsListItemV2.Indicator && it.afterLineIndex == deferredCurrentLineIndex)
                            }
                            when {
                                exact != -1 -> exact
                                deferredCurrentLineIndex < 0 -> 0
                                // La línea actual no está en la lista (hueco sin círculo, línea
                                // filtrada): se muestra la siguiente que va a cantar, no el inicio.
                                else -> mergedLyricsList.indexOfFirst {
                                    it is LyricsListItemV2.Line && it.index >= deferredCurrentLineIndex
                                }.takeIf { it != -1 } ?: mergedLyricsList.lastIndex.coerceAtLeast(0)
                            }
                        }
                    }
                }

                var userManualOffset by remember { mutableFloatStateOf(0f) }
                var flingJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
                var isFingerOnLyrics by remember { mutableStateOf(false) }
                val velocityTracker = remember { VelocityTracker() }
                val decayAnimSpec = remember { exponentialDecay<Float>(frictionMultiplier = 1.8f) }
                val itemHeights = remember(lyrics, mergedLyricsList) { mutableStateMapOf<Int, Int>() }
                var isInitialLayout by remember(lyrics, mergedLyricsList) { mutableStateOf(true) }
                val contentAlpha by animateFloatAsState(
                    targetValue = if (isInitialLayout) 0f else 1f,
                    animationSpec = tween(durationMillis = 200, easing = FastOutSlowInEasing),
                    label = "lyricContentAlpha"
                )

                // Se repite al cambiar la lista (no solo su tamaño): si no, tras cambiar el interruptor de sílabas la letra queda transparente
                LaunchedEffect(showLyrics, lyrics, mergedLyricsList) {
                    if (showLyrics && mergedLyricsList.isNotEmpty()) {
                        isInitialLayout = true
                        snapshotFlow {
                            val h = itemHeights.toMap()
                            val windowStart = (activeListIndex - 8).coerceAtLeast(0)
                            val windowEnd = (activeListIndex + 12).coerceAtMost(mergedLyricsList.size - 1)
                            (windowStart..windowEnd).all { h.containsKey(it) }
                        }.first { it }
                        delay(16)
                        isInitialLayout = false
                    }
                }

                LaunchedEffect(activeListIndex) {
                    if (mergedLyricsList.isNotEmpty()) {
                        val h = itemHeights.toMap()
                        val windowStart = (activeListIndex - 3).coerceAtLeast(0)
                        val windowEnd = (activeListIndex + 3).coerceAtMost(mergedLyricsList.size - 1)
                        val needsMeasurement = (windowStart..windowEnd).any { !h.containsKey(it) }
                        if (needsMeasurement) {
                            isInitialLayout = true
                            snapshotFlow {
                                val hh = itemHeights.toMap()
                                (windowStart..windowEnd).all { hh.containsKey(it) }
                            }.first { it }
                            isInitialLayout = false
                        }
                    }
                }

                LaunchedEffect(lyrics, lines) {
                    isAutoScrollEnabled = scrollLyrics
                    val pos = positionProvider()
                    val active = lineForPosition(lines, pos + lyricsOffset, lyricsByRealTiming)
                    scrollTargetIndex = active
                    currentLineIndex = active
                    deferredCurrentLineIndex = active
                    previousScrollActiveIndices = emptySet()
                    lastMainMaxSeen = active
                    userManualOffset = 0f
                }

                LaunchedEffect(lyrics, lines, lyricsByRealTiming) {
                    if (lyrics.isNullOrEmpty() || !lyrics.startsWith("[")) {
                        currentLineIndex = -1
                        activeLineIndices = emptySet()
                        return@LaunchedEffect
                    }
                    var lastPlayerPos = playerConnection.player.currentPosition
                    var lastUpdateTime = System.currentTimeMillis()
                    var lastPlaybackPosition = lastPlayerPos
                    var lastOffset = lyricsOffset
                    val hasWordTimings = lines.any { !it.words.isNullOrEmpty() }

                    // Puerta de audio: tras un salto (barra soltada, anterior/siguiente, cambio de
                    // posición) la letra se queda en el punto elegido y NO avanza hasta que el audio
                    // suene de verdad. Así no corre sola mientras la canción carga.
                    val statePlayer = playerConnection.player
                    var gateActive = statePlayer.playWhenReady &&
                        statePlayer.playbackState != androidx.media3.common.Player.STATE_READY
                    var gateFromSlider = false
                    var gateTarget = lastPlayerPos
                    var gateRef = lastPlayerPos
                    var gateSince = lastUpdateTime
                    var prevSliderPos: Long? = null
                    var obsPos = lastPlayerPos
                    var obsTime = lastUpdateTime
                    var obsPlaying = statePlayer.isPlaying
                    var obsMediaId = statePlayer.currentMediaItem?.mediaId

                    while (isActive) {
                        withFrameNanos { _ -> }
                        val now = System.currentTimeMillis()

                        // After tapping a line the player already reports the new position while
                        // it is still loading, which lit lines (sometimes several) before any
                        // sound. Wait until the position moves forward by itself, i.e. the sound
                        // is really coming out. Paused = nothing to wait for. 4 s safety limit.
                        if (awaitingSeekSince != 0L) {
                            val p = playerConnection.player
                            val soundAdvancing = p.isPlaying &&
                                p.currentPosition - awaitingSeekTarget >= 150L
                            if (!p.playWhenReady || soundAdvancing || now - awaitingSeekSince > 4000L) {
                                awaitingSeekSince = 0L
                                lastPlayerPos = p.currentPosition
                                lastUpdateTime = now
                                obsPos = p.currentPosition
                                obsTime = now
                                obsPlaying = p.isPlaying
                                obsMediaId = p.currentMediaItem?.mediaId
                            } else {
                                activeLineIndices = emptySet()
                                continue
                            }
                        }

                        val sliderPos = sliderPositionProvider()
                        isSeeking = sliderPos != null

                        val gp = playerConnection.player
                        val gpPos = gp.currentPosition
                        val gpMediaId = gp.currentMediaItem?.mediaId
                        // Barra soltada: ir al punto elegido al instante y esperar el audio.
                        val previousSlider = prevSliderPos
                        if (previousSlider != null && sliderPos == null) {
                            gateActive = true
                            gateFromSlider = true
                            gateTarget = previousSlider
                            gateRef = gpPos
                            gateSince = now
                        }
                        prevSliderPos = sliderPos
                        // Otro salto (anterior/siguiente, notificación, etc.).
                        if (!gateActive && sliderPos == null) {
                            val expected = obsPos + (if (obsPlaying) now - obsTime else 0L)
                            if (gpMediaId != obsMediaId || kotlin.math.abs(gpPos - expected) > 1500L) {
                                gateActive = true
                                gateFromSlider = false
                                gateTarget = gpPos
                                gateRef = gpPos
                                gateSince = now
                            }
                        }
                        obsPos = gpPos
                        obsTime = now
                        obsPlaying = gp.isPlaying
                        obsMediaId = gpMediaId
                        if (gateActive) {
                            val ready = gp.playbackState == androidx.media3.common.Player.STATE_READY
                            if (!gp.isPlaying || !ready || gpPos < gateRef || gpPos - gateRef > 1200L) {
                                // Sigue cargando o hubo otro salto: volver a medir desde aquí.
                                gateRef = gpPos
                                if (!gateFromSlider) gateTarget = gpPos
                            }
                            val soundAdvancing = gp.isPlaying && ready && gpPos - gateRef >= 150L
                            val pausedAndSettled = !gp.playWhenReady &&
                                (!gateFromSlider || kotlin.math.abs(gpPos - gateTarget) < 600L || now - gateSince > 1000L)
                            if (soundAdvancing || pausedAndSettled || now - gateSince > 4000L) {
                                gateActive = false
                                lastPlayerPos = gpPos
                                lastUpdateTime = now
                            }
                        }

                        val position = if (isSeeking) {
                            sliderPos ?: positionProvider()
                        } else if (gateActive) {
                            gateTarget
                        } else {
                            val providerPos = positionProvider()
                            val playerPos = playerConnection.player.currentPosition
                            val isPlaying = playerConnection.player.isPlaying
                            if (kotlin.math.abs(providerPos - playerPos) > 1000L) {
                                lastPlayerPos = playerPos
                                lastUpdateTime = now
                                providerPos
                            } else {
                                if (playerPos != lastPlayerPos || !isPlaying) {
                                    lastPlayerPos = playerPos
                                    lastUpdateTime = now
                                }
                                val elapsed = now - lastUpdateTime
                                lastPlayerPos + (if (isPlaying) elapsed else 0L)
                            }
                        }

                        currentPlaybackPosition = position
                        val effectivePosition = position + lyricsOffset

                        val initialActiveIndices = LyricsUtils.findActiveLineIndices(lines, effectivePosition, lyricsByRealTiming)
                        val scrollActiveIndicesRaw = LyricsUtils.findActiveLineIndices(lines, effectivePosition + (if (hasWordTimings) 0L else 250L), lyricsByRealTiming)

                        // La voz de fondo solo mantiene activa a su línea principal si no hay ya una
                        // línea principal posterior sonando; si no, la letra se queda "pegada" arriba.
                        val scrollMainMax = scrollActiveIndicesRaw
                            .filter { lines.getOrNull(it)?.isBackground == false }
                            .maxOrNull() ?: -1
                        val scrollActiveIndices = scrollActiveIndicesRaw.toMutableSet()
                        for (i in scrollActiveIndicesRaw) {
                            if (lines.getOrNull(i)?.isBackground == true) {
                                for (j in i - 1 downTo 0) {
                                    if (lines.getOrNull(j)?.isBackground == false) {
                                        if (j > scrollMainMax) scrollActiveIndices.add(j)
                                        break
                                    }
                                }
                            }
                        }

                        val activeMainMax = initialActiveIndices
                            .filter { lines.getOrNull(it)?.isBackground == false }
                            .maxOrNull() ?: -1
                        val newActiveIndices = initialActiveIndices.toMutableSet()
                        for (i in initialActiveIndices) {
                            if (lines.getOrNull(i)?.isBackground == true) {
                                for (j in i - 1 downTo 0) {
                                    if (lines.getOrNull(j)?.isBackground == false) {
                                        if (j > activeMainMax) newActiveIndices.add(j)
                                        break
                                    }
                                }
                            }
                        }

                        val scrollMax = scrollActiveIndices
                            .filter { !it.let { lines[it].isBackground } }
                            .maxOrNull() ?: (scrollActiveIndices.maxOrNull() ?: -1)

                        // Detect seek backwards or slider scrub
                        // Cualquier salto (atrás o adelante, anterior/siguiente, volver de segundo plano).
                        // Cambiar el offset cuenta como salto: la lista también debe poder volver atrás.
                        val isBackwardSeek = kotlin.math.abs(position - lastPlaybackPosition) > 1500L ||
                            lyricsOffset != lastOffset
                        lastOffset = lyricsOffset
                        if (isSeeking || isBackwardSeek) {
                            lastMainMaxSeen = scrollMax
                            if (scrollMax != -1) {
                                scrollTargetIndex = scrollMax
                                deferredCurrentLineIndex = scrollMax
                            } else {
                                // Nada suena en ese punto (hueco sin cantar): se va a la línea más
                                // cercana, la anterior ya terminada o la siguiente por cantar.
                                val near = lineForPosition(lines, effectivePosition, lyricsByRealTiming)
                                val before = lines.indices.lastOrNull {
                                    !lines[it].isBackground && lines[it].time <= effectivePosition
                                } ?: -1
                                lastMainMaxSeen = before
                                scrollTargetIndex = near
                                deferredCurrentLineIndex = near
                                previousScrollActiveIndices = emptySet()
                            }
                        }
                        lastPlaybackPosition = position

                        val isCurrentTargetStillActive = scrollTargetIndex in scrollActiveIndices
                        val anyStillActive = scrollActiveIndices.isNotEmpty()

                        // Al abrir las letras en un hueco (nada sonando todavía) no hay ninguna línea
                        // activa y las letras se quedaban arriba. Aquí se baja a la línea que viene
                        // (o a la última si la canción ya terminó de cantarse).
                        if (scrollTargetIndex == -1 && !anyStillActive && !isSeeking && lines.isNotEmpty()) {
                            val passed = lines.indexOfLast { it.time <= effectivePosition }
                            val upcoming = (passed + 1 until lines.size).firstOrNull { i ->
                                val l = lines[i]
                                !l.isBackground && l.text.isNotBlank() && !l.text.isInstrumentalPlaceholder()
                            } ?: passed.takeIf { it >= 0 }
                            if (upcoming != null) {
                                lastMainMaxSeen = passed
                                scrollTargetIndex = upcoming
                                deferredCurrentLineIndex = upcoming
                            }
                        }

                        val shouldScroll = when {
                            isSeeking -> true
                            // Una línea nueva ya suena aunque la anterior siga activa por su voz de fondo: bajar igual.
                            scrollMax > scrollTargetIndex && anyStillActive -> true
                            !isCurrentTargetStillActive && anyStillActive && scrollMax > scrollTargetIndex -> true
                            !isCurrentTargetStillActive && !anyStillActive && previousScrollActiveIndices.isNotEmpty() -> true
                            scrollTargetIndex == -1 && anyStillActive -> true
                            previousScrollActiveIndices.isEmpty() && anyStillActive && scrollMax > scrollTargetIndex -> true
                            else -> false
                        }

                        if (shouldScroll) {
                            val targetToScroll = when {
                                isSeeking -> scrollMax
                                !isCurrentTargetStillActive && anyStillActive -> scrollMax
                                !isCurrentTargetStillActive && !anyStillActive -> {
                                    (lastMainMaxSeen + 1 until lines.size).firstOrNull {
                                        !it.let { lines[it].isBackground }
                                    } ?: scrollTargetIndex
                                }
                                else -> scrollMax
                            }
                            if (targetToScroll != -1 && (isSeeking || targetToScroll > scrollTargetIndex || isBackwardSeek)) {
                                scrollTargetIndex = targetToScroll
                                if (isSeeking) {
                                    deferredCurrentLineIndex = targetToScroll
                                }
                            }
                        }

                        if (scrollMax > lastMainMaxSeen && scrollMax != -1) {
                            lastMainMaxSeen = scrollMax
                        }

                        previousScrollActiveIndices = scrollActiveIndices
                        activeLineIndices = newActiveIndices
                        currentLineIndex = scrollMax
                    }
                }

                LaunchedEffect(scrollTargetIndex, isAutoScrollEnabled) {
                    if (scrollTargetIndex != -1 && isAutoScrollEnabled) {
                        deferredCurrentLineIndex = scrollTargetIndex
                    }
                }

                // When user is slider-seeking, force auto-scroll immediately.
                LaunchedEffect(isSeeking) {
                    if (isSeeking) {
                        isAutoScrollEnabled = true
                    }
                }

                val density = LocalDensity.current

                // The lyrics area resizes when the player controls show/hide, so the anchor is
                // measured against the whole player instead, keeping the active line at a fixed height.
                var zoneTopInPlayerPx by remember { mutableFloatStateOf(Float.NaN) }
                var playerHeightPx by remember { mutableFloatStateOf(Float.NaN) }
                // Al inicio de la canción (círculo de espera o primera línea) la letra se queda en la
                // posición alta, con o sin controles, para no dejar un hueco bajo el encabezado.
                // Si la lista empieza con el círculo de espera, "inicio" incluye también la primera letra:
                // así el ancla no cambia cuando termina el círculo y el label no baja.
                val leadingIndicatorFirstLineIdx = if (mergedLyricsList.firstOrNull() is LyricsListItemV2.Indicator) {
                    mergedLyricsList.indexOfFirst { it is LyricsListItemV2.Line }.coerceAtLeast(0)
                } else 0
                val isAtLyricsStart = activeListIndex <= leadingIndicatorFirstLineIdx
                val anchorRatio = if (controlsVisible || isAtLyricsStart) LYRICS_ANCHOR_RATIO_CONTROLS_VISIBLE else LYRICS_ANCHOR_RATIO

                BoxWithConstraints(
                    contentAlignment = Alignment.TopCenter,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(bottom = 12.dp)
                        .onGloballyPositioned { zone ->
                            val player = playerCoordinates?.takeIf { it.isAttached }
                                ?: return@onGloballyPositioned
                            val zoneTop = player.localPositionOf(zone, Offset.Zero).y
                            zoneTopInPlayerPx = zoneTop
                            playerHeightPx = player.size.height.toFloat()
                        }
                ) {
                    val maxHeightPx = constraints.maxHeight.toFloat()
                    val lineHeightPx = with(density) { LYRICS_ITEM_FALLBACK_HEIGHT_DP.toPx() }
                    // Con los controles visibles, la zona de letras queda entre el encabezado y la barra
                    // de progreso. La línea activa se centra verticalmente ahí usando su altura real
                    // (1, 2, 3, 4... renglones), para que el bloque quede en el medio y no arriba.
                    val activeItemHeightPx = itemHeights[activeListIndex]?.toFloat()
                        ?: if (mergedLyricsList.getOrNull(activeListIndex) is LyricsListItemV2.Indicator)
                            with(density) { 72.dp.toPx() } else lineHeightPx
                    val centeredAnchorY = (maxHeightPx - activeItemHeightPx) / 2f
                    val baseAnchorY = if (controlsVisible && !isAtLyricsStart) centeredAnchorY
                    else if (zoneTopInPlayerPx.isNaN() || playerHeightPx.isNaN()) maxHeightPx * anchorRatio
                    else playerHeightPx * anchorRatio - zoneTopInPlayerPx
                    val constraintLineHeightPx = with(density) { 120.dp.toPx() }

                    val positions = remember(itemHeights.toMap(), activeListIndex, mergedLyricsList) {
                        val map = mutableMapOf<Int, Float>()
                        if (activeListIndex == -1 || mergedLyricsList.isEmpty()) return@remember map

                        map[activeListIndex] = 0f
                        var currentY = 0f
                        val indicatorHeightPx = with(density) { 72.dp.toPx() }
                        for (i in activeListIndex - 1 downTo 0) {
                            val item = mergedLyricsList[i]
                            val height = itemHeights[i]?.toFloat() ?: (if (item is LyricsListItemV2.Indicator) indicatorHeightPx else lineHeightPx)
                            val noGap = (item as? LyricsListItemV2.Line)?.entry?.isBackground == true || item is LyricsListItemV2.Indicator
                            currentY -= (height + if (noGap) 0f else with(density) { LYRICS_ITEM_GAP_DP.toPx() })
                            map[i] = currentY
                        }
                        currentY = 0f
                        for (i in activeListIndex until mergedLyricsList.size - 1) {
                            val currentItem = mergedLyricsList[i]
                            val nextItem = mergedLyricsList[i + 1]
                            val height = itemHeights[i]?.toFloat() ?: (if (currentItem is LyricsListItemV2.Indicator) indicatorHeightPx else lineHeightPx)
                            val nextNoGap = (nextItem as? LyricsListItemV2.Line)?.entry?.isBackground == true || nextItem is LyricsListItemV2.Indicator
                            currentY += (height + if (nextNoGap) 0f else with(density) { LYRICS_ITEM_GAP_DP.toPx() })
                            map[i + 1] = currentY
                        }
                        map
                    }

                    // Derive scroll bounds directly from the already-computed positions map.
                    // Each item's screen Y = anchorY + positions[listIndex] + userManualOffset.
                    //
                    // maxOffset (drag DOWN → first item visible near top):
                    //   anchorY + positions[0] + maxOffset = topPad  →  maxOffset = topPad - anchorY - positions[0]
                    //   positions[0] is negative, so maxOffset is positive.
                    //
                    // minOffset (drag UP → last item visible near bottom):
                    //   anchorY + positions[last] + minOffset = maxH - botPad  →  minOffset = maxH - botPad - anchorY - positions[last]
                    //   positions[last] is large positive, so minOffset is negative.
                    val topPad = with(density) { 56.dp.toPx() }
                    val botPad = with(density) { 100.dp.toPx() }
                    val firstPos = if (mergedLyricsList.isEmpty()) 0f
                        else positions.getOrDefault(0, (0 - activeListIndex) * lineHeightPx)
                    val lastPos = if (mergedLyricsList.isEmpty()) 0f
                        else positions.getOrDefault(
                            mergedLyricsList.size - 1,
                            (mergedLyricsList.size - 1 - activeListIndex) * lineHeightPx
                        )

                    // El primer renglón empieza en la zona centrada (el ancla normal), igual que el resto
                    // de la canción. "Lyrics from…" va justo encima del primer renglón y se mueve con las letras.
                    val anchorY = baseAnchorY

                    // Al deslizar, las líneas quedan quietas donde estaban aunque la canción avance:
                    // los límites se calculan contra esa posición quieta, no contra la línea que suena.
                    var browseListIndex by remember(mergedLyricsList) { mutableIntStateOf(activeListIndex) }
                    var browseAnchorY by remember(mergedLyricsList) { mutableFloatStateOf(anchorY) }
                    val followsPlayback = isAutoScrollEnabled || isInitialLayout
                    SideEffect {
                        if (followsPlayback) {
                            browseListIndex = activeListIndex
                            browseAnchorY = anchorY
                        }
                    }
                    val refShift = if (followsPlayback) 0f else positions[browseListIndex] ?: 0f
                    val refAnchorY = if (followsPlayback) anchorY else browseAnchorY

                    val scrollClampMax = (topPad - refAnchorY - (firstPos - refShift)).coerceAtLeast(0f)
                    val scrollClampMin = (maxHeightPx - botPad - refAnchorY - (lastPos - refShift)).coerceAtMost(0f)
                    // El gesto (pointerInput(Unit)) se crea una sola vez: sin esto se quedaba con los
                    // límites del primer cálculo (0 al abrir) y no dejaba subir a las líneas anteriores.
                    val clampMinNow by rememberUpdatedState(scrollClampMin)
                    val clampMaxNow by rememberUpdatedState(scrollClampMax)


                    LaunchedEffect(scrollClampMin, scrollClampMax) {
                        if (userManualOffset < scrollClampMin || userManualOffset > scrollClampMax) {
                            userManualOffset = userManualOffset.coerceIn(scrollClampMin, scrollClampMax)
                        }
                    }

                    LaunchedEffect(isAutoScrollEnabled, mergedLyricsList.size) {
                        if (isAutoScrollEnabled) {
                            val start = userManualOffset
                            if (kotlin.math.abs(start) < 1f) {
                                userManualOffset = 0f
                                return@LaunchedEffect
                            }
                            // Direct assignment so there's no drift from concurrent fling/drag state
                            val durationMs = (kotlin.math.abs(start) / 3f).toInt().coerceIn(300, 700)
                            val anim = Animatable(start)
                            anim.animateTo(
                                targetValue = 0f,
                                animationSpec = tween(durationMs, easing = FastOutSlowInEasing)
                            ) {
                                userManualOffset = value
                            }
                            userManualOffset = 0f
                        }
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .fadingEdge(
                                top = LYRICS_FADE_TOP_DP,
                                bottom = LYRICS_FADE_BOTTOM_DP,
                                blendMode = if (isPlusLighter) androidx.compose.ui.graphics.BlendMode.Plus
                                else androidx.compose.ui.graphics.BlendMode.SrcOver,
                            )
                            .lyricsProgressiveBlur(
                                topEndFraction = 0.22f,
                                bottomStartFraction = 0.78f,
                                maxRadius = 8.dp,
                                enabled = lyricsProgressiveBlur && isAutoScrollEnabled && !isSelectionModeActive,
                            )
                            .clipToBounds()
                            .pointerInput(Unit) {
                                coroutineScope {
                                    awaitEachGesture {
                                        val down = awaitFirstDown(requireUnconsumed = false)
                                        isFingerOnLyrics = true
                                        flingJob?.cancel()
                                        velocityTracker.resetTracking()
                                        velocityTracker.addPosition(down.uptimeMillis, down.position)

                                        var dragConsumed = false
                                        val applyDrag: (androidx.compose.ui.input.pointer.PointerInputChange, Float) -> Unit = { change, dragAmount ->
                                            velocityTracker.addPosition(change.uptimeMillis, change.position)

                                            val newOffset = userManualOffset + dragAmount
                                            if (newOffset in clampMinNow..clampMaxNow) {
                                                userManualOffset = newOffset
                                                dragConsumed = true
                                                change.consume()
                                            } else {
                                                val overscroll = if (newOffset < clampMinNow) newOffset - clampMinNow else newOffset - clampMaxNow
                                                val friction = 0.35f / (1f + kotlin.math.abs(overscroll) / 300f)
                                                userManualOffset = (userManualOffset + dragAmount * friction).coerceIn(
                                                    clampMinNow - 150f,
                                                    clampMaxNow + 150f
                                                )
                                                change.consume()
                                            }
                                            isAutoScrollEnabled = false
                                        }

                                        // Solo cuenta como deslizar si el dedo supera el umbral de toque;
                                        // así un toque corto llega a la línea de letra y hace seek.
                                        val slopChange = awaitVerticalTouchSlopOrCancellation(down.id) { change, overSlop ->
                                            applyDrag(change, overSlop)
                                        }
                                        if (slopChange != null) {
                                            verticalDrag(slopChange.id) { change ->
                                                applyDrag(change, change.positionChange().y)
                                            }
                                        }

                                        isFingerOnLyrics = false
                                        if (isAutoScrollEnabled) return@awaitEachGesture

                                        val velocity = velocityTracker.calculateVelocity().y
                                        if (kotlin.math.abs(velocity) > 100f) {
                                            flingJob = launch {
                                                val animState = AnimationState(
                                                    initialValue = userManualOffset,
                                                    initialVelocity = velocity
                                                )
                                                animState.animateDecay(decayAnimSpec) {
                                                    if (!isAutoScrollEnabled && value in clampMinNow..clampMaxNow) {
                                                        userManualOffset = value
                                                    } else if (!isAutoScrollEnabled) {
                                                        val target = value.coerceIn(clampMinNow, clampMaxNow)
                                                        cancelAnimation()
                                                        launch {
                                                            Animatable(userManualOffset).animateTo(
                                                                targetValue = target,
                                                                animationSpec = androidx.compose.animation.core.spring(
                                                                    dampingRatio = androidx.compose.animation.core.Spring.DampingRatioLowBouncy,
                                                                    stiffness = androidx.compose.animation.core.Spring.StiffnessMedium
                                                                )
                                                            ) {
                                                                if (!isAutoScrollEnabled) userManualOffset = value
                                                            }
                                                        }
                                                    } else {
                                                        cancelAnimation()
                                                    }
                                                }
                                            }
                                        } else {
                                            if (userManualOffset < clampMinNow || userManualOffset > clampMaxNow) {
                                                val target = userManualOffset.coerceIn(clampMinNow, clampMaxNow)
                                                flingJob = launch {
                                                    androidx.compose.animation.core.Animatable(userManualOffset).animateTo(
                                                        targetValue = target,
                                                        animationSpec = tween(300, easing = FastOutSlowInEasing)
                                                    ) {
                                                        userManualOffset = value
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                    ) {
                        if (isLyricsProviderShown) {
                            // Con círculo de espera al inicio, el encabezado queda fijo: la primera letra
                            // ocupa el lugar del círculo, igual que si la letra hubiera empezado desde el inicio.
                            // Mientras dura el círculo el encabezado queda fijo encima de él; después
                            // se pega a la primera letra (igual que si no hubiera círculo).
                            val firstLineListIndex = mergedLyricsList.indexOfFirst { it is LyricsListItemV2.Line }.coerceAtLeast(0)
                            val headerItemPos = if (mergedLyricsList.firstOrNull() is LyricsListItemV2.Indicator &&
                                (if (followsPlayback) activeListIndex else browseListIndex) < firstLineListIndex
                            ) 0f else (positions[firstLineListIndex] ?: ((firstLineListIndex - activeListIndex) * lineHeightPx)) - refShift
                            val targetProviderBase = refAnchorY + headerItemPos - with(density) { 32.dp.toPx() }
                            val animatedProviderBase by animateFloatAsState(
                                targetValue = targetProviderBase,
                                animationSpec = if (isInitialLayout || !isAutoScrollEnabled || isSeeking) snap()
                                else {
                                    tween(750, 0, LyricsGlideEasing)
                                },
                                label = "lyricsProviderOffset"
                            )
                            Text(
                                text = stringResource(R.string.lyrics_from_provider, currentLyrics?.provider.toString()),
                                fontSize = 12.sp,
                                color = adaptivePrimary.copy(alpha = 0.6f * contentAlpha),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .offset { IntOffset(0, (animatedProviderBase + userManualOffset).roundToInt()) }
                                    .padding(horizontal = 24.dp, vertical = 4.dp)
                                    .then(providerCreditLink),
                                textAlign = TextAlign.Center,
                                textDecoration = if (isUnisonLyrics) TextDecoration.Underline else null
                            )
                        }

                        mergedLyricsList.forEachIndexed { listIndex, listItem ->
                            key(listItem) {
                                val distance = kotlin.math.abs(listIndex - activeListIndex)
                                val targetOffset = anchorY + (positions[listIndex] ?: ((listIndex - activeListIndex) * lineHeightPx))

                                val frozenOffset = remember { androidx.compose.runtime.mutableFloatStateOf(targetOffset) }
                                LaunchedEffect(isAutoScrollEnabled, targetOffset, isInitialLayout) {
                                    if (isAutoScrollEnabled || isInitialLayout) {
                                        frozenOffset.floatValue = targetOffset
                                    }
                                }

                                val animatedOffset by animateFloatAsState(
                                    targetValue = if (isAutoScrollEnabled) targetOffset else frozenOffset.floatValue,
                                    animationSpec = if (isInitialLayout || !isAutoScrollEnabled || isSeeking) snap()
                                    else {
                                        tween(
                                            750,
                                            // Solo las líneas de abajo se escalonan; las de arriba salen a la vez
                                            // que la activa para que no se les superponga.
                                            if (listIndex > activeListIndex) (distance * LYRICS_STAGGER_DELAY_PER_DISTANCE).coerceAtMost(LYRICS_STAGGER_DELAY_MAX_MS) else 0,
                                            LyricsGlideEasing
                                        )
                                    },
                                    label = "lyricStaggeredOffset_$listIndex"
                                )

                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .graphicsLayer {
                                            alpha = contentAlpha
                                        }
                                        .layout { measurable, constraints ->
                                            val placeable = measurable.measure(constraints.copy(maxHeight = Constraints.Infinity))
                                            // Solo se anota si cambió, para no volver a dibujar todo sin motivo
                                            if (Snapshot.withoutReadObservation { itemHeights[listIndex] } != placeable.height) {
                                                itemHeights[listIndex] = placeable.height
                                            }
                                            layout(placeable.width, 0) {
                                                placeable.place(0, 0)
                                            }
                                        }
                                        .offset { IntOffset(0, (animatedOffset + userManualOffset).roundToInt()) }
                                ) {
                                    when (listItem) {
                                        is LyricsListItemV2.Line -> {
                                            val index = listItem.index
                                            val line = listItem.entry
                                            val isSelected = selectedIndices.contains(index)
                                            val pairedMainLineIndex = if (line.isBackground) {
                                                (index - 1 downTo 0).firstOrNull { lines.getOrNull(it)?.isBackground == false } ?: -1
                                            } else -1
                                            val isInGapWithMain by remember(lines, index) {
                                                derivedStateOf {
                                                    line.isBackground && pairedMainLineIndex != -1 &&
                                                        linePosition() in lines[pairedMainLineIndex].time..line.time
                                                }
                                            }
                                            val bgVisibleNow = !line.isBackground || (
                                                activeLineIndices.contains(pairedMainLineIndex) ||
                                                activeLineIndices.contains(index) ||
                                                isInGapWithMain
                                            )
                                            // La línea secundaria se queda un momento antes de desaparecer.
                                            val bgVisible = rememberLingerVisible(bgVisibleNow, LYRICS_BG_LINGER_MS)

                                            MetroLyricsLine(
                                                entry = line,
                                                nextEntryTime = lines.getOrNull(index + 1)?.time,
                                                playbackPosition = linePosition,
                                                lyricsOffset = lyricsOffset,
                                                isSynced = true,
                                                // La voz de fondo se ilumina cuando suena ella o su línea principal (como en Metrolist).
                                                isActive = activeLineIndices.contains(index) ||
                                                    (line.isBackground && activeLineIndices.contains(pairedMainLineIndex)),
                                                distanceFromCurrent = kotlin.math.abs(index - deferredCurrentLineIndex),
                                                lyricsTextPosition = LyricsPosition.LEFT,
                                                textColor = adaptivePrimary,
                                                showRomanized = showRomanized,
                                                isAutoScrollActive = isAutoScrollEnabled,
                                                isSelectionModeActive = isSelectionModeActive,
                                                isSelected = isSelected,
                                                expressiveAccent = adaptivePrimary,
                                                bgVisible = bgVisible,
                                                bgInstantCollapse = false,
                                                isPlusLighter = isPlusLighter,
                                                onClick = {
                                                    if (isSelectionModeActive) {
                                                        toggleSelection(index)
                                                    } else if (!isGuest && lyricsClickToSeek) {
                                                        val seekTarget = (line.time - lyricsOffset).coerceAtLeast(0)
                                                        playerConnection.seekTo(seekTarget)
                                                        awaitingSeekTarget = seekTarget
                                                        awaitingSeekSince = System.currentTimeMillis()
                                                        scrollTargetIndex = index
                                                        if (scrollLyrics) isAutoScrollEnabled = true
                                                    }
                                                },
                                                onLongClick = {
                                                    startSelection(index)
                                                }
                                            )
                                        }

                                        is LyricsListItemV2.Indicator -> {
                                            val isInIndicatorGap by remember(listItem) {
                                                derivedStateOf {
                                                    currentPlaybackPosition in listItem.gapStartMs..(listItem.gapEndMs - 650L)
                                                }
                                            }
                                            val indicatorVisible = isAutoScrollEnabled && isInIndicatorGap
                                            IntervalIndicator(
                                                gapStartMs = listItem.gapStartMs,
                                                gapEndMs = listItem.gapEndMs - 650L,
                                                currentPositionMs = { currentPlaybackPosition },
                                                visible = indicatorVisible,
                                                color = adaptivePrimary,
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(horizontal = 24.dp)
                                                    .wrapContentWidth(Alignment.CenterHorizontally)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                    val resumeAutoScroll: () -> Unit = {
                        // Se corta la inercia para que no pelee con la vuelta a la línea actual
                        flingJob?.cancel()
                        flingJob = null
                        if (currentLineIndex != -1) {
                            scrollTargetIndex = currentLineIndex
                            deferredCurrentLineIndex = currentLineIndex
                            lastMainMaxSeen = currentLineIndex
                        }
                        isAutoScrollEnabled = true
                    }
                    val latestResume by rememberUpdatedState(resumeAutoScroll)

                    // Tras 5 s sin tocar ni deslizar, la letra vuelve sola a la línea que suena
                    LaunchedEffect(isAutoScrollEnabled, isFingerOnLyrics, isSelectionModeActive) {
                        if (scrollLyrics && !isAutoScrollEnabled && !isFingerOnLyrics && !isSelectionModeActive) {
                            // Cada movimiento (también la inercia) reinicia la cuenta
                            snapshotFlow { userManualOffset }.collectLatest {
                                delay(5000L)
                                latestResume()
                            }
                        }
                    }

                    Box(
                        modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 16.dp)
                    ) {
                        AnimatedVisibility(
                            visible = !isAutoScrollEnabled && !isSelectionModeActive,
                            enter = slideInVertically(tween(300, easing = FastOutSlowInEasing)) { it } + fadeIn(tween(300)),
                            exit = slideOutVertically(tween(250, easing = FastOutSlowInEasing)) { it } + fadeOut(tween(250))
                        ) {
                            FilledTonalButton(onClick = resumeAutoScroll) {
                                Icon(
                                    painter = painterResource(id = R.drawable.sync),
                                    contentDescription = stringResource(R.string.auto_scroll),
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(text = stringResource(R.string.auto_scroll))
                            }
                        }
                    }

                    LyricsSelectionFloatingBox(
                        visible = isSelectionModeActive,
                        selectedCount = selectedIndices.size,
                        onCancel = exitSelection,
                        onShare = {
                            if (selectedIndices.isNotEmpty()) {
                                showShareSheet = true
                            }
                        },
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = 24.dp)
                            .zIndex(10f)
                    )
                }
            }
        }

    if (showShareSheet && mediaMetadata != null) {
        val rawLyrics = currentLyrics?.lyrics
        val shareLines = lines.orEmpty()
        val selectedLyricsText = selectedIndices.sorted()
            .mapNotNull { shareLines.getOrNull(it)?.text }
            .joinToString("\n")

        LyricsShareBottomSheet(
            mediaMetadata = mediaMetadata,
            lyrics = selectedLyricsText,
            onDismissRequest = {
                showShareSheet = false
                exitSelection()
            }
        )
    }
}

@Composable
private fun LyricsSelectionFloatingBox(
    visible: Boolean,
    selectedCount: Int,
    onCancel: () -> Unit,
    onShare: () -> Unit,
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(
        visible = visible,
        enter = slideInVertically(tween(350, easing = FastOutSlowInEasing)) { it } + fadeIn(tween(350)),
        exit = slideOutVertically(tween(250, easing = FastOutSlowInEasing)) { it } + fadeOut(tween(250)),
        modifier = modifier
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.95f),
            tonalElevation = 8.dp,
            shadowElevation = 10.dp,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)),
            modifier = Modifier.wrapContentSize()
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                TextButton(
                    onClick = onCancel,
                    shape = RoundedCornerShape(16.dp),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
                ) {
                    Icon(
                        painter = painterResource(id = R.drawable.close),
                        contentDescription = stringResource(R.string.cancel),
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.cancel),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                Box(
                    modifier = Modifier
                        .width(1.dp)
                        .height(24.dp)
                        .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                )

                Button(
                    onClick = onShare,
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)
                ) {
                    Icon(
                        painter = painterResource(id = R.drawable.share),
                        contentDescription = stringResource(R.string.share),
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "${stringResource(R.string.share)} ($selectedCount)",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LyricsShareBottomSheet(
    mediaMetadata: MediaMetadata,
    lyrics: String,
    onDismissRequest: () -> Unit
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    var isGeneratingImage by remember { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        tonalElevation = 6.dp,
        dragHandle = {
            BottomSheetDefaults.DragHandle()
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(bottom = 32.dp, start = 20.dp, end = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = stringResource(R.string.share_lyrics),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(bottom = 16.dp)
            )

            // Blur Card Preview (Dynamic Height: expands as more lyrics lines are selected)
            LyricsImageCard(
                lyricText = lyrics,
                mediaMetadata = mediaMetadata,
                backgroundStyle = LyricsBackgroundStyle.BLUR,
                backgroundColor = Color.Transparent,
                textAlign = TextAlign.Start,
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(24.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Save button
                FilledTonalButton(
                    onClick = {
                        if (isGeneratingImage) return@FilledTonalButton
                        isGeneratingImage = true
                        coroutineScope.launch(Dispatchers.IO) {
                            try {
                                val image = ComposeToImage.createLyricsImage(
                                    context = context,
                                    mediaMetadata = mediaMetadata,
                                    lyrics = lyrics,
                                    backgroundStyle = LyricsBackgroundStyle.BLUR,
                                    backgroundColor = android.graphics.Color.TRANSPARENT,
                                    textColor = android.graphics.Color.WHITE,
                                    secondaryTextColor = android.graphics.Color.WHITE,
                                    lyricsAlignment = Layout.Alignment.ALIGN_NORMAL
                                )
                                val timestamp = System.currentTimeMillis()
                                val filename = "lyrics_$timestamp"
                                ComposeToImage.saveBitmapAsFile(context, image, filename)
                                withContext(Dispatchers.Main) {
                                    Toast.makeText(
                                        context,
                                        context.getString(R.string.lyrics_image_saved),
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                            } catch (e: Exception) {
                                withContext(Dispatchers.Main) {
                                    Toast.makeText(
                                        context,
                                        context.getString(R.string.failed_to_create_image, e.message),
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                            } finally {
                                isGeneratingImage = false
                            }
                        }
                    },
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(52.dp),
                    enabled = !isGeneratingImage
                ) {
                    if (isGeneratingImage) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(22.dp),
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            strokeWidth = 2.5.dp
                        )
                    } else {
                        Icon(
                            painter = painterResource(id = R.drawable.download),
                            contentDescription = stringResource(R.string.save),
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.save),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                // Share button
                Button(
                    onClick = {
                        if (isGeneratingImage) return@Button
                        isGeneratingImage = true
                        coroutineScope.launch(Dispatchers.IO) {
                            try {
                                val image = ComposeToImage.createLyricsImage(
                                    context = context,
                                    mediaMetadata = mediaMetadata,
                                    lyrics = lyrics,
                                    backgroundStyle = LyricsBackgroundStyle.BLUR,
                                    backgroundColor = android.graphics.Color.TRANSPARENT,
                                    textColor = android.graphics.Color.WHITE,
                                    secondaryTextColor = android.graphics.Color.WHITE,
                                    lyricsAlignment = Layout.Alignment.ALIGN_NORMAL
                                )
                                val timestamp = System.currentTimeMillis()
                                val filename = "lyrics_$timestamp"
                                val uri = ComposeToImage.saveBitmapToCache(context, image, filename)
                                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                    type = "image/png"
                                    putExtra(Intent.EXTRA_STREAM, uri)
                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                }
                                context.startActivity(
                                    Intent.createChooser(
                                        shareIntent,
                                        context.getString(R.string.share_lyrics)
                                    )
                                )
                            } catch (e: Exception) {
                                withContext(Dispatchers.Main) {
                                    Toast.makeText(
                                        context,
                                        context.getString(R.string.failed_to_create_image, e.message),
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                            } finally {
                                isGeneratingImage = false
                            }
                        }
                    },
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(52.dp),
                    enabled = !isGeneratingImage
                ) {
                    if (isGeneratingImage) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(22.dp),
                            color = MaterialTheme.colorScheme.onPrimary,
                            strokeWidth = 2.5.dp
                        )
                    } else {
                        Icon(
                            painter = painterResource(id = R.drawable.share),
                            contentDescription = stringResource(R.string.share),
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.share),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}
