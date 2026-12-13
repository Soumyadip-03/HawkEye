package com.soumyadip.hawkeye.backup

import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

object CryptoUtils {
    private const val ALGORITHM = "AES"
    private const val TRANSFORMATION = "AES/GCM/NoPadding"
    private const val KEY_SIZE = 256
    private const val ITERATION_COUNT = 600_000 // Recommended for PBKDF2
    private const val SALT_LENGTH = 16
    private const val IV_LENGTH = 12
    private const val TAG_LENGTH = 128

    fun generateSalt(): ByteArray = ByteArray(SALT_LENGTH).apply { SecureRandom().nextBytes(this) }
    fun generateIv(): ByteArray = ByteArray(IV_LENGTH).apply { SecureRandom().nextBytes(this) }

    fun deriveKey(password: String, salt: ByteArray): SecretKeySpec {
        val spec = PBEKeySpec(password.toCharArray(), salt, ITERATION_COUNT, KEY_SIZE)
        val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        val secretKey = factory.generateSecret(spec)
        return SecretKeySpec(secretKey.encoded, ALGORITHM)
    }

    fun getCipher(mode: Int, key: SecretKeySpec, iv: ByteArray): Cipher {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        val spec = GCMParameterSpec(TAG_LENGTH, iv)
        cipher.init(mode, key, spec)
        return cipher
    }
}
