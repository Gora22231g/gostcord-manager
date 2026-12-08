package app.revenge.manager.installer.session

import android.app.Activity
import android.content.Intent
import android.content.pm.PackageInstaller
import android.os.Build
import android.os.Bundle
import app.revenge.manager.R
import app.revenge.manager.ui.activity.MainActivity
import app.revenge.manager.utils.showToast

class InstallActivity : Activity() {

    private val messages = mapOf(
        PackageInstaller.STATUS_FAILURE to R.string.install_fail_generic,
        PackageInstaller.STATUS_FAILURE_BLOCKED to R.string.install_fail_blocked,
        PackageInstaller.STATUS_FAILURE_INVALID to R.string.install_fail_invalid,
        PackageInstaller.STATUS_FAILURE_CONFLICT to R.string.install_fail_conflict,
        PackageInstaller.STATUS_FAILURE_STORAGE to R.string.install_fail_storage,
        PackageInstaller.STATUS_FAILURE_INCOMPATIBLE to R.string.install_fail_incompatible,
        8 /* STATUS_FAILURE_TIMEOUT (Added in Android 14) */ to R.string.install_fail_timeout
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        handleIntent(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(intent: Intent?) {
        if (intent == null) {
            finish()
            return
        }

        val isInstall = intent.action == ACTION_INSTALL
        when (val statusCode = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, -999)) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                val confirmationIntent = confirmationIntent(intent)
                if (confirmationIntent == null) {
                    showToast(R.string.install_fail_generic)
                    notifyActivity("Missing installer confirmation intent")
                } else {
                    runCatching {
                        startActivity(confirmationIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    }.onFailure {
                        showToast(R.string.install_fail_generic)
                        notifyActivity(it.message)
                    }
                }
            }

            PackageInstaller.STATUS_SUCCESS -> if (isInstall) showToast(R.string.installer_success)

            PackageInstaller.STATUS_FAILURE_ABORTED -> if (isInstall) showToast(R.string.installer_aborted)

            else -> {
                if (isInstall) {
                    messages[statusCode]?.let(::showToast)
                    notifyActivity(intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE))
                }
            }
        }

        finish()
    }

    private fun confirmationIntent(intent: Intent): Intent? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableExtra(Intent.EXTRA_INTENT)
        }

    private fun notifyActivity(message: String?) {
        startActivity(
            Intent(ACTION_INSTALL_FINISHED).apply {
                setClass(this@InstallActivity, MainActivity::class.java)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                putExtra(EXTRA_MESSAGE, message)
            }
        )
    }

    companion object {
        const val ACTION_INSTALL = "revenge.actions.ACTION_INSTALL"
        const val ACTION_UNINSTALL = "revenge.actions.ACTION_UNINSTALL"
        const val ACTION_INSTALL_FINISHED = "revenge.actions.ACTION_INSTALL_FINISHED"
        const val EXTRA_MESSAGE = "revenge.extras.EXTRA_MESSAGE"
    }
}
