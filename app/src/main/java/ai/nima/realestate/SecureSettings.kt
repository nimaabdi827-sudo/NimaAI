package ai.nima.realestate

import android.content.Context
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey

class SecureSettings(context: Context) {
    private val masterKey = MasterKey.Builder(context)
        .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
        .build()
    private val prefs = EncryptedSharedPreferences.create(
        context,
        "nima_secure_settings",
        masterKey,
        EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
        EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
    )
    init { prefs.edit().remove("openai_api_key").remove("openai_model").apply() }

    var apiKey: String
        get() = prefs.getString("gemini_api_key", "") ?: ""
        set(value) { prefs.edit().putString("gemini_api_key", value.trim()).apply() }

    var model: String
        get() = prefs.getString("gemini_model", "gemini-3.5-flash-lite") ?: "gemini-3.5-flash-lite"
        set(value) { prefs.edit().putString("gemini_model", value.trim()).apply() }

    var speechModel: String
        get() = prefs.getString("gemini_speech_model", "gemini-3.8-flash-tts") ?: "gemini-3.8-flash-tts"
        set(value) { prefs.edit().putString("gemini_speech_model", value.trim()).apply() }

    fun hasApiKey() = apiKey.isNotBlank()
    fun clearKey() { prefs.edit().remove("gemini_api_key").apply() }
}

