/**
 * Gracie Music Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.gracie.music.ui.screens.settings

import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.saveable.rememberSaveable
import com.gracie.music.R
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
import com.gracie.music.LocalPlayerAwareWindowInsets
import com.gracie.music.ui.component.IconButton
import com.gracie.music.ui.component.ExpressiveSettingGroup
import com.gracie.music.ui.component.Material3SettingsItem
import com.gracie.music.ui.screens.Screens
import com.gracie.music.ui.utils.backToMain


@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    navController: NavController,
    scrollBehavior: TopAppBarScrollBehavior,
    homeViewModel: com.gracie.music.viewmodels.HomeViewModel,
) {
    val accountImageUrl by homeViewModel.accountImageUrl.collectAsState()
    val (innerTubeCookie) = com.gracie.music.utils.rememberPreference(com.gracie.music.constants.InnerTubeCookieKey, "")
    val isLoggedIn = "SAPISID" in innerTubeCookie
    val context = LocalContext.current
    var searchQuery by rememberSaveable { mutableStateOf("") }
    val (enableSettingsPopup) = com.gracie.music.utils.rememberPreference(com.gracie.music.constants.EnableSettingsPopupKey, true)
    val isAndroid12OrLater = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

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

        SettingsSearchField(searchQuery, accountImageUrl.takeIf { isLoggedIn }) { searchQuery = it }

        if (searchQuery.isNotBlank()) {
            SettingsSearchResults(navController, searchQuery)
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
                            icon = painterResource(R.drawable.rounded_mobile_layout_24),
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
                            icon = painterResource(R.drawable.group),
                            title = { Text(stringResource(R.string.listen_together)) },
                            description = { Text(stringResource(R.string.setting_listen_together_desc)) },
                            onClick = { navController.navigate("listen_together_from_topbar") }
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
                    add(
                        Material3SettingsItem(
                            icon = painterResource(R.drawable.translate),
                            title = { Text(stringResource(R.string.ai_lyrics_translation)) },
                            description = { Text(stringResource(R.string.setting_ai_lyrics_translation_desc)) },
                            onClick = { navController.navigate("settings/ai") }
                        )
                    )
                    // Integrations vive en el menú de la cuenta; aquí solo si ese menú está desactivado.
                    if (!enableSettingsPopup) add(
                        Material3SettingsItem(
                            icon = painterResource(R.drawable.lastfm),
                            title = { Text(stringResource(R.string.integrations)) },
                            onClick = { navController.navigate("settings/integrations") }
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
