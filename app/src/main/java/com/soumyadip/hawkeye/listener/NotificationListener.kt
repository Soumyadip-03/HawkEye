package com.soumyadip.hawkeye.listener

import android.content.ComponentName
import android.content.Context
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Log
import com.soumyadip.hawkeye.alert.AlertManager
import com.soumyadip.hawkeye.classifier.ClassifierConfigRepository
import com.soumyadip.hawkeye.classifier.UrgencyClassifier
import com.soumyadip.hawkeye.data.AppDatabase
import com.soumyadip.hawkeye.navigation.NotificationActionRegistry
import com.soumyadip.hawkeye.parser.GmailParser
import com.soumyadip.hawkeye.parser.MessagesParser
import com.soumyadip.hawkeye.parser.WhatsAppParser
import java.util.UUID
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

class NotificationListener : NotificationListenerService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private lateinit var configRepository: ClassifierConfigRepository

    override fun onCreate() {
        super.onCreate()
        configRepository = ClassifierConfigRepository(applicationContext)
        AlertManager.createNotificationChannel(applicationContext)
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        isListenerConnected = true
        Log.d(TAG, "Notification listener connected successfully")
    }

    override fun onListenerDisconnected() {
        super.onListenerDisconnected()
        isListenerConnected = false
        Log.w(TAG, "Notification listener disconnected. Requesting system rebind...")

        try {
            requestRebind(ComponentName(this, NotificationListener::class.java))
        } catch (e: Exception) {
            Log.e(TAG, "Failed to request listener rebind: ${e.message}")
        }
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        super.onNotificationPosted(sbn)

        val traceId = UUID.randomUUID().toString().take(8)
        val packageName = sbn?.packageName
        if (packageName == null) {
            TraceLogger.log(traceId, "Listener", "Callback received with null packageName. Discarding.")
            return
        }

        val providerName = SUPPORTED_PACKAGES[packageName]
        if (providerName == null) {
            TraceLogger.log(traceId, "Listener", "Package '$packageName' not supported. Discarding.")
            return
        }

        val config = configRepository.getConfig()
        if (!config.isListeningEnabled) {
            TraceLogger.log(traceId, "Listener", "Master listening switch is OFF. Discarding notification.")
            return
        }

        TraceLogger.log(traceId, "Listener", "Callback received from provider '$providerName'. Extracting messages...")

        val messages = when (packageName) {
            PACKAGE_WHATSAPP, PACKAGE_WHATSAPP_BUSINESS -> WhatsAppParser.parse(sbn)
            PACKAGE_GMAIL -> GmailParser.parse(sbn)
            PACKAGE_MESSAGES -> MessagesParser.parse(sbn)
            else -> emptyList()
        }

        if (messages.isEmpty()) {
            TraceLogger.log(traceId, "Parser", "Extracted 0 valid candidate messages. Discarding.")
            return
        }

        TraceLogger.log(traceId, "Parser", "Successfully extracted ${messages.size} candidate message(s).")

        val contentIntent = sbn.notification?.contentIntent

        if (contentIntent != null) {
            for (msg in messages) {
                NotificationActionRegistry.registerAction(msg, contentIntent)
            }
        }

        serviceScope.launch {
            try {
                val dao = AppDatabase.getDatabase(applicationContext).urgentMessageDao()
                
                for ((index, msg) in messages.withIndex()) {
                    val classification = UrgencyClassifier.classify(msg, config)
                    val keyHash = TraceLogger.hashKey(msg.dedupKey)

                    TraceLogger.log(
                        traceId,
                        "Classifier",
                        "Candidate #$index (KeyHash: $keyHash, Len: ${msg.fullText.length}): IsUrgent=${classification.isUrgent}, Signal=${classification.matchedSignal}",
                    )

                    if (classification.isUrgent) {
                        try {
                            val capturedTime = System.currentTimeMillis()
                            val expiresTime = if (config.retentionDays > 0) {
                                capturedTime + (config.retentionDays.toLong() * 24 * 60 * 60 * 1000L)
                            } else {
                                null
                            }
                            
                            val msgToInsert = msg.copy(
                                capturedAtMillis = capturedTime,
                                expiresAtMillis = expiresTime
                            )
                            
                            val insertedId = dao.insertMessage(msgToInsert)
                            if (insertedId != -1L) {
                                TraceLogger.log(traceId, "Database", "INSERT SUCCESS (KeyHash: $keyHash) ➔ New Row ID: $insertedId")
                                val savedMessage = msgToInsert.copy(id = insertedId)
                                AlertManager.triggerUrgentAlert(applicationContext, savedMessage)
                            } else {
                                TraceLogger.log(traceId, "Database", "INSERT IGNORED (KeyHash: $keyHash) ➔ Duplicate message already exists in Room.")
                            }
                        } catch (e: Exception) {
                            TraceLogger.log(traceId, "DatabaseError", "Failed to insert message (KeyHash: $keyHash): ${e.message}")
                        }
                    }
                }
            } catch (_: com.soumyadip.hawkeye.security.DatabaseLockedException) {
                TraceLogger.log(traceId, "Security", "Database is securely locked (Direct Boot/Screen Lock). Message queued or ignored gracefully.")
                Log.w(TAG, "Database is locked. Cannot save message right now.")
            } catch (e: Exception) {
                TraceLogger.log(traceId, "PipelineError", "Unhandled exception in notification pipeline: ${e.message}")
            }
        }
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        super.onNotificationRemoved(sbn)

        val packageName = sbn?.packageName ?: return
        if (!SUPPORTED_PACKAGES.containsKey(packageName)) return

        val messages = when (packageName) {
            PACKAGE_WHATSAPP, PACKAGE_WHATSAPP_BUSINESS -> WhatsAppParser.parse(sbn)
            PACKAGE_GMAIL -> GmailParser.parse(sbn)
            PACKAGE_MESSAGES -> MessagesParser.parse(sbn)
            else -> emptyList()
        }

        for (msg in messages) {
            NotificationActionRegistry.unregisterAction(msg)
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        isListenerConnected = false
        serviceScope.cancel()
        NotificationActionRegistry.clear()
    }

    companion object {
        private const val TAG = "HawkEyeListener"

        @Volatile
        var isListenerConnected: Boolean = false
            private set

        fun requestReconnect(context: Context) {
            try {
                requestRebind(ComponentName(context, NotificationListener::class.java))
            } catch (e: Exception) {
                Log.e(TAG, "Failed to request manual rebind: ${e.message}")
            }
        }

        private const val PACKAGE_WHATSAPP = "com.whatsapp"
        private const val PACKAGE_WHATSAPP_BUSINESS = "com.whatsapp.w4b"
        private const val PACKAGE_GMAIL = "com.google.android.gm"
        private const val PACKAGE_MESSAGES = "com.google.android.apps.messaging"

        val SUPPORTED_PACKAGES = mapOf(
            PACKAGE_WHATSAPP to "WhatsApp",
            PACKAGE_WHATSAPP_BUSINESS to "WhatsApp Business",
            PACKAGE_GMAIL to "Gmail",
            PACKAGE_MESSAGES to "Google Messages",
        )
    }
}
