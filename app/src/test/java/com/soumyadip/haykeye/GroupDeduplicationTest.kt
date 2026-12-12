package com.soumyadip.haykeye

import com.soumyadip.haykeye.classifier.ClassifierConfig
import com.soumyadip.haykeye.classifier.UrgencyClassifier
import com.soumyadip.haykeye.data.UrgentMessage
import com.soumyadip.haykeye.parser.WhatsAppParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GroupDeduplicationTest {

    @Test
    fun testStableGroupIdentityCleaning() {
        val raw1 = "AIML5C ARTIFICIAL INTELLIGENCE"
        val raw2 = "AIML5C ARTIFICIAL INTELLIGENCE (2 messages)"
        val raw3 = "AIML5C ARTIFICIAL INTELLIGENCE (3 messages)"
        val raw4 = "Family Group (15 new messages)"
        val raw5 = "Group 123"

        assertEquals("AIML5C ARTIFICIAL INTELLIGENCE", WhatsAppParser.cleanGroupName(raw1))
        assertEquals("AIML5C ARTIFICIAL INTELLIGENCE", WhatsAppParser.cleanGroupName(raw2))
        assertEquals("AIML5C ARTIFICIAL INTELLIGENCE", WhatsAppParser.cleanGroupName(raw3))
        assertEquals("Family Group", WhatsAppParser.cleanGroupName(raw4))
        assertEquals("Group 123", WhatsAppParser.cleanGroupName(raw5))
    }

    @Test
    fun testThreeMessageGroupNotificationSequence() {
        val config = ClassifierConfig()
        val provider = "WhatsApp Business"
        val rawGroup1 = "AIML5C ARTIFICIAL INTELLIGENCE"
        val rawGroup2 = "AIML5C ARTIFICIAL INTELLIGENCE (2 messages)"
        val rawGroup3 = "AIML5C ARTIFICIAL INTELLIGENCE (3 messages)"

        val cleanGroup1 = WhatsAppParser.cleanGroupName(rawGroup1)!!
        val cleanGroup2 = WhatsAppParser.cleanGroupName(rawGroup2)!!
        val cleanGroup3 = WhatsAppParser.cleanGroupName(rawGroup3)!!

        assertEquals(cleanGroup1, cleanGroup2)
        assertEquals(cleanGroup2, cleanGroup3)

        val t1 = 1740000000000L
        val t2 = 1740000120000L
        val t3 = 1740000300000L

        val m1Text = "Students pls speak to sumana , regarding practicals. Its important."
        val m1 = UrgentMessage(
            provider = provider,
            senderName = "~ Pranashi",
            groupName = cleanGroup1,
            preview = m1Text,
            fullText = m1Text,
            timestamp = t1,
            dedupKey = "$provider|$cleanGroup1|~ Pranashi|$t1|$m1Text",
        )

        val resultM1 = UrgencyClassifier.classify(m1, config)
        assertTrue("M1 must be classified as urgent", resultM1.isUrgent)

        val m2Text = "Sumana Unavailable"
        val m2 = UrgentMessage(
            provider = provider,
            senderName = "~ Surja",
            groupName = cleanGroup2,
            preview = m2Text,
            fullText = m2Text,
            timestamp = t2,
            dedupKey = "$provider|$cleanGroup2|~ Surja|$t2|$m2Text",
        )

        val m1ReParsedFromNotif2 = m1.copy(groupName = cleanGroup2, dedupKey = "$provider|$cleanGroup2|~ Pranashi|$t1|$m1Text")
        assertEquals(m1.dedupKey, m1ReParsedFromNotif2.dedupKey)

        val resultM2 = UrgencyClassifier.classify(m2, config)
        assertFalse("M2 ('Sumana Unavailable') must be classified as NOT urgent", resultM2.isUrgent)

        val m3Text = "Acha ekhoni call kor bolchi urgent"
        val m3 = UrgentMessage(
            provider = provider,
            senderName = "~ Pranashi",
            groupName = cleanGroup3,
            preview = m3Text,
            fullText = m3Text,
            timestamp = t3,
            dedupKey = "$provider|$cleanGroup3|~ Pranashi|$t3|$m3Text",
        )

        val m1ReParsedFromNotif3 = m1.copy(groupName = cleanGroup3, dedupKey = "$provider|$cleanGroup3|~ Pranashi|$t1|$m1Text")
        assertEquals(m1.dedupKey, m1ReParsedFromNotif3.dedupKey)

        val resultM3 = UrgencyClassifier.classify(m3, config)
        assertTrue("M3 ('Acha ekhoni call kor bolchi urgent') must be classified as urgent", resultM3.isUrgent)
    }

    @Test
    fun testSameTextDifferentTimestampIsDistinguishable() {
        val provider = "WhatsApp"
        val group = "AIML5C ARTIFICIAL INTELLIGENCE"
        val text = "Students pls speak to sumana"

        val t1 = 1740000000000L
        val t2 = 1740000005000L

        val msgA = UrgentMessage(provider = provider, senderName = "Pranashi", groupName = group, preview = text, fullText = text, timestamp = t1, dedupKey = "$provider|$group|Pranashi|$t1|$text")
        val msgB = UrgentMessage(provider = provider, senderName = "Pranashi", groupName = group, preview = text, fullText = text, timestamp = t2, dedupKey = "$provider|$group|Pranashi|$t2|$text")

        assertNotEquals("Messages with different timestamps must have different dedupKeys", msgA.dedupKey, msgB.dedupKey)
    }
}
