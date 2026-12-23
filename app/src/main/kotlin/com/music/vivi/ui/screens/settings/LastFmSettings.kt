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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.datastore.preferences.core.edit
import androidx.navigation.NavController
import com.music.lastfm.LastFM
import com.music.vivi.LocalPlayerAwareWindowInsets
import com.music.vivi.R
import com.music.vivi.constants.EnableLastFMScrobblingKey
import com.music.vivi.constants.LastFMApiKeyKey
import com.music.vivi.constants.LastFMSecretKey
import com.music.vivi.constants.LastFMSessionKey
import com.music.vivi.constants.LastFMUseNowPlaying
import com.music.vivi.constants.LastFMUseSendLikes
import com.music.vivi.constants.LastFMUsernameKey
import com.music.vivi.ui.component.IconButton
import com.music.vivi.ui.utils.backToMain
import com.music.vivi.utils.FavoriteCache
import com.music.vivi.utils.ScrobbleCache
import com.music.vivi.utils.dataStore
import com.music.vivi.utils.rememberPreference
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LastFmSettings(navController: NavController) {
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    val scope = rememberCoroutineScope()

    var apiKey by rememberPreference(LastFMApiKeyKey, "")
    var secret by rememberPreference(LastFMSecretKey, "")
    val session by rememberPreference(LastFMSessionKey, "")
    val savedUser by rememberPreference(LastFMUsernameKey, "")
    var scrobbling by rememberPreference(EnableLastFMScrobblingKey, false)
    var nowPlaying by rememberPreference(LastFMUseNowPlaying, false)
    var sendLikes by rememberPreference(LastFMUseSendLikes, false)

    var username by rememberSaveable { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val connectionError = stringResource(R.string.lastfm_error)

    fun login() {
        loading = true
        error = null
        scope.launch {
            LastFM.initialize(apiKey.trim(), secret.trim())
            LastFM.getMobileSession(username.trim(), password)
                .onSuccess { auth ->
                    LastFM.sessionKey = auth.session.key
                    password = ""
                    context.dataStore.edit {
                        it[LastFMSessionKey] = auth.session.key
                        it[LastFMUsernameKey] = auth.session.name
                        it[EnableLastFMScrobblingKey] = true
                    }
                }
                .onFailure {
                    error = (it as? LastFM.LastFmException)?.message ?: connectionError
                }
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
            title = { Text(stringResource(R.string.lastfm_title)) },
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
            if (session.isEmpty()) {
                Text(stringResource(R.string.lastfm_help), style = MaterialTheme.typography.bodyMedium)
                TextButton(onClick = { uriHandler.openUri("https://www.last.fm/api/account/create") }) {
                    Text(stringResource(R.string.lastfm_get_key))
                }
                ScrobbleField(apiKey, { apiKey = it }, stringResource(R.string.lastfm_api_key))
                ScrobbleField(secret, { secret = it }, stringResource(R.string.lastfm_secret), hidden = true)
                ScrobbleField(username, { username = it }, stringResource(R.string.lastfm_user))
                ScrobbleField(password, { password = it }, stringResource(R.string.lastfm_password), hidden = true)
                error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                Button(
                    onClick = ::login,
                    enabled = !loading && apiKey.isNotBlank() && secret.isNotBlank() &&
                        username.isNotBlank() && password.isNotEmpty(),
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
                        LastFM.sessionKey = null
                        scope.launch {
                            ScrobbleCache.clear(context)
                            FavoriteCache.clear(context)
                            context.dataStore.edit {
                                it.remove(LastFMSessionKey)
                                it.remove(LastFMUsernameKey)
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

@Composable
internal fun ScrobbleField(value: String, onChange: (String) -> Unit, label: String, hidden: Boolean = false) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        singleLine = true,
        visualTransformation = if (hidden) PasswordVisualTransformation() else androidx.compose.ui.text.input.VisualTransformation.None,
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
internal fun ScrobbleToggle(text: String, checked: Boolean, enabled: Boolean = true, onChange: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Text(text, modifier = Modifier.weight(1f).padding(end = 12.dp))
        Switch(checked = checked, onCheckedChange = onChange, enabled = enabled)
    }
}
