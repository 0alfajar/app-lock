package id.applock.core

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo

internal data class InstalledApp(val packageName: String, val label: String, val info: ApplicationInfo)

@Suppress("DEPRECATION")
internal fun Context.homePackages(): Set<String> =
    packageManager.queryIntentActivities(
        Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), 0
    ).map { it.activityInfo.packageName }.toSet()

@Suppress("DEPRECATION")
internal fun Context.launcherApps(): List<InstalledApp> {
    val manager = packageManager
    val homePackages = homePackages()
    return manager.queryIntentActivities(
        Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0
    ).asSequence()
        .map { it.activityInfo.applicationInfo }
        .filter { it.packageName != packageName && it.packageName !in homePackages }
        .distinctBy { it.packageName }
        .map { InstalledApp(it.packageName, it.loadLabel(manager).toString(), it) }
        .sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.label })
        .toList()
}
