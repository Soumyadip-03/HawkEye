package com.soumyadip.haykeye

import com.soumyadip.haykeye.data.UrgentMessage
import com.soumyadip.haykeye.parser.WhatsAppParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class Migration2To3Test {

    @Test
    fun testGroupNameCleaningForMigrationAllCases() {
        val cases = mapOf(
            "AIML5C ARTIFICIAL INTELLIGENCE (2 messages)" to "AIML5C ARTIFICIAL INTELLIGENCE",
            "AIML5C (Evening Batch) (3 messages)" to "AIML5C (Evening Batch)",
            "Project (2026) (15 new messages)" to "Project (2026)",
            "Group 123" to "Group 123",
            "Research (North)" to "Research (North)",
        )

        for ((input, expected) in cases) {
            val actual = WhatsAppParser.cleanGroupName(input)
            assertEquals("Failed for group name '$input'", expected, actual)
        }
    }

    @Test
    fun testDeduplicationCollapseLogicWithReadAndMentionFlags() {
        val t1 = 1740000000000L
        val text = "Students pls speak to sumana"

        val row1 = UrgentMessage(
            id = 10,
            provider = "WhatsApp Business",
            senderName = "~ Pranashi",
            groupName = "AIML5C (Evening Batch)",
            preview = text,
            fullText = text,
            timestamp = t1,
            isRead = false,
            wasMentioned = false,
            dedupKey = "WhatsApp Business|AIML5C (Evening Batch)|~ Pranashi|$t1|$text",
        )

        val row2 = UrgentMessage(
            id = 11,
            provider = "WhatsApp Business",
            senderName = "~ Pranashi",
            groupName = "AIML5C (Evening Batch) (2 messages)",
            preview = text,
            fullText = text,
            timestamp = t1,
            isRead = true,
            wasMentioned = true,
            dedupKey = "WhatsApp Business|AIML5C (Evening Batch) (2 messages)|~ Pranashi|$t1|$text",
        )

        val row3 = UrgentMessage(
            id = 12,
            provider = "WhatsApp Business",
            senderName = "~ Pranashi",
            groupName = "AIML5C (Evening Batch) (3 messages)",
            preview = text,
            fullText = text,
            timestamp = t1,
            isRead = false,
            wasMentioned = false,
            dedupKey = "WhatsApp Business|AIML5C (Evening Batch) (3 messages)|~ Pranashi|$t1|$text",
        )

        val rawList = listOf(row1, row2, row3)

        val collapsed = rawList.groupBy {
            "${it.provider}|${WhatsAppParser.cleanGroupName(it.groupName) ?: ""}|${it.senderName}|${it.timestamp}|${it.fullText}"
        }.map { (key, duplicates) ->
            val minId = duplicates.minOf { it.id }
            val isReadPreserved = duplicates.any { it.isRead }
            val wasMentionedPreserved = duplicates.any { it.wasMentioned }
            val first = duplicates.first { it.id == minId }
            first.copy(
                groupName = WhatsAppParser.cleanGroupName(first.groupName),
                isRead = isReadPreserved,
                wasMentioned = wasMentionedPreserved,
                dedupKey = key,
            )
        }

        assertEquals(1, collapsed.size)
        val retainedRow = collapsed[0]
        assertEquals(10L, retainedRow.id)
        assertEquals("AIML5C (Evening Batch)", retainedRow.groupName)
        assertTrue("isRead status must be preserved if any copy was read", retainedRow.isRead)
        assertTrue("wasMentioned status must be preserved if any copy was mentioned", retainedRow.wasMentioned)
        assertEquals("WhatsApp Business|AIML5C (Evening Batch)|~ Pranashi|$t1|$text", retainedRow.dedupKey)
    }

    @Test
    fun testDistinctTimestampMessagesPreserved() {
        val t1 = 1740000000000L
        val t2 = 1740000005000L
        val text = "Students pls speak to sumana"

        val rowA = UrgentMessage(id = 1, provider = "WhatsApp", senderName = "Pranashi", groupName = "AIML5C (Evening Batch)", preview = text, fullText = text, timestamp = t1, dedupKey = "WhatsApp|AIML5C (Evening Batch)|Pranashi|$t1|$text")
        val rowB = UrgentMessage(id = 2, provider = "WhatsApp", senderName = "Pranashi", groupName = "AIML5C (Evening Batch)", preview = text, fullText = text, timestamp = t2, dedupKey = "WhatsApp|AIML5C (Evening Batch)|Pranashi|$t2|$text")

        assertNotEquals(rowA.dedupKey, rowB.dedupKey)
    }
}
