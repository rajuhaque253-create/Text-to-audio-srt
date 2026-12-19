package com.example.data.local

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.BuildConfig
import com.example.model.AudioFormat
import com.example.model.SrtGranularity
import com.example.model.VoiceLanguage
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

private val Context.studioDataStore by preferencesDataStore(name = "voicemaster_prefs")

data class StudioPreferences(
    val isDarkTheme: Boolean = true,
    val defaultSrtGranularity: SrtGranularity = SrtGranularity.SENTENCE,
    val defaultFormat: AudioFormat = AudioFormat.WAV,
    val defaultLanguage: VoiceLanguage = VoiceLanguage.BENGALI
)

class PreferencesRepository(context: Context) {
    private val appContext = context.applicationContext
    private val secretPrefs = appContext.getSharedPreferences("voicemaster_secure_keys", Context.MODE_PRIVATE)

    private object Keys {
        val DARK_THEME = booleanPreferencesKey("dark_theme")
        val DEFAULT_SRT = stringPreferencesKey("default_srt_mode")
        val DEFAULT_FORMAT = stringPreferencesKey("default_format")
        val DEFAULT_LANG = stringPreferencesKey("default_language")
    }

    val preferencesFlow: Flow<StudioPreferences> = appContext.studioDataStore.data.map { prefs ->
        StudioPreferences(
            isDarkTheme = prefs[Keys.DARK_THEME] ?: true,
            defaultSrtGranularity = SrtGranularity.fromRaw(prefs[Keys.DEFAULT_SRT] ?: SrtGranularity.SENTENCE.name),
            defaultFormat = AudioFormat.fromRaw(prefs[Keys.DEFAULT_FORMAT] ?: AudioFormat.WAV.name),
            defaultLanguage = VoiceLanguage.fromCode(prefs[Keys.DEFAULT_LANG] ?: VoiceLanguage.BENGALI.code)
        )
    }

    suspend fun setDarkTheme(enabled: Boolean) {
        appContext.studioDataStore.edit { it[Keys.DARK_THEME] = enabled }
    }

    suspend fun setDefaultSrtGranularity(mode: SrtGranularity) {
        appContext.studioDataStore.edit { it[Keys.DEFAULT_SRT] = mode.name }
    }

    suspend fun setDefaultFormat(format: AudioFormat) {
        appContext.studioDataStore.edit { it[Keys.DEFAULT_FORMAT] = format.name }
    }

    suspend fun setDefaultLanguage(language: VoiceLanguage) {
        appContext.studioDataStore.edit { it[Keys.DEFAULT_LANG] = language.code }
    }

    fun saveElevenLabsApiKey(rawKey: String) {
        val trimmed = rawKey.trim()
        if (trimmed.isEmpty()) {
            clearElevenLabsApiKey()
            return
        }
        val encrypted = encryptValue(trimmed)
        secretPrefs.edit()
            .putString(PREF_ELEVEN_CIPHER, encrypted.first)
            .putString(PREF_ELEVEN_IV, encrypted.second)
            .apply()
    }

    fun clearElevenLabsApiKey() {
        secretPrefs.edit()
            .remove(PREF_ELEVEN_CIPHER)
            .remove(PREF_ELEVEN_IV)
            .apply()
    }

    fun getElevenLabsApiKey(): String {
        val storedCipher = secretPrefs.getString(PREF_ELEVEN_CIPHER, null)
        val storedIv = secretPrefs.getString(PREF_ELEVEN_IV, null)
        if (!storedCipher.isNullOrBlank() && !storedIv.isNullOrBlank()) {
            val decrypted = decryptValue(storedCipher, storedIv)
            if (decrypted.isNotBlank()) return decrypted
        }
        val buildConfigKey = BuildConfig.ELEVENLABS_API_KEY
        if (buildConfigKey.isNotBlank() && buildConfigKey != "MY_ELEVENLABS_API_KEY") {
            return buildConfigKey
        }
        return ""
    }

    fun getElevenLabsKeySource(): String {
        val storedCipher = secretPrefs.getString(PREF_ELEVEN_CIPHER, null)
        if (!storedCipher.isNullOrBlank()) return "Saved securely on device"
        val buildConfigKey = BuildConfig.ELEVENLABS_API_KEY
        if (buildConfigKey.isNotBlank() && buildConfigKey != "MY_ELEVENLABS_API_KEY") {
            return "Injected from Secrets panel"
        }
        return "Not configured"
    }

    fun getMaskedElevenLabsKey(): String {
        val key = getElevenLabsApiKey()
        if (key.isBlank()) return ""
        return if (key.length > 8) {
            "${key.take(4)}••••••••${key.takeLast(4)}"
        } else {
            "••••••••"
        }
    }

    private fun getOrCreateSecretKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existing = keyStore.getEntry(KEY_ALIAS, null) as? KeyStore.SecretKeyEntry
        if (existing != null) return existing.secretKey

        val keyGenerator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        keyGenerator.init(spec)
        return keyGenerator.generateKey()
    }

    private fun encryptValue(plainText: String): Pair<String, String> {
        val cipher = Cipher.getInstance(AES_GCM_TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateSecretKey())
        val ivBase64 = Base64.encodeToString(cipher.iv, Base64.NO_WRAP)
        val cipherBytes = cipher.doFinal(plainText.toByteArray(Charsets.UTF_8))
        val cipherBase64 = Base64.encodeToString(cipherBytes, Base64.NO_WRAP)
        return cipherBase64 to ivBase64
    }

    private fun decryptValue(cipherBase64: String, ivBase64: String): String {
        return try {
            val cipher = Cipher.getInstance(AES_GCM_TRANSFORMATION)
            val iv = Base64.decode(ivBase64, Base64.NO_WRAP)
            val cipherBytes = Base64.decode(cipherBase64, Base64.NO_WRAP)
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateSecretKey(), GCMParameterSpec(128, iv))
            String(cipher.doFinal(cipherBytes), Charsets.UTF_8)
        } catch (_: Exception) {
            ""
        }
    }

    companion object {
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val KEY_ALIAS = "voicemaster_api_key_aes"
        private const val AES_GCM_TRANSFORMATION = "AES/GCM/NoPadding"
        private const val PREF_ELEVEN_CIPHER = "elevenlabs_cipher"
        private const val PREF_ELEVEN_IV = "elevenlabs_iv"
    }
}
