package com.jadefairbanks.tracktikhelper.domain

import android.content.Intent
import android.content.pm.PackageManager

data class InstalledAppInfo(
    val packageName: String,
    val appName: String,
    val isTrackTikMatch: Boolean
)

object InstalledAppFinder {
    private const val TRACKTIK_KEYWORD = "tracktik"

    fun isTrackTikCandidate(packageName: String, appName: String): Boolean {
        return packageName.contains(TRACKTIK_KEYWORD, ignoreCase = true) ||
            appName.contains(TRACKTIK_KEYWORD, ignoreCase = true)
    }

    fun rankCandidates(apps: List<InstalledAppInfo>): List<InstalledAppInfo> {
        return apps.sortedWith(
            compareByDescending<InstalledAppInfo> { it.isTrackTikMatch }
                .thenBy { it.appName.lowercase() }
                .thenBy { it.packageName.lowercase() }
        )
    }

    fun findInstalledApps(
        packageManager: PackageManager,
        selfPackageName: String
    ): List<InstalledAppInfo> {
        val seen = LinkedHashMap<String, InstalledAppInfo>()

        // 1. Query launchable apps (works on all Android versions with <queries> MAIN/LAUNCHER)
        val launcherIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val resolveInfos = packageManager.queryIntentActivities(launcherIntent, 0)
        for (ri in resolveInfos) {
            val pkg = ri.activityInfo?.packageName ?: continue
            if (pkg == selfPackageName) continue
            val label = ri.loadLabel(packageManager)?.toString()?.trim().takeUnless { it.isNullOrEmpty() } ?: pkg
            seen[pkg] = InstalledAppInfo(
                packageName = pkg,
                appName = label,
                isTrackTikMatch = isTrackTikCandidate(pkg, label)
            )
        }

        // 2. Also scan installed applications for any TrackTik match (in case it has no standard launcher activity)
        val installedApps = try {
            packageManager.getInstalledApplications(0)
        } catch (_: Exception) {
            emptyList()
        }
        for (appInfo in installedApps) {
            val pkg = appInfo.packageName ?: continue
            if (pkg == selfPackageName || seen.containsKey(pkg)) continue
            val label = try {
                packageManager.getApplicationLabel(appInfo)?.toString()?.trim()
            } catch (_: Exception) {
                null
            }.takeUnless { it.isNullOrEmpty() } ?: pkg

            val isMatch = isTrackTikCandidate(pkg, label)
            if (isMatch) {
                seen[pkg] = InstalledAppInfo(
                    packageName = pkg,
                    appName = label,
                    isTrackTikMatch = true
                )
            }
        }

        return rankCandidates(seen.values.toList())
    }

    fun resolveAppName(packageManager: PackageManager, packageName: String): String {
        return try {
            val appInfo = packageManager.getApplicationInfo(packageName, 0)
            packageManager.getApplicationLabel(appInfo)?.toString()?.trim()
                ?.takeIf { it.isNotEmpty() } ?: packageName
        } catch (_: Exception) {
            packageName
        }
    }
}
