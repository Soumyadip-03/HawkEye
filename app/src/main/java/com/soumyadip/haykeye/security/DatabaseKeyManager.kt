package com.soumyadip.haykeye.security

import android.content.Context
import android.content.SharedPreferences
import android.security.keystore.KeyPermanentlyInvalidatedException
import android.util.Base64
import android.util.Log
import java.security.SecureRandom

class DatabaseLockedException(message: String, cause: Throwable? = null) : Exception(message, cause)
class KeyPermanentlyLostException(message: String, cause: Throwable? = null) : Exception(message, cause)

class DatabaseKeyManager(
    private val context: Context,
    private val keystoreManager: KeystoreManager = KeystoreManager(),
) {

    private val prefs: SharedPreferences = context.applicationContext.getSharedPreferences(
        PREFS_NAME,
        Context.MODE_PRIVATE,
    )

    fun getOrCreatePassphrase(): ByteArray {
        val encryptedBase64 = prefs.getString(KEY_ENCRYPTED_PASSPHRASE, null)
        val ivBase64 = prefs.getString(KEY_PASSPHRASE_IV, null)

        if (!encryptedBase64.isNullOrBlank() && !ivBase64.isNullOrBlank()) {
            val encryptedData = Base64.decode(encryptedBase64, Base64.NO_WRAP)
            val iv = Base64.decode(ivBase64, Base64.NO_WRAP)
            try {
                return keystoreManager.decryptPassphrase(encryptedData, iv)
            } catch (e: KeyPermanentlyInvalidatedException) {
                Log.e(TAG, "Master key permanently invalidated by OS: ${e.message}")
                throw KeyPermanentlyLostException("Master key permanently invalidated by OS.", e)
            } catch (e: Exception) {
                Log.e(TAG, "Failed to decrypt existing database passphrase from Keystore: ${e.message}")
                throw DatabaseLockedException("Database encryption passphrase cannot be decrypted. Key material may be corrupted, or Keystore is locked.", e)
            }
        }

        // CRITICAL SAFETY CHECK: If the database already exists, we MUST NOT generate a new password.
        // Generating a new password will cause SQLCipher to fail decryption, which triggers
        // the DefaultDatabaseErrorHandler to permanently delete the user's database.
        val dbFile = context.getDatabasePath("haykeye_database")
        if (dbFile.exists() && dbFile.length() > 0L) {
            throw KeyPermanentlyLostException("Fatal safety check: The database exists, but the encryption passphrase is missing from SharedPreferences. Generating a new key is blocked to prevent data loss.")
        }

        // Generate a new 256-bit (32 byte) secure random passphrase
        val newPassphrase = ByteArray(PASSPHRASE_SIZE_BYTES)
        SecureRandom().nextBytes(newPassphrase)

        try {
            val (encryptedData, iv) = keystoreManager.encryptPassphrase(newPassphrase)
            prefs.edit().apply {
                putString(KEY_ENCRYPTED_PASSPHRASE, Base64.encodeToString(encryptedData, Base64.NO_WRAP))
                putString(KEY_PASSPHRASE_IV, Base64.encodeToString(iv, Base64.NO_WRAP))
                apply()
            }
            return newPassphrase
        } catch (e: Exception) {
            Log.e(TAG, "Failed to encrypt and store database passphrase with Keystore: ${e.message}")
            throw IllegalStateException("Failed to securely store database encryption key.", e)
        }
    }

    companion object {
        private const val TAG = "HaykeyeDatabaseKeyManager"
        private const val PREFS_NAME = "haykeye_security_prefs"
        private const val KEY_ENCRYPTED_PASSPHRASE = "encrypted_db_passphrase"
        private const val KEY_PASSPHRASE_IV = "db_passphrase_iv"
        private const val PASSPHRASE_SIZE_BYTES = 32
    }
}
