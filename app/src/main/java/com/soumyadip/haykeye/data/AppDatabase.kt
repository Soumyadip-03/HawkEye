package com.soumyadip.haykeye.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.soumyadip.haykeye.parser.WhatsAppParser
import com.soumyadip.haykeye.security.DatabaseKeyManager
import com.soumyadip.haykeye.security.DatabaseMigrator
import net.zetetic.database.sqlcipher.SupportOpenHelperFactory

@Database(entities = [UrgentMessage::class], version = 4, exportSchema = false)
abstract class AppDatabase : RoomDatabase() {

    abstract fun urgentMessageDao(): UrgentMessageDao

    companion object {
        const val DB_NAME = "haykeye_database"

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE urgent_messages ADD COLUMN dedupKey TEXT NOT NULL DEFAULT ''")

                db.execSQL(
                    """
                    UPDATE urgent_messages 
                    SET dedupKey = provider || '|' || COALESCE(groupName, '') || '|' || senderName || '|' || timestamp || '|' || fullText || '|legacy_' || id
                    WHERE dedupKey = '' OR dedupKey IS NULL
                    """.trimIndent(),
                )

                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_urgent_messages_dedupKey ON urgent_messages(dedupKey)")
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // 1. Drop existing unique index temporarily to avoid constraint exceptions
                db.execSQL("DROP INDEX IF EXISTS index_urgent_messages_dedupKey;")

                // 2. Read existing v2 rows to clean group names using canonical WhatsAppParser.cleanGroupName()
                val cursor = db.query("SELECT id, provider, groupName, senderName, preview, fullText, timestamp, isRead, wasMentioned FROM urgent_messages;")
                val idIndex = cursor.getColumnIndex("id")
                val providerIndex = cursor.getColumnIndex("provider")
                val groupIndex = cursor.getColumnIndex("groupName")
                val senderIndex = cursor.getColumnIndex("senderName")
                val previewIndex = cursor.getColumnIndex("preview")
                val fullTextIndex = cursor.getColumnIndex("fullText")
                val timeIndex = cursor.getColumnIndex("timestamp")
                val isReadIndex = cursor.getColumnIndex("isRead")
                val wasMentionedIndex = cursor.getColumnIndex("wasMentioned")

                data class TempRow(
                    val id: Long,
                    val provider: String,
                    val rawGroup: String?,
                    val cleanGroup: String?,
                    val senderName: String,
                    val preview: String,
                    val fullText: String,
                    val timestamp: Long,
                    val isRead: Boolean,
                    val wasMentioned: Boolean,
                    val canonicalDedupKey: String,
                )

                val rows = mutableListOf<TempRow>()
                while (cursor.moveToNext()) {
                    val id = cursor.getLong(idIndex)
                    val provider = cursor.getString(providerIndex) ?: ""
                    val rawGroup = cursor.getString(groupIndex)
                    val cleanGroup = WhatsAppParser.cleanGroupName(rawGroup)
                    val senderName = cursor.getString(senderIndex) ?: ""
                    val preview = cursor.getString(previewIndex) ?: ""
                    val fullText = cursor.getString(fullTextIndex) ?: ""
                    val timestamp = cursor.getLong(timeIndex)
                    val isRead = cursor.getInt(isReadIndex) == 1
                    val wasMentioned = cursor.getInt(wasMentionedIndex) == 1

                    val canonicalDedupKey = "$provider|${cleanGroup ?: ""}|$senderName|$timestamp|$fullText"

                    rows.add(
                        TempRow(
                            id = id,
                            provider = provider,
                            rawGroup = rawGroup,
                            cleanGroup = cleanGroup,
                            senderName = senderName,
                            preview = preview,
                            fullText = fullText,
                            timestamp = timestamp,
                            isRead = isRead,
                            wasMentioned = wasMentioned,
                            canonicalDedupKey = canonicalDedupKey,
                        ),
                    )
                }
                cursor.close()

                // 3. Group by canonicalDedupKey to identify and collapse duplicates
                val grouped = rows.groupBy { it.canonicalDedupKey }

                val idsToDelete = mutableListOf<Long>()
                for ((canonicalKey, duplicates) in grouped) {
                    val minIdRow = duplicates.minByOrNull { it.id }!!
                    val isAnyRead = duplicates.any { it.isRead }
                    val isAnyMentioned = duplicates.any { it.wasMentioned }

                    val bindGroup = minIdRow.cleanGroup
                    val sqlUpdate = if (bindGroup != null) {
                        "UPDATE urgent_messages SET groupName = ?, dedupKey = ?, isRead = ?, wasMentioned = ? WHERE id = ${minIdRow.id};"
                    } else {
                        "UPDATE urgent_messages SET groupName = NULL, dedupKey = ?, isRead = ?, wasMentioned = ? WHERE id = ${minIdRow.id};"
                    }

                    if (bindGroup != null) {
                        db.execSQL(sqlUpdate, arrayOf<Any>(bindGroup, canonicalKey, if (isAnyRead) 1 else 0, if (isAnyMentioned) 1 else 0))
                    } else {
                        db.execSQL(sqlUpdate, arrayOf<Any>(canonicalKey, if (isAnyRead) 1 else 0, if (isAnyMentioned) 1 else 0))
                    }

                    for ((id) in duplicates) {
                        if (id != minIdRow.id) {
                            idsToDelete.add(id)
                        }
                    }
                }

                // 4. Delete duplicate rows safely
                if (idsToDelete.isNotEmpty()) {
                    val idListStr = idsToDelete.joinToString(",")
                    db.execSQL("DELETE FROM urgent_messages WHERE id IN ($idListStr);")
                }

                // 5. Re-create unique index on dedupKey cleanly
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_urgent_messages_dedupKey ON urgent_messages(dedupKey);")
            }
        }

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // Add new retention columns safely
                db.execSQL("ALTER TABLE urgent_messages ADD COLUMN capturedAtMillis INTEGER NOT NULL DEFAULT 0;")
                db.execSQL("ALTER TABLE urgent_messages ADD COLUMN expiresAtMillis INTEGER;")
                
                // Initialize capturedAtMillis with the existing timestamp for legacy messages.
                // We set expiresAtMillis = NULL (Never expire) to ensure no existing user data is unexpectedly deleted.
                db.execSQL("UPDATE urgent_messages SET capturedAtMillis = timestamp, expiresAtMillis = NULL;")
            }
        }

        @Volatile
        private var INSTANCE: AppDatabase? = null

        fun getDatabase(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                val appContext = context.applicationContext

                val keyManager = DatabaseKeyManager(appContext)
                val passphrase = keyManager.getOrCreatePassphrase()

                if (DatabaseMigrator.isDatabasePlaintext(appContext, DB_NAME)) {
                    DatabaseMigrator.migratePlaintextToEncrypted(appContext, DB_NAME, passphrase)
                }

                val factory = SupportOpenHelperFactory(passphrase)
                val instance = Room.databaseBuilder(
                    appContext,
                    AppDatabase::class.java,
                    DB_NAME,
                )
                    .openHelperFactory(factory)
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4)
                    .build()

                INSTANCE = instance
                instance
            }
        }
    }
}
