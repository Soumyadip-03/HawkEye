package com.soumyadip.haykeye.data

import android.content.Context
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.IOException

@RunWith(AndroidJUnit4::class)
class CleanupLogicTest {

    private lateinit var db: AppDatabase
    private lateinit var dao: UrgentMessageDao

    @Before
    fun createDb() {
        val context: Context = InstrumentationRegistry.getInstrumentation().targetContext
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        dao = db.urgentMessageDao()
    }

    @After
    @Throws(IOException::class)
    fun closeDb() {
        db.close()
    }

    @Test
    fun testExpirationCleanupRules() = runBlocking {
        val now = 1000000L
        
        // 1. Future expiry: message remains.
        dao.insertMessage(createMsg("Future", expiresAt = now + 50000L))
        
        // 2. Expired timestamp: message is deleted.
        dao.insertMessage(createMsg("Expired", expiresAt = now - 50000L))
        
        // 3. NULL expiry: message remains.
        dao.insertMessage(createMsg("NullExpiry", expiresAt = null))
        
        // 4. Exact current time expiry: message is deleted (<= current time)
        dao.insertMessage(createMsg("ExactTime", expiresAt = now))
        
        // 5. Read/unread doesn't affect retention
        val readMsgId = dao.insertMessage(createMsg("ReadMsg", expiresAt = now + 50000L))
        dao.markRead(readMsgId, true)
        
        // Perform cleanup at `now`
        val deletedCount = dao.deleteExpiredMessages(now)
        
        // Verify exactly 2 were deleted (Expired and ExactTime)
        assertEquals(2, deletedCount)
        
        val remaining = dao.getAllMessages().first()
        // We inserted 5, 2 deleted -> 3 remaining
        assertEquals(3, remaining.size)
        
        val remainingSenders = remaining.map { it.senderName }
        assertEquals(true, remainingSenders.contains("Future"))
        assertEquals(true, remainingSenders.contains("NullExpiry"))
        assertEquals(true, remainingSenders.contains("ReadMsg"))
        
        // Ensure the read message is actually read
        val readMsg = remaining.first { it.senderName == "ReadMsg" }
        assertEquals(true, readMsg.isRead)
    }

    private fun createMsg(sender: String, expiresAt: Long?): UrgentMessage {
        return UrgentMessage(
            provider = "WhatsApp",
            senderName = sender,
            preview = "Test",
            fullText = "Test text",
            timestamp = 500000L,
            capturedAtMillis = 500000L,
            expiresAtMillis = expiresAt,
            dedupKey = "W||$sender|500000|Test"
        )
    }
}
