package com.music.vivi.ui.screens.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.datastore.preferences.core.edit
import androidx.navigation.NavController
import com.music.vivi.LocalPlayerAwareWindowInsets
import com.music.vivi.R
import com.music.listenbrainz.ListenBrainz
import com.music.vivi.constants.EnableListenBrainzScrobblingKey
import com.music.vivi.constants.ListenBrainzTokenKey
import com.music.vivi.constants.ListenBrainzUseNowPlayingKey
import com.music.vivi.constants.ListenBrainzUseSendLikesKey
import com.music.vivi.constants.ListenBrainzUsernameKey
import com.music.vivi.ui.component.IconButton
import com.music.vivi.ui.utils.backToMain
import com.music.vivi.utils.dataStore
import com.music.vivi.utils.rememberPreference
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ListenBrainzSettings(navController: NavController) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val savedToken by rememberPreference(ListenBrainzTokenKey, "")
    val savedUser by rememberPreference(ListenBrainzUsernameKey, "")
    var scrobbling by rememberPreference(EnableListenBrainzScrobblingKey, false)
    var nowPlaying by rememberPreference(ListenBrainzUseNowPlayingKey, false)
    var sendLikes by rememberPreference(ListenBrainzUseSendLikesKey, false)

    var token by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }

    fun login() {
        loading = true
        failed = false
        scope.launch {
            val clean = token.trim()
            ListenBrainz.validateToken(clean)
                .onSuccess { user ->
                    ListenBrainz.token = clean
                    token = ""
                    context.dataStore.edit {
                        it[ListenBrainzTokenKey] = clean
                        it[ListenBrainzUsernameKey] = user.username
                        it[EnableListenBrainzScrobblingKey] = true
                    }
                }
                .onFailure { failed = true }
            loading = false
        }
    }

    Column(
        modifier = Modifier
            .windowInsetsPadding(
                LocalPlayerAwareWindowInsets.current.only(
                    WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom
                )
            )
            .verticalScroll(rememberScrollState())
    ) {
        TopAppBar(
            title = { Text(stringResource(R.string.listenbrainz_title)) },
            navigationIcon = {
                IconButton(
                    onClick = navController::navigateUp,
                    onLongClick = navController::backToMain,
                ) {
                    Icon(painterResource(R.drawable.arrow_back), contentDescription = null)
                }
            },
        )

        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (savedToken.isEmpty()) {
                val uriHandler = androidx.compose.ui.platform.LocalUriHandler.current
                Text(stringResource(R.string.listenbrainz_help), style = MaterialTheme.typography.bodyMedium)
                TextButton(onClick = { uriHandler.openUri("https://listenbrainz.org/settings/") }) {
                    Text(stringResource(R.string.listenbrainz_get_token))
                }
                ScrobbleField(token, { token = it }, stringResource(R.string.listenbrainz_token), hidden = true)
                if (failed) {
                    Text(stringResource(R.string.lastfm_error), color = MaterialTheme.colorScheme.error)
                }
                Button(
                    onClick = ::login,
                    enabled = !loading && token.isNotBlank(),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(stringResource(if (loading) R.string.lastfm_connecting else R.string.lastfm_login))
                }
            } else {
                Text(
                    stringResource(R.string.lastfm_connected_as, savedUser),
                    style = MaterialTheme.typography.titleMedium,
                )
                ScrobbleToggle(stringResource(R.string.lastfm_scrobble), scrobbling) { scrobbling = it }
                ScrobbleToggle(stringResource(R.string.lastfm_now_playing), nowPlaying, scrobbling) { nowPlaying = it }
                ScrobbleToggle(stringResource(R.string.lastfm_likes), sendLikes) { sendLikes = it }
                TextButton(
                    onClick = {
                        ListenBrainz.token = null
                        scope.launch {
                            ListenBrainz.clearPending(context.filesDir)
                            context.dataStore.edit {
                                it.remove(ListenBrainzTokenKey)
                                it.remove(ListenBrainzUsernameKey)
                            }
                        }
                    }
                ) {
                    Text(stringResource(R.string.lastfm_logout))
                }
            }
        }
    }
}
