package to.volpa.youtubetldw.config

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Process-wide SharedPreferences-backed configuration store sharing a single [StateFlow]
 * across activities and broadcast receivers (avoids WeakHashMap listener GC under R8).
 */
internal class ConfigStore private constructor(context: Context) {
    private val preferences: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _config = MutableStateFlow(readSnapshot())
    val config: StateFlow<AppConfig> = _config.asStateFlow()

    fun current(): AppConfig = _config.value

    fun update(apiKey: String? = null, model: String? = null): AppConfig {
        val editor = preferences.edit()
        if (apiKey != null) {
            editor.putString(KEY_API_KEY, apiKey.trim())
        }
        if (model != null) {
            val cleaned = model.trim()
            if (cleaned.isNotEmpty()) {
                editor.putString(KEY_MODEL, cleaned)
            }
        }
        editor.apply()
        val updated = readSnapshot()
        _config.value = updated
        return updated
    }

    private fun readSnapshot(): AppConfig {
        val key = preferences.getString(KEY_API_KEY, "").orEmpty().trim()
        val model = preferences.getString(KEY_MODEL, AppConfig.DEFAULT_MODEL)
            .orEmpty()
            .trim()
            .ifEmpty { AppConfig.DEFAULT_MODEL }
        return AppConfig(apiKey = key, model = model)
    }

    companion object {
        private const val PREFS_NAME = "youtube_tldw_config"
        private const val KEY_API_KEY = "api_key"
        private const val KEY_MODEL = "model"

        @Volatile
        private var instance: ConfigStore? = null

        fun getInstance(context: Context): ConfigStore =
            instance ?: synchronized(this) {
                instance ?: ConfigStore(context.applicationContext).also { instance = it }
            }
    }
}
