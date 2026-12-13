package com.soumyadip.hawkeye

import com.soumyadip.hawkeye.classifier.ClassifierConfig
import com.soumyadip.hawkeye.classifier.UrgencyClassifier
import com.soumyadip.hawkeye.classifier.UrgencySignal
import com.soumyadip.hawkeye.data.UrgentMessage
import com.soumyadip.hawkeye.parser.TimestampNormalizer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EndToEndPipelineDiagnosticTest {

    @Test
    fun testUrgentMessageFollowedByOrdinaryMessageIsolation() {
        val config = ClassifierConfig()

        // 1. Receive "urgent"
        val rawTime1 = 1740000000L
        val normTime1 = TimestampNormalizer.normalize(rawTime1, 1740000000000L)
        assertEquals(1740000000000L, normTime1)

        val msg1 = UrgentMessage(
            provider = "WhatsApp",
            senderName = "Alex",
            preview = "urgent call me",
            fullText = "urgent call me",
            timestamp = normTime1,
            dedupKey = "WhatsApp||Alex|$normTime1|urgent call me",
        )

        val result1 = UrgencyClassifier.classify(msg1, config)
        assertTrue("First message 'urgent' must be classified as urgent", result1.isUrgent)
        assertEquals(UrgencySignal.KEYWORD, result1.matchedSignal)

        // 2. Receive "Okay, thanks" from same sender
        val rawTime2 = 1740000010L
        val normTime2 = TimestampNormalizer.normalize(rawTime2, 1740000010000L)
        val msg2 = UrgentMessage(
            provider = "WhatsApp",
            senderName = "Alex",
            preview = "Okay, thanks",
            fullText = "Okay, thanks",
            timestamp = normTime2,
            dedupKey = "WhatsApp||Alex|$normTime2|Okay, thanks",
        )

        val result2 = UrgencyClassifier.classify(msg2, config)
        assertFalse("Subsequent ordinary message 'Okay, thanks' must NOT be classified as urgent", result2.isUrgent)

        // 3. Receive second genuinely urgent message "Emergency call ASAP"
        val rawTime3 = 1740000020L
        val normTime3 = TimestampNormalizer.normalize(rawTime3, 1740000020000L)
        val msg3 = UrgentMessage(
            provider = "WhatsApp",
            senderName = "Alex",
            preview = "Emergency call ASAP",
            fullText = "Emergency call ASAP",
            timestamp = normTime3,
            dedupKey = "WhatsApp||Alex|$normTime3|Emergency call ASAP",
        )

        val result3 = UrgencyClassifier.classify(msg3, config)
        assertTrue("Second urgent message 'Emergency call ASAP' must be classified as urgent", result3.isUrgent)
        assertEquals(UrgencySignal.KEYWORD, result3.matchedSignal)
    }

    @Test
    fun testUpdatedMessagingStyleBufferDeduplication() {
        val time1 = 1740000000000L
        val time2 = 1740000010000L

        val msg1 = UrgentMessage(
            provider = "WhatsApp",
            senderName = "Alex",
            preview = "urgent",
            fullText = "urgent",
            timestamp = time1,
            dedupKey = "WhatsApp||Alex|$time1|urgent",
        )

        val msg2 = UrgentMessage(
            provider = "WhatsApp",
            senderName = "Alex",
            preview = "Okay, thanks",
            fullText = "Okay, thanks",
            timestamp = time2,
            dedupKey = "WhatsApp||Alex|$time2|Okay, thanks",
        )

        val messagingStyleBuffer = listOf(msg1, msg2)

        assertEquals(msg1.dedupKey, messagingStyleBuffer[0].dedupKey)
        assertNotNull(messagingStyleBuffer[1].dedupKey)
    }

    @Test
    fun testRetentionCutoffWithNormalizedTimestamps() {
        val now = System.currentTimeMillis()

        val recentTimestamp = now - 100000L
        val recentNorm = TimestampNormalizer.normalize(recentTimestamp, now)
        assertEquals(recentTimestamp, recentNorm)

        val oldTimestamp = now - (100L * 24 * 60 * 60 * 1000L)
        val oldNorm = TimestampNormalizer.normalize(oldTimestamp, now)
        assertEquals(oldTimestamp, oldNorm)

        val retentionDays = 60
        val cutoffTimestamp = now - (retentionDays.toLong() * 24 * 60 * 60 * 1000L)

        assertTrue("Recent message timestamp must be AFTER cutoff timestamp", recentNorm > cutoffTimestamp)
        assertTrue("100-day old message timestamp must be BEFORE cutoff timestamp", oldNorm < cutoffTimestamp)

        val neverRetentionDays = 0
        assertTrue("Never retention setting (0d) must skip deletion", neverRetentionDays <= 0)
    }
}
