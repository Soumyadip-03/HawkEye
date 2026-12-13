package com.soumyadip.haykeye.backup

import android.content.Context
import android.net.Uri
import android.util.Log
import com.soumyadip.haykeye.data.AppDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.nio.ByteBuffer
import javax.crypto.Cipher
import javax.crypto.CipherInputStream
import javax.crypto.CipherOutputStream

object BackupManager {
    private const val TAG = "HaykeyeBackupManager"
    const val BACKUP_VERSION = 1
    
    suspend fun createBackup(context: Context, password: String, destinationUri: Uri): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val db = AppDatabase.getDatabase(context)
            db.openHelper.writableDatabase.execSQL("PRAGMA wal_checkpoint(TRUNCATE);")
            
            val dbFile = context.getDatabasePath(AppDatabase.DB_NAME)
            if (!dbFile.exists() || dbFile.length() == 0L) {
                return@withContext Result.failure(IllegalStateException("Source database file is missing or empty."))
            }

            val salt = CryptoUtils.generateSalt()
            val iv = CryptoUtils.generateIv()
            val secretKey = CryptoUtils.deriveKey(password, salt)
            val cipher = CryptoUtils.getCipher(Cipher.ENCRYPT_MODE, secretKey, iv)

            context.contentResolver.openOutputStream(destinationUri)?.use { outputStream ->
                outputStream.write(ByteBuffer.allocate(4).putInt(BACKUP_VERSION).array())
                outputStream.write(ByteBuffer.allocate(4).putInt(salt.size).array())
                outputStream.write(salt)
                outputStream.write(ByteBuffer.allocate(4).putInt(iv.size).array())
                outputStream.write(iv)

                CipherOutputStream(outputStream, cipher).use { cipherStream ->
                    FileInputStream(dbFile).use { inputStream ->
                        inputStream.copyTo(cipherStream)
                    }
                }
            } ?: throw Exception("Could not open destination URI for writing.")

            Log.d(TAG, "Secure backup created successfully.")
            Result.success(Unit)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to create backup", e)
            Result.failure(e)
        }
    }

    suspend fun restoreBackup(context: Context, password: String, sourceUri: Uri): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val dbFile = context.getDatabasePath(AppDatabase.DB_NAME)
            val tempFile = File(context.cacheDir, "temp_restore_db")
            if (tempFile.exists()) tempFile.delete()

            context.contentResolver.openInputStream(sourceUri)?.use { inputStream ->
                val versionBytes = ByteArray(4)
                if (inputStream.read(versionBytes) != 4) throw Exception("Invalid backup file.")
                val version = ByteBuffer.wrap(versionBytes).int
                if (version != BACKUP_VERSION) throw Exception("Unsupported backup version: $version")

                val saltLengthBytes = ByteArray(4)
                inputStream.read(saltLengthBytes)
                val salt = ByteArray(ByteBuffer.wrap(saltLengthBytes).int)
                inputStream.read(salt)

                val ivLengthBytes = ByteArray(4)
                inputStream.read(ivLengthBytes)
                val iv = ByteArray(ByteBuffer.wrap(ivLengthBytes).int)
                inputStream.read(iv)

                val secretKey = CryptoUtils.deriveKey(password, salt)
                val cipher = CryptoUtils.getCipher(Cipher.DECRYPT_MODE, secretKey, iv)
                
                try {
                    CipherInputStream(inputStream, cipher).use { cipherStream ->
                        FileOutputStream(tempFile).use { fileOut ->
                            cipherStream.copyTo(fileOut)
                        }
                    }
                } catch (e: Exception) {
                    tempFile.delete()
                    throw Exception("Incorrect password or corrupted backup.", e)
                }
            } ?: throw Exception("Could not open source URI for reading.")

            val walFile = context.getDatabasePath("${AppDatabase.DB_NAME}-wal")
            val shmFile = context.getDatabasePath("${AppDatabase.DB_NAME}-shm")
            
            AppDatabase.getDatabase(context).close()
            
            if (walFile.exists()) walFile.delete()
            if (shmFile.exists()) shmFile.delete()
            
            if (dbFile.exists()) dbFile.delete()
            tempFile.copyTo(dbFile, overwrite = true)
            tempFile.delete()

            Log.d(TAG, "Secure backup restored successfully.")
            Result.success(Unit)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to restore backup", e)
            Result.failure(e)
        }
    }
}
