package id.applock.gate

import android.app.Activity
import android.app.KeyguardManager
import android.content.Intent
import android.hardware.biometrics.BiometricPrompt
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Bundle
import android.os.CancellationSignal
import android.os.PowerManager
import android.view.WindowManager
import id.applock.R
import id.applock.core.AppPreferences
import id.applock.core.DeviceBiometrics
import id.applock.core.LockSession
import id.applock.core.Pin
import id.applock.ui.LockScreen
import id.applock.ui.PinForm
import id.applock.ui.pinScreen
import id.applock.ui.refreshCooldown
import id.applock.ui.setupWindow

class LockActivity : Activity() {
    private val preferences by lazy { AppPreferences(this) }
    private val biometrics by lazy { DeviceBiometrics(this) }
    private var target = ""
    private var generation = -1L
    private var pinVisible = false
    private var autoStarted = false
    private var started = false
    private var bridgeVisible = false
    private var focus: AudioFocusRequest? = null
    private var authentication: CancellationSignal? = null
    private var lockScreen: LockScreen? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setupWindow()
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        readChallenge(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        readChallenge(intent)
    }

    private fun readChallenge(intent: Intent) {
        val next = intent.getStringExtra(EXTRA_PACKAGE).orEmpty()
        val nextGeneration = intent.getLongExtra(EXTRA_GENERATION, -1L)
        if (next == target && nextGeneration == generation && lockScreen != null) return
        cancelBiometrics()
        target = next
        generation = nextGeneration
        autoStarted = false
        if (isProtected()) showGate() else finish()
    }

    private fun isProtected() =
        target.isNotEmpty() && target in preferences.selected && !LockSession.isUnlocked(target) && Pin.isSet(this)

    private fun isInteractive() = getSystemService(PowerManager::class.java).isInteractive &&
        !getSystemService(KeyguardManager::class.java).isKeyguardLocked

    override fun onStart() {
        super.onStart()
        started = true
    }

    override fun onResume() {
        super.onResume()
        if (!isProtected()) {
            finish()
            return
        }
        if (!isInteractive()) return
        if (generation != LockSession.generation) {
            generation = LockSession.generation
            autoStarted = false
            showGate()
        }
        bridgeVisible = true
        GateBridge.onActivityShown?.invoke(target)
        val audio = getSystemService(AudioManager::class.java)
        focus = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
            .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).build())
            .build()
            .also { audio.requestAudioFocus(it) }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        val requested = intent.getBooleanExtra(EXTRA_BIOMETRIC, false)
        if (hasFocus && !autoStarted && !pinVisible &&
            (requested || preferences.automaticBiometrics) && canAuthenticate()
        ) {
            autoStarted = true
            window.decorView.post { if (hasWindowFocus() && !pinVisible) promptBiometrics() }
        }
    }

    override fun onPause() {
        focus?.let { getSystemService(AudioManager::class.java).abandonAudioFocusRequest(it) }
        focus = null
        super.onPause()
    }

    override fun onStop() {
        started = false
        cancelBiometrics()
        if (bridgeVisible) {
            bridgeVisible = false
            GateBridge.onActivityHidden?.invoke()
        }
        super.onStop()
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        finish()
    }

    @Suppress("DEPRECATION")
    private fun targetLabel(): String = runCatching {
        packageManager.getApplicationInfo(target, 0).loadLabel(packageManager).toString()
    }.getOrDefault("Aplikasi")

    private fun showGate() {
        pinVisible = false
        val screen = LockScreen(
            this,
            targetLabel(),
            if (canAuthenticate()) "Gunakan " + biometrics.methodName else null,
            onPin = ::showPin,
            onBiometric = {
                autoStarted = true
                promptBiometrics()
            },
            onHome = ::goHome
        )
        lockScreen = screen
        setContentView(screen.content)
    }

    private fun showPin() {
        if (isFinishing || !isProtected()) return
        autoStarted = true
        cancelBiometrics()
        pinVisible = true
        lateinit var form: PinForm
        form = PinForm(this, "Masukkan PIN", targetLabel()) { pin ->
            if (isCurrentChallenge()) {
                if (Pin.check(this, pin)) unlock() else form.refreshCooldown(showWrong = true)
            }
        }
        setContentView(pinScreen(form, ::showGate))
        form.refreshCooldown()
    }

    private fun canAuthenticate() = biometrics.canAuthenticate(preferences.allowFaceUnlock)

    private fun promptBiometrics() {
        if (!isCurrentChallenge() || authentication != null || !canAuthenticate()) return
        val signal = CancellationSignal().also { authentication = it }
        val prompt = BiometricPrompt.Builder(this)
            .setTitle("Buka %s".format(targetLabel()))
            .setAllowedAuthenticators(biometrics.authenticators(preferences.allowFaceUnlock))
            .setConfirmationRequired(false)
            .setNegativeButton("Gunakan PIN", mainExecutor) { _, _ ->
                if (authentication === signal) showPin()
            }
            .build()
        prompt.authenticate(signal, mainExecutor, object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                if (authentication !== signal) return
                authentication = null
                unlock()
            }

            override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                if (authentication !== signal) return
                authentication = null
                when (errorCode) {
                    BiometricPrompt.BIOMETRIC_ERROR_CANCELED, BiometricPrompt.BIOMETRIC_ERROR_USER_CANCELED -> Unit
                    else -> lockScreen?.showFeedback(getString(R.string.biometrics_unavailable))
                }
            }
        })
    }

    private fun cancelBiometrics() {
        val previous = authentication
        authentication = null
        previous?.cancel()
    }

    private fun isCurrentChallenge() = started && !isFinishing && isInteractive() &&
        generation == LockSession.generation && isProtected()

    private fun unlock() {
        if (!isCurrentChallenge()) return
        LockSession.unlock(target)
        finish()
    }

    @Deprecated("Handled by the platform Back action.")
    override fun onBackPressed() {
        if (pinVisible) showGate() else goHome()
    }

    private fun goHome() {
        startActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        finish()
    }

    companion object {
        const val EXTRA_PACKAGE = "id.applock.extra.PACKAGE"
        const val EXTRA_GENERATION = "id.applock.extra.GENERATION"
        const val EXTRA_BIOMETRIC = "id.applock.extra.BIOMETRIC"
    }
}
