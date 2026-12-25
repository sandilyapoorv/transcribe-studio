package com.transcribestudio.app.data

data class TranscriptSegment(
    val start: Double = 0.0,
    val end: Double = 0.0,
    val text: String = "",
)

data class LocalTranscript(
    val id: String,
    val title: String,
    val sourceType: String,
    val sourceLabel: String,
    val method: String,
    val language: String,
    val durationSeconds: Double?,
    val wordCount: Int,
    val plainText: String,
    val timestampedText: String,
    val includeTimestamps: Boolean,
    val createdAt: String,
) {
    fun textForDisplay(showTimestamps: Boolean): String {
        return if (showTimestamps && timestampedText.isNotBlank()) timestampedText else plainText
    }

    fun suggestedFileName(): String {
        val cleaned = title.replace(Regex("[^A-Za-z0-9._-]+"), "_").trim('_', '-', '.')
        val base = cleaned.take(72).ifBlank { "transcript" }
        return "$base.txt"
    }
}

data class AppSettings(
    val preferCaptions: Boolean = true,
    val includeTimestamps: Boolean = false,
    val language: String = "",
)

enum class AppTab(val label: String) {
    HOME("Transcribe"),
    HISTORY("Library"),
}

enum class InputMode(val label: String) {
    YOUTUBE("YouTube Link"),
    FILE("Audio / Video"),
}

data class SelectedMediaFile(
    val uriString: String,
    val name: String,
    val mimeType: String,
    val sizeBytes: Long,
)
