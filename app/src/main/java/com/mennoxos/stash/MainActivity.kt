package com.mennoxos.stash

import android.app.PictureInPictureParams
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import android.util.Rational
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mennoxos.stash.ui.nav.AppRoot
import com.mennoxos.stash.ui.theme.StashTheme

class MainActivity : ComponentActivity() {

    /** Set by the scene player while a video plays, so leaving the app goes picture-in-picture. */
    var pipAspect: Rational? = null
        set(value) {
            field = value
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && hasPip()) {
                // Android 12+: enter PiP automatically (smooth animation) only while a video plays.
                runCatching {
                    setPictureInPictureParams(
                        PictureInPictureParams.Builder()
                            .setAspectRatio(clampAspect(value ?: Rational(16, 9)))
                            .setAutoEnterEnabled(value != null)
                            .setSeamlessResizeEnabled(true)
                            .build(),
                    )
                }
            }
        }

    private fun hasPip() = packageManager.hasSystemFeature("android.software.picture_in_picture")

    var inPip by mutableStateOf(false)
        private set

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        val container = StashApp.container
        setContent {
            val settings by container.settings.collectAsStateWithLifecycle()
            StashTheme(settings) {
                AppRoot(activity = this)
            }
        }
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        val aspect = pipAspect ?: return
        // Android 12+ enters on its own (auto-enter); older versions need the explicit call.
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S && hasPip()) {
            runCatching {
                enterPictureInPictureMode(PictureInPictureParams.Builder().setAspectRatio(clampAspect(aspect)).build())
            }
        }
    }

    override fun onPictureInPictureModeChanged(isInPictureInPictureMode: Boolean, newConfig: Configuration) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        inPip = isInPictureInPictureMode
    }

    private fun clampAspect(r: Rational): Rational {
        val v = r.toFloat()
        return when {
            v > 2.39f -> Rational(239, 100)
            v < 1 / 2.39f -> Rational(100, 239)
            else -> r
        }
    }
}
