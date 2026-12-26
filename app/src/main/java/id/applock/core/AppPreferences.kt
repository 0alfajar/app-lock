package id.applock.core

import android.content.Context

internal class AppPreferences(context: Context) {
    private val prefs = context.getSharedPreferences("applock", Context.MODE_PRIVATE)

    init {
        if (!prefs.contains("lockedApps")) {
            val initial = if (Pin.isSet(context)) legacyTargets else emptySet()
            prefs.edit().putStringSet("lockedApps", initial).apply()
        }
    }

    val selected: Set<String>
        get() = prefs.getStringSet("lockedApps", emptySet()).orEmpty().toSet()

    var automaticBiometrics: Boolean
        get() = prefs.getBoolean("automaticBiometrics", false)
        set(value) { prefs.edit().putBoolean("automaticBiometrics", value).apply() }

    var allowFaceUnlock: Boolean
        get() = prefs.getBoolean("allowFaceUnlock", false)
        set(value) { prefs.edit().putBoolean("allowFaceUnlock", value).apply() }

    fun setSelected(packageName: String, enabled: Boolean) {
        val updated = if (enabled) selected + packageName else selected - packageName
        prefs.edit().putStringSet("lockedApps", updated).apply()
        LockSession.revoke(packageName)
    }

    private companion object {
        val legacyTargets = setOf(
            "com.zhiliaoapp.musically",
            "com.ss.android.ugc.trill",
            "com.zhiliaoapp.musically.go",
            "com.ss.android.ugc.trill.go",
        )
    }
}
