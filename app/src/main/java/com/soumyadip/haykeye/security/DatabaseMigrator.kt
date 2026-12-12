package com.soumyadip.haykeye.security

import android.content.Context
import android.database.sqlite.SQLiteDatabase as AndroidSQLiteDatabase
import android.util.Log
import net.zetetic.database.sqlcipher.SQLiteDatabase as SqlCipherDatabase

object DatabaseMigrator {

    private const val TAG = "HaykeyeDatabaseMigrator"

    init {
        try {
            System.loadLibrary("sqlcipher")
        } catch (e: Throwable) {
            Log.e(TAG, "Failed to load sqlcipher native library: ${e.message}")
        }
    }

    fun isDatabasePlaintext(context: Context, dbName: String): Boolean {
        val dbFile = context.getDatabasePath(dbName)
        
        return dbFile.exists() && dbFile.length() > 0L && try {
            java.io.FileInputStream(dbFile).use { fis ->
                val header = ByteArray(16)
                fis.read(header) == 16 && String(header, Charsets.UTF_8).startsWith("SQLite format 3")
            }
        } catch (e: Exception) {
            Log.w(TAG, "isDatabasePlaintext check failed for '$dbName': ${e.message}")
            false
        }
    }

    fun migratePlaintextToEncrypted(context: Context, dbName: String, passphrase: ByteArray): Boolean {
        val dbFile = context.getDatabasePath(dbName)
        if (!dbFile.exists() || (dbFile.length() == 0L)) {
            Log.w(TAG, "Source database file '$dbName' does not exist or is empty.")
            return false
        }

        // 1. Flush active SQLite WAL log entries into the main database file first
        try {
            val walCheck = AndroidSQLiteDatabase.openDatabase(
                dbFile.absolutePath,
                null,
                AndroidSQLiteDatabase.OPEN_READWRITE,
            )
            val cursor = walCheck.rawQuery("PRAGMA wal_checkpoint(FULL);", null)
            cursor.moveToFirst()
            cursor.close()
            walCheck.rawQuery("PRAGMA journal_mode=DELETE;", null).close()
            walCheck.close()

            context.getDatabasePath("$dbName-wal").delete()
            context.getDatabasePath("$dbName-shm").delete()
        } catch (_: Exception) {
            // Ignore if WAL checkpoint is not required
        }

        AndroidSQLiteDatabase.releaseMemory()

        val tempDbName = "${dbName}_encrypted_temp"
        val tempDbFile = context.getDatabasePath(tempDbName)
        val backupDbName = "${dbName}_plaintext_backup"
        val backupDbFile = context.getDatabasePath(backupDbName)

        if (tempDbFile.exists()) {
            context.deleteDatabase(tempDbName)
        }
        if (backupDbFile.exists()) {
            context.deleteDatabase(backupDbName)
        }

        Log.d(TAG, "Starting safe plaintext to SQLCipher database migration for '$dbName'...")

        try {
            // 2. Open source plaintext database using Android SQLite
            val plaintextDb = AndroidSQLiteDatabase.openDatabase(
                dbFile.absolutePath,
                null,
                AndroidSQLiteDatabase.OPEN_READONLY,
            )

            var userVersion = 4
            try {
                val versionCursor = plaintextDb.rawQuery("PRAGMA user_version;", null)
                if (versionCursor.moveToFirst()) {
                    userVersion = versionCursor.getInt(0)
                }
                versionCursor.close()
            } catch (_: Exception) {}

            val cursor = plaintextDb.rawQuery("SELECT * FROM urgent_messages;", null)
            val idIndex = cursor.getColumnIndex("id")
            val providerIndex = cursor.getColumnIndex("provider")
            val senderIndex = cursor.getColumnIndex("senderName")
            val groupIndex = cursor.getColumnIndex("groupName")
            val previewIndex = cursor.getColumnIndex("preview")
            val fullTextIndex = cursor.getColumnIndex("fullText")
            val timeIndex = cursor.getColumnIndex("timestamp")
            val isReadIndex = cursor.getColumnIndex("isRead")
            val wasMentionedIndex = cursor.getColumnIndex("wasMentioned")
            val dedupIndex = cursor.getColumnIndex("dedupKey")
            val capturedIndex = cursor.getColumnIndex("capturedAtMillis")
            val expiresIndex = cursor.getColumnIndex("expiresAtMillis")

            data class RowData(
                val id: Long,
                val provider: String,
                val senderName: String,
                val groupName: String?,
                val preview: String,
                val fullText: String,
                val timestamp: Long,
                val isRead: Int,
                val wasMentioned: Int,
                val dedupKey: String,
                val capturedAtMillis: Long,
                val expiresAtMillis: Long?,
            )

            val sourceRows = mutableListOf<RowData>()
            while (cursor.moveToNext()) {
                val timestamp = cursor.getLong(timeIndex)
                sourceRows.add(
                    RowData(
                        id = cursor.getLong(idIndex),
                        provider = cursor.getString(providerIndex) ?: "",
                        senderName = cursor.getString(senderIndex) ?: "",
                        groupName = if (groupIndex >= 0) cursor.getString(groupIndex) else null,
                        preview = cursor.getString(previewIndex) ?: "",
                        fullText = cursor.getString(fullTextIndex) ?: "",
                        timestamp = timestamp,
                        isRead = cursor.getInt(isReadIndex),
                        wasMentioned = cursor.getInt(wasMentionedIndex),
                        dedupKey = if (dedupIndex >= 0) cursor.getString(dedupIndex) ?: "" else "",
                        capturedAtMillis = if (capturedIndex >= 0 && !cursor.isNull(capturedIndex)) cursor.getLong(capturedIndex) else timestamp,
                        expiresAtMillis = if (expiresIndex >= 0 && !cursor.isNull(expiresIndex)) cursor.getLong(expiresIndex) else null,
                    ),
                )
            }
            cursor.close()
            plaintextDb.close()

            // 3. Open new SQLCipher encrypted database and create schema
            val encryptedDb = SqlCipherDatabase.openDatabase(
                tempDbFile.absolutePath,
                passphrase,
                null,
                SqlCipherDatabase.OPEN_READWRITE or SqlCipherDatabase.CREATE_IF_NECESSARY,
                null,
            )

            encryptedDb.beginTransaction()
            try {
                encryptedDb.execSQL("PRAGMA user_version = $userVersion;")
                encryptedDb.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS urgent_messages (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        provider TEXT NOT NULL,
                        senderName TEXT NOT NULL,
                        groupName TEXT,
                        preview TEXT NOT NULL,
                        fullText TEXT NOT NULL,
                        timestamp INTEGER NOT NULL,
                        capturedAtMillis INTEGER NOT NULL DEFAULT 0,
                        expiresAtMillis INTEGER,
                        isRead INTEGER NOT NULL,
                        wasMentioned INTEGER NOT NULL,
                        dedupKey TEXT NOT NULL
                    );
                    """.trimIndent(),
                )
                encryptedDb.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_urgent_messages_dedupKey ON urgent_messages(dedupKey);")
                encryptedDb.execSQL("CREATE TABLE IF NOT EXISTS room_master_table (id INTEGER PRIMARY KEY, identity_hash TEXT);")
                encryptedDb.execSQL("INSERT OR REPLACE INTO room_master_table (id, identity_hash) VALUES(42, 'f73f27f88a24ca418e2858ae6a0907e5');")

                val stmt = encryptedDb.compileStatement(
                    "INSERT INTO urgent_messages (id, provider, senderName, groupName, preview, fullText, timestamp, capturedAtMillis, expiresAtMillis, isRead, wasMentioned, dedupKey) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?);",
                )

                for ((id, provider, senderName, groupName, preview, fullText, timestamp, isRead, wasMentioned, dedupKey, capturedAtMillis, expiresAtMillis) in sourceRows) {
                    stmt.bindLong(1, id)
                    stmt.bindString(2, provider)
                    stmt.bindString(3, senderName)
                    if (groupName != null) {
                        stmt.bindString(4, groupName)
                    } else {
                        stmt.bindNull(4)
                    }
                    stmt.bindString(5, preview)
                    stmt.bindString(6, fullText)
                    stmt.bindLong(7, timestamp)
                    stmt.bindLong(8, capturedAtMillis)
                    if (expiresAtMillis != null) {
                        stmt.bindLong(9, expiresAtMillis)
                    } else {
                        stmt.bindNull(9)
                    }
                    stmt.bindLong(10, isRead.toLong())
                    stmt.bindLong(11, wasMentioned.toLong())
                    val key = dedupKey.ifBlank { "${provider}|${groupName ?: ""}|${senderName}|${timestamp}|${fullText}" }
                    stmt.bindString(12, key)
                    stmt.executeInsert()
                    stmt.clearBindings()
                }

                encryptedDb.setTransactionSuccessful()
            } finally {
                encryptedDb.endTransaction()
            }

            // Flush WAL and set journal mode to DELETE so single database file contains all pages
            try {
                encryptedDb.rawQuery("PRAGMA wal_checkpoint(FULL);", null)?.close()
                encryptedDb.rawQuery("PRAGMA journal_mode=DELETE;", null)?.close()
            } catch (_: Exception) {}
            encryptedDb.close()

            // 4. Verify encrypted destination database
            val verificationDb = SqlCipherDatabase.openDatabase(
                tempDbFile.absolutePath,
                passphrase,
                null,
                SqlCipherDatabase.OPEN_READONLY,
                null,
            )
            val verifyCursor = verificationDb.rawQuery("SELECT COUNT(*) FROM urgent_messages;", null)
            val destCount = if (verifyCursor.moveToFirst()) verifyCursor.getInt(0) else -1
            verifyCursor.close()
            verificationDb.close()

            if (destCount != sourceRows.size) {
                Log.e(TAG, "Migration failed: expected ${sourceRows.size} rows, but got $destCount.")
                context.deleteDatabase(tempDbName)
                return false
            }

            Log.d(TAG, "Migration verified ($destCount rows). Swapping files safely...")

            dbFile.copyTo(backupDbFile, overwrite = true)
            context.deleteDatabase(dbName)
            tempDbFile.copyTo(dbFile, overwrite = true)

            // Final verification on dbFile
            val finalCheckDb = SqlCipherDatabase.openDatabase(
                dbFile.absolutePath,
                passphrase,
                null,
                SqlCipherDatabase.OPEN_READONLY,
                null,
            )
            val finalCursor = finalCheckDb.rawQuery("SELECT COUNT(*) FROM urgent_messages;", null)
            val finalCount = if (finalCursor.moveToFirst()) finalCursor.getInt(0) else -1
            finalCursor.close()
            finalCheckDb.close()

            if (finalCount != sourceRows.size) {
                Log.e(TAG, "Final verification failed. Rolling back from backup database.")
                backupDbFile.copyTo(dbFile, overwrite = true)
                context.deleteDatabase(backupDbName)
                context.deleteDatabase(tempDbName)
                return false
            }

            context.deleteDatabase(backupDbName)
            context.deleteDatabase(tempDbName)

            Log.d(TAG, "Plaintext database '$dbName' successfully migrated ($finalCount records preserved).")
            return true
        } catch (e: Exception) {
            Log.e(TAG, "Database migration failed: ${e.message}", e)
            context.deleteDatabase(tempDbName)
            context.deleteDatabase(backupDbName)
            return false
        }
    }
}
