package com.gracie.music.ui.component

import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.gracie.music.LocalDatabase
import com.gracie.music.R
import com.gracie.music.constants.AiProviderKey
import com.gracie.music.constants.AutoTranslateLyricsKey
import com.gracie.music.constants.DeeplApiKey
import com.gracie.music.constants.DeeplFormalityKey
import com.gracie.music.constants.OpenRouterApiKey
import com.gracie.music.constants.OpenRouterBaseUrlKey
import com.gracie.music.constants.OpenRouterModelKey
import com.gracie.music.constants.TranslateLanguageKey
import com.gracie.music.constants.TranslateLyricsKey
import com.gracie.music.constants.TranslateModeKey
import com.gracie.music.db.entities.LyricsEntity
import com.gracie.music.lyrics.LyricsEntry
import com.gracie.music.lyrics.LyricsTranslationHelper
import com.gracie.music.utils.rememberPreference

/** Carga, pide y borra la traducción de las líneas que se están mostrando. */
@Composable
fun LyricsTranslationEffects(lines: List<LyricsEntry>, lyricsEntity: LyricsEntity?, songId: String) {
    val context = LocalContext.current
    val database = LocalDatabase.current
    val scope = rememberCoroutineScope()

    val enabled by rememberPreference(TranslateLyricsKey, false)
    val auto by rememberPreference(AutoTranslateLyricsKey, false)
    val provider by rememberPreference(AiProviderKey, "OpenRouter")
    val apiKey by rememberPreference(OpenRouterApiKey, "")
    val baseUrl by rememberPreference(OpenRouterBaseUrlKey, "https://openrouter.ai/api/v1/chat/completions")
    val model by rememberPreference(OpenRouterModelKey, "qwen/qwen3.7-flash")
    val language by rememberPreference(TranslateLanguageKey, "en")
    val mode by rememberPreference(TranslateModeKey, "Literal")
    val deeplApiKey by rememberPreference(DeeplApiKey, "")
    val deeplFormality by rememberPreference(DeeplFormalityKey, "default")
    var lastAutoSongId by remember { mutableStateOf<String?>(null) }

    // Las letras guardadas pueden ser todavía las de la canción anterior.
    val entity = lyricsEntity?.takeIf { it.id == songId }
    val hasKey = (if (provider == "DeepL") deeplApiKey else apiKey).isNotBlank()

    val translate by rememberUpdatedState<() -> Unit> {
        LyricsTranslationHelper.translateLyrics(
            lyrics = lines,
            targetLanguage = language,
            apiKey = apiKey,
            baseUrl = baseUrl,
            model = model,
            mode = mode,
            scope = scope,
            context = context,
            provider = provider,
            deeplApiKey = deeplApiKey,
            deeplFormality = deeplFormality,
            useStreaming = true,
            songId = songId,
            database = database,
        )
    }
    val canTranslate by rememberUpdatedState(enabled && lines.isNotEmpty() && entity != null)
    val keyReady by rememberUpdatedState(hasKey)

    DisposableEffect(songId) {
        LyricsTranslationHelper.setCompositionActive(true)
        onDispose {
            LyricsTranslationHelper.cancelTranslation()
        }
    }

    LaunchedEffect(lines, entity, language, mode, enabled, auto, hasKey) {
        if (!enabled) {
            LyricsTranslationHelper.triggerClearTranslations()
            lines.forEach { it.translatedTextFlow.value = null }
        } else if (lines.isNotEmpty() && entity != null) {
            LyricsTranslationHelper.setCompositionActive(true)
            LyricsTranslationHelper.loadTranslationsFromDatabase(lines, entity, language, mode)
            if (auto && hasKey && !LyricsTranslationHelper.hasActiveTranslations.value && lastAutoSongId != songId) {
                lastAutoSongId = songId
                translate()
            }
        }
    }

    LaunchedEffect(lines) {
        LyricsTranslationHelper.manualTrigger.collect {
            if (!canTranslate) return@collect
            if (keyReady) {
                LyricsTranslationHelper.setCompositionActive(true)
                translate()
            } else {
                Toast.makeText(context, R.string.ai_api_key_required, Toast.LENGTH_SHORT).show()
            }
        }
    }

    LaunchedEffect(lines) {
        LyricsTranslationHelper.clearTranslationsTrigger.collect {
            lines.forEach { it.translatedTextFlow.value = null }
        }
    }

    val status by LyricsTranslationHelper.status.collectAsState()
    LaunchedEffect(status) {
        val error = status as? LyricsTranslationHelper.TranslationStatus.Error ?: return@LaunchedEffect
        Toast.makeText(context, error.message, Toast.LENGTH_LONG).show()
        LyricsTranslationHelper.resetStatus()
    }
}
