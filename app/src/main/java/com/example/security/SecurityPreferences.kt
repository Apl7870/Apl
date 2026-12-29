package com.example.security

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.securityDataStore: DataStore<Preferences> by preferencesDataStore(name = "arpan_lab_security")

data class SecurityState(
    val isMasterUnlocked: Boolean = false,
    val failedMasterAttempts: Int = 0,
    val lockoutUntilEpochMs: Long = 0L,
    val activeSessionToken: String? = null,
    val lastPortalMode: String = "MAIN",
    val darkModeEnabled: Boolean = false,
)

class SecurityPreferences(private val context: Context) {
    private object Keys {
        val MASTER_UNLOCKED = booleanPreferencesKey("master_unlocked")
        val CUSTOM_MASTER_HASH = stringPreferencesKey("custom_master_hash")
        val CUSTOM_MASTER_SALT = stringPreferencesKey("custom_master_salt")
        val FAILED_ATTEMPTS = intPreferencesKey("failed_attempts")
        val LOCKOUT_UNTIL_MS = longPreferencesKey("lockout_until_ms")
        val ACTIVE_SESSION_TOKEN = stringPreferencesKey("active_session_token")
        val LAST_PORTAL_MODE = stringPreferencesKey("last_portal_mode")
        val DARK_MODE = booleanPreferencesKey("dark_mode")
    }

    val stateFlow: Flow<SecurityState> = context.securityDataStore.data.map { prefs ->
        SecurityState(
            isMasterUnlocked = prefs[Keys.MASTER_UNLOCKED] ?: false,
            failedMasterAttempts = prefs[Keys.FAILED_ATTEMPTS] ?: 0,
            lockoutUntilEpochMs = prefs[Keys.LOCKOUT_UNTIL_MS] ?: 0L,
            activeSessionToken = prefs[Keys.ACTIVE_SESSION_TOKEN],
            lastPortalMode = prefs[Keys.LAST_PORTAL_MODE] ?: "MAIN",
            darkModeEnabled = prefs[Keys.DARK_MODE] ?: false,
        )
    }

    suspend fun verifyAndUnlockMaster(candidate: String): Result<Unit> {
        val prefs = context.securityDataStore.data.first()
        val now = System.currentTimeMillis()
        val lockoutUntil = prefs[Keys.LOCKOUT_UNTIL_MS] ?: 0L
        if (now < lockoutUntil) {
            val remainingSec = ((lockoutUntil - now) / 1000L).coerceAtLeast(1L)
            return Result.failure(IllegalStateException("Too many failed attempts. Wait ${remainingSec}s."))
        }

        val customHash = prefs[Keys.CUSTOM_MASTER_HASH]
        val customSalt = prefs[Keys.CUSTOM_MASTER_SALT]
        val matched = SecurityCrypto.verifyMasterPassword(candidate, customHash, customSalt)
        if (matched) {
            context.securityDataStore.edit { edit ->
                edit[Keys.MASTER_UNLOCKED] = true
                edit[Keys.FAILED_ATTEMPTS] = 0
                edit[Keys.LOCKOUT_UNTIL_MS] = 0L
            }
            return Result.success(Unit)
        } else {
            val nextAttempts = (prefs[Keys.FAILED_ATTEMPTS] ?: 0) + 1
            val nextLockout = if (nextAttempts >= 5) now + 30_000L else 0L
            context.securityDataStore.edit { edit ->
                edit[Keys.FAILED_ATTEMPTS] = if (nextAttempts >= 5) 0 else nextAttempts
                edit[Keys.LOCKOUT_UNTIL_MS] = nextLockout
            }
            val msg = if (nextLockout > 0L) {
                "Incorrect master password. Locked for 30 seconds."
            } else {
                "Incorrect master password. Attempt $nextAttempts of 5."
            }
            return Result.failure(IllegalArgumentException(msg))
        }
    }

    suspend fun verifyMasterOnly(candidate: String): Boolean {
        val prefs = context.securityDataStore.data.first()
        return SecurityCrypto.verifyMasterPassword(
            candidate = candidate,
            customHashHex = prefs[Keys.CUSTOM_MASTER_HASH],
            customSaltHex = prefs[Keys.CUSTOM_MASTER_SALT],
        )
    }

    suspend fun changeMasterPassword(currentCandidate: String, newPassword: String): Result<Unit> {
        if (newPassword.trim().length < 6) {
            return Result.failure(IllegalArgumentException("New master password must be at least 6 characters."))
        }
        if (!verifyMasterOnly(currentCandidate)) {
            return Result.failure(IllegalArgumentException("Current master password is incorrect."))
        }
        val hashed = SecurityCrypto.hashSecret(newPassword.trim())
        context.securityDataStore.edit { edit ->
            edit[Keys.CUSTOM_MASTER_HASH] = hashed.hashHex
            edit[Keys.CUSTOM_MASTER_SALT] = hashed.saltHex
        }
        return Result.success(Unit)
    }

    suspend fun lockApp() {
        context.securityDataStore.edit { edit ->
            edit[Keys.MASTER_UNLOCKED] = false
            edit.remove(Keys.ACTIVE_SESSION_TOKEN)
        }
    }

    suspend fun setActiveSessionToken(token: String?) {
        context.securityDataStore.edit { edit ->
            if (token.isNullOrBlank()) {
                edit.remove(Keys.ACTIVE_SESSION_TOKEN)
            } else {
                edit[Keys.ACTIVE_SESSION_TOKEN] = token
            }
        }
    }

    suspend fun setLastPortalMode(mode: String) {
        context.securityDataStore.edit { edit ->
            edit[Keys.LAST_PORTAL_MODE] = mode
        }
    }

    suspend fun setDarkMode(enabled: Boolean) {
        context.securityDataStore.edit { edit ->
            edit[Keys.DARK_MODE] = enabled
        }
    }
}
