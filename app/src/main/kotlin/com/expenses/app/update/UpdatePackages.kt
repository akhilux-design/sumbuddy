package com.expenses.app.update

import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.content.pm.Signature
import android.os.Build
import androidx.core.content.pm.PackageInfoCompat
import java.io.File
import java.security.MessageDigest

/** Reads this app's [InstalledApp] from Android's package manager. Never throws: what cannot be read is left empty. */
fun installedApp(context: Context): InstalledApp {
    val pm = context.packageManager
    val name = context.packageName
    val info = runCatching { packageInfo(pm, name) }.getOrNull()
    return InstalledApp(
        packageName = name,
        versionCode = info?.let { PackageInfoCompat.getLongVersionCode(it).toInt() } ?: 0,
        versionName = info?.versionName.orEmpty(),
        certSha256 = info?.let(::signerDigests).orEmpty(),
        installer = runCatching { installerOf(pm, name) }.getOrNull(),
    )
}

/** [ArchiveInspector] with Android's `getPackageArchiveInfo`. */
class AndroidArchiveInspector(context: Context) : ArchiveInspector {
    private val pm: PackageManager = context.applicationContext.packageManager

    override fun inspect(file: File): ArchiveFacts? {
        val info = runCatching { archiveInfo(pm, file.path) }.getOrNull() ?: return null
        return ArchiveFacts(
            packageName = info.packageName,
            versionCode = PackageInfoCompat.getLongVersionCode(info),
            certSha256 = signerDigests(info),
        )
    }
}

@Suppress("DEPRECATION")
private fun packageInfo(pm: PackageManager, name: String): PackageInfo =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        pm.getPackageInfo(name, PackageManager.GET_SIGNING_CERTIFICATES)
    } else {
        pm.getPackageInfo(name, PackageManager.GET_SIGNATURES)
    }

/**
 * The archive's info with its signers. Some Android versions leave `signingInfo` empty for an archive, so the old
 * `signatures` are asked for too.
 */
@Suppress("DEPRECATION")
private fun archiveInfo(pm: PackageManager, path: String): PackageInfo? {
    val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        PackageManager.GET_SIGNING_CERTIFICATES or PackageManager.GET_SIGNATURES
    } else {
        PackageManager.GET_SIGNATURES
    }
    return pm.getPackageArchiveInfo(path, flags)
}

/** SHA-256 of each certificate that signs the APK now (not the past ones of a key rotation), lower-case hex. */
@Suppress("DEPRECATION")
private fun signerDigests(info: PackageInfo): Set<String> {
    val signers: Array<Signature>? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        info.signingInfo?.apkContentsSigners?.takeIf { it.isNotEmpty() } ?: info.signatures
    } else {
        info.signatures
    }
    return signers.orEmpty().mapTo(HashSet()) { MessageDigest.getInstance("SHA-256").digest(it.toByteArray()).toHex() }
}

/** The installer of record: who installed (or last updated) the app. */
@Suppress("DEPRECATION")
private fun installerOf(pm: PackageManager, name: String): String? =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        pm.getInstallSourceInfo(name).installingPackageName
    } else {
        pm.getInstallerPackageName(name)
    }
