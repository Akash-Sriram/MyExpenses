package org.totschnig.myexpenses.util

import android.os.Build
import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Binder
import androidx.annotation.IntDef
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import org.totschnig.myexpenses.R
import java.io.File

object PermissionHelper {
    @IntDef(PERMISSIONS_REQUEST_WRITE_CALENDAR, PERMISSIONS_REQUEST_NOTIFICATIONS_WEBUI,
        PERMISSIONS_REQUEST_NOTIFICATIONS_SYNC, PERMISSIONS_REQUEST_NOTIFICATIONS_PLANNER,
        PERMISSIONS_REQUEST_NOTIFICATIONS_AUTO_BACKUP, PERMISSIONS_REQUEST_STORAGE
    )
    @Retention(AnnotationRetention.SOURCE)
    annotation class PermissionRequestCode

    const val PERMISSIONS_REQUEST_WRITE_CALENDAR = 1
    const val PERMISSIONS_REQUEST_NOTIFICATIONS_WEBUI = 2
    const val PERMISSIONS_REQUEST_NOTIFICATIONS_SYNC = 3
    const val PERMISSIONS_REQUEST_NOTIFICATIONS_PLANNER = 4
    const val PERMISSIONS_REQUEST_NOTIFICATIONS_AUTO_BACKUP = 5
    const val PERMISSIONS_REQUEST_STORAGE = 6

    fun hasCalendarPermission(context: Context) = PermissionGroup.CALENDAR.hasPermission(context)

    fun canReadUri(uri: Uri, context: Context): Boolean {
        if ("file" == uri.scheme) {
            uri.path?.let {
                return with(File(it)) {
                    exists() && canRead()
                }
            }
            return false
        }
        if (AppDirHelper.isMyExpensesAuthority(uri.authority)) {
            return true
        }
        return AppDirHelper.getFileProviderAuthority(context) == uri.authority || context.checkUriPermission(
            uri, Binder.getCallingPid(), Binder.getCallingUid(),
            Intent.FLAG_GRANT_READ_URI_PERMISSION
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun getRationale(context: Context, @PermissionRequestCode requestCode: Int, vararg group: PermissionGroup): String =
        when (requestCode) {
            PERMISSIONS_REQUEST_WRITE_CALENDAR -> {
                group.joinToString(" ") {
                    Utils.getTextWithAppName(
                        context, when(it) {
                            PermissionGroup.CALENDAR -> R.string.calendar_permission_required
                            PermissionGroup.NOTIFICATION -> R.string.notifications_permission_required_planner
                            else -> throw IllegalArgumentException()
                        }).toString()
                }
            }
            PERMISSIONS_REQUEST_NOTIFICATIONS_WEBUI -> context.getString(R.string.notifications_permission_required_webui)
            PERMISSIONS_REQUEST_NOTIFICATIONS_SYNC -> context.getString(R.string.notifications_permission_required_sync)
            PERMISSIONS_REQUEST_NOTIFICATIONS_PLANNER -> Utils.getTextWithAppName(context, R.string.notifications_permission_required_planner).toString()
            PERMISSIONS_REQUEST_NOTIFICATIONS_AUTO_BACKUP -> context.getString(R.string.notifications_permission_required_auto_backup)
            PERMISSIONS_REQUEST_STORAGE -> "In order to save images to external storage you must grant Storage Permission"
            else -> throw IllegalArgumentException()
        }

    enum class PermissionGroup(
        val androidPermissions: List<String>
    ) {
        STORAGE(
            listOf(Manifest.permission.WRITE_EXTERNAL_STORAGE)
        ),
        CALENDAR(
            listOf(Manifest.permission.WRITE_CALENDAR, Manifest.permission.READ_CALENDAR)
        ),
        NOTIFICATION(
            listOf(Manifest.permission.POST_NOTIFICATIONS)
        )
        ;

        /**
         * @return true if all of our [androidPermissions] are granted
         */
        fun hasPermission(context: Context): Boolean {
            if (this == NOTIFICATION && Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
                return true
            }
            return androidPermissions.all {
                ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
            }
        }

        companion object {
            fun fromPermission(permission: String): PermissionGroup {
                return PermissionGroup.entries.first { it.androidPermissions.contains(permission) }
            }
        }
    }

    fun somePermissionPermanentlyDenied(activity: Activity, perms: List<String>): Boolean =
        perms.any {
            ContextCompat.checkSelfPermission(activity, it) != PackageManager.PERMISSION_GRANTED &&
                    !ActivityCompat.shouldShowRequestPermissionRationale(activity, it)
        }

    fun showSettingsDialog(activity: Activity, rationale: String) {
        MaterialAlertDialogBuilder(activity)
            .setTitle(R.string.permissions_label)
            .setMessage(rationale)
            .setPositiveButton(R.string.settings_label) { _, _ ->
                val intent = Intent(
                    android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.fromParts("package", activity.packageName, null)
                )
                activity.startActivity(intent)
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }
}