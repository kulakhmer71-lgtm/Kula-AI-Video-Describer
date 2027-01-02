package com.kula.audiodubbing.data.repository

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import java.security.KeyStore
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.first

val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "alad_settings")

data class InitialMixerSettings(
    val dubbingVolume: Float,
    val dubbingMuted: Boolean,
    val originalVolume: Float,
    val originalMuted: Boolean
)

class UserPreferencesRepository(private val context: Context) {

    companion object {
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val API_KEY_ALIAS = "kula_audio_dubbing_api_key"
        private const val ENCRYPTED_KEY_PREFIX = "enc:"
        private const val GCM_IV_LENGTH = 12
        private const val GCM_TAG_BITS = 128

        val WS_URL = stringPreferencesKey("ws_url")
        val API_KEY = stringPreferencesKey("api_key")
        val SOURCE_LANG = stringPreferencesKey("source_lang")
        val TARGET_LANG = stringPreferencesKey("target_lang")
        val TARGET_LANG_DEFAULTED = booleanPreferencesKey("target_lang_defaulted")
        val TARGET_DIALECT = stringPreferencesKey("target_dialect")
        val VOLUME_RATIO = floatPreferencesKey("volume_ratio") // Dubbing volume
        val IS_DUBBING_MUTED = booleanPreferencesKey("is_dubbing_muted")
        val ORIGINAL_VOLUME = floatPreferencesKey("original_volume")
        val IS_ORIGINAL_MUTED = booleanPreferencesKey("is_original_muted")
        val VOICE_PERSONA = stringPreferencesKey("voice_persona")
        val DUBBING_MODE = stringPreferencesKey("dubbing_mode")
        val SHOW_DUAL_SUBTITLES = booleanPreferencesKey("show_dual_subtitles")

        const val MODE_HYBRID = "HYBRID"               // Voice dubbing + Live subtitles
        const val MODE_AUDIO_ONLY = "AUDIO_ONLY"       // Voice dubbing only
        const val MODE_SUBTITLE_ONLY = "SUBTITLE_ONLY" // Live subtitles only (silent mode)

        val AVAILABLE_VOICES = listOf(
            "Puck",    // Energetic & Friendly
            "Charon",  // Deep & Resonant
            "Aoede",   // Melodic & Warm
            "Fenrir",  // Crisp & Authoritative
            "Kore"     // Gentle & Calm
        )
    }

    val wsUrlFlow: Flow<String> = context.dataStore.data.map { it[WS_URL] ?: "ws://192.168.1.100:8000/ws/dub" }.distinctUntilChanged()
    val apiKeyFlow: Flow<String> = context.dataStore.data.map { decodeApiKey(it[API_KEY] ?: "") }.distinctUntilChanged()
    val sourceLangFlow: Flow<String> = context.dataStore.data.map { it[SOURCE_LANG] ?: "en" }.distinctUntilChanged()
    // Khmer is the first-run target language. Once the user changes it, keep their choice.
    val targetLangFlow: Flow<String> = context.dataStore.data.map { preferences ->
        if (preferences[TARGET_LANG_DEFAULTED] != true) "km"
        else preferences[TARGET_LANG] ?: "km"
    }.distinctUntilChanged()

    suspend fun readInitialMixerSettings(): InitialMixerSettings {
        val preferences = context.dataStore.data.first()
        return InitialMixerSettings(
            dubbingVolume = preferences[VOLUME_RATIO] ?: 1.0f,
            dubbingMuted = preferences[IS_DUBBING_MUTED] ?: false,
            originalVolume = preferences[ORIGINAL_VOLUME] ?: 0.30f,
            originalMuted = preferences[IS_ORIGINAL_MUTED] ?: false
        )
    }

