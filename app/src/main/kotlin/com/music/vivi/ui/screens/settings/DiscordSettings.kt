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
import com.music.vivi.constants.DiscordAppIdKey
import com.music.vivi.constants.DiscordNameKey
import com.music.vivi.constants.DiscordTokenKey
import com.music.vivi.constants.EnableDiscordRPCKey
import com.music.vivi.utils.SuperProperties
import com.my.kizzy.rpc.KizzyRPC
import androidx.compose.runtime.LaunchedEffect
import android.webkit.WebStorage
import com.music.vivi.ui.component.IconButton
import com.music.vivi.ui.utils.backToMain
import com.music.vivi.utils.dataStore
import com.music.vivi.utils.rememberPreference
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DiscordSettings(navController: NavController) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val token by rememberPreference(DiscordTokenKey, "")
    var name by rememberPreference(DiscordNameKey, "")
    var appId by rememberPreference(DiscordAppIdKey, "")
    var enabled by rememberPreference(EnableDiscordRPCKey, false)

    LaunchedEffect(token) {
        if (token.isNotEmpty()) {
            KizzyRPC.getUserInfo(token, SuperProperties.userAgent, SuperProperties.superPropertiesBase64)
                .onSuccess { name = it.name }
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
            title = { Text(stringResource(R.string.discord_title)) },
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
            Text(stringResource(R.string.discord_warning), color = MaterialTheme.colorScheme.error)
            if (token.isEmpty()) {
                Button(
                    onClick = { navController.navigate("settings/discord/login") },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(stringResource(R.string.lastfm_login))
                }
            } else {
                Text(
                    stringResource(R.string.lastfm_connected_as, name),
                    style = MaterialTheme.typography.titleMedium,
                )
                ScrobbleToggle(stringResource(R.string.discord_show), enabled) { enabled = it }
                Text(stringResource(R.string.discord_app_id_help), style = MaterialTheme.typography.bodyMedium)
                ScrobbleField(appId, { appId = it }, stringResource(R.string.discord_app_id))
                TextButton(
                    onClick = {
                        // Borra también la sesión guardada en el navegador interno
                        WebStorage.getInstance().deleteOrigin("https://discord.com")
                        scope.launch {
                            context.dataStore.edit {
                                it.remove(DiscordTokenKey)
                                it.remove(DiscordNameKey)
                                it[EnableDiscordRPCKey] = false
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
