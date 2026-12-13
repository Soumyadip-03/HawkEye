package com.soumyadip.hawkeye.listener

import android.util.Log
import java.security.MessageDigest

object TraceLogger {

    private const val TAG = "HawkEyeTrace"

    fun log(traceId: String, stage: String, message: String) {
        Log.d(TAG, "[$traceId][$stage] $message")
    }

    fun hashKey(key: String): String {
        return try {
            val bytes = MessageDigest.getInstance("SHA-256").digest(key.toByteArray())
            bytes.joinToString("") { "%02x".format(it) }.take(8)
        } catch (_: Exception) {
            key.hashCode().toString()
        }
    }
}
