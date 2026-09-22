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

    var apiKey: String
        get() = prefs.getString("openai_api_key", "") ?: ""
        set(value) { prefs.edit().putString("openai_api_key", value.trim()).apply() }

    var model: String
        get() = prefs.getString("openai_model", "gpt-5") ?: "gpt-5"
        set(value) { prefs.edit().putString("openai_model", value.trim()).apply() }

    fun hasApiKey() = apiKey.isNotBlank()
    fun clearKey() { prefs.edit().remove("openai_api_key").apply() }
}
