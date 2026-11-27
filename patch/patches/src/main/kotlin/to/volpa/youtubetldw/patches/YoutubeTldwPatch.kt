package to.volpa.youtubetldw.patches

import app.revanced.patcher.extensions.addInstructionsWithLabels
import app.revanced.patcher.patch.PatchException
import app.revanced.patcher.patch.bytecodePatch
import app.revanced.patcher.patch.rawResourcePatch
import app.revanced.patcher.patch.stringOption

private const val EXTENSION_CLASS_DESCRIPTOR = "Lto/volpa/youtubetldw/extension/TldwBridge;"

private fun userscriptUrlBinaryPatch(userscriptUrlProvider: () -> String) = rawResourcePatch {
    apply {
        val rawUrl = userscriptUrlProvider()
        val paddedUrl: String
        val cspHostReplacement: String?
        try {
            paddedUrl = UserscriptUrlFormatter.formatPaddedUserscriptUrl(rawUrl)
            cspHostReplacement = UserscriptUrlFormatter.resolveCspHostReplacement(rawUrl)
        } catch (exception: IllegalArgumentException) {
            throw PatchException(exception.message ?: "Invalid userscript URL.", exception)
        }

        val urlNeedle = UserscriptUrlFormatter.ORIGINAL_USERSCRIPT_URL.toByteArray(Charsets.US_ASCII)
        val urlReplacement = paddedUrl.toByteArray(Charsets.US_ASCII)
        val cspNeedle = UserscriptUrlFormatter.ORIGINAL_CSP_HOST_SLOT.toByteArray(Charsets.US_ASCII)
        val cspReplacement = cspHostReplacement?.toByteArray(Charsets.US_ASCII)

        var patchedCount = 0
        for (libraryPath in UserscriptUrlFormatter.TARGET_LIBRARY_PATHS) {
            val libraryFile = get(libraryPath, copy = true)
            if (!libraryFile.exists()) continue

            var updatedBytes = try {
                UserscriptUrlFormatter.replaceBytesExactlyOnce(
                    haystack = libraryFile.readBytes(),
                    needle = urlNeedle,
                    replacement = urlReplacement,
                )
            } catch (exception: IllegalStateException) {
                throw PatchException(
                    "Failed to patch userscript URL in $libraryPath: ${exception.message}",
                    exception,
                )
            }

            if (cspReplacement != null) {
                updatedBytes = try {
                    UserscriptUrlFormatter.replaceBytesExactlyOnce(
                        haystack = updatedBytes,
                        needle = cspNeedle,
                        replacement = cspReplacement,
                    )
                } catch (exception: IllegalStateException) {
                    throw PatchException(
                        "Failed to patch CSP allowlist host in $libraryPath: ${exception.message}",
                        exception,
                    )
                }
            }

            libraryFile.writeBytes(updatedBytes)
            patchedCount++
        }

        if (patchedCount == 0) {
            throw PatchException(
                "No Cobalt native library found in APK (checked: ${
                    UserscriptUrlFormatter.TARGET_LIBRARY_PATHS.joinToString()
                }).",
            )
        }
    }
}

/**
 * ReVanced patch for TizenTube Cobalt that redirects userscript loading to the YouTube TL;DW
 * wrapper script and intercepts {@code BaseStarboardBridge.showAlertDialog} sentinel calls
 * to launch the YouTube TL;DW companion Android TV app.
 */
@Suppress("unused")
val youtubeTldwPatch = bytecodePatch(
    name = "YouTube TL;DW",
    description = "Adds a 'Summarize (TL;DW)' long-press menu option to TizenTube Cobalt that launches YouTube TL;DW.",
) {
    compatibleWith("io.gh.reisxd.tizentube.cobalt")

    val userscriptUrl by stringOption(
        name = "Userscript URL",
        default = UserscriptUrlFormatter.DEFAULT_USERSCRIPT_URL,
        description = "Userscript URL to inject into Cobalt (max 69 bytes including ?v=; custom hosts must be 13 bytes to replace tizentube.app in CSP).",
        required = true,
    ) { candidate ->
        candidate != null && runCatching {
            UserscriptUrlFormatter.formatPaddedUserscriptUrl(candidate)
            UserscriptUrlFormatter.resolveCspHostReplacement(candidate)
        }.isSuccess
    }

    extendWith("extensions/tldw.rve")

    dependsOn(
        userscriptUrlBinaryPatch { userscriptUrl!! },
    )

    apply {
        showAlertDialogMethod.addInstructionsWithLabels(
            0,
            """
                iget-object v0, p0, Ldev/cobalt/coat/BaseStarboardBridge;->mActivityHolder:Ldev/cobalt/util/Holder;
                invoke-virtual {v0}, Ldev/cobalt/util/Holder;->get()Ljava/lang/Object;
                move-result-object v0
                check-cast v0, Landroid/app/Activity;
                invoke-static {v0, p1, p2}, $EXTENSION_CLASS_DESCRIPTOR->handleAlertDialog(Landroid/app/Activity;Ljava/lang/String;Ljava/lang/String;)Z
                move-result v1
                if-eqz v1, :tldw_not_handled
                return-void
                :tldw_not_handled
                nop
            """.trimIndent(),
        )
    }
}
