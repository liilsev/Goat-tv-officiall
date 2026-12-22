package com.example.browser

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.ContextCompat

data class PermissionStatusItem(
    val id: String,
    val label: String,
    val description: String,
    val granted: Boolean,
    val runtimePermissions: List<String>,
)

object BrowserPermissions {

    /**
     * All Android runtime permissions used by Goat Browser features:
     * - Popup notifications (downloads, media radar, websites)
     * - Camera & microphone (websites, WebRTC, voice/video calls)
     * - Location (websites requesting geolocation)
     * - Bluetooth headsets (API 31+)
     *
     * File uploads use the zero-permission Android system document/photo picker,
     * and downloads save via MediaStore so broad storage permissions are not needed.
     */
    fun allRuntimePermissions(): Array<String> = buildList {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            add(Manifest.permission.POST_NOTIFICATIONS)
        }
        add(Manifest.permission.CAMERA)
        add(Manifest.permission.RECORD_AUDIO)
        add(Manifest.permission.ACCESS_FINE_LOCATION)
        add(Manifest.permission.ACCESS_COARSE_LOCATION)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            add(Manifest.permission.BLUETOOTH_CONNECT)
        }
    }.toTypedArray()

    fun missingRuntimePermissions(context: Context): Array<String> =
        allRuntimePermissions().filter { !isGranted(context, it) }.toTypedArray()

    fun isGranted(context: Context, permission: String): Boolean =
        ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

    fun statusList(context: Context): List<PermissionStatusItem> = buildList {
        add(
            PermissionStatusItem(
                id = "notifications",
                label = "Pop-up Notifications",
                description = "Download progress, completions, failures & website alerts",
                granted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    isGranted(context, Manifest.permission.POST_NOTIFICATIONS)
                } else true,
                runtimePermissions = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    listOf(Manifest.permission.POST_NOTIFICATIONS)
                } else emptyList()
            )
        )
        add(
            PermissionStatusItem(
                id = "camera",
                label = "Camera",
                description = "Video calls, QR scanners, and website camera access",
                granted = isGranted(context, Manifest.permission.CAMERA),
                runtimePermissions = listOf(Manifest.permission.CAMERA)
            )
        )
        add(
            PermissionStatusItem(
                id = "microphone",
                label = "Microphone",
                description = "Voice search, WebRTC calls, and website audio capture",
                granted = isGranted(context, Manifest.permission.RECORD_AUDIO),
                runtimePermissions = listOf(Manifest.permission.RECORD_AUDIO)
            )
        )
        add(
            PermissionStatusItem(
                id = "location",
                label = "Location",
                description = "Maps and websites requesting your current location",
                granted = isGranted(context, Manifest.permission.ACCESS_FINE_LOCATION) ||
                    isGranted(context, Manifest.permission.ACCESS_COARSE_LOCATION),
                runtimePermissions = listOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION
                )
            )
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            add(
                PermissionStatusItem(
                    id = "bluetooth",
                    label = "Bluetooth Audio",
                    description = "Route web audio & calls to wireless headsets",
                    granted = isGranted(context, Manifest.permission.BLUETOOTH_CONNECT),
                    runtimePermissions = listOf(Manifest.permission.BLUETOOTH_CONNECT)
                )
            )
        }
        add(
            PermissionStatusItem(
                id = "storage",
                label = "Storage & File Uploads",
                description = "Always ready via MediaStore Downloads & system file picker",
                granted = true,
                runtimePermissions = emptyList()
            )
        )
    }

    fun openAppPermissionSettings(context: Context) {
        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.fromParts("package", context.packageName, null)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
    }
}