    suspend fun ensureKhmerTargetLanguageDefault() {
        context.dataStore.edit { preferences ->
            if (preferences[TARGET_LANG_DEFAULTED] != true) {
                preferences[TARGET_LANG] = "km"
                preferences[TARGET_DIALECT] = ""
                preferences[TARGET_LANG_DEFAULTED] = true
            }
        }
    }
    val targetDialectFlow: Flow<String> = context.dataStore.data.map { it[TARGET_DIALECT] ?: "" }.distinctUntilChanged()
    val volumeRatioFlow: Flow<Float> = context.dataStore.data.map { it[VOLUME_RATIO] ?: 1.0f }.distinctUntilChanged()
    val isDubbingMutedFlow: Flow<Boolean> = context.dataStore.data.map { it[IS_DUBBING_MUTED] ?: false }.distinctUntilChanged()
    val originalVolumeFlow: Flow<Float> = context.dataStore.data.map { it[ORIGINAL_VOLUME] ?: 0.30f }.distinctUntilChanged()
    val isOriginalMutedFlow: Flow<Boolean> = context.dataStore.data.map { it[IS_ORIGINAL_MUTED] ?: false }.distinctUntilChanged()
    val voicePersonaFlow: Flow<String> = context.dataStore.data.map { it[VOICE_PERSONA] ?: "Puck" }.distinctUntilChanged()
    val dubbingModeFlow: Flow<String> = context.dataStore.data.map { it[DUBBING_MODE] ?: MODE_HYBRID }.distinctUntilChanged()
    val showDualSubtitlesFlow: Flow<Boolean> = context.dataStore.data.map { it[SHOW_DUAL_SUBTITLES] ?: true }.distinctUntilChanged()

    suspend fun updateWsUrl(url: String) { context.dataStore.edit { it[WS_URL] = url } }
    suspend fun updateApiKey(key: String) {
        context.dataStore.edit { it[API_KEY] = if (key.isBlank()) "" else encodeApiKey(key) }
    }

    /** Encrypt API keys stored in plaintext by older versions. */
    suspend fun migrateApiKeyToEncryptedStorage() {
        context.dataStore.edit { preferences ->
            val stored = preferences[API_KEY].orEmpty()
            if (stored.isNotBlank() && !stored.startsWith(ENCRYPTED_KEY_PREFIX)) {
                preferences[API_KEY] = encodeApiKey(stored)
            }
        }
    }

    private fun encodeApiKey(value: String): String {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateApiKeySecret())
        val encrypted = cipher.doFinal(value.toByteArray(Charsets.UTF_8))
        return ENCRYPTED_KEY_PREFIX + Base64.encodeToString(cipher.iv + encrypted, Base64.NO_WRAP)
    }

    private fun decodeApiKey(value: String): String {
        if (value.isBlank()) return ""
        if (!value.startsWith(ENCRYPTED_KEY_PREFIX)) return value
        return runCatching {
            val payload = Base64.decode(value.removePrefix(ENCRYPTED_KEY_PREFIX), Base64.NO_WRAP)
            require(payload.size > GCM_IV_LENGTH)
            val iv = payload.copyOfRange(0, GCM_IV_LENGTH)
            val ciphertext = payload.copyOfRange(GCM_IV_LENGTH, payload.size)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateApiKeySecret(), GCMParameterSpec(GCM_TAG_BITS, iv))
            String(cipher.doFinal(ciphertext), Charsets.UTF_8)
        }.getOrDefault("")
    }

    private fun getOrCreateApiKeySecret(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        (keyStore.getKey(API_KEY_ALIAS, null) as? SecretKey)?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        generator.init(
            KeyGenParameterSpec.Builder(
                API_KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setRandomizedEncryptionRequired(true)
                .build()
        )
        return generator.generateKey()
    }
    suspend fun updateSourceLang(lang: String) { context.dataStore.edit { it[SOURCE_LANG] = lang } }
    suspend fun updateTargetLang(lang: String) { context.dataStore.edit { it[TARGET_LANG] = lang; it[TARGET_LANG_DEFAULTED] = true } }
    suspend fun updateTargetDialect(dialect: String) { context.dataStore.edit { it[TARGET_DIALECT] = dialect } }
    suspend fun updateVolumeRatio(ratio: Float) { context.dataStore.edit { it[VOLUME_RATIO] = ratio } }
    suspend fun updateDubbingMuted(muted: Boolean) { context.dataStore.edit { it[IS_DUBBING_MUTED] = muted } }
    suspend fun updateOriginalVolume(volume: Float) { context.dataStore.edit { it[ORIGINAL_VOLUME] = volume } }
    suspend fun updateOriginalMuted(muted: Boolean) { context.dataStore.edit { it[IS_ORIGINAL_MUTED] = muted } }
    suspend fun updateVoicePersona(voice: String) { context.dataStore.edit { it[VOICE_PERSONA] = voice } }
    suspend fun updateDubbingMode(mode: String) { context.dataStore.edit { it[DUBBING_MODE] = mode } }
    suspend fun updateShowDualSubtitles(show: Boolean) { context.dataStore.edit { it[SHOW_DUAL_SUBTITLES] = show } }
}
