package id.applock.core

/** A grant lasts while its app remains in the foreground and the screen is on. */
internal object LockSession {
    private var unlockedPackage: String? = null
    var generation = 0L
        private set

    fun isUnlocked(packageName: String) = unlockedPackage == packageName

    fun unlock(packageName: String) {
        unlockedPackage = packageName
    }

    fun onForegroundChanged(packageName: String) {
        if (unlockedPackage != packageName) unlockedPackage = null
    }

    fun revoke(packageName: String) {
        if (isUnlocked(packageName)) unlockedPackage = null
    }

    fun reset() {
        unlockedPackage = null
        generation++
    }
}
