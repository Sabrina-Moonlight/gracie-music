/**
 * Gracie Music Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.gracie.music

import com.music.lastfm.LastFM
import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import android.widget.Toast
import androidx.datastore.preferences.core.edit
import org.json.JSONObject
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.disk.DiskCache
import coil3.disk.directory
import coil3.memory.MemoryCache
import coil3.request.allowHardware
import coil3.request.crossfade
import com.music.innertube.YouTube
import com.music.innertube.models.IpVersion
import com.music.innertube.models.YouTubeLocale
import com.music.kugou.KuGou
import com.gracie.music.constants.*
import com.gracie.music.di.ApplicationScope
import com.gracie.music.extensions.toEnum
import com.gracie.music.extensions.toInetSocketAddress
import com.gracie.music.utils.CrashHandler
import com.gracie.music.utils.InnerTubeXPlayer
import com.gracie.music.utils.cipher.CipherDeobfuscator
import com.gracie.music.utils.dataStore
import com.gracie.music.utils.get
import com.gracie.music.utils.normalizeDataSyncId
import com.gracie.music.utils.reportException
import com.gracie.music.ui.utils.isDataSaverEnabled
import dagger.hilt.android.HiltAndroidApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import okhttp3.Credentials
import timber.log.Timber
import java.net.Authenticator
import java.net.PasswordAuthentication
import java.net.Proxy
import java.util.Locale
import javax.inject.Inject

@HiltAndroidApp
class App : Application(), SingletonImageLoader.Factory {


    @Inject
    @ApplicationScope
    lateinit var applicationScope: CoroutineScope

    @Inject
    lateinit var localMusicRepository: com.gracie.music.localmedia.LocalMusicRepository

    @Inject
    lateinit var musicDatabase: dagger.Lazy<com.gracie.music.db.MusicDatabase>

    /** MB de caché de imágenes Coil; se actualiza al observar ajustes (evita runBlocking en newImageLoader). */
    @Volatile
    private var imageDiskCacheMb: Int? = null

    override fun onCreate() {
        super.onCreate()
        context = this

        // En el proceso :crash solo se muestra la pantalla de error; no se arranca nada más
        if (isCrashProcess()) {
            if ((applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) != 0) {
                Timber.plant(Timber.DebugTree())
            }
            return
        }

        // Calienta los ajustes (DataStore) en segundo plano: así las lecturas que esperan
        // (DataStore.get) no pasan del límite de 1,5 s ni devuelven valores por defecto por error.
        applicationScope.launch(Dispatchers.IO) {
            runCatching {
                val prefs = dataStore.data.first()
                imageDiskCacheMb = prefs[MaxImageCacheSizeKey] ?: 512
            }
        }

        // Install crash handler first
        CrashHandler.install(this)

        // Initialize InnerTubeX stream extractor
        InnerTubeXPlayer.initialize(this)

        // Initialize cipher deobfuscator for WEB_REMIX streaming
        CipherDeobfuscator.initialize(this)

        if ((applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) != 0) {
            Timber.plant(Timber.DebugTree())
        }

        // تهيئة إعدادات التطبيق عند الإقلاع
        applicationScope.launch {
            LastFM.initialize(
                apiKey = BuildConfig.LASTFM_API_KEY,
                secret = BuildConfig.LASTFM_SECRET,
            )
            initializeSettings()
            observeSettingsChanges()
        }

        // Música local: carga la lista guardada para que la pestaña salga llena al instante
        applicationScope.launch(Dispatchers.IO) {
            runCatching { localMusicRepository.warmUp() }
        }

        // Limpieza diferida: no compite con la primera pantalla ni con la cola.
        applicationScope.launch(Dispatchers.IO) {
            delay(STARTUP_SYNC_DELAY_MS)
            runCatching {
                java.io.File(filesDir, "voice_model").deleteRecursively()
                java.io.File(cacheDir, "voice_align").deleteRecursively()
                // Caché de imágenes antigua (ahora vive en filesDir)
                java.io.File(cacheDir, "coil").deleteRecursively()
            }
            runCatching {
                com.gracie.music.utils.PlaylistCovers.rescueFromCache(this@App, musicDatabase.get())
            }
        }

        // Prepara el motor de reproducción en segundo plano. Espera a que la app termine de abrirse:
        // crea un WebView en el hilo principal y, hecho al arrancar, trababa la pantalla de inicio.
        // Si se reproduce algo antes, el motor se prepara en ese momento.
        applicationScope.launch(Dispatchers.IO) {
            delay(PREWARM_DELAY_MS)
            runCatching { InnerTubeXPlayer.prewarm() }
        }
    }

    private fun isCrashProcess(): Boolean {
        val processName = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            getProcessName()
        } else {
            try {
                val pid = android.os.Process.myPid()
                val am = getSystemService(Context.ACTIVITY_SERVICE) as? android.app.ActivityManager
                am?.runningAppProcesses?.firstOrNull { it.pid == pid }?.processName
            } catch (_: Exception) {
                null
            }
        }
        return processName?.endsWith(":crash") == true
    }

    private suspend fun initializeSettings() {
        val settings = dataStore.data.first()
        val locale = Locale.getDefault()
        val languageTag = locale.language

        YouTube.locale = YouTubeLocale(
            gl = settings[ContentCountryKey]?.takeIf { it != SYSTEM_DEFAULT && it != "system" }
                ?: locale.country.takeIf { it in CountryCodeToName }
                ?: "US",
            hl = settings[ContentLanguageKey]?.takeIf { it != SYSTEM_DEFAULT && it != "system" }
                ?: locale.language.takeIf { it in LanguageCodeToName }
                ?: languageTag.takeIf { it in LanguageCodeToName }
                ?: "en"
        )

        if (languageTag == "zh-TW") {
            KuGou.useTraditionalChinese = true
        }

        if (settings[ProxyEnabledKey] == true) {
            val username = settings[ProxyUsernameKey].orEmpty()
            val password = settings[ProxyPasswordKey].orEmpty()
            val type = settings[ProxyTypeKey].toEnum(defaultValue = Proxy.Type.HTTP)

            if (username.isNotEmpty() || password.isNotEmpty()) {
                if (type == Proxy.Type.HTTP) {
                    YouTube.proxyAuth = Credentials.basic(username, password)
                } else {
                    Authenticator.setDefault(object : Authenticator() {
                        override fun getPasswordAuthentication(): PasswordAuthentication =
                            PasswordAuthentication(username, password.toCharArray())
                    })
                }
            }
            try {
                settings[ProxyUrlKey]?.let {
                    YouTube.proxy = Proxy(type, it.toInetSocketAddress())
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    Toast.makeText(this@App, getString(R.string.failed_to_parse_proxy), Toast.LENGTH_SHORT).show()
                }
                reportException(e)
            }
        }

        YouTube.useLoginForBrowse = settings[UseLoginForBrowse] ?: true
        YouTube.ipVersion = settings[IpVersionKey]?.toEnum(defaultValue = IpVersion.IPV4) ?: IpVersion.IPV4
        isDataSaverEnabled = settings[DataSaverKey] ?: false

        val channel = NotificationChannel(
            "updates",
            getString(R.string.update_channel_name),
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = getString(R.string.update_channel_desc)
        }
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(channel)
    }

    private fun observeSettingsChanges() {
        applicationScope.launch(Dispatchers.IO) {
            dataStore.data
                .map { it[VisitorDataKey] }
                .distinctUntilChanged()
                .collect { visitorData ->
                    YouTube.visitorData = visitorData?.takeIf { it != "null" }
                        ?: YouTube.visitorData().getOrNull()?.also { newVisitorData ->
                            dataStore.edit { settings ->
                                settings[VisitorDataKey] = newVisitorData
                            }
                        }
                }
        }

        applicationScope.launch(Dispatchers.IO) {
            dataStore.data
                .map { it[DataSyncIdKey] }
                .distinctUntilChanged()
                .collect { dataSyncId ->
                    YouTube.dataSyncId = normalizeDataSyncId(dataSyncId)
                }
        }

        YouTube.onCookieChanged = { updatedCookie ->
            applicationScope.launch(Dispatchers.IO) {
                dataStore.edit { preferences ->
                    preferences[InnerTubeCookieKey] = updatedCookie
                }
            }
        }

        YouTube.onVisitorCookieChanged = { updatedVisitorCookie ->
            applicationScope.launch(Dispatchers.IO) {
                dataStore.edit { preferences ->
                    preferences[VisitorCookieKey] = updatedVisitorCookie
                }
            }
        }

        applicationScope.launch(Dispatchers.IO) {
            dataStore.data
                .map { it[VisitorCookieKey] }
                .distinctUntilChanged()
                .collect { visitorCookie ->
                    YouTube.visitorCookie = visitorCookie
                }
        }

        applicationScope.launch(Dispatchers.IO) {
            dataStore.data
                .map { it[InnerTubeCookieKey] }
                .distinctUntilChanged()
                .collect { cookie ->
                    try {
                        YouTube.cookie = cookie
                    } catch (e: Exception) {
                        Timber.e(e, "Could not parse cookie. Clearing existing cookie.")
                        forgetAccount(this@App)
                    }
                }
        }

        applicationScope.launch(Dispatchers.IO) {
            dataStore.data
                .map { Triple(it[ContentCountryKey], it[ContentLanguageKey], it[AppLanguageKey]) }
                .distinctUntilChanged()
                .collect { (contentCountry, contentLanguage, appLanguage) ->
                    val systemLocale = Locale.getDefault()
                    val effectiveAppLocale = appLanguage
                        ?.takeUnless { it == SYSTEM_DEFAULT }
                        ?.let { Locale.forLanguageTag(it) }
                        ?: systemLocale

                    val previousGl = YouTube.locale.gl
                    val newGl = contentCountry?.takeIf { it != SYSTEM_DEFAULT && it != "system" }
                        ?: effectiveAppLocale.country.takeIf { it in CountryCodeToName }
                        ?: systemLocale.country.takeIf { it in CountryCodeToName }
                        ?: "US"
                    val newHl = contentLanguage?.takeIf { it != SYSTEM_DEFAULT && it != "system" }
                        ?: effectiveAppLocale.toLanguageTag().takeIf { it in LanguageCodeToName }
                        ?: effectiveAppLocale.language.takeIf { it in LanguageCodeToName }
                        ?: "en"

                    YouTube.locale = YouTubeLocale(gl = newGl, hl = newHl)

                    // Si cambia el país, se renueva visitorData para que los resultados sean los de ese país
                    if (previousGl != newGl) {
                        YouTube.refreshVisitorData().onSuccess { newVisitorData ->
                            dataStore.edit { prefs ->
                                prefs[VisitorDataKey] = newVisitorData
                            }
                        }
                    }
                }
        }

        applicationScope.launch(Dispatchers.IO) {
            dataStore.data
                .map { it[IpVersionKey] }
                .distinctUntilChanged()
                .collect { ipVersion ->
                    YouTube.ipVersion = ipVersion?.toEnum(defaultValue = IpVersion.IPV4) ?: IpVersion.IPV4
                }
        }

        // New release alerts were removed: cancel the old periodic job left on devices that had it.
        androidx.work.WorkManager.getInstance(this).cancelUniqueWork("NewReleaseCheckWork")

        applicationScope.launch(Dispatchers.IO) {
            dataStore.data
                .map { it[DataSaverKey] ?: false }
                .distinctUntilChanged()
                .collect { enabled ->
                    isDataSaverEnabled = enabled
                }
        }

        applicationScope.launch(Dispatchers.IO) {
            dataStore.data
                .map { it[MaxImageCacheSizeKey] ?: 512 }
                .distinctUntilChanged()
                .collect { size ->
                    imageDiskCacheMb = size
                }
        }
    }

    override fun newImageLoader(context: PlatformContext): ImageLoader {
        return ImageLoader.Builder(this).apply {
            crossfade(true)
            // Carátulas nítidas según el tamaño en pantalla y la red
            components {
                add(com.gracie.music.utils.ArtworkQualityInterceptor(this@App))
            }
            allowHardware(Build.VERSION.SDK_INT >= Build.VERSION_CODES.P)
            // Memory cache for fast image loading (prevents network requests on recomposition)
            memoryCache {
                MemoryCache.Builder()
                    .maxSizePercent(context, 0.25)
                    .build()
            }
            // La caché de disco se crea de forma diferida (fuera del hilo principal):
            // así no se bloquea la primera imagen leyendo los ajustes.
            diskCache {
                // Valor mantenido por observeSettingsChanges; sin runBlocking en el hilo de Coil.
                val cacheSize = imageDiskCacheMb ?: dataStore.get(MaxImageCacheSizeKey, 512)
                if (cacheSize == 0) {
                    null
                } else {
                    DiskCache.Builder()
                        // En filesDir: en cacheDir Android la vacía y las carátulas se volvían a descargar
                        .directory(filesDir.resolve("coil"))
                        .maxSizeBytes(cacheSize * 1024 * 1024L)
                        .build()
                }
            }
        }.build()
    }

    companion object {
        // Orden de arranque: primero la pantalla elegida; lo demás entra por turnos (ms)
        private const val PREWARM_DELAY_MS = 3_000L
        const val STARTUP_EXTRAS_DELAY_MS = 5_000L
        const val STARTUP_SYNC_DELAY_MS = 8_000L

        lateinit var context: Context
            private set

        val applicationScope: CoroutineScope
            get() = (context as App).applicationScope

        suspend fun forgetAccount(context: Context) {
            if (BuildConfig.DEBUG) Timber.d("forgetAccount: Starting logout process")

            // Clear DataStore preferences
            if (BuildConfig.DEBUG) Timber.d("forgetAccount: Clearing DataStore preferences")
            context.dataStore.edit { settings ->
                settings.remove(InnerTubeCookieKey)
                settings.remove(PendingYtLikesKey) // belong to the account being closed
                settings.remove(VisitorCookieKey)
                settings.remove(VisitorDataKey)
                settings.remove(DataSyncIdKey)
                settings.remove(AccountNameKey)
                settings.remove(AccountEmailKey)
                settings.remove(AccountChannelHandleKey)
            }
            if (BuildConfig.DEBUG) Timber.d("forgetAccount: DataStore preferences cleared")

            // Immediately clear YouTube object's auth state
            if (BuildConfig.DEBUG) Timber.d("forgetAccount: Clearing YouTube object auth state")
            if (BuildConfig.DEBUG) Timber.d("forgetAccount: Before")
            YouTube.cookie = null
            YouTube.visitorCookie = null
            YouTube.visitorData = null
            YouTube.dataSyncId = null
            if (BuildConfig.DEBUG) Timber.d("forgetAccount: After")

            // Clear WebView cookies to prevent auto-relogin
            if (BuildConfig.DEBUG) Timber.d("forgetAccount: Clearing WebView CookieManager")
            withContext(Dispatchers.Main) {
                android.webkit.CookieManager.getInstance().apply {
                    removeAllCookies { removed ->
                        if (BuildConfig.DEBUG) Timber.d("forgetAccount: CookieManager.removeAllCookies callback: removed=$removed")
                    }
                    flush()
                }
            }
            if (BuildConfig.DEBUG) Timber.d("forgetAccount: Logout process complete")
        }
    }
}
