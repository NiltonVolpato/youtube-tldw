package to.volpa.youtubetldw.config

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log

/**
 * BroadcastReceiver guarded by {@code android.permission.DUMP} so configuration can be
 * pushed cleanly from {@code adb shell am broadcast} without exposing writes to third-party apps.
 *
 * <p>Example:
 * <pre>
 * adb shell am broadcast -a to.volpa.youtubetldw.CONFIGURE \
 *   -n to.volpa.youtubetldw/.config.ConfigReceiver \
 *   --es api_key "AIza..." \
 *   --es model "gemini-4-hydrogen"
 * </pre>
 */
class ConfigReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_CONFIGURE) {
            Log.w(LOG_TAG, "Ignoring unexpected broadcast action: ${intent.action}")
            return
        }

        val apiKey = intent.getStringExtra(EXTRA_API_KEY)
        val model = intent.getStringExtra(EXTRA_MODEL)
        if (apiKey == null && model == null) {
            Log.w(LOG_TAG, "Configure broadcast had neither '$EXTRA_API_KEY' nor '$EXTRA_MODEL' extra.")
            return
        }

        val updated = ConfigStore.getInstance(context).update(apiKey = apiKey, model = model)
        Log.i(
            LOG_TAG,
            "Updated config: model=${updated.model}, apiKey=${updated.maskedApiKey()}",
        )
    }

    companion object {
        const val ACTION_CONFIGURE = "to.volpa.youtubetldw.CONFIGURE"
        const val EXTRA_API_KEY = "api_key"
        const val EXTRA_MODEL = "model"
        private const val LOG_TAG = "YouTubeTLDWConfig"
    }
}
