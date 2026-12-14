package com.mennoxos.stash.downloads

import android.Manifest
import android.app.DownloadManager
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import androidx.core.content.ContextCompat
import com.mennoxos.stash.data.Scene
import com.mennoxos.stash.data.StashClient
import com.mennoxos.stash.redgifs.RedGifsClient
import com.mennoxos.stash.redgifs.RgGif
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Saves clips to the phone's Movies/Stash folder with the system DownloadManager, so downloads
 * keep going in the background, show in the notification shade and appear in the gallery.
 * Remembers what was downloaded (by feed key) so the UI can show it.
 */
class Downloads(private val context: Context, private val stash: StashClient, private val redgifs: RedGifsClient) {
    private val prefs = context.getSharedPreferences("downloads", Context.MODE_PRIVATE)
    private val _done = MutableStateFlow(prefs.getStringSet(KEY, emptySet()).orEmpty().toSet())

    /** Keys ("rg:<id>", "scene:<id>") of everything this phone has downloaded. */
    val downloaded: StateFlow<Set<String>> = _done

    /** Android 9 and older need storage permission to write to a shared folder. */
    val needsPermission: Boolean
        get() = Build.VERSION.SDK_INT < Build.VERSION_CODES.Q &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED

    /**
     * Downloads a RedGifs clip in HD. Asks RedGifs for fresh links first, since the ones in the feed
     * may have expired. Returns the file name.
     */
    suspend fun redGifs(gif: RgGif): String {
        val fresh = runCatching { redgifs.gif(gif.id) }.getOrNull() ?: gif
        val url = fresh.urls.hd ?: fresh.urls.sd ?: throw IllegalStateException("This clip has no video to save")
        val who = fresh.userName?.takeIf { it.isNotBlank() } ?: "redgifs"
        val name = safe("${who}_${fresh.id}") + ".mp4"
        enqueue(url, "RedGifs/$name", "RedGifs · @$who", mapOf("User-Agent" to RedGifsClient.USER_AGENT, "Referer" to "https://www.redgifs.com/"))
        mark("rg:" + gif.id)
        return name
    }

    /** Downloads a Stash scene's original file (authenticated with the API key). */
    fun scene(scene: Scene): String {
        val url = stash.resolve(scene.paths.stream) ?: throw IllegalStateException("This scene has no file to save")
        val ext = scene.file?.basename?.substringAfterLast('.', "mp4")?.takeIf { it.length in 2..4 } ?: "mp4"
        val name = safe(scene.displayTitle).take(80) + "_" + scene.id + "." + ext
        val headers = buildMap {
            put("User-Agent", "StashMobile/0.1 (Android)")
            stash.server.apiKey.takeIf { it.isNotBlank() }?.let { put("ApiKey", it) }
        }
        enqueue(url, "Scenes/$name", scene.displayTitle, headers)
        mark("scene:" + scene.id)
        return name
    }

    private fun enqueue(url: String, path: String, title: String, headers: Map<String, String>) {
        val req = DownloadManager.Request(Uri.parse(url))
            .setTitle(title)
            .setDescription("Saving to Movies/Stash")
            .setMimeType("video/mp4")
            .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
            .setDestinationInExternalPublicDir(Environment.DIRECTORY_MOVIES, "Stash/$path")
        headers.forEach { (k, v) -> req.addRequestHeader(k, v) }
        @Suppress("DEPRECATION")
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) req.allowScanningByMediaScanner()
        val dm = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
        dm.enqueue(req)
    }

    private fun mark(key: String) {
        val next = _done.value + key
        _done.value = next
        prefs.edit().putStringSet(KEY, next).apply()
    }

    companion object {
        private const val KEY = "done"
        fun safe(s: String) = s.replace(Regex("[^A-Za-z0-9._ -]+"), "_").trim().ifEmpty { "clip" }
    }
}
