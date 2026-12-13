package com.soumyadip.hawkeye.navigation

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit

class ContactMappingRepository(context: Context) {

    private val prefs: SharedPreferences = context.applicationContext.getSharedPreferences(
        PREFS_NAME,
        Context.MODE_PRIVATE,
    )

    fun getPhoneNumberForSender(senderName: String): String? {
        if (senderName.isBlank()) return null
        val cleanSender = senderName.trim().lowercase()
        return prefs.getString("$KEY_PREFIX_PHONE$cleanSender", null)
    }

    fun saveContactMapping(senderName: String, phoneNumber: String) {
        if (senderName.isNotBlank() && phoneNumber.isNotBlank()) {
            val cleanSender = senderName.trim().lowercase()
            val cleanPhone = phoneNumber.trim()
            prefs.edit { putString("$KEY_PREFIX_PHONE$cleanSender", cleanPhone) }
        }
    }

    fun removeContactMapping(senderName: String) {
        if (senderName.isNotBlank()) {
            val cleanSender = senderName.trim().lowercase()
            prefs.edit { remove("$KEY_PREFIX_PHONE$cleanSender") }
        }
    }

    fun getAllMappings(): Map<String, String> {
        val allEntries = prefs.all
        val mappings = mutableMapOf<String, String>()
        for ((key, value) in allEntries) {
            if (key.startsWith(KEY_PREFIX_PHONE) && value is String) {
                val senderName = key.removePrefix(KEY_PREFIX_PHONE)
                mappings[senderName] = value
            }
        }
        return mappings
    }

    @Suppress("unused")
    fun clearAllMappings() {
        prefs.edit { clear() }
    }

    companion object {
        private const val PREFS_NAME = "hawkeye_contact_mappings"
        private const val KEY_PREFIX_PHONE = "phone_map_"
    }
}
