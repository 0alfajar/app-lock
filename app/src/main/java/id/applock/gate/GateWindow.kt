package id.applock.gate

import android.accessibilityservice.AccessibilityService
import android.app.KeyguardManager
import android.graphics.PixelFormat
import android.os.PowerManager
import android.util.Log
import android.view.ContextThemeWrapper
import android.view.KeyEvent
import android.view.WindowManager
import android.widget.FrameLayout
import id.applock.R
import id.applock.core.AppPreferences
import id.applock.core.DeviceBiometrics
import id.applock.core.LockSession
import id.applock.core.Pin
import id.applock.ui.LockScreen
import id.applock.ui.PinForm
import id.applock.ui.pinScreen
import id.applock.ui.refreshCooldown

internal class GateWindow(
    private val service: AccessibilityService,
    private val preferences: AppPreferences,
    private val openBiometrics: (String) -> Unit,
    private val goHome: () -> Unit
) {
    private val windowManager = service.getSystemService(WindowManager::class.java)
    private val theme = ContextThemeWrapper(service, R.style.Theme_AppLock)
    private val biometrics = DeviceBiometrics(service)
    private var container: FrameLayout? = null
    private var packageName = ""
    private var generation = -1L
    private var showingPin = false
    private var biometricPending = false

    private fun canUseBiometrics() = biometrics.canAuthenticate(preferences.allowFaceUnlock)

    fun show(target: String, tryAutomaticBiometrics: Boolean) {
        if (container != null && target == packageName && generation == LockSession.generation) return
        dismiss()
        packageName = target
        generation = LockSession.generation
        val frame = object : FrameLayout(theme) {
            override fun dispatchKeyEvent(event: KeyEvent): Boolean {
                if (event.keyCode != KeyEvent.KEYCODE_BACK) return super.dispatchKeyEvent(event)
                if (event.action == KeyEvent.ACTION_UP) {
                    if (showingPin) showLock() else goHome()
                }
                return true
            }
        }
        frame.isFocusableInTouchMode = true
        container = frame
        showLock()
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_SECURE,
            PixelFormat.OPAQUE
        ).apply {
            title = "App Lock"
            setFitInsetsTypes(0)
        }
        try {
            windowManager.addView(frame, params)
            frame.requestFocus()
        } catch (failure: WindowManager.BadTokenException) {
            Log.e("AppLock", "Accessibility window could not be attached", failure)
            container = null
            return
        }
        if (tryAutomaticBiometrics && preferences.automaticBiometrics && canUseBiometrics()) {
            frame.post { if (container === frame) requestBiometrics(frame) }
        }
    }

    private fun showLock() {
        val frame = container ?: return
        showingPin = false
        val screen = LockScreen(
            theme,
            targetLabel(),
            if (canUseBiometrics()) "Gunakan " + biometrics.methodName else null,
            onPin = { showPin() },
            onBiometric = { requestBiometrics(frame, userRequested = true) },
            onHome = goHome
        )
        frame.removeAllViews()
        frame.addView(screen.content, FrameLayout.LayoutParams(-1, -1))
    }

    private fun requestBiometrics(frame: FrameLayout, userRequested: Boolean = false) {
        if (biometricPending || !isCurrent(frame)) return
        biometricPending = true
        openBiometrics(packageName)
        frame.postDelayed({
            if (container === frame) {
                biometricPending = false
                if (userRequested && !showingPin) showPin("Dialog biometrik tidak terbuka. Gunakan PIN.")
            }
        }, 1200)
    }

    private fun showPin(message: String? = null) {
        val frame = container ?: return
        showingPin = true
        lateinit var form: PinForm
        form = PinForm(theme, "Masukkan PIN", targetLabel()) { pin ->
            if (isCurrent(frame)) {
                if (Pin.check(service, pin)) {
                    LockSession.unlock(packageName)
                    dismiss()
                } else form.refreshCooldown(showWrong = true)
            }
        }
        frame.removeAllViews()
        frame.addView(theme.pinScreen(form, ::showLock), FrameLayout.LayoutParams(-1, -1))
        form.refreshCooldown()
        if (message != null && Pin.cooldownLeft(service) == 0L) form.showError(message)
    }

    private fun isCurrent(frame: FrameLayout) = container === frame &&
        generation == LockSession.generation && packageName in preferences.selected &&
        service.getSystemService(PowerManager::class.java).isInteractive &&
        !service.getSystemService(KeyguardManager::class.java).isKeyguardLocked

    @Suppress("DEPRECATION")
    private fun targetLabel() = runCatching {
        service.packageManager.getApplicationInfo(packageName, 0)
            .loadLabel(service.packageManager).toString()
    }.getOrDefault("Aplikasi")

    fun dismiss() {
        val previous = container ?: return
        container = null
        biometricPending = false
        showingPin = false
        if (previous.isAttachedToWindow) windowManager.removeViewImmediate(previous)
    }
}
