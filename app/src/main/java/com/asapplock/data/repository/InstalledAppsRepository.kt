package com.asapplock.data.repository

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable
import com.asapplock.data.model.AppInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap

class InstalledAppsRepository(private val context: Context) {

    private val packageManager: PackageManager = context.packageManager
    private val iconCache = ConcurrentHashMap<String, Drawable>()

    suspend fun getLaunchableApps(lockedPackages: Set<String>): List<AppInfo> =
        withContext(Dispatchers.IO) {
            val intent = Intent(Intent.ACTION_MAIN, null).apply {
                addCategory(Intent.CATEGORY_LAUNCHER)
            }

            val resolveInfos = packageManager.queryIntentActivities(intent, 0)
            val seen = HashSet<String>()
            val apps = ArrayList<AppInfo>(resolveInfos.size)

            for (ri in resolveInfos) {
                val activityInfo = ri.activityInfo ?: continue
                val pkg = activityInfo.packageName ?: continue
                if (pkg == context.packageName || !seen.add(pkg)) continue

                val appInfo = try {
                    packageManager.getApplicationInfo(pkg, 0)
                } catch (_: Exception) {
                    continue
                }
                val label = ri.loadLabel(packageManager)?.toString()?.trim().orEmpty()
                    .ifEmpty { appInfo.loadLabel(packageManager).toString() }
                val isSystem = (appInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0 &&
                    (appInfo.flags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) == 0
                val installedAt = try {
                    packageManager.getPackageInfo(pkg, 0).firstInstallTime
                } catch (_: Exception) {
                    0L
                }
                val icon = iconCache.getOrPut(pkg) {
                    try {
                        ri.loadIcon(packageManager)
                    } catch (_: Exception) {
                        packageManager.defaultActivityIcon
                    }
                }

                apps.add(
                    AppInfo(
                        packageName = pkg,
                        label = label,
                        icon = icon,
                        isLocked = pkg in lockedPackages,
                        isSystemApp = isSystem,
                        installedAt = installedAt
                    )
                )
            }

            apps.sortWith(compareByDescending<AppInfo> { it.isLocked }.thenBy { it.label.lowercase() })
            apps
        }

    fun getAppLabel(packageName: String): String {
        if (packageName == context.packageName) return "AS App Lock"
        return try {
            val info = packageManager.getApplicationInfo(packageName, 0)
            info.loadLabel(packageManager).toString()
        } catch (_: Exception) {
            packageName
        }
    }

    fun getAppIcon(packageName: String): Drawable? {
        return iconCache[packageName] ?: try {
            packageManager.getApplicationIcon(packageName).also { iconCache[packageName] = it }
        } catch (_: Exception) {
            null
        }
    }

    fun isLaunchableApp(packageName: String): Boolean {
        return packageManager.getLaunchIntentForPackage(packageName) != null
    }

    fun getHomeLauncherPackages(): Set<String> {
        val intent = Intent(Intent.ACTION_MAIN).apply { addCategory(Intent.CATEGORY_HOME) }
        return try {
            packageManager.queryIntentActivities(intent, 0)
                .mapNotNull { it.activityInfo?.packageName }
                .toSet()
        } catch (_: Exception) {
            emptySet()
        }
    }
}
