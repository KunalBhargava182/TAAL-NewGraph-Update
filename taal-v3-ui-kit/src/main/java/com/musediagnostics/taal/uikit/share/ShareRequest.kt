package com.musediagnostics.taal.uikit.share

/**
 * Pure Kotlin descriptor of a share action — no android.content.Intent / android.net.Uri
 * dependency, so its shape is plain-JVM unit-testable (ShareRequestTest) without a device or
 * Robolectric.
 *
 * [attachmentPaths] are local file paths; the Android-facing caller (GraphShareBundler /
 * SavedRecordingsFragment) turns each into a content:// Uri via FileProvider.getUriForFile and
 * builds the real Intent from this descriptor's [action]/[mimeType]/[subject]/[chooserTitle].
 *
 * [audioOnly] documents the EXISTING, untouched SavedRecordingsFragment.shareRecording() body
 * as a reference shape only — that function is not refactored to call this (the legacy path is
 * never edited), so this factory exists purely so ShareRequestTest can pin both the old and new
 * share shapes side by side and catch either one drifting in a future change.
 */
internal enum class ShareAction { SEND, SEND_MULTIPLE }

internal data class ShareRequest(
    val action: ShareAction,
    val mimeType: String,
    val attachmentPaths: List<String>,
    val subject: String?,
    val title: String?,
    val chooserTitle: String
) {
    companion object {
        // Matches SavedRecordingsFragment.shareRecording's Intent(Intent.ACTION_SEND).type
        // exactly — see that function's own comment for why it's generic, not "audio/wav".
        const val LEGACY_SINGLE_MIME_TYPE = "application/octet-stream"

        // A mixed wav+png bundle has no single correct MIME type; "*/*" routes receiving
        // apps down their generic "send as document" path, same anti-transcode reasoning as
        // the existing single-file share.
        const val BUNDLE_MIME_TYPE = "*/*"

        fun audioOnly(wavPath: String, displayName: String): ShareRequest = ShareRequest(
            action = ShareAction.SEND,
            mimeType = LEGACY_SINGLE_MIME_TYPE,
            attachmentPaths = listOf(wavPath),
            subject = displayName,
            title = displayName,
            chooserTitle = displayName
        )

        /** TAAL v3 (2026-12-22): the bundle is wav + png only (no pdf). */
        fun audioWithGraph(
            wavPath: String,
            pngPath: String,
            displayName: String
        ): ShareRequest = ShareRequest(
            action = ShareAction.SEND_MULTIPLE,
            mimeType = BUNDLE_MIME_TYPE,
            attachmentPaths = listOf(wavPath, pngPath),
            subject = displayName,
            title = displayName,
            chooserTitle = displayName
        )
    }
}
