/**
 * vivimusic Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.music.vivi.ui.screens.settings

import androidx.compose.material3.OutlinedTextField
import androidx.compose.runtime.saveable.rememberSaveable
import com.music.vivi.R
import android.os.Build
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.music.vivi.LocalPlayerAwareWindowInsets
import com.music.vivi.ui.component.IconButton
import com.music.vivi.ui.component.ExpressiveSettingGroup
import com.music.vivi.ui.component.Material3SettingsItem
import com.music.vivi.ui.screens.Screens
import com.music.vivi.ui.utils.backToMain


@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    navController: NavController,
    scrollBehavior: TopAppBarScrollBehavior,
) {
    val context = LocalContext.current
    val isAndroid12OrLater = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

    var query by rememberSaveable { mutableStateOf("") }

    Column(
        Modifier
            .windowInsetsPadding(LocalPlayerAwareWindowInsets.current)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            text = stringResource(R.string.settings),
            style = MaterialTheme.typography.displaySmall.copy(
                fontWeight = FontWeight.SemiBold
            ),
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.padding(start = 8.dp, top = 16.dp, bottom = 8.dp)
        )

        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            singleLine = true,
            shape = RoundedCornerShape(28.dp),
            placeholder = { Text(stringResource(R.string.settings_search_hint)) },
            leadingIcon = { Icon(painterResource(R.drawable.search), contentDescription = null) },
            trailingIcon = if (query.isEmpty()) null else {
                {
                    IconButton(onClick = { query = "" }, onLongClick = {}) {
                        Icon(painterResource(R.drawable.close), contentDescription = null)
                    }
                }
            },
            modifier = Modifier.fillMaxWidth(),
        )

        val wanted = query.forSearch()
        if (wanted.isNotEmpty()) {
            val results = settingsEntries
                .map { it to stringResource(it.title) }
                .filter { (_, title) -> wanted in title.forSearch() }
            if (results.isEmpty()) {
                Text(
                    text = stringResource(R.string.settings_search_empty),
                    modifier = Modifier.padding(8.dp),
                )
            } else {
                ExpressiveSettingGroup(
                    itemMinHeight = 64.dp,
                    items = results.map { (entry, title) ->
                        Material3SettingsItem(
                            icon = painterResource(entry.icon),
                            title = { Text(title) },
                            description = if (entry.parent == null) null else { { Text(stringResource(entry.parent)) } },
                            onClick = { navController.navigate(entry.route) }
                        )
                    }
                )
            }
        } else {
            // Group 1: Important / Account
            ExpressiveSettingGroup(
                itemMinHeight = 64.dp,
                items = buildList {
                    add(
                        Material3SettingsItem(
                            icon = painterResource(R.drawable.google),
                            title = { Text(stringResource(R.string.account)) },
                            description = { Text(stringResource(R.string.setting_account_desc)) },
                            onClick = { navController.navigate("settings/account") }
                        )
                    )
                }
            )

            // Group 2: Media & Player Experience
            ExpressiveSettingGroup(
                itemMinHeight = 64.dp,
                items = buildList {
                    add(
                        Material3SettingsItem(
                            icon = painterResource(R.drawable.palette),
                            title = { Text(stringResource(R.string.appearance)) },
                            description = { Text(stringResource(R.string.setting_appearance_desc)) },
                            onClick = { navController.navigate("settings/appearance") }
                        )
                    )
                    add(
                        Material3SettingsItem(
                            icon = painterResource(R.drawable.earbud_case),
                            title = { Text(stringResource(R.string.player_and_audio)) },
                            description = { Text(stringResource(R.string.setting_player_desc)) },
                            onClick = { navController.navigate("settings/player") }
                        )
                    )
                    add(
                        Material3SettingsItem(
                            icon = painterResource(R.drawable.language),
                            title = { Text(stringResource(R.string.content)) },
                            description = { Text(stringResource(R.string.setting_content_desc)) },
                            onClick = { navController.navigate("settings/content") }
                        )
                    )
                }
            )

            // Group 3: Features & Data
            ExpressiveSettingGroup(
                itemMinHeight = 64.dp,
                items = buildList {
                    add(
                        Material3SettingsItem(
                            icon = painterResource(R.drawable.security),
                            title = { Text(stringResource(R.string.privacy)) },
                            description = { Text(stringResource(R.string.setting_privacy_desc)) },
                            onClick = { navController.navigate("settings/privacy") }
                        )
                    )
                    add(
                        Material3SettingsItem(
                            icon = painterResource(R.drawable.storage),
                            title = { Text(stringResource(R.string.storage)) },
                            description = { Text(stringResource(R.string.setting_storage_desc)) },
                            onClick = { navController.navigate("settings/storage") }
                        )
                    )
                    addAll(listOf(
                        Material3SettingsItem(
                            icon = painterResource(R.drawable.lastfm),
                            title = { Text("Last.fm") },
                            description = { Text(stringResource(R.string.lastfm_desc)) },
                            onClick = { navController.navigate("settings/lastfm") }
                        ),
                        Material3SettingsItem(
                            icon = painterResource(R.drawable.listenbrainz),
                            title = { Text("ListenBrainz") },
                            description = { Text(stringResource(R.string.lastfm_desc)) },
                            onClick = { navController.navigate("settings/listenbrainz") }
                        ),
                        Material3SettingsItem(
                            icon = painterResource(R.drawable.discord),
                            title = { Text("Discord") },
                            description = { Text(stringResource(R.string.discord_desc)) },
                            onClick = { navController.navigate("settings/discord") }
                        ),
                        Material3SettingsItem(
                            icon = painterResource(R.drawable.handyman),
                            title = { Text(stringResource(R.string.repair_mode_title)) },
                            description = { Text(stringResource(R.string.setting_repair_desc)) },
                            onClick = { navController.navigate("settings/repair") }
                        )
                    ))
                }
            )

            // Group 4: System & Support
            ExpressiveSettingGroup(
                itemMinHeight = 64.dp,
                items = buildList {
                    add(
                        Material3SettingsItem(
                            icon = painterResource(R.drawable.restore),
                            title = { Text(stringResource(R.string.backup_restore)) },
                            description = { Text(stringResource(R.string.setting_backup_restore_desc)) },
                            onClick = { navController.navigate("settings/backup_restore") }
                        )
                    )
                }
            )
        }

        Spacer(modifier = Modifier.height(50.dp))
    }

    TopAppBar(
        title = {
//            Text(stringResource(R.string.settings))
                },
        navigationIcon = {
            IconButton(
                onClick = navController::navigateUp,
                onLongClick = navController::backToMain
            ) {
                Icon(
                    painterResource(R.drawable.arrow_back),
                    contentDescription = null
                )
            }
        }
    )
}
