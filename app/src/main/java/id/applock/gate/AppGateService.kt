package id.applock.gate

import android.accessibilityservice.AccessibilityService
import android.app.KeyguardManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.PowerManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityWindowInfo
import id.applock.core.AppPreferences
import id.applock.core.LockSession
import id.applock.core.Pin
import id.applock.core.homePackages

open class AppGateService : AccessibilityService() {
    private val preferences by lazy { AppPreferences(this) }
    private val launchers by lazy { homePackages() }
    private val gate by lazy {
        GateWindow(this, preferences, ::openBiometricPrompt) {
            performGlobalAction(GLOBAL_ACTION_HOME)
        }
    }
    private var biometricActivity: String? = null
    private var biometricAttemptedFor: String? = null

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.action) {
                Intent.ACTION_SCREEN_OFF -> {
                    biometricAttemptedFor = null
                    LockSession.reset()
                    gate.dismiss()
                }
                Intent.ACTION_USER_PRESENT -> refreshGate()
            }
        }
    }

    override fun onServiceConnected() {
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_USER_PRESENT)
        }
        if (Build.VERSION.SDK_INT >= 33) {
            registerReceiver(screenReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            registerReceiver(screenReceiver, filter)
        }
        GateBridge.onActivityShown = { target ->
            biometricActivity = target
            gate.dismiss()
        }
        GateBridge.onActivityHidden = {
            biometricActivity = null
            refreshGate(tryAutomaticBiometrics = false)
        }
        GateConnection.update(true)
        refreshGate()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent) {
        val candidate = if (event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            event.packageName?.toString()
        } else null
        if (candidate != null && candidate in launchers) {
            LockSession.onForegroundChanged(candidate)
            biometricAttemptedFor = null
            gate.dismiss()
            return
        }
        refreshGate(candidate)
    }

    private fun refreshGate(candidate: String? = null, tryAutomaticBiometrics: Boolean = true) {
        if (!getSystemService(PowerManager::class.java).isInteractive ||
            getSystemService(KeyguardManager::class.java).isKeyguardLocked
        ) {
            gate.dismiss()
            return
        }
        if (biometricActivity != null) return
        val selected = preferences.selected
        val target = foregroundPackage() ?: candidate?.takeIf { it in selected } ?: return
        // The biometric activity belongs to this app and can remain visible briefly as it closes.
        if (target == packageName) {
            gate.dismiss()
            return
        }
        if (target == "com.android.systemui") return
        LockSession.onForegroundChanged(target)
        if (target !in selected || LockSession.isUnlocked(target) || !Pin.isSet(this)) {
            biometricAttemptedFor = null
            gate.dismiss()
            return
        }
        gate.show(target, tryAutomaticBiometrics && biometricAttemptedFor != target)
    }

    private fun foregroundPackage(): String? {
        val applicationWindows = windows.filter { it.type == AccessibilityWindowInfo.TYPE_APPLICATION }
        val foreground = applicationWindows.firstOrNull { it.isFocused }
            ?: applicationWindows.firstOrNull { it.isActive }
            ?: applicationWindows.firstOrNull()
        return foreground?.root?.packageName?.toString()
    }

    private fun openBiometricPrompt(target: String) {
        biometricAttemptedFor = target
        startActivity(
            Intent(this, LockActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION)
                .putExtra(LockActivity.EXTRA_PACKAGE, target)
                .putExtra(LockActivity.EXTRA_GENERATION, LockSession.generation)
                .putExtra(LockActivity.EXTRA_BIOMETRIC, true)
        )
    }

    override fun onInterrupt() = Unit

    override fun onUnbind(intent: Intent?): Boolean {
        GateConnection.update(false)
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        GateConnection.update(false)
        GateBridge.onActivityShown = null
        GateBridge.onActivityHidden = null
        gate.dismiss()
        LockSession.reset()
        runCatching { unregisterReceiver(screenReceiver) }
        super.onDestroy()
    }
}

/** The persisted Android switch alone does not indicate whether the service is running. */
internal object GateConnection {
    var connected = false
        private set
    private val listeners = mutableSetOf<() -> Unit>()

    fun addListener(listener: () -> Unit) { listeners.add(listener) }
    fun removeListener(listener: () -> Unit) { listeners.remove(listener) }

    fun update(value: Boolean) {
        if (connected == value) return
        connected = value
        listeners.toList().forEach { it() }
    }
}

internal object GateBridge {
    var onActivityShown: ((String) -> Unit)? = null
    var onActivityHidden: (() -> Unit)? = null
}
