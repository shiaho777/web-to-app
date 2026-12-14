package com.webtoapp.core.appmodifier

import android.content.Intent
import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

class AppListProvider(private val context: Context) {

    private val packageManager: PackageManager = context.packageManager

    internal suspend fun library(includeIcons: Boolean = false): List<InstalledAppInfo> = withContext(Dispatchers.IO) {
        val launchers = launcherPackageNames()
        getVisiblePackages(launchers).mapNotNull { info ->
            info.toInstalledAppInfo(includeIcon = includeIcons, hasLauncher = info.packageName in launchers)
        }
    }

    suspend fun getInstalledApps(
        filter: AppFilterType = AppFilterType.USER,
        searchQuery: String = ""
    ): List<InstalledAppInfo> = withContext(Dispatchers.IO) {

        val query = searchQuery.trim()
        library(includeIcons = true).filter { app ->
            val matches = when (filter) {
                AppFilterType.ALL -> true
                AppFilterType.USER -> !app.isSystemApp
                AppFilterType.SYSTEM -> app.isSystemApp
            }
            matches && (app.appName.contains(query, true) || app.packageName.contains(query, true))
        }.sortedBy { it.appName.lowercase() }
    }

    suspend fun getAppInfo(packageName: String): InstalledAppInfo? = withContext(Dispatchers.IO) {
        getPackageInfoSafely(packageName)?.toInstalledAppInfo(
            hasLauncher = packageManager.getLaunchIntentForPackage(packageName) != null
        )
    }

    private fun PackageInfo.toInstalledAppInfo(includeIcon: Boolean = true, hasLauncher: Boolean): InstalledAppInfo? {
        val appInfo = applicationInfo ?: return null

        val appName = try {
            packageManager.getApplicationLabel(appInfo).toString()
        } catch (e: Exception) {
            packageName
        }

        val icon = if (!includeIcon) null else try {
            packageManager.getApplicationIcon(appInfo)
        } catch (e: Exception) {
            null
        }

        val isSystemApp = (appInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0

        val apkPath = appInfo.sourceDir.orEmpty()
        val apkSize = try {
            File(apkPath).length() + appInfo.splitSourceDirs.orEmpty().sumOf { File(it).length() }
        } catch (e: Exception) {
            0L
        }

        val versionCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            longVersionCode
        } else {
            @Suppress("DEPRECATION")
            versionCode.toLong()
        }

        return InstalledAppInfo(
            packageName = packageName,
            appName = appName,
            versionName = versionName.orEmpty(),
            versionCode = versionCode,
            icon = icon,
            apkPath = apkPath,
            isSystemApp = isSystemApp,
            installedTime = firstInstallTime,
            updatedTime = lastUpdateTime,
            apkSize = apkSize,
            hasSplitApks = !appInfo.splitSourceDirs.isNullOrEmpty(),
            hasLauncher = hasLauncher
        )
    }

    fun isAppInstalled(packageName: String): Boolean {
        return getPackageInfoSafely(packageName) != null
    }

    suspend fun getAppCount(filter: AppFilterType = AppFilterType.USER): Int {
        return getInstalledApps(filter).size
    }

    private fun getPackageInfoSafely(packageName: String): PackageInfo? {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                packageManager.getPackageInfo(packageName, PackageManager.PackageInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                packageManager.getPackageInfo(packageName, 0)
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun getVisiblePackages(launchers: Set<String>): List<PackageInfo> {
        val byName = mutableMapOf<String, PackageInfo>()
        runCatching {
            val installed = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                packageManager.getInstalledPackages(PackageManager.PackageInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                packageManager.getInstalledPackages(0)
            }
            installed.forEach { byName[it.packageName] = it }
        }
        launchers
            .filter { it !in byName }
            .forEach { name -> getPackageInfoSafely(name)?.let { byName[name] = it } }
        getPackageInfoSafely(context.packageName)?.let { byName.putIfAbsent(context.packageName, it) }
        return byName.values.toList()
    }

    private fun launcherPackageNames(): Set<String> {
        val intent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
        }
        val resolves = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            packageManager.queryIntentActivities(
                intent,
                PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_ALL.toLong())
            )
        } else {
            @Suppress("DEPRECATION")
            packageManager.queryIntentActivities(intent, PackageManager.MATCH_ALL)
        }
        return resolves
            .mapNotNull { it.activityInfo?.packageName }
            .toMutableSet()
    }
}
