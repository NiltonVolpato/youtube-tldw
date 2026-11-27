package to.volpa.youtubetldw.patches

import app.revanced.patcher.extensions.addInstructionsWithLabels
import app.revanced.patcher.patch.PatchException
import app.revanced.patcher.patch.bytecodePatch
import app.revanced.patcher.patch.rawResourcePatch
import app.revanced.patcher.patch.stringOption

private const val EXTENSION_CLASS_DESCRIPTOR = "Lto/volpa/youtubetldw/extension/TldwBridge;"

private fun userscriptUrlBinaryPatch(userscriptUrlProvider: () -> String) = rawResourcePatch {
    apply {
        val paddedUrl = try {
            UserscriptUrlFormatter.formatPaddedUserscriptUrl(userscriptUrlProvider())
        } catch (exception: IllegalArgumentException) {
            throw PatchException(exception.message ?: "Invalid userscript URL.", exception)
        }

        val needle = UserscriptUrlFormatter.ORIGINAL_USERSCRIPT_URL.toByteArray(Charsets.US_ASCII)
        val replacement = paddedUrl.toByteArray(Charsets.US_ASCII)

        var patchedCount = 0
        for (libraryPath in UserscriptUrlFormatter.TARGET_LIBRARY_PATHS) {
            val libraryFile = get(libraryPath, copy = true)
            if (!libraryFile.exists()) continue

            val updatedBytes = try {
                UserscriptUrlFormatter.replaceBytesExactlyOnce(
                    haystack = libraryFile.readBytes(),
                    needle = needle,
                    replacement = replacement,
                )
            } catch (exception: IllegalStateException) {
                throw PatchException(
                    "Failed to patch $libraryPath: ${exception.message}",
                    exception,
                )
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
        description = "Userscript URL to inject into Cobalt (max 69 bytes including ?v=).",
        required = true,
    ) { candidate ->
        candidate != null && runCatching {
            UserscriptUrlFormatter.formatPaddedUserscriptUrl(candidate)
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
