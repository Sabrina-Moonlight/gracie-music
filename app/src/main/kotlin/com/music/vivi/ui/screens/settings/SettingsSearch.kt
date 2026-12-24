package com.music.vivi.ui.screens.settings

import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.size
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.music.vivi.R
import com.music.vivi.ui.component.ExpressiveSettingGroup
import com.music.vivi.ui.component.Material3SettingsItem
import java.text.Normalizer

private data class SettingEntry(
    @StringRes val title: Int,
    @StringRes val section: Int?,
    val route: String,
    @DrawableRes val icon: Int,
)

/** Opciones que se pueden buscar. Al añadir una opción nueva en Ajustes, añadirla también aquí. */
private val settingEntries = listOf(
    SettingEntry(R.string.apple_music_fit_image, R.string.appearance, "settings/appearance", R.drawable.palette),
    SettingEntry(R.string.hide_volume_slider, R.string.appearance, "settings/appearance", R.drawable.palette),
    SettingEntry(R.string.animated_covers, R.string.appearance, "settings/appearance", R.drawable.palette),
    SettingEntry(R.string.album_animated_covers, R.string.appearance, "settings/appearance", R.drawable.palette),
    SettingEntry(R.string.animated_cover_source, R.string.appearance, "settings/appearance", R.drawable.palette),
    SettingEntry(R.string.video_wifi_only, R.string.appearance, "settings/appearance", R.drawable.palette),
    SettingEntry(R.string.animated_cover_cache, R.string.storage, "settings/storage", R.drawable.cached),
    SettingEntry(R.string.spotify_canvas, R.string.appearance, "settings/appearance", R.drawable.palette),
    SettingEntry(R.string.music_video_cache, R.string.storage, "settings/storage", R.drawable.cached),
    SettingEntry(R.string.canvas_cache, R.string.storage, "settings/storage", R.drawable.cached),
    SettingEntry(R.string.hide_player_status_bar, R.string.appearance, "settings/appearance", R.drawable.palette),
    SettingEntry(R.string.account, null, "settings/account", R.drawable.google),
    SettingEntry(R.string.more_content, R.string.account, "settings/account", R.drawable.google),
    SettingEntry(R.string.yt_sync, R.string.account, "settings/account", R.drawable.google),
    SettingEntry(R.string.action_logout, R.string.account, "settings/account", R.drawable.google),
    SettingEntry(R.string.advanced_login, R.string.account, "settings/account", R.drawable.google),
    SettingEntry(R.string.logout_dialog_title, R.string.account, "settings/account", R.drawable.google),
    SettingEntry(R.string.appearance, null, "settings/appearance", R.drawable.palette),
    SettingEntry(R.string.enable_dynamic_icon, R.string.appearance, "settings/appearance", R.drawable.palette),
    SettingEntry(R.string.theme, R.string.appearance, "settings/appearance", R.drawable.palette),
    SettingEntry(R.string.app_font, R.string.appearance, "settings/appearance", R.drawable.palette),
    SettingEntry(R.string.enable_high_refresh_rate, R.string.appearance, "settings/appearance", R.drawable.palette),
    SettingEntry(R.string.mini_player, R.string.appearance, "settings/appearance", R.drawable.palette),
    SettingEntry(R.string.pure_black_mini_player, R.string.appearance, "settings/appearance", R.drawable.palette),
    SettingEntry(R.string.miniplayer_background_style, R.string.appearance, "settings/appearance", R.drawable.palette),
    SettingEntry(R.string.player_design, R.string.appearance, "settings/appearance", R.drawable.palette),
    SettingEntry(R.string.player_background_style, R.string.appearance, "settings/appearance", R.drawable.palette),
    SettingEntry(R.string.show_audio_quality_badge, R.string.appearance, "settings/appearance", R.drawable.palette),
    SettingEntry(R.string.hide_player_thumbnail, R.string.appearance, "settings/appearance", R.drawable.palette),
    SettingEntry(R.string.show_player_thumbnail_shadow, R.string.appearance, "settings/appearance", R.drawable.palette),
    SettingEntry(R.string.player_thumbnail_shadow_depth, R.string.appearance, "settings/appearance", R.drawable.palette),
    SettingEntry(R.string.thumbnail_corner_radius, R.string.appearance, "settings/appearance", R.drawable.palette),
    SettingEntry(R.string.crop_album_art, R.string.appearance, "settings/appearance", R.drawable.palette),
    SettingEntry(R.string.player_buttons_style, R.string.appearance, "settings/appearance", R.drawable.palette),
    SettingEntry(R.string.player_slider_style, R.string.appearance, "settings/appearance", R.drawable.palette),
    SettingEntry(R.string.enable_swipe_thumbnail, R.string.appearance, "settings/appearance", R.drawable.palette),
    SettingEntry(R.string.rotating_thumbnail, R.string.appearance, "settings/appearance", R.drawable.palette),
    SettingEntry(R.string.show_comment_button, R.string.appearance, "settings/appearance", R.drawable.palette),
    SettingEntry(R.string.swipe_sensitivity, R.string.appearance, "settings/appearance", R.drawable.palette),
    SettingEntry(R.string.use_expressive_album_design, R.string.appearance, "settings/appearance", R.drawable.palette),
    SettingEntry(R.string.show_song_thumbnail_in_list, R.string.appearance, "settings/appearance", R.drawable.palette),
    SettingEntry(R.string.lyrics_text_position, R.string.appearance, "settings/appearance", R.drawable.palette),
    SettingEntry(R.string.lyrics_animation_style, R.string.appearance, "settings/appearance", R.drawable.palette),
    SettingEntry(R.string.lyrics_real_timing, R.string.appearance, "settings/appearance", R.drawable.palette),
    SettingEntry(R.string.lyrics_auto_syllables, R.string.appearance, "settings/appearance", R.drawable.palette),
    SettingEntry(R.string.lyrics_audio_syllables, R.string.appearance, "settings/appearance", R.drawable.palette),
    SettingEntry(R.string.lyrics_progressive_blur, R.string.appearance, "settings/appearance", R.drawable.palette),
    SettingEntry(R.string.lyrics_plus_lighter, R.string.appearance, "settings/appearance", R.drawable.palette),
    SettingEntry(R.string.lyrics_text_size, R.string.appearance, "settings/appearance", R.drawable.palette),
    SettingEntry(R.string.lyrics_line_spacing, R.string.appearance, "settings/appearance", R.drawable.palette),
    SettingEntry(R.string.lyrics_global_offset, R.string.appearance, "settings/appearance", R.drawable.palette),
    SettingEntry(R.string.lyrics_click_change, R.string.appearance, "settings/appearance", R.drawable.palette),
    SettingEntry(R.string.lyrics_line_scale, R.string.appearance, "settings/appearance", R.drawable.palette),
    SettingEntry(R.string.lyrics_auto_scroll, R.string.appearance, "settings/appearance", R.drawable.palette),
    SettingEntry(R.string.lyrics_swipe_to_change_song, R.string.appearance, "settings/appearance", R.drawable.palette),
    SettingEntry(R.string.lyrics_thumbnail_play_pause, R.string.appearance, "settings/appearance", R.drawable.palette),
    SettingEntry(R.string.default_open_tab, R.string.appearance, "settings/appearance", R.drawable.palette),
    SettingEntry(R.string.swipe_song_to_add, R.string.appearance, "settings/appearance", R.drawable.palette),
    SettingEntry(R.string.swipe_song_to_remove, R.string.appearance, "settings/appearance", R.drawable.palette),
    SettingEntry(R.string.slim_navbar, R.string.appearance, "settings/appearance", R.drawable.palette),
    SettingEntry(R.string.floating_navbar, R.string.appearance, "settings/appearance", R.drawable.palette),
    SettingEntry(R.string.frosted_nav_bar, R.string.appearance, "settings/appearance", R.drawable.palette),
    SettingEntry(R.string.frosted_mini_player, R.string.appearance, "settings/appearance", R.drawable.palette),
    SettingEntry(R.string.grid_cell_size, R.string.appearance, "settings/appearance", R.drawable.palette),
    SettingEntry(R.string.display_density, R.string.appearance, "settings/appearance", R.drawable.palette),
    SettingEntry(R.string.enable_landscape_scaling, R.string.appearance, "settings/appearance", R.drawable.palette),
    SettingEntry(R.string.show_liked_playlist, R.string.appearance, "settings/appearance", R.drawable.palette),
    SettingEntry(R.string.show_downloaded_playlist, R.string.appearance, "settings/appearance", R.drawable.palette),
    SettingEntry(R.string.show_top_playlist, R.string.appearance, "settings/appearance", R.drawable.palette),
    SettingEntry(R.string.show_cached_playlist, R.string.appearance, "settings/appearance", R.drawable.palette),
    SettingEntry(R.string.theme, null, "settings/appearance/theme", R.drawable.palette),
    SettingEntry(R.string.theme_colors, R.string.theme, "settings/appearance/theme", R.drawable.palette),
    SettingEntry(R.string.theme_mode, R.string.theme, "settings/appearance/theme", R.drawable.palette),
    SettingEntry(R.string.color_palette, R.string.theme, "settings/appearance/theme", R.drawable.palette),
    SettingEntry(R.string.cd_pure_black_mode, R.string.theme, "settings/appearance/theme", R.drawable.palette),
    SettingEntry(R.string.enable_dynamic_theme, R.string.theme, "settings/appearance/theme", R.drawable.palette),
    SettingEntry(R.string.font_system, null, "settings/appearance/font", R.drawable.palette),
    SettingEntry(R.string.font_sf_pro, null, "settings/appearance/font", R.drawable.palette),
    SettingEntry(R.string.font_outfit, null, "settings/appearance/font", R.drawable.palette),
    SettingEntry(R.string.font_plus_jakarta_sans, null, "settings/appearance/font", R.drawable.palette),
    SettingEntry(R.string.font_custom, null, "settings/appearance/font", R.drawable.palette),
    SettingEntry(R.string.import_custom_font, null, "settings/appearance/font", R.drawable.palette),
    SettingEntry(R.string.app_font, null, "settings/appearance/font", R.drawable.palette),
    SettingEntry(R.string.player_and_audio, null, "settings/player", R.drawable.earbud_case),
    SettingEntry(R.string.audio_quality, R.string.player_and_audio, "settings/player", R.drawable.earbud_case),
    SettingEntry(R.string.enable_video_streaming, R.string.player_and_audio, "settings/player", R.drawable.slow_motion_video),
    SettingEntry(R.string.video_quality, R.string.player_and_audio, "settings/player", R.drawable.slow_motion_video),
    SettingEntry(R.string.jiosaavn_settings, R.string.player_and_audio, "settings/player", R.drawable.earbud_case),
    SettingEntry(R.string.sponsorblock, R.string.player_and_audio, "settings/player", R.drawable.earbud_case),
    SettingEntry(R.string.crossfade, R.string.player_and_audio, "settings/player", R.drawable.earbud_case),
    SettingEntry(R.string.crossfade_duration, R.string.player_and_audio, "settings/player", R.drawable.earbud_case),
    SettingEntry(R.string.crossfade_curve, R.string.player_and_audio, "settings/player", R.drawable.earbud_case),
    SettingEntry(R.string.crossfade_gapless, R.string.player_and_audio, "settings/player", R.drawable.earbud_case),
    SettingEntry(R.string.crossfade_manual_skip, R.string.player_and_audio, "settings/player", R.drawable.earbud_case),
    SettingEntry(R.string.history_duration, R.string.player_and_audio, "settings/player", R.drawable.earbud_case),
    SettingEntry(R.string.skip_silence, R.string.player_and_audio, "settings/player", R.drawable.earbud_case),
    SettingEntry(R.string.skip_silence_instant, R.string.player_and_audio, "settings/player", R.drawable.earbud_case),
    SettingEntry(R.string.audio_normalization, R.string.player_and_audio, "settings/player", R.drawable.earbud_case),
    SettingEntry(R.string.audio_offload, R.string.player_and_audio, "settings/player", R.drawable.earbud_case),
    SettingEntry(R.string.audio_track_playback_params, R.string.player_and_audio, "settings/player", R.drawable.earbud_case),
    SettingEntry(R.string.google_cast, R.string.player_and_audio, "settings/player", R.drawable.earbud_case),
    SettingEntry(R.string.seek_seconds_addup, R.string.player_and_audio, "settings/player", R.drawable.earbud_case),
    SettingEntry(R.string.vivi_equalizer, R.string.player_and_audio, "settings/player", R.drawable.earbud_case),
    SettingEntry(R.string.persistent_queue, R.string.player_and_audio, "settings/player", R.drawable.earbud_case),
    SettingEntry(R.string.auto_load_more, R.string.player_and_audio, "settings/player", R.drawable.earbud_case),
    SettingEntry(R.string.disable_load_more_when_repeat_all, R.string.player_and_audio, "settings/player", R.drawable.earbud_case),
    SettingEntry(R.string.auto_download_on_like, R.string.player_and_audio, "settings/player", R.drawable.earbud_case),
    SettingEntry(R.string.enable_similar_content, R.string.player_and_audio, "settings/player", R.drawable.earbud_case),
    SettingEntry(R.string.persistent_shuffle_title, R.string.player_and_audio, "settings/player", R.drawable.earbud_case),
    SettingEntry(R.string.remember_shuffle_and_repeat, R.string.player_and_audio, "settings/player", R.drawable.earbud_case),
    SettingEntry(R.string.shuffle_playlist_first, R.string.player_and_audio, "settings/player", R.drawable.earbud_case),
    SettingEntry(R.string.prevent_duplicate_tracks_in_queue, R.string.player_and_audio, "settings/player", R.drawable.earbud_case),
    SettingEntry(R.string.auto_skip_next_on_error, R.string.player_and_audio, "settings/player", R.drawable.earbud_case),
    SettingEntry(R.string.stop_music_on_task_clear, R.string.player_and_audio, "settings/player", R.drawable.earbud_case),
    SettingEntry(R.string.pause_music_when_media_is_muted, R.string.player_and_audio, "settings/player", R.drawable.earbud_case),
    SettingEntry(R.string.resume_on_bluetooth_connect, R.string.player_and_audio, "settings/player", R.drawable.earbud_case),
    SettingEntry(R.string.keep_screen_on_when_player_is_expanded, R.string.player_and_audio, "settings/player", R.drawable.earbud_case),
    SettingEntry(R.string.jiosaavn_settings, null, "settings/player/jio", R.drawable.earbud_case),
    SettingEntry(R.string.sponsorblock, null, "settings/player/sponsorblock", R.drawable.earbud_case),
    SettingEntry(R.string.sponsorblock_skip_non_music, R.string.sponsorblock, "settings/player/sponsorblock", R.drawable.earbud_case),
    SettingEntry(R.string.sponsorblock_skip_sponsor, R.string.sponsorblock, "settings/player/sponsorblock", R.drawable.earbud_case),
    SettingEntry(R.string.sponsorblock_skip_selfpromo, R.string.sponsorblock, "settings/player/sponsorblock", R.drawable.earbud_case),
    SettingEntry(R.string.sponsorblock_skip_interaction, R.string.sponsorblock, "settings/player/sponsorblock", R.drawable.earbud_case),
    SettingEntry(R.string.sponsorblock_skip_intro_outro, R.string.sponsorblock, "settings/player/sponsorblock", R.drawable.earbud_case),
    SettingEntry(R.string.sponsorblock_skip_preview_filler, R.string.sponsorblock, "settings/player/sponsorblock", R.drawable.earbud_case),
    SettingEntry(R.string.sponsorblock_show_toast, R.string.sponsorblock, "settings/player/sponsorblock", R.drawable.earbud_case),
    SettingEntry(R.string.content, null, "settings/content", R.drawable.language),
    SettingEntry(R.string.config_proxy, R.string.content, "settings/content", R.drawable.language),
    SettingEntry(R.string.lyrics_preload_count, R.string.content, "settings/content", R.drawable.language),
    SettingEntry(R.string.top_length, R.string.content, "settings/content", R.drawable.language),
    SettingEntry(R.string.content_language, R.string.content, "settings/content", R.drawable.language),
    SettingEntry(R.string.content_country, R.string.content, "settings/content", R.drawable.language),
    SettingEntry(R.string.hide_explicit, R.string.content, "settings/content", R.drawable.language),
    SettingEntry(R.string.hide_video_songs, R.string.content, "settings/content", R.drawable.language),
    SettingEntry(R.string.hide_youtube_shorts, R.string.content, "settings/content", R.drawable.language),
    SettingEntry(R.string.data_saver, R.string.content, "settings/content", R.drawable.language),
    SettingEntry(R.string.show_artist_description, R.string.content, "settings/content", R.drawable.language),
    SettingEntry(R.string.show_artist_subscriber_count, R.string.content, "settings/content", R.drawable.language),
    SettingEntry(R.string.show_artist_monthly_listeners, R.string.content, "settings/content", R.drawable.language),
    SettingEntry(R.string.show_artist_video, R.string.content, "settings/content", R.drawable.language),
    SettingEntry(R.string.show_artist_background_video, R.string.content, "settings/content", R.drawable.language),
    SettingEntry(R.string.show_album_canvas, R.string.content, "settings/content", R.drawable.language),
    SettingEntry(R.string.app_language, R.string.content, "settings/content", R.drawable.language),
    SettingEntry(R.string.network_ip_version, R.string.content, "settings/content", R.drawable.language),
    SettingEntry(R.string.enable_proxy, R.string.content, "settings/content", R.drawable.language),
    SettingEntry(R.string.enable_spotify_lyrics, R.string.content, "settings/content", R.drawable.language),
    SettingEntry(R.string.enable_lyricsify, R.string.content, "settings/content", R.drawable.language),
    SettingEntry(R.string.enable_lrclib, R.string.content, "settings/content", R.drawable.language),
    SettingEntry(R.string.enable_lrcred, R.string.content, "settings/content", R.drawable.language),
    SettingEntry(R.string.enable_lrccx, R.string.content, "settings/content", R.drawable.language),
    SettingEntry(R.string.enable_kugou, R.string.content, "settings/content", R.drawable.language),
    SettingEntry(R.string.enable_better_lyrics, R.string.content, "settings/content", R.drawable.language),
    SettingEntry(R.string.enable_better_lyrics_portato, R.string.content, "settings/content", R.drawable.language),
    SettingEntry(R.string.enable_genius_lyrics, R.string.content, "settings/content", R.drawable.language),
    SettingEntry(R.string.enable_youtube_lyrics, R.string.content, "settings/content", R.drawable.language),
    SettingEntry(R.string.lyrics_provider_priority, R.string.content, "settings/content", R.drawable.language),
    SettingEntry(R.string.lyrics_prioritize_sync_accuracy, R.string.content, "settings/content", R.drawable.language),
    SettingEntry(R.string.lyrics_romanization, R.string.content, "settings/content", R.drawable.language),
    SettingEntry(R.string.show_wrapped_card, R.string.content, "settings/content", R.drawable.language),
    SettingEntry(R.string.randomize_home_order, R.string.content, "settings/content", R.drawable.language),
    SettingEntry(R.string.set_quick_picks, R.string.content, "settings/content", R.drawable.language),
    SettingEntry(R.string.playback_logs, R.string.content, "settings/content", R.drawable.language),
    SettingEntry(R.string.lyrics_romanization, null, "settings/content/romanization", R.drawable.language),
    SettingEntry(R.string.lyrics_romanize_as_main, R.string.lyrics_romanization, "settings/content/romanization", R.drawable.language),
    SettingEntry(R.string.lyrics_romanize_japanese, R.string.lyrics_romanization, "settings/content/romanization", R.drawable.language),
    SettingEntry(R.string.lyrics_romanize_korean, R.string.lyrics_romanization, "settings/content/romanization", R.drawable.language),
    SettingEntry(R.string.lyrics_romanize_chinese, R.string.lyrics_romanization, "settings/content/romanization", R.drawable.language),
    SettingEntry(R.string.lyrics_romanize_hindi, R.string.lyrics_romanization, "settings/content/romanization", R.drawable.language),
    SettingEntry(R.string.lyrics_romanize_punjabi, R.string.lyrics_romanization, "settings/content/romanization", R.drawable.language),
    SettingEntry(R.string.lyrics_romanize_arabic, R.string.lyrics_romanization, "settings/content/romanization", R.drawable.language),
    SettingEntry(R.string.lyrics_romanize_urdu, R.string.lyrics_romanization, "settings/content/romanization", R.drawable.language),
    SettingEntry(R.string.lyrics_romanize_russian, R.string.lyrics_romanization, "settings/content/romanization", R.drawable.language),
    SettingEntry(R.string.lyrics_romanize_ukrainian, R.string.lyrics_romanization, "settings/content/romanization", R.drawable.language),
    SettingEntry(R.string.lyrics_romanize_serbian, R.string.lyrics_romanization, "settings/content/romanization", R.drawable.language),
    SettingEntry(R.string.lyrics_romanize_bulgarian, R.string.lyrics_romanization, "settings/content/romanization", R.drawable.language),
    SettingEntry(R.string.lyrics_romanize_belarusian, R.string.lyrics_romanization, "settings/content/romanization", R.drawable.language),
    SettingEntry(R.string.lyrics_romanize_kyrgyz, R.string.lyrics_romanization, "settings/content/romanization", R.drawable.language),
    SettingEntry(R.string.lyrics_romanize_macedonian, R.string.lyrics_romanization, "settings/content/romanization", R.drawable.language),
    SettingEntry(R.string.line_by_line_option_title, R.string.lyrics_romanization, "settings/content/romanization", R.drawable.language),
    SettingEntry(R.string.lyrics_romanize_title, R.string.lyrics_romanization, "settings/content/romanization", R.drawable.language),
    SettingEntry(R.string.ai_lyrics_translation, null, "settings/ai", R.drawable.translate),
    SettingEntry(R.string.ai_translation_literal, R.string.ai_lyrics_translation, "settings/ai", R.drawable.translate),
    SettingEntry(R.string.ai_translation_transcribed, R.string.ai_lyrics_translation, "settings/ai", R.drawable.translate),
    SettingEntry(R.string.ai_api_key, R.string.ai_lyrics_translation, "settings/ai", R.drawable.translate),
    SettingEntry(R.string.ai_base_url, R.string.ai_lyrics_translation, "settings/ai", R.drawable.translate),
    SettingEntry(R.string.ai_model, R.string.ai_lyrics_translation, "settings/ai", R.drawable.translate),
    SettingEntry(R.string.ai_provider, R.string.ai_lyrics_translation, "settings/ai", R.drawable.translate),
    SettingEntry(R.string.ai_deepl_formality, R.string.ai_lyrics_translation, "settings/ai", R.drawable.translate),
    SettingEntry(R.string.ai_translation_mode, R.string.ai_lyrics_translation, "settings/ai", R.drawable.translate),
    SettingEntry(R.string.ai_target_language, R.string.ai_lyrics_translation, "settings/ai", R.drawable.translate),
    SettingEntry(R.string.ai_auto_translate_lyrics, R.string.ai_lyrics_translation, "settings/ai", R.drawable.translate),
    SettingEntry(R.string.integrations, null, "settings/integrations", R.drawable.lastfm),
    SettingEntry(R.string.discord_integration, R.string.integrations, "settings/integrations", R.drawable.lastfm),
    SettingEntry(R.string.lastfm_integration, R.string.integrations, "settings/integrations", R.drawable.lastfm),
    SettingEntry(R.string.listenbrainz_integration, R.string.integrations, "settings/integrations", R.drawable.lastfm),
    SettingEntry(R.string.spotify, R.string.integrations, "settings/integrations", R.drawable.lastfm),
    SettingEntry(R.string.listen_together, R.string.integrations, "settings/integrations", R.drawable.lastfm),
    SettingEntry(R.string.discord_integration, null, "settings/integrations/discord", R.drawable.lastfm),
    SettingEntry(R.string.enable_discord_rpc, R.string.discord_integration, "settings/integrations/discord", R.drawable.lastfm),
    SettingEntry(R.string.discord_use_details, R.string.discord_integration, "settings/integrations/discord", R.drawable.lastfm),
    SettingEntry(R.string.discord_advanced_mode, R.string.discord_integration, "settings/integrations/discord", R.drawable.lastfm),
    SettingEntry(R.string.discord_activity_type, R.string.discord_integration, "settings/integrations/discord", R.drawable.lastfm),
    SettingEntry(R.string.discord_activity_name, R.string.discord_integration, "settings/integrations/discord", R.drawable.lastfm),
    SettingEntry(R.string.discord_button_1, R.string.discord_integration, "settings/integrations/discord", R.drawable.lastfm),
    SettingEntry(R.string.discord_button_2, R.string.discord_integration, "settings/integrations/discord", R.drawable.lastfm),
    SettingEntry(R.string.lastfm_integration, null, "settings/integrations/lastfm", R.drawable.lastfm),
    SettingEntry(R.string.enable_scrobbling, R.string.lastfm_integration, "settings/integrations/lastfm", R.drawable.lastfm),
    SettingEntry(R.string.lastfm_now_playing, R.string.lastfm_integration, "settings/integrations/lastfm", R.drawable.lastfm),
    SettingEntry(R.string.last_fm_send_likes, R.string.lastfm_integration, "settings/integrations/lastfm", R.drawable.lastfm),
    SettingEntry(R.string.listenbrainz_integration, null, "settings/integrations/listenbrainz", R.drawable.lastfm),
    SettingEntry(R.string.enable_scrobbling, R.string.listenbrainz_integration, "settings/integrations/listenbrainz", R.drawable.lastfm),
    SettingEntry(R.string.lastfm_now_playing, R.string.listenbrainz_integration, "settings/integrations/listenbrainz", R.drawable.lastfm),
    SettingEntry(R.string.last_fm_send_likes, R.string.listenbrainz_integration, "settings/integrations/listenbrainz", R.drawable.lastfm),
    SettingEntry(R.string.listen_together, null, "settings/integrations/listen_together", R.drawable.lastfm),
    SettingEntry(R.string.listen_together_username, R.string.listen_together, "settings/integrations/listen_together", R.drawable.lastfm),
    SettingEntry(R.string.listen_together_create_room, R.string.listen_together, "settings/integrations/listen_together", R.drawable.lastfm),
    SettingEntry(R.string.listen_together_join_room, R.string.listen_together, "settings/integrations/listen_together", R.drawable.lastfm),
    SettingEntry(R.string.listen_together_server_url, R.string.listen_together, "settings/integrations/listen_together", R.drawable.lastfm),
    SettingEntry(R.string.listen_together_blocked_users, R.string.listen_together, "settings/integrations/listen_together", R.drawable.lastfm),
    SettingEntry(R.string.listen_together_auto_approval, R.string.listen_together, "settings/integrations/listen_together", R.drawable.lastfm),
    SettingEntry(R.string.listen_together_sync_volume, R.string.listen_together, "settings/integrations/listen_together", R.drawable.lastfm),
    SettingEntry(R.string.listen_together_smart_resync, R.string.listen_together, "settings/integrations/listen_together", R.drawable.lastfm),
    SettingEntry(R.string.listen_together_view_logs, R.string.listen_together, "settings/integrations/listen_together", R.drawable.lastfm),
    SettingEntry(R.string.listen_together_logs, R.string.listen_together, "settings/integrations/listen_together", R.drawable.lastfm),
    SettingEntry(R.string.listen_together_choose_server, R.string.listen_together, "settings/integrations/listen_together", R.drawable.lastfm),
    SettingEntry(R.string.privacy, null, "settings/privacy", R.drawable.security),
    SettingEntry(R.string.pause_listen_history, R.string.privacy, "settings/privacy", R.drawable.security),
    SettingEntry(R.string.clear_listen_history, R.string.privacy, "settings/privacy", R.drawable.security),
    SettingEntry(R.string.pause_search_history, R.string.privacy, "settings/privacy", R.drawable.security),
    SettingEntry(R.string.clear_search_history, R.string.privacy, "settings/privacy", R.drawable.security),
    SettingEntry(R.string.disable_screenshot, R.string.privacy, "settings/privacy", R.drawable.security),
    SettingEntry(R.string.disable_screenshot_desc, R.string.privacy, "settings/privacy", R.drawable.security),
    SettingEntry(R.string.storage, null, "settings/storage", R.drawable.storage),
    SettingEntry(R.string.cache_size_warning_title, R.string.storage, "settings/storage", R.drawable.storage),
    SettingEntry(R.string.downloaded_songs, R.string.storage, "settings/storage", R.drawable.storage),
    SettingEntry(R.string.clear_all_downloads, R.string.storage, "settings/storage", R.drawable.storage),
    SettingEntry(R.string.max_song_cache_size, R.string.storage, "settings/storage", R.drawable.storage),
    SettingEntry(R.string.clear_song_cache, R.string.storage, "settings/storage", R.drawable.storage),
    SettingEntry(R.string.max_image_cache_size, R.string.storage, "settings/storage", R.drawable.storage),
    SettingEntry(R.string.clear_image_cache, R.string.storage, "settings/storage", R.drawable.storage),
    SettingEntry(R.string.clear_lyrics_cache, R.string.storage, "settings/storage", R.drawable.storage),
    SettingEntry(R.string.backup_restore, null, "settings/backup_restore", R.drawable.restore),
    SettingEntry(R.string.autobackup_settings, R.string.backup_restore, "settings/backup_restore", R.drawable.restore),
    SettingEntry(R.string.action_backup, R.string.backup_restore, "settings/backup_restore", R.drawable.restore),
    SettingEntry(R.string.action_restore, R.string.backup_restore, "settings/backup_restore", R.drawable.restore),
    SettingEntry(R.string.import_online, R.string.backup_restore, "settings/backup_restore", R.drawable.restore),
    SettingEntry(R.string.import_csv, R.string.backup_restore, "settings/backup_restore", R.drawable.restore),
    SettingEntry(R.string.autobackup_settings, null, "settings/backup_restore/autobackup", R.drawable.restore),
    SettingEntry(R.string.weekly_backup, R.string.autobackup_settings, "settings/backup_restore/autobackup", R.drawable.restore),
    SettingEntry(R.string.backup_before_update, R.string.autobackup_settings, "settings/backup_restore/autobackup", R.drawable.restore),
    SettingEntry(R.string.no_stored_backups, R.string.autobackup_settings, "settings/backup_restore/autobackup", R.drawable.restore),
    SettingEntry(R.string.automatic_backup, R.string.autobackup_settings, "settings/backup_restore/autobackup", R.drawable.restore),
    SettingEntry(R.string.delete, R.string.autobackup_settings, "settings/backup_restore/autobackup", R.drawable.restore),
    SettingEntry(R.string.action_restore, R.string.autobackup_settings, "settings/backup_restore/autobackup", R.drawable.restore),
)

