package com.sainivasmangu.shiftmute

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build

data class ScannedApp(
    val packageName: String,
    val appName: String
)

object AppScanner {

    fun isTargetPackage(packageName: String): Boolean {
        return packageName.contains("microsoft", ignoreCase = true) ||
                packageName.contains("telegram", ignoreCase = true)
    }

    fun getTargetApps(context: Context): List<ScannedApp> {
        val pm = context.packageManager
        val installedApps = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.getInstalledApplications(PackageManager.ApplicationInfoFlags.of(0L))
        } else {
            @Suppress("DEPRECATION")
            pm.getInstalledApplications(0)
        }

        return installedApps
            .filter { isTargetPackage(it.packageName) }
            .map { appInfo ->
                ScannedApp(
                    packageName = appInfo.packageName,
                    appName = pm.getApplicationLabel(appInfo).toString()
                )
            }
            .sortedBy { it.appName.lowercase() }
    }
}