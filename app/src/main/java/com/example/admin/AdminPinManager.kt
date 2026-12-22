package com.example.admin

import android.content.Context
import android.util.Base64
import java.security.MessageDigest
import java.security.SecureRandom

/**
 * Manages the owner's secret PIN for the standalone Salati Admin Inbox launcher app.
 * Initialized with default PIN `0000` (accepts Arabic-Indic `٠٠٠٠`) stored strictly as
 * a salted SHA-256 digest with brute-force cooldown. The owner can change it permanently
 * at any time from inside the app.
 */
class AdminPinManager(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(
        PREFS_NAME,
        Context.MODE_PRIVATE
    )

    init {
        ensureDefaultPinSeeded()
    }

    private fun ensureDefaultPinSeeded() {
        val currentVersion = prefs.getInt(KEY_SEED_VERSION, 0)
        if (currentVersion < CURRENT_SEED_VERSION) {
            storePinHash(DEFAULT_PIN, seedVersion = CURRENT_SEED_VERSION)
        }
    }

    fun hasPin(): Boolean =
        !prefs.getString(KEY_HASH, null).isNullOrBlank() &&
            !prefs.getString(KEY_SALT, null).isNullOrBlank()

    fun setPin(rawPin: String): Boolean {
        val clean = normalizeDigits(rawPin.trim())
        if (!PIN_REGEX.matches(clean)) return false
        return storePinHash(clean, seedVersion = CURRENT_SEED_VERSION)
    }

    private fun storePinHash(cleanPin: String, seedVersion: Int): Boolean {
        val saltBytes = ByteArray(16)
        SecureRandom().nextBytes(saltBytes)
        val saltB64 = Base64.encodeToString(saltBytes, Base64.NO_WRAP)
        val hashB64 = hashPin(cleanPin, saltBytes)
        return prefs.edit()
            .putString(KEY_SALT, saltB64)
            .putString(KEY_HASH, hashB64)
            .putInt(KEY_SEED_VERSION, seedVersion)
            .putInt(KEY_FAILED_ATTEMPTS, 0)
            .putLong(KEY_LOCKOUT_UNTIL, 0L)
            .commit()
    }

    /**
     * Resets the locally stored PIN digest back to the default PIN (`0000`) and clears
     * lockout counters so the owner can re-enter and set a new PIN from inside the app.
     * Cloud admin access remains strictly protected by verified Firebase Authentication
     * enforced server-side in Firestore security rules.
     */
    fun resetPin(): Boolean = storePinHash(DEFAULT_PIN, seedVersion = CURRENT_SEED_VERSION)

    fun lockoutRemainingSeconds(): Int {
        val until = prefs.getLong(KEY_LOCKOUT_UNTIL, 0L)
        val remainingMs = until - System.currentTimeMillis()
        return if (remainingMs > 0L) ((remainingMs + 999L) / 1000L).toInt() else 0
    }

    fun verifyPin(rawPin: String): VerifyResult {
        val remaining = lockoutRemainingSeconds()
        if (remaining > 0) return VerifyResult.LockedOut(remaining)

        val saltB64 = prefs.getString(KEY_SALT, null) ?: return VerifyResult.NotConfigured
        val expectedHashB64 = prefs.getString(KEY_HASH, null) ?: return VerifyResult.NotConfigured

        val saltBytes = runCatching { Base64.decode(saltB64, Base64.NO_WRAP) }.getOrNull()
            ?: return VerifyResult.NotConfigured
        val clean = normalizeDigits(rawPin.trim())
        val actualHashB64 = hashPin(clean, saltBytes)

        val expectedBytes = expectedHashB64.toByteArray(Charsets.UTF_8)
        val actualBytes = actualHashB64.toByteArray(Charsets.UTF_8)
        val match = MessageDigest.isEqual(expectedBytes, actualBytes)

        return if (match) {
            prefs.edit()
                .putInt(KEY_FAILED_ATTEMPTS, 0)
                .putLong(KEY_LOCKOUT_UNTIL, 0L)
                .commit()
            VerifyResult.Success
        } else {
            val attempts = prefs.getInt(KEY_FAILED_ATTEMPTS, 0) + 1
            if (attempts >= MAX_ATTEMPTS) {
                val until = System.currentTimeMillis() + LOCKOUT_DURATION_MS
                prefs.edit()
                    .putInt(KEY_FAILED_ATTEMPTS, 0)
                    .putLong(KEY_LOCKOUT_UNTIL, until)
                    .commit()
                VerifyResult.LockedOut((LOCKOUT_DURATION_MS / 1000L).toInt())
            } else {
                prefs.edit().putInt(KEY_FAILED_ATTEMPTS, attempts).commit()
                VerifyResult.WrongPin(MAX_ATTEMPTS - attempts)
            }
        }
    }

    private fun hashPin(pin: String, salt: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256")
        digest.update(salt)
        val first = digest.digest(pin.toByteArray(Charsets.UTF_8))
        // Extra stretching rounds to slow offline guessing
        var current = first
        repeat(4000) {
            digest.reset()
            digest.update(salt)
            current = digest.digest(current)
        }
        return Base64.encodeToString(current, Base64.NO_WRAP)
    }

    sealed class VerifyResult {
        data object Success : VerifyResult()
        data object NotConfigured : VerifyResult()
        data class WrongPin(val attemptsLeft: Int) : VerifyResult()
        data class LockedOut(val secondsRemaining: Int) : VerifyResult()
    }

    companion object {
        private const val PREFS_NAME = "salati_admin_pin_store"
        private const val KEY_SALT = "pin_salt"
        private const val KEY_HASH = "pin_hash"
        private const val KEY_SEED_VERSION = "default_pin_seed_version"
        private const val KEY_FAILED_ATTEMPTS = "failed_attempts"
        private const val KEY_LOCKOUT_UNTIL = "lockout_until"
        private const val MAX_ATTEMPTS = 5
        private const val LOCKOUT_DURATION_MS = 30_000L
        private const val CURRENT_SEED_VERSION = 1
        private const val DEFAULT_PIN = "0000"
        private val PIN_REGEX = Regex("^\\d{4,6}$")
        const val ADMIN_EMAIL = "mohammedemad14112012@gmail.com"

        /**
         * Converts Arabic-Indic (٠-٩) and Persian (۰-۹) digits to standard ASCII digits (0-9).
         */
        fun normalizeDigits(input: String): String = buildString(input.length) {
            for (ch in input) {
                when (ch) {
                    in '\u0660'..'\u0669' -> append('0' + (ch - '\u0660'))
                    in '\u06F0'..'\u06F9' -> append('0' + (ch - '\u06F0'))
                    else -> append(ch)
                }
            }
        }
    }
}
