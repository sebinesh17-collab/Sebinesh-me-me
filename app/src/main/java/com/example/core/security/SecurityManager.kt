package com.example.core.security

import android.content.Context
import androidx.biometric.BiometricManager
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.securityDataStore by preferencesDataStore(name = "neural_studio_security")

class SecurityManager(private val context: Context) {

    companion object {
        private val KEY_PIN_HASH = stringPreferencesKey("pin_hash")
        private val KEY_BIOMETRIC_ENABLED = booleanPreferencesKey("biometric_enabled")
        private val KEY_LOCK_ENABLED = booleanPreferencesKey("lock_enabled")
        private val KEY_THEME_MODE = stringPreferencesKey("theme_mode")
        private val KEY_ACTIVE_PROJECT_ID = stringPreferencesKey("active_project_id")
    }

    val isLockEnabled: Flow<Boolean> = context.securityDataStore.data.map { prefs ->
        prefs[KEY_LOCK_ENABLED] ?: false
    }

    val isBiometricEnabled: Flow<Boolean> = context.securityDataStore.data.map { prefs ->
        prefs[KEY_BIOMETRIC_ENABLED] ?: false
    }

    val hasPinConfigured: Flow<Boolean> = context.securityDataStore.data.map { prefs ->
        !prefs[KEY_PIN_HASH].isNullOrBlank()
    }

    val themeModeFlow: Flow<String> = context.securityDataStore.data.map { prefs ->
        prefs[KEY_THEME_MODE] ?: "DARK"
    }

    val activeProjectIdFlow: Flow<String?> = context.securityDataStore.data.map { prefs ->
        prefs[KEY_ACTIVE_PROJECT_ID]
    }

    suspend fun setThemeMode(mode: String) {
        context.securityDataStore.edit { it[KEY_THEME_MODE] = mode }
    }

    suspend fun setActiveProjectId(projectId: String) {
        context.securityDataStore.edit { it[KEY_ACTIVE_PROJECT_ID] = projectId }
    }

    suspend fun setPin(pin: String) {
        val hash = KeystoreCryptoManager.sha256String("neural_pin_salt:$pin")
        context.securityDataStore.edit {
            it[KEY_PIN_HASH] = hash
            it[KEY_LOCK_ENABLED] = true
        }
    }

    suspend fun verifyPin(pin: String): Boolean {
        val stored = context.securityDataStore.data.first()[KEY_PIN_HASH] ?: return false
        val candidate = KeystoreCryptoManager.sha256String("neural_pin_salt:$pin")
        return stored == candidate
    }

    suspend fun disableLock() {
        context.securityDataStore.edit {
            it[KEY_LOCK_ENABLED] = false
            it[KEY_BIOMETRIC_ENABLED] = false
            it.remove(KEY_PIN_HASH)
        }
    }

    suspend fun setBiometricEnabled(enabled: Boolean) {
        context.securityDataStore.edit {
            it[KEY_BIOMETRIC_ENABLED] = enabled
            if (enabled) it[KEY_LOCK_ENABLED] = true
        }
    }

    fun isBiometricHardwareAvailable(): Boolean {
        val manager = BiometricManager.from(context)
        val result = manager.canAuthenticate(
            BiometricManager.Authenticators.BIOMETRIC_STRONG or
                BiometricManager.Authenticators.DEVICE_CREDENTIAL
        )
        return result == BiometricManager.BIOMETRIC_SUCCESS
    }
}
