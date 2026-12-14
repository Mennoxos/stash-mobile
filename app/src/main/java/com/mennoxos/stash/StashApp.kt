package com.mennoxos.stash

import android.app.Application
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.disk.DiskCache
import coil.memory.MemoryCache
import com.mennoxos.stash.data.AppSettings
import com.mennoxos.stash.data.Prefs
import com.mennoxos.stash.data.ServerConfig
import com.mennoxos.stash.data.SocialRepository
import com.mennoxos.stash.data.StashClient
import com.mennoxos.stash.data.StashRepository
import com.mennoxos.stash.data.StatsRepository
import com.mennoxos.stash.player.PlaybackReporter
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull

/** App-wide singletons. Small enough that a DI framework would be more code than it saves. */
class AppContainer(app: Application) {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    val prefs = Prefs(app)
    val client = StashClient()
    val repo = StashRepository(client)
    val stats = StatsRepository(repo)
    val social = SocialRepository(repo)
    val reporter = PlaybackReporter(repo, stats, scope)

    /** Matte Stash settings saved on the server, used when "Follow Matte Stash" is on. */
    val matteServer = MutableStateFlow<JsonObject?>(null)

    /** The saved server; the client is configured before a value is published, so screens never race it. */
    val server: StateFlow<ServerConfig?> = prefs.server
        .onEach { cfg ->
            client.configure(cfg)
            if (cfg.isSet) refreshServerPlugins()
        }
        .stateIn(scope, SharingStarted.Eagerly, null)

    /** Local settings with the server's Matte look applied on top when following it. */
    val settings: StateFlow<AppSettings> = combine(prefs.settings, matteServer) { local, matte ->
        if (!local.followMatte || matte == null) local else local.withMatte(matte)
    }.stateIn(scope, SharingStarted.Eagerly, AppSettings())

    fun refreshServerPlugins() {
        scope.launch {
            runCatching { matteServer.value = repo.pluginConfig("matte-stash") }
            runCatching { stats.detect() }
        }
    }
}

private fun AppSettings.withMatte(m: JsonObject): AppSettings {
    fun s(k: String) = (m[k] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()
    fun b(k: String) = (m[k] as? JsonPrimitive)?.booleanOrNull
    fun i(k: String) = (m[k] as? JsonPrimitive)?.intOrNull
    return copy(
        palette = s("palette").ifEmpty { palette },
        accent = s("accent").ifEmpty { accent },
        density = s("density").ifEmpty { density },
        fontStyle = s("fontStyle").ifEmpty { fontStyle },
        reduceMotion = b("reduceMotion") ?: reduceMotion,
        showSceneDate = b("showSceneDate") ?: showSceneDate,
        showCardDetails = b("showSceneDetails") ?: showCardDetails,
        blurStrength = i("blurStrength")?.takeIf { it > 0 } ?: blurStrength,
    )
}

class StashApp : Application(), ImageLoaderFactory {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        instance = this
        container = AppContainer(this)
    }

    override fun newImageLoader(): ImageLoader = ImageLoader.Builder(this)
        .okHttpClient(container.client.http)
        .memoryCache { MemoryCache.Builder(this).maxSizePercent(0.25).build() }
        .diskCache { DiskCache.Builder().directory(cacheDir.resolve("images")).maxSizeBytes(300L * 1024 * 1024).build() }
        .crossfade(true)
        .respectCacheHeaders(false)
        .build()

    companion object {
        lateinit var instance: StashApp
            private set
        val container get() = instance.container
    }
}
