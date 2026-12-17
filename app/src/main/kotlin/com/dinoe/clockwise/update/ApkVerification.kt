package com.dinoe.clockwise.update

import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.content.pm.Signature
import android.os.Build
import java.io.File
import java.security.MessageDigest

/**
 * The decision of comparing a downloaded APK with the app that is already installed.
 *
 * [Verified] is the only outcome that allows the APK to reach the system installer; every other
 * outcome is a closed failure with the reason that stopped it. The decision is Android-free so it
 * is unit-tested on the JVM against plain strings.
 */
sealed interface ApkVerificationResult {
    /** Package name and signer certificate set both match the installed app. */
    data object Verified : ApkVerificationResult

    /** The archive is missing package metadata or has no signing certificate. */
    data class MissingSignature(val detail: String) : ApkVerificationResult

    /** The archive's package name is not the installed app's package name. */
    data class PackageMismatch(
        val installedPackage: String,
        val archivePackage: String?,
    ) : ApkVerificationResult

    /** The archive's signer certificate set differs from the installed app's set. */
    data class SignerMismatch(
        val installedSigners: Set<String>,
        val archiveSigners: Set<String>,
    ) : ApkVerificationResult
}

/**
 * Decides whether an archive may be installed over the currently installed app.
 *
 * This is the pure, Android-free part of the update trust model. The release metadata is trusted
 * from GitHub over HTTPS and the downloader only checks the downloaded byte count; neither proves
 * that the bytes are the binary this app was built from. This layer pins the archive to the
 * installed app instead:
 *
 * - the archive package name must equal [installedPackage];
 * - the archive must carry at least one signing certificate, and the set of SHA-256 certificate
 *   digests must equal [installedSignerDigests] exactly (multi-signer sets must match as a set);
 * - certificate rotation through a signing lineage is intentionally rejected until it is needed,
 *   so a future signer does not pass this check. GitHub releases publish no separate checksum, so
 *   this pin plus HTTPS transport is the integrity check against a substituted binary.
 *
 * Hex digests are compared case-insensitively (normalized to lowercase).
 */
fun verifyApk(
    installedPackage: String,
    installedSignerDigests: Set<String>,
    archivePackage: String?,
    archiveSignerDigests: Set<String>,
): ApkVerificationResult {
    if (archivePackage == null) {
        return ApkVerificationResult.MissingSignature("archive has no package metadata")
    }
    if (archivePackage != installedPackage) {
        return ApkVerificationResult.PackageMismatch(
            installedPackage = installedPackage,
            archivePackage = archivePackage,
        )
    }
    if (archiveSignerDigests.isEmpty()) {
        return ApkVerificationResult.MissingSignature("archive is not signed")
    }
    val installed = installedSignerDigests.map { it.lowercase() }.toSet()
    val archive = archiveSignerDigests.map { it.lowercase() }.toSet()
    if (installed.isEmpty()) {
        return ApkVerificationResult.MissingSignature("installed app has no signing certificate")
    }
    if (archive != installed) {
        return ApkVerificationResult.SignerMismatch(
            installedSigners = installed,
            archiveSigners = archive,
        )
    }
    return ApkVerificationResult.Verified
}

/**
 * Verifies a downloaded APK before the caller hands it to [UpdateInstaller].
 *
 * The Android adapter owns every platform read: package metadata and signing certificates of both
 * the installed app and the downloaded archive, hashed as SHA-256 lowercase hex. The archive is
 * read with [PackageManager.getPackageArchiveInfo], never executed or loaded. Any failure to parse
 * the archive (null metadata, missing certificates, a malformed file) is a failure result, never
 * [ApkVerificationResult.Verified].
 */
interface ApkVerifier {
    /** Verifies [apk] against the currently installed app. Never throws for a bad archive. */
    fun verify(apk: File): ApkVerificationResult
}

/**
 * Android implementation of [ApkVerifier] backed by [PackageManager].
 *
 * On API 28+ both the installed app and the archive are read with
 * [PackageManager.GET_SIGNING_CERTIFICATES] and [PackageInfo.signingInfo]'s current
 * `apkContentsSigners`. On API 26-27 they are read with [PackageManager.GET_SIGNATURES] and
 * [PackageInfo.signatures]. Signing lineage / rotation is deliberately not consulted, matching
 * [verifyApk].
 */
class AndroidApkVerifier(context: Context) : ApkVerifier {
    private val appContext: Context = context.applicationContext

    override fun verify(apk: File): ApkVerificationResult = try {
        val packageManager = appContext.packageManager
        val flags = signatureFlags()
        val installed = packageManager.getPackageInfo(appContext.packageName, flags)
        val archive = packageManager.getPackageArchiveInfo(apk.absolutePath, flags)
            ?: return ApkVerificationResult.MissingSignature("archive could not be parsed")
        verifyApk(
            installedPackage = appContext.packageName,
            installedSignerDigests = signerDigests(installed),
            archivePackage = archive.packageName,
            archiveSignerDigests = signerDigests(archive),
        )
    } catch (e: Exception) {
        // PackageManager throws for files that are not valid APKs on some Android versions.
        ApkVerificationResult.MissingSignature("could not read APK metadata: ${e.message}")
    }

    private fun signatureFlags(): Int =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            PackageManager.GET_SIGNING_CERTIFICATES
        } else {
            @Suppress("DEPRECATION")
            PackageManager.GET_SIGNATURES
        }

    @Suppress("DEPRECATION")
    private fun signerDigests(packageInfo: PackageInfo): Set<String> {
        val signatures: Array<Signature>? =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                packageInfo.signingInfo?.apkContentsSigners
            } else {
                packageInfo.signatures
            }
        return signatures.orEmpty()
            .map { signature -> sha256Hex(signature.toByteArray()) }
            .toSet()
    }

    private fun sha256Hex(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        val hex = StringBuilder(digest.size * 2)
        for (byte in digest) {
            val value = byte.toInt() and 0xFF
            hex.append(HEX_DIGITS[value ushr 4]).append(HEX_DIGITS[value and 0x0F])
        }
        return hex.toString()
    }

    private companion object {
        const val HEX_DIGITS = "0123456789abcdef"
    }
}
