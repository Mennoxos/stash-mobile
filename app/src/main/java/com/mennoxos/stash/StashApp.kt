package com.mennoxos.stash

import android.app.Application
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.disk.DiskCache
import coil.memory.MemoryCache
import com.mennoxos.stash.data.AppSettings
import com.mennoxos.stash.data.Prefs
import com.mennoxos.stash.data.ServerConfig
import com.mennoxos.stash.data.StashClient
import com.mennoxos.stash.data.StashRepository
import com.mennoxos.stash.downloads.Downloads
import com.mennoxos.stash.player.PlaybackReporter
import com.mennoxos.stash.redgifs.RedGifsClient
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn

/** App-wide singletons. Small enough that a DI framework would be more code than it saves. */
class AppContainer(app: Application) {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    val prefs = Prefs(app)
    val client = StashClient()
    val repo = StashRepository(client)
    val edit = com.mennoxos.stash.data.EditRepository(client)
    val redgifs = RedGifsClient(client.http)
    val downloads = Downloads(app, client, redgifs)
    val heat = com.mennoxos.stash.data.HeatRepository(app, repo)
    val reporter = PlaybackReporter(repo, scope)
    val ratings = com.mennoxos.stash.ratings.RatingsRepository(client, scope)
    val queue = com.mennoxos.stash.data.WatchQueue(app)

    /** The saved server; the client is configured before a value is published, so screens never race it. */
    val server: StateFlow<ServerConfig?> = prefs.server
        .onEach { cfg ->
            client.configure(cfg)
            queue.useServer(cfg.url)
        }
        .stateIn(scope, SharingStarted.Eagerly, null)

    val settings: StateFlow<AppSettings> = prefs.settings.stateIn(scope, SharingStarted.Eagerly, AppSettings())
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
