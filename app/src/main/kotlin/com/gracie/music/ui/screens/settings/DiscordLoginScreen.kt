/**
 * Gracie Music Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.gracie.music.ui.screens.settings

import android.annotation.SuppressLint
import android.os.Build
import android.view.View
import android.view.ViewGroup
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.viewinterop.AndroidView
import androidx.datastore.preferences.core.edit
import androidx.navigation.NavController
import com.gracie.music.LocalPlayerAwareWindowInsets
import com.gracie.music.R
import com.gracie.music.constants.DiscordTokenKey
import com.gracie.music.ui.component.IconButton
import com.gracie.music.ui.utils.backToMain
import com.gracie.music.utils.dataStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import timber.log.Timber

private const val EXTRACT_TOKEN_JS =
    "(function(){try{var i=document.createElement('iframe');document.body.appendChild(i);" +
        "var t=i.contentWindow.localStorage.getItem('token');i.remove();" +
        "return t?JSON.parse(t):'';}catch(e){return '';}})()"
private const val MAX_TOKEN_ATTEMPTS = 12
private const val TOKEN_RETRY_MS = 500L

private const val MOTOROLA = "motorola"
private const val SAMSUNG_USER_AGENT =
    "Mozilla/5.0 (Linux; Android 14; SM-S921U; Build/UP1A.231005.007) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/129.0.0.0 Mobile Safari/537.36"

@SuppressLint("SetJavaScriptEnabled")
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DiscordLoginScreen(navController: NavController) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var webView: WebView? = null

    AndroidView(
        modifier = Modifier
            .windowInsetsPadding(LocalPlayerAwareWindowInsets.current)
            .fillMaxSize(),
        factory = { context ->
            WebView(context).apply {
                layoutParams = ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )

                settings.javaScriptEnabled = true
                settings.domStorageEnabled = true

                // Fix for Motorola devices - UA parsing issue breaks Discord login
                // See: https://github.com/dead8309/Kizzy/issues/345#issuecomment-2699729072
                if (Build.MANUFACTURER.equals(MOTOROLA, ignoreCase = true)) {
                    settings.userAgentString = SAMSUNG_USER_AGENT
                }

                var tokenReceived = false
                var checking = false
                var attempts = 0

                // Discord cambia de página sin recargar, así que se comprueba varias veces
                fun readToken(view: WebView) {
                    view.evaluateJavascript(EXTRACT_TOKEN_JS) { raw ->
                        if (tokenReceived) return@evaluateJavascript
                        val token = raw?.trim('"').orEmpty()
                        if (token.isNotBlank() && token != "null") {
                            tokenReceived = true
                            Timber.d("Discord Token received")
                            view.visibility = View.GONE
                            scope.launch(Dispatchers.Main) {
                                context.dataStore.edit { it[DiscordTokenKey] = token }
                                navController.navigateUp()
                            }
                        } else if (++attempts < MAX_TOKEN_ATTEMPTS) {
                            view.postDelayed({ readToken(view) }, TOKEN_RETRY_MS)
                        } else {
                            checking = false
                        }
                    }
                }

                fun checkLogin(view: WebView, url: String) {
                    val signedIn = url.contains("discord.com/channels") || url.endsWith("/app")
                    if (!signedIn || checking || tokenReceived) return
                    checking = true
                    attempts = 0
                    readToken(view)
                }

                webViewClient = object : WebViewClient() {
                    override fun doUpdateVisitedHistory(view: WebView, url: String, isReload: Boolean) {
                        super.doUpdateVisitedHistory(view, url, isReload)
                        checkLogin(view, url)
                    }

                    override fun onPageFinished(view: WebView, url: String) {
                        super.onPageFinished(view, url)
                        checkLogin(view, url)
                    }
                }

                webView = this
                loadUrl("https://discord.com/login")
            }
        },
        onRelease = { it.destroy() }
    )

    TopAppBar(
        title = { Text(stringResource(R.string.action_login)) },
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

    BackHandler(enabled = webView?.canGoBack() == true) {
        webView?.goBack()
    }
}
