package com.soumyadip.haykeye.parser

import android.app.Notification
import android.service.notification.StatusBarNotification
import androidx.core.app.NotificationCompat
import com.soumyadip.haykeye.data.UrgentMessage

object WhatsAppParser {

    private const val PACKAGE_WHATSAPP = "com.whatsapp"
    private const val PACKAGE_WHATSAPP_BUSINESS = "com.whatsapp.w4b"

    private val SUMMARY_REGEX = Regex(
        """^(\d+\s+new\s+messages?|\d+\s+messages?\s+from\s+\d+\s+chats?)$""",
        RegexOption.IGNORE_CASE,
    )

    private val MESSAGE_COUNT_SUFFIX_REGEX = Regex(
        """\s*\(\d+\s*(?:new\s*)?(?:messages?|emails?|chats?)\)$""",
        RegexOption.IGNORE_CASE,
    )

    fun cleanGroupName(rawGroupName: String?): String? {
        if (rawGroupName.isNullOrBlank()) return null
        val cleaned = rawGroupName.replace(MESSAGE_COUNT_SUFFIX_REGEX, "").trim()
        return cleaned.ifBlank { null }
    }

    fun parse(sbn: StatusBarNotification): List<UrgentMessage> {
        val packageName = sbn.packageName ?: return emptyList()
        val provider = when (packageName) {
            PACKAGE_WHATSAPP -> "WhatsApp"
            PACKAGE_WHATSAPP_BUSINESS -> "WhatsApp Business"
            else -> return emptyList()
        }

        val notification = sbn.notification ?: return emptyList()
        val extras = notification.extras ?: return emptyList()

        val isGroupSummary = ((notification.flags and Notification.FLAG_GROUP_SUMMARY) != 0) ||
                extras.getBoolean("android.isGroupSummary")
        if (isGroupSummary) {
            return emptyList()
        }

        val parsedMessages = mutableListOf<UrgentMessage>()

        val messagingStyle = NotificationCompat.MessagingStyle.extractMessagingStyleFromNotification(notification)
        if ((messagingStyle != null) && messagingStyle.messages.isNotEmpty()) {
            val isGroup = messagingStyle.isGroupConversation || extras.getBoolean("android.isGroupConversation")
            val rawGroupName = if (isGroup) {
                messagingStyle.conversationTitle?.toString()
                    ?: extras.getCharSequence(NotificationCompat.EXTRA_CONVERSATION_TITLE)?.toString()
            } else null

            val groupName = cleanGroupName(rawGroupName)

            for (msg in messagingStyle.messages) {
                val text = msg.text?.toString()?.trim() ?: continue
                if (text.isBlank() || SUMMARY_REGEX.matches(text)) {
                    continue
                }

                val senderName = msg.person?.name?.toString()
                    ?: extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()
                    ?: "Unknown"

                val timestamp = TimestampNormalizer.normalize(msg.timestamp, sbn.postTime)
                val preview = if (text.length > 100) text.take(100) + "..." else text
                val wasMentioned = false

                val dedupKey = "$provider|${groupName ?: ""}|$senderName|$timestamp|$text"

                parsedMessages.add(
                    UrgentMessage(
                        provider = provider,
                        senderName = senderName,
                        groupName = groupName,
                        preview = preview,
                        fullText = text,
                        timestamp = timestamp,
                        isRead = false,
                        wasMentioned = wasMentioned,
                        dedupKey = dedupKey,
                    ),
                )
            }
            return parsedMessages
        }

        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim()
        val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.trim()

        if (title.isNullOrBlank() || text.isNullOrBlank() || SUMMARY_REGEX.matches(text)) {
            return emptyList()
        }

        val timestamp = TimestampNormalizer.normalize(0L, sbn.postTime)
        val preview = if (text.length > 100) text.take(100) + "..." else text
        val dedupKey = "$provider||$title|$timestamp|$text"

        parsedMessages.add(
            UrgentMessage(
                provider = provider,
                senderName = title,
                groupName = null,
                preview = preview,
                fullText = text,
                timestamp = timestamp,
                isRead = false,
                wasMentioned = false,
                dedupKey = dedupKey,
            ),
        )

        return parsedMessages
    }
}
