package com.soumyadip.haykeye.security

import android.content.Context
import android.database.sqlite.SQLiteDatabase as AndroidSQLiteDatabase
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.soumyadip.haykeye.data.AppDatabase
import com.soumyadip.haykeye.data.UrgentMessage
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import net.zetetic.database.sqlcipher.SupportOpenHelperFactory
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class DatabaseSecurityTest {

    private lateinit var context: Context
    private val testDbName = "test_encrypted_security.db"
    private val correctPassphrase = "correct_secret_passphrase_32_bytes!".toByteArray()
    private val wrongPassphrase = "wrong_secret_passphrase_32_bytes!!".toByteArray()

    @Before
    fun setUp() {
        try {
            System.loadLibrary("sqlcipher")
        } catch (_: Throwable) {}
        context = InstrumentationRegistry.getInstrumentation().targetContext
        context.deleteDatabase(testDbName)
    }

    @After
    fun tearDown() {
        context.deleteDatabase(testDbName)
    }

    @Test
    fun testEncryptedDatabaseOpensWithCorrectKey() = runBlocking {
        val factory = SupportOpenHelperFactory(correctPassphrase)
        val db = Room.databaseBuilder(context, AppDatabase::class.java, testDbName)
            .openHelperFactory(factory)
            .build()

        val dao = db.urgentMessageDao()
        val message = UrgentMessage(
            provider = "WhatsApp",
            senderName = "SecTest",
            preview = "Encrypted Test",
            fullText = "Encrypted Test Full Body",
            timestamp = System.currentTimeMillis(),
        )

        val id = dao.insertMessage(message)
        assertTrue(id > 0)

        val list = dao.getAllMessages().first()
        assertEquals(1, list.size)
        assertEquals("SecTest", list[0].senderName)

        db.close()
    }

    @Test
    fun testOpeningDatabaseWithWrongKeyFails() = runBlocking {
        val factory1 = SupportOpenHelperFactory(correctPassphrase)
        val db1 = Room.databaseBuilder(context, AppDatabase::class.java, testDbName)
            .openHelperFactory(factory1)
            .build()

        db1.urgentMessageDao().insertMessage(
            UrgentMessage(
                provider = "Gmail",
                senderName = "Secret",
                preview = "Secret Message",
                fullText = "Secret Message",
                timestamp = System.currentTimeMillis(),
            ),
        )
        db1.close()

        var failed = false
        try {
            val factory2 = SupportOpenHelperFactory(wrongPassphrase)
            val db2 = Room.databaseBuilder(context, AppDatabase::class.java, testDbName)
                .openHelperFactory(factory2)
                .build()

            db2.urgentMessageDao().getAllMessages().first()
            db2.close()
        } catch (_: Exception) {
            failed = true
        }

        assertTrue("Opening encrypted database with wrong passphrase MUST fail", failed)
    }

    @Test
    fun testPlaintextToEncryptedMigrationPreservesRecords() = runBlocking {
        val migrationDbName = "test_plaintext_to_encrypted.db"
        context.deleteDatabase(migrationDbName)

        try {
            // Step 1: Create a plain unencrypted SQLite database and insert test records
            val plainDbFile = context.getDatabasePath(migrationDbName)
            val plainDb = AndroidSQLiteDatabase.openOrCreateDatabase(plainDbFile, null)
            plainDb.execSQL("PRAGMA user_version = 3;")
            plainDb.execSQL(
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
                """.trimIndent(),
            )
            plainDb.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_urgent_messages_dedupKey ON urgent_messages(dedupKey);")

            plainDb.execSQL("INSERT INTO urgent_messages VALUES (1, 'WhatsApp', 'Alice', NULL, 'Msg 1', 'Msg 1', 1000, 0, 0, 'WhatsApp||Alice|1000|Msg 1');")
            plainDb.execSQL("INSERT INTO urgent_messages VALUES (2, 'Gmail', 'Bob', NULL, 'Msg 2', 'Msg 2', 2000, 0, 0, 'Gmail||Bob|2000|Msg 2');")
            plainDb.close()

            // Verify database is plaintext
            assertTrue(DatabaseMigrator.isDatabasePlaintext(context, migrationDbName))

            // Step 2: Execute plaintext to SQLCipher migration
            val migrationSuccess = DatabaseMigrator.migratePlaintextToEncrypted(context, migrationDbName, correctPassphrase)
            assertTrue("Migration should succeed", migrationSuccess)

            // Database should no longer be plaintext
            assertFalse(DatabaseMigrator.isDatabasePlaintext(context, migrationDbName))

            // Step 3: Open migrated database with Room using SupportOpenHelperFactory(correctPassphrase) and verify data
            val factory = SupportOpenHelperFactory(correctPassphrase)
            val encryptedDb = Room.databaseBuilder(context, AppDatabase::class.java, migrationDbName)
                .openHelperFactory(factory)
                .build()

            val migratedList = encryptedDb.urgentMessageDao().getAllMessages().first()
            assertEquals(2, migratedList.size)
            assertEquals("Bob", migratedList[0].senderName) // Sorted timestamp DESC
            assertEquals("Alice", migratedList[1].senderName)

            encryptedDb.close()
        } finally {
            context.deleteDatabase(migrationDbName)
        }
    }
}
