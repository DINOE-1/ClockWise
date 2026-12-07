package com.dinoe.clockwise.update

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller

/**
 * Receives the status the package installer broadcasts for the session committed by
 * [UpdateInstaller], and maps it to an [InstallResult].
 *
 * The receiver is declared in the manifest with `android:exported="false"` because only this app
 * sends it, and it is addressed explicitly, which Android 12+ also requires before a mutable
 * PendingIntent may carry it.
 */
class UpdateInstallReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> showSystemConfirmation(context, intent)
            PackageInstaller.STATUS_SUCCESS -> PendingInstall.deliver(InstallResult.INSTALLED)
            else -> PendingInstall.deliver(InstallResult.REJECTED)
        }
    }

    private fun showSystemConfirmation(context: Context, intent: Intent) {
        @Suppress("DEPRECATION")
        val confirmation = intent.getParcelableExtra<Intent>(Intent.EXTRA_INTENT)
        if (confirmation == null) {
            PendingInstall.deliver(InstallResult.REJECTED)
            return
        }
        confirmation.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(confirmation)
    }
}
