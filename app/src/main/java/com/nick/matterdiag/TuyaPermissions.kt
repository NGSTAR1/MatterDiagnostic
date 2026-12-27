package com.nick.matterdiag

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.os.Build
import android.widget.Toast
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat

object TuyaPermissions {

    const val REQUEST_CODE = 9401

    fun ensure(activity: Activity): Boolean {

        val required = mutableListOf<String>()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            required.add(Manifest.permission.BLUETOOTH_SCAN)
            required.add(Manifest.permission.BLUETOOTH_CONNECT)
            required.add(Manifest.permission.BLUETOOTH_ADVERTISE)
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            required.add(Manifest.permission.NEARBY_WIFI_DEVICES)
        }

        required.add(Manifest.permission.ACCESS_FINE_LOCATION)

        val unique = required.distinct()

        val report = StringBuilder()
        report.append("TUYA PERMISSION CHECK\n")

        for (permission in unique) {
            val granted =
                ContextCompat.checkSelfPermission(
                    activity,
                    permission
                ) == PackageManager.PERMISSION_GRANTED

            report.append(
                permission.substringAfterLast(".")
            )
            report.append(": ")
            report.append(if (granted) "GRANTED" else "DENIED")
            report.append("\n")
        }

        AppLog.add(
            activity,
            report.toString()
        )

        val missing =
            unique.filter {
                ContextCompat.checkSelfPermission(
                    activity,
                    it
                ) != PackageManager.PERMISSION_GRANTED
            }

        if (missing.isEmpty()) {
            AppLog.add(
                activity,
                "TUYA PERMISSION CHECK: ALL REQUIRED PERMISSIONS GRANTED"
            )

            return true
        }

        AppLog.add(
            activity,
            "TUYA PERMISSION REQUEST: " +
                missing.joinToString { it.substringAfterLast(".") }
        )

        ActivityCompat.requestPermissions(
            activity,
            missing.toTypedArray(),
            REQUEST_CODE
        )

        Toast.makeText(
            activity,
            "Grant the requested permissions, then tap Add Device again.",
            Toast.LENGTH_LONG
        ).show()

        return false
    }
}
