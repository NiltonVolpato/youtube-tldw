package to.volpa.youtubetldw.config

/**
 * Persisted configuration for Gemini API requests.
 */
internal data class AppConfig(
    val apiKey: String = "",
    val model: String = DEFAULT_MODEL,
) {
    val hasApiKey: Boolean
        get() = apiKey.isNotBlank()

    /**
     * Returns a masked preview of [apiKey] safe for display in TV UI and logs.
     */
    fun maskedApiKey(): String {
        val trimmed = apiKey.trim()
        if (trimmed.isEmpty()) return "Not configured"
        if (trimmed.length <= 8) return "••••••••"
        return "${trimmed.take(4)}••••••••${trimmed.takeLast(4)}"
    }

    companion object {
        const val DEFAULT_MODEL = "gemini-flash-lite-latest"

        val MODEL_PRESETS = listOf(
            "gemini-flash-lite-latest",
            "gemini-4-hydrogen",
        )
    }
}
