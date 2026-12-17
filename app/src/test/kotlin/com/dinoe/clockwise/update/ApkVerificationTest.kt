package com.dinoe.clockwise.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ApkVerificationTest {
    @Test
    fun verifiesExactPackageAndSignerMatch() {
        val result = verifyApk(
            installedPackage = PACKAGE,
            installedSignerDigests = setOf(SIGNER_A),
            archivePackage = PACKAGE,
            archiveSignerDigests = setOf(SIGNER_A),
        )

        assertEquals(ApkVerificationResult.Verified, result)
    }

    @Test
    fun rejectsPackageMismatch() {
        val result = verifyApk(
            installedPackage = PACKAGE,
            installedSignerDigests = setOf(SIGNER_A),
            archivePackage = "com.example.other",
            archiveSignerDigests = setOf(SIGNER_A),
        )

        assertEquals(
            ApkVerificationResult.PackageMismatch(
                installedPackage = PACKAGE,
                archivePackage = "com.example.other",
            ),
            result,
        )
    }

    @Test
    fun rejectsDifferentSigner() {
        val result = verifyApk(
            installedPackage = PACKAGE,
            installedSignerDigests = setOf(SIGNER_A),
            archivePackage = PACKAGE,
            archiveSignerDigests = setOf(SIGNER_B),
        )

        assertEquals(
            ApkVerificationResult.SignerMismatch(
                installedSigners = setOf(SIGNER_A),
                archiveSigners = setOf(SIGNER_B),
            ),
            result,
        )
    }

    @Test
    fun rejectsMissingArchivePackageInfo() {
        val result = verifyApk(
            installedPackage = PACKAGE,
            installedSignerDigests = setOf(SIGNER_A),
            archivePackage = null,
            archiveSignerDigests = emptySet(),
        )

        assertTrue(result is ApkVerificationResult.MissingSignature)
        assertNotEquals(ApkVerificationResult.Verified, result)
    }

    @Test
    fun rejectsMissingArchiveSignerSet() {
        val result = verifyApk(
            installedPackage = PACKAGE,
            installedSignerDigests = setOf(SIGNER_A),
            archivePackage = PACKAGE,
            archiveSignerDigests = emptySet(),
        )

        assertTrue(result is ApkVerificationResult.MissingSignature)
        assertNotEquals(ApkVerificationResult.Verified, result)
    }

    @Test
    fun rejectsEmptyInstalledSignerSet() {
        val result = verifyApk(
            installedPackage = PACKAGE,
            installedSignerDigests = emptySet(),
            archivePackage = PACKAGE,
            archiveSignerDigests = setOf(SIGNER_A),
        )

        assertTrue(result is ApkVerificationResult.MissingSignature)
        assertNotEquals(ApkVerificationResult.Verified, result)
    }

    @Test
    fun multiSignerSetsMustMatchExactly() {
        val installed = setOf(SIGNER_A, SIGNER_B)

        val sameSetDifferentOrder = verifyApk(
            installedPackage = PACKAGE,
            installedSignerDigests = installed,
            archivePackage = PACKAGE,
            archiveSignerDigests = setOf(SIGNER_B, SIGNER_A),
        )
        val subset = verifyApk(
            installedPackage = PACKAGE,
            installedSignerDigests = installed,
            archivePackage = PACKAGE,
            archiveSignerDigests = setOf(SIGNER_A),
        )
        val superset = verifyApk(
            installedPackage = PACKAGE,
            installedSignerDigests = installed,
            archivePackage = PACKAGE,
            archiveSignerDigests = setOf(SIGNER_A, SIGNER_B, SIGNER_C),
        )

        assertEquals(ApkVerificationResult.Verified, sameSetDifferentOrder)
        assertTrue(subset is ApkVerificationResult.SignerMismatch)
        assertTrue(superset is ApkVerificationResult.SignerMismatch)
    }

    @Test
    fun comparesHexDigestsCaseInsensitively() {
        val result = verifyApk(
            installedPackage = PACKAGE,
            installedSignerDigests = setOf(SIGNER_A_LOWERCASE),
            archivePackage = PACKAGE,
            archiveSignerDigests = setOf(SIGNER_A_LOWERCASE.uppercase()),
        )

        assertEquals(ApkVerificationResult.Verified, result)
    }

    private companion object {
        const val PACKAGE = "com.dinoe.clockwise"
        const val SIGNER_A_LOWERCASE =
            "0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef"
        const val SIGNER_A = SIGNER_A_LOWERCASE
        const val SIGNER_B =
            "fedcba9876543210fedcba9876543210fedcba9876543210fedcba9876543210"
        const val SIGNER_C =
            "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa"
    }
}
