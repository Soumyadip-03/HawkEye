package com.soumyadip.hawkeye.receiver

import android.content.Context
import android.content.Intent
import androidx.core.net.toUri
import android.os.PowerManager
import android.provider.Settings

object BatteryOptimizationHelper {

    fun isIgnoringBatteryOptimizations(context: Context): Boolean {
        val powerManager = (context.getSystemService(Context.POWER_SERVICE) as? PowerManager)
            ?: return false
        return powerManager.isIgnoringBatteryOptimizations(context.packageName)
    }

    @android.annotation.SuppressLint("BatteryLife")
    fun openBatterySettingsIntent(context: Context): Intent {
        val isIgnored = isIgnoringBatteryOptimizations(context)

        if (isIgnored) {
            val settingsIntent = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
            if (settingsIntent.resolveActivity(context.packageManager) != null) {
                return settingsIntent
            }
            return Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = "package:${context.packageName}".toUri()
            }
        } else {
            val requestIntent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                data = "package:${context.packageName}".toUri()
            }
            if (requestIntent.resolveActivity(context.packageManager) != null) {
                return requestIntent
            }
            return Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
        }
    }
}
