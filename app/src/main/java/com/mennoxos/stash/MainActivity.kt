package com.mennoxos.stash

import android.app.PictureInPictureParams
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import android.util.Rational
import android.app.KeyguardManager
import android.content.Intent
import android.hardware.biometrics.BiometricManager
import android.hardware.biometrics.BiometricPrompt
import android.os.CancellationSignal
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.withResumed
import com.mennoxos.stash.ui.screens.LockScreen
import kotlinx.coroutines.launch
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

    /** A page asked for from a launcher shortcut ("shorts", "random", "queue", "organize"); AppRoot opens it. */
    var pendingRoute by mutableStateOf<String?>(null)

    /** App lock: true while the lock screen covers the app. */
    var locked by mutableStateOf(false)
        private set
    private var stoppedAt = 0L
    private var authenticating = false
    private var firstStart = true

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        val container = StashApp.container
        pendingRoute = intent?.getStringExtra("route")
        // A cold start with the lock on: cover the app before the first frame shows anything.
        lifecycleScope.launch {
            if (container.prefs.currentSettings().appLock && savedInstanceState == null) { locked = true; withResumed { unlock() } }
        }
        lifecycleScope.launch {
            container.settings.collect { s ->
                if (s.hideInRecents) window.setFlags(WindowManager.LayoutParams.FLAG_SECURE, WindowManager.LayoutParams.FLAG_SECURE)
                else window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                if (Build.VERSION.SDK_INT >= 33) setRecentsScreenshotEnabled(!s.hideInRecents)
                if (!s.appLock) locked = false
            }
        }
        setContent {
            val settings by container.settings.collectAsStateWithLifecycle()
            StashTheme(settings) {
                Box(Modifier.fillMaxSize()) {
                    AppRoot(activity = this@MainActivity)
                    AnimatedVisibility(locked, enter = fadeIn(), exit = fadeOut(tween(300)) + scaleOut(targetScale = 1.08f)) {
                        LockScreen(onUnlock = { unlock() })
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        intent.getStringExtra("route")?.let { pendingRoute = it }
    }

    override fun onStart() {
        super.onStart()
        val first = firstStart
        firstStart = false
        if (first || authenticating) return
        // Coming back after more than a minute away (not from picture-in-picture): lock again.
        if (StashApp.container.settings.value.appLock && System.currentTimeMillis() - stoppedAt > LOCK_AFTER_MS) {
            locked = true
            unlock()
        }
    }

    override fun onStop() {
        super.onStop()
        if (!authenticating) stoppedAt = System.currentTimeMillis()
    }

    private val confirmCredential = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        authenticating = false
        if (r.resultCode == RESULT_OK) locked = false
    }

    /** Shows the system's fingerprint / face / screen lock prompt. A phone with no screen lock can't be locked. */
    fun unlock() {
        if (authenticating) return
        val km = getSystemService(KEYGUARD_SERVICE) as KeyguardManager
        if (!km.isDeviceSecure) { locked = false; return }
        authenticating = true
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val b = BiometricPrompt.Builder(this).setTitle("Unlock Stash")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                b.setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_WEAK or BiometricManager.Authenticators.DEVICE_CREDENTIAL)
            } else {
                @Suppress("DEPRECATION") b.setDeviceCredentialAllowed(true)
            }
            runCatching {
                b.build().authenticate(CancellationSignal(), mainExecutor, object : BiometricPrompt.AuthenticationCallback() {
                    override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult?) { authenticating = false; locked = false }
                    override fun onAuthenticationError(errorCode: Int, errString: CharSequence?) { authenticating = false }
                })
            }.onFailure { authenticating = false; locked = false }
        } else {
            @Suppress("DEPRECATION")
            val i = km.createConfirmDeviceCredentialIntent("Unlock Stash", null)
            if (i == null) { authenticating = false; locked = false } else confirmCredential.launch(i)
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

    private companion object { const val LOCK_AFTER_MS = 60_000L }

    private fun clampAspect(r: Rational): Rational {
        val v = r.toFloat()
        return when {
            v > 2.39f -> Rational(239, 100)
            v < 1 / 2.39f -> Rational(100, 239)
            else -> r
        }
    }
}
