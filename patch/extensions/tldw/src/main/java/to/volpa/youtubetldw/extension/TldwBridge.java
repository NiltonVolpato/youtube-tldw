package to.volpa.youtubetldw.extension;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.util.Log;
import android.widget.Toast;

/**
 * Bridge invoked by patched {@code dev.cobalt.coat.BaseStarboardBridge.showAlertDialog}.
 *
 * <p>Intercepts sentinel calls ({@code title == "__TLDW__"}) from the injected userscript
 * and launches the YouTube TL;DW Android TV companion app with the video URL.
 */
@SuppressWarnings("unused")
public final class TldwBridge {
    private static final String LOG_TAG = "YouTubeTLDW";

    private TldwBridge() {
    }

    /**
     * Handles an intercepted {@code showAlertDialog} call from Cobalt's JavaScript layer.
     *
     * @param activity Current foreground Cobalt activity, or {@code null} if unavailable.
     * @param title    Dialog title passed from JavaScript; {@code "__TLDW__"} triggers launch.
     * @param message  Payload passed from JavaScript; expected to be a YouTube video URL when
     *                 {@code title} is the TL;DW sentinel.
     * @return {@code true} if the call was handled as a TL;DW request and the caller should
     *         return early; {@code false} to proceed with the original alert dialog.
     */
    public static boolean handleAlertDialog(Activity activity, String title, String message) {
        if (!TldwRequestParser.isTldwSentinel(title)) {
            return false;
        }

        String videoUrl = TldwRequestParser.parseYouTubeUrl(message);
        if (videoUrl == null) {
            Log.w(LOG_TAG, "Ignoring invalid TL;DW URL payload: " + message);
            showToast(activity, "YouTube TL;DW: invalid video URL");
            return true;
        }

        if (activity == null) {
            Log.w(LOG_TAG, "Cannot launch TL;DW without an active Activity for URL: " + videoUrl);
            return true;
        }

        activity.runOnUiThread(() -> launchSummarizer(activity, videoUrl));
        return true;
    }

    private static void launchSummarizer(Activity activity, String videoUrl) {
        Intent intent = new Intent(Intent.ACTION_SEND);
        intent.setType("text/plain");
        intent.putExtra(Intent.EXTRA_TEXT, videoUrl);
        intent.setPackage(TldwRequestParser.TARGET_PACKAGE);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);

        try {
            Log.i(LOG_TAG, "Launching YouTube TL;DW for URL: " + videoUrl);
            activity.startActivity(intent);
        } catch (ActivityNotFoundException exception) {
            Log.i(
                    LOG_TAG,
                    "YouTube TL;DW app (" + TldwRequestParser.TARGET_PACKAGE
                            + ") is not installed; requested URL: " + videoUrl
            );
            Toast.makeText(activity, "YouTube TL;DW app not installed", Toast.LENGTH_SHORT).show();
        } catch (RuntimeException exception) {
            Log.e(LOG_TAG, "Failed to launch YouTube TL;DW for URL: " + videoUrl, exception);
            Toast.makeText(activity, "YouTube TL;DW: failed to launch", Toast.LENGTH_SHORT).show();
        }
    }

    private static void showToast(Activity activity, String text) {
        if (activity == null) {
            return;
        }
        activity.runOnUiThread(() -> Toast.makeText(activity, text, Toast.LENGTH_SHORT).show());
    }
}
