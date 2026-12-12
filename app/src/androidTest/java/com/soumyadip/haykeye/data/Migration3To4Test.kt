package com.soumyadip.haykeye.data

import android.content.Context
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.soumyadip.haykeye.security.DatabaseKeyManager
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import net.zetetic.database.sqlcipher.SQLiteDatabase
import net.zetetic.database.sqlcipher.SupportOpenHelperFactory
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.IOException

@RunWith(AndroidJUnit4::class)
class Migration3To4Test {

    private val dbName = "migration_test_db"
    private lateinit var context: Context
    private lateinit var passphrase: ByteArray

    @Before
    fun setup() {
        context = InstrumentationRegistry.getInstrumentation().targetContext
        context.deleteDatabase(dbName)
        
        try {
            System.loadLibrary("sqlcipher")
        } catch (e: Throwable) {
            // Ignore
        }
        
        val keyManager = DatabaseKeyManager(context)
        passphrase = keyManager.getOrCreatePassphrase()
    }

    @After
    @Throws(IOException::class)
    fun teardown() {
        context.deleteDatabase(dbName)
    }

    @Test
    fun testMigration3To4() = runBlocking {
        val factory = SupportOpenHelperFactory(passphrase)
        
        // Step 1: Create a raw v3 encrypted database and insert some legacy data manually
        val dbPath = context.getDatabasePath(dbName)
        val v3Db = SQLiteDatabase.openDatabase(
            dbPath.absolutePath,
            passphrase,
            null,
            SQLiteDatabase.OPEN_READWRITE or SQLiteDatabase.CREATE_IF_NECESSARY,
            null
        )
        
        v3Db.execSQL("PRAGMA user_version = 3;")
        v3Db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS urgent_messages (
                id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                provider TEXT NOT NULL,
                senderName TEXT NOT NULL,
                groupName TEXT,
                preview TEXT NOT NULL,
                fullText TEXT NOT NULL,
                timestamp INTEGER NOT NULL,
                isRead INTEGER NOT NULL,
                wasMentioned INTEGER NOT NULL,
                dedupKey TEXT NOT NULL
            );
            """.trimIndent()
        )
        v3Db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_urgent_messages_dedupKey ON urgent_messages(dedupKey);")
        v3Db.execSQL("CREATE TABLE IF NOT EXISTS room_master_table (id INTEGER PRIMARY KEY, identity_hash TEXT);")
        v3Db.execSQL("INSERT OR REPLACE INTO room_master_table (id, identity_hash) VALUES(42, 'f73f27f88a24ca418e2858ae6a0907e5');")
        
        val testTime1 = 1710000000000L
        val testTime2 = 1720000000000L
        
        v3Db.execSQL(
            "INSERT INTO urgent_messages (provider, senderName, groupName, preview, fullText, timestamp, isRead, wasMentioned, dedupKey) " +
            "VALUES ('WhatsApp', 'Alice', 'Family', 'Hello v3', 'Hello v3 text', $testTime1, 0, 1, 'WhatsApp|Family|Alice|$testTime1|Hello v3 text')"
        )
        
        v3Db.execSQL(
            "INSERT INTO urgent_messages (provider, senderName, groupName, preview, fullText, timestamp, isRead, wasMentioned, dedupKey) " +
            "VALUES ('Gmail', 'Boss', NULL, 'Important', 'Important report', $testTime2, 1, 0, 'Gmail||Boss|$testTime2|Important report')"
        )
        
        v3Db.close()
        
        // Step 2: Open with v4 and run the migration
        val v4Db = Room.databaseBuilder(context, AppDatabase::class.java, dbName)
            .openHelperFactory(factory)
            .addMigrations(AppDatabase.MIGRATION_1_2, AppDatabase.MIGRATION_2_3, AppDatabase.MIGRATION_3_4)
            .build()
            
        val dao = v4Db.urgentMessageDao()
        val messages = dao.getAllMessages().first()
        
        // Step 3: Verify the migration results
        assertEquals(2, messages.size)
        
        // Message 2 (most recent timestamp first)
        val msg1 = messages[0] 
        assertEquals("Gmail", msg1.provider)
        assertEquals("Boss", msg1.senderName)
        assertNull(msg1.groupName)
        assertTrue(msg1.isRead)
        assertEquals(testTime2, msg1.timestamp)
        // Verify migration mapping: capturedAtMillis should equal timestamp, expiresAtMillis should be null
        assertEquals(testTime2, msg1.capturedAtMillis)
        assertNull(msg1.expiresAtMillis)
        
        // Message 1 (older timestamp)
        val msg2 = messages[1]
        assertEquals("WhatsApp", msg2.provider)
        assertEquals("Alice", msg2.senderName)
        assertEquals("Family", msg2.groupName)
        assertTrue(msg2.wasMentioned)
        assertEquals(testTime1, msg2.timestamp)
        // Verify migration mapping: capturedAtMillis should equal timestamp, expiresAtMillis should be null
        assertEquals(testTime1, msg2.capturedAtMillis)
        assertNull(msg2.expiresAtMillis)
        
        v4Db.close()
    }
}
