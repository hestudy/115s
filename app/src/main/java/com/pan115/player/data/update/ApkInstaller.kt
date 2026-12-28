package com.pan115.player.data.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import java.io.File

sealed interface ApkInstallLaunchResult {
    data object Launched : ApkInstallLaunchResult
    data class RequiresInstallPermission(val settingsIntent: Intent) : ApkInstallLaunchResult
    data class Failed(val message: String) : ApkInstallLaunchResult
}

object ApkInstaller {

    fun updatesDirectory(context: Context): File =
        File(context.cacheDir, "updates").apply { mkdirs() }

    fun canRequestPackageInstalls(context: Context): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.packageManager.canRequestPackageInstalls()
        } else {
            true
        }

    fun buildInstallPermissionIntent(context: Context): Intent =
        Intent(
            Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
            Uri.parse("package:${context.packageName}")
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    fun buildInstallApkIntent(context: Context, apkFile: File): Intent {
        val authority = "${context.packageName}.fileprovider"
        val contentUri = FileProvider.getUriForFile(context, authority, apkFile)
        return Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(contentUri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    fun launchInstall(context: Context, apkFile: File): ApkInstallLaunchResult {
        if (!apkFile.exists() || apkFile.length() == 0L) {
            return ApkInstallLaunchResult.Failed("安装包文件不存在，请重新下载")
        }
        if (!canRequestPackageInstalls(context)) {
            return ApkInstallLaunchResult.RequiresInstallPermission(buildInstallPermissionIntent(context))
        }
        return try {
            context.startActivity(buildInstallApkIntent(context, apkFile))
            ApkInstallLaunchResult.Launched
        } catch (e: Exception) {
            ApkInstallLaunchResult.Failed("拉起系统安装器失败：${e.message}")
        }
    }
}