private val accents = Regex("\\p{Mn}+")

private fun String.searchable(): String =
    Normalizer.normalize(this, Normalizer.Form.NFD).replace(accents, "").lowercase()

@Composable
fun SettingsSearchField(query: String, avatarUrl: String? = null, onQueryChange: (String) -> Unit) {
    OutlinedTextField(
        value = query,
        onValueChange = onQueryChange,
        singleLine = true,
        shape = CircleShape,
        placeholder = { Text(stringResource(R.string.search)) },
        leadingIcon = {
            if (avatarUrl.isNullOrBlank()) {
                Icon(painterResource(R.drawable.search), contentDescription = null)
            } else {
                coil3.compose.AsyncImage(
                    model = avatarUrl,
                    contentDescription = null,
                    contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                    modifier = Modifier
                        .padding(start = 8.dp)
                        .size(36.dp)
                        .clip(CircleShape)
                )
            }
        },
        trailingIcon = if (query.isEmpty()) null else {
            {
                androidx.compose.material3.IconButton(onClick = { onQueryChange("") }) {
                    Icon(painterResource(R.drawable.close), contentDescription = null)
                }
            }
        },
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
fun SettingsSearchResults(navController: NavController, query: String) {
    val context = LocalContext.current
    val results = remember(query, context) {
        val wanted = query.trim().searchable()
        settingEntries.filter { entry ->
            context.getString(entry.title).searchable().contains(wanted) ||
                entry.section?.let { context.getString(it).searchable().contains(wanted) } == true
        }
    }

    if (results.isEmpty()) {
        Text(
            text = stringResource(R.string.no_results_found),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(16.dp),
        )
    } else {
        ExpressiveSettingGroup(
            itemMinHeight = 64.dp,
            items = results.map { entry ->
                Material3SettingsItem(
                    icon = painterResource(entry.icon),
                    title = { Text(stringResource(entry.title)) },
                    description = if (entry.section != null) {
                        { Text(stringResource(entry.section)) }
                    } else {
                        null
                    },
                    onClick = { navController.navigate(entry.route) },
                )
            },
        )
    }
}
