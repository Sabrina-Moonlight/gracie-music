package com.music.vivi.ui.screens.settings

import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.viewinterop.AndroidView
import com.music.lyricsify.Lyricsify
import com.music.vivi.R
import com.music.vivi.lyrics.LyricsifyLyricsProvider
import com.music.vivi.lyrics.LyricsifySession

/** Ventana para pasar la verificación de Lyricsify y guardar la sesión. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LyricsifyVerifySheet(
    onSessionChange: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current

        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        var webViewRef by remember { mutableStateOf<WebView?>(null) }
        var verified by remember { mutableStateOf(false) }

        fun saveSession(view: WebView, reason: String) {
            if (verified) return
            val cookieManager = CookieManager.getInstance()
            val baseCookie = cookieManager.getCookie(Lyricsify.BASE_URL).orEmpty()
            val pageCookie = view.url?.let { cookieManager.getCookie(it) }.orEmpty()
            val cookie = if (pageCookie.length > baseCookie.length) pageCookie else baseCookie
            val cookieKeys = cookie
                .split(";")
                .mapNotNull { it.trim().substringBefore("=", missingDelimiterValue = "").takeIf(String::isNotBlank) }
                .joinToString(",")
            timber.log.Timber.tag("Lyricsify").d(
                "saveSession(%s) title='%s' url='%s' cookies=[%s]",
                reason,
                view.title.orEmpty(),
                view.url.orEmpty(),
                cookieKeys,
            )
            verified = true
            cookieManager.flush()
            onSessionChange(
                LyricsifyLyricsProvider.encodeSession(
                    LyricsifySession(
                        cookie = cookie,
                        userAgent = view.settings.userAgentString,
                        expired = false,
                    )
                )
            )
            onDismiss()
            Toast.makeText(
                context,
                context.getString(R.string.lyricsify_verify_success),
                Toast.LENGTH_SHORT,
            ).show()
        }

        DisposableEffect(Unit) {
            onDispose {
                webViewRef?.stopLoading()
                webViewRef?.loadUrl("about:blank")
                webViewRef?.destroy()
                webViewRef = null
            }
        }

        ModalBottomSheet(
            onDismissRequest = { onDismiss() },
            sheetState = sheetState,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(540.dp),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 8.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = stringResource(R.string.lyricsify_verify_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TextButton(
                            onClick = { webViewRef?.let { saveSession(it, "manual") } },
                        ) {
                            Text(stringResource(android.R.string.ok))
                        }
                        androidx.compose.material3.IconButton(onClick = { onDismiss() }) {
                            Icon(
                                painter = painterResource(R.drawable.close),
                                contentDescription = stringResource(R.string.close),
                            )
                        }
                    }
                }
                Text(
                    text = stringResource(R.string.lyricsify_verify_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                )
                AndroidView(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    factory = { ctx ->
                        val cookieManager = CookieManager.getInstance()
                        cookieManager.setAcceptCookie(true)
                        WebView(ctx).apply {
                            layoutParams = ViewGroup.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT,
                            )
                            settings.javaScriptEnabled = true
                            settings.domStorageEnabled = true
                            settings.databaseEnabled = true
                            settings.loadWithOverviewMode = true
                            settings.useWideViewPort = true
                            settings.setSupportZoom(true)
                            settings.builtInZoomControls = true
                            settings.displayZoomControls = false
                            cookieManager.setAcceptThirdPartyCookies(this, true)
                            webChromeClient = android.webkit.WebChromeClient()
                            setOnTouchListener { v, event ->
                                when (event.action) {
                                    android.view.MotionEvent.ACTION_DOWN,
                                    android.view.MotionEvent.ACTION_MOVE ->
                                        v.parent?.requestDisallowInterceptTouchEvent(true)
                                    android.view.MotionEvent.ACTION_UP,
                                    android.view.MotionEvent.ACTION_CANCEL ->
                                        v.parent?.requestDisallowInterceptTouchEvent(false)
                                }
                                false
                            }
                            webViewClient = WebViewClient()
                            loadUrl(Lyricsify.VERIFY_URL)
                            webViewRef = this
                        }
                    },
                )
            }
        }
}
