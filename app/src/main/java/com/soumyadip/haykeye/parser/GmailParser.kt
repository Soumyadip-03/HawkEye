package com.soumyadip.haykeye.parser

import android.app.Notification
import android.service.notification.StatusBarNotification
import com.soumyadip.haykeye.data.UrgentMessage

object GmailParser {

    private const val PACKAGE_GMAIL = "com.google.android.gm"

    private val SUMMARY_REGEX = Regex(
        """^(\d+\s+new\s+(messages?|emails?)(|\s+from\s+.*)|new\s+messages?)$""",
        RegexOption.IGNORE_CASE,
    )

    fun parse(sbn: StatusBarNotification): List<UrgentMessage> {
        if (sbn.packageName != PACKAGE_GMAIL) {
            return emptyList()
        }

        val notification = sbn.notification ?: return emptyList()
        val extras = notification.extras ?: return emptyList()

        val isGroupSummary = ((notification.flags and Notification.FLAG_GROUP_SUMMARY) != 0) ||
                extras.getBoolean("android.isGroupSummary")
        if (isGroupSummary) {
            return emptyList()
        }

        val rawTitle = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim()
        val rawSubText = extras.getCharSequence(Notification.EXTRA_SUB_TEXT)?.toString()?.trim()
        val rawText = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.trim()
        val rawBigText = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()?.trim()
        val rawTextLines = extras.getCharSequenceArray(Notification.EXTRA_TEXT_LINES)

        val senderName = when {
            !rawTitle.isNullOrBlank() -> rawTitle
            !rawSubText.isNullOrBlank() -> rawSubText
            else -> return emptyList()
        }

        if (SUMMARY_REGEX.matches(senderName) || ((rawText != null) && SUMMARY_REGEX.matches(rawText))) {
            return emptyList()
        }

        val availableText = when {
            !rawBigText.isNullOrBlank() -> rawBigText
            !rawText.isNullOrBlank() -> rawText
            !rawTextLines.isNullOrEmpty() -> rawTextLines.joinToString("\n") { it?.toString()?.trim() ?: "" }.trim()
            else -> ""
        }

        val fullText = availableText.ifBlank { "No subject" }
        val preview = if (fullText.length > 100) fullText.take(100) + "..." else fullText

        val timestamp = TimestampNormalizer.normalize(0L, sbn.postTime)
        val provider = "Gmail"
        val dedupKey = "$provider||$senderName|$timestamp|$fullText"

        return listOf(
            UrgentMessage(
                provider = provider,
                senderName = senderName,
                groupName = null,
                preview = preview,
                fullText = fullText,
                timestamp = timestamp,
                isRead = false,
                wasMentioned = false,
                dedupKey = dedupKey,
            ),
        )
    }
}
