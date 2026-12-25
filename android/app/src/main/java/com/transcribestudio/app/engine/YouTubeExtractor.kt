package com.transcribestudio.app.engine

import android.net.Uri
import android.text.Html
import com.transcribestudio.app.data.TranscriptSegment
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.concurrent.TimeUnit
import java.util.regex.Pattern

data class YouTubeCaptionTrack(
    val languageCode: String,
    val baseUrl: String,
)

data class YouTubeAudioStream(
    val url: String,
    val mimeType: String,
    val contentLength: Long,
)

data class YouTubeVideoInfo(
    val videoId: String,
    val title: String,
    val durationSeconds: Double?,
    val captionTracks: List<YouTubeCaptionTrack>,
    val audioStreams: List<YouTubeAudioStream>,
)

class YouTubeExtractor {
    private val jsonType = "application/json; charset=utf-8".toMediaType()
    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    companion object {
        private val VIDEO_ID_REGEX = Regex("^[A-Za-z0-9_-]{11}$")
        private val ALLOWED_HOSTS = setOf(
            "youtube.com",
            "www.youtube.com",
            "m.youtube.com",
            "music.youtube.com",
            "youtu.be",
            "www.youtu.be",
            "youtube-nocookie.com",
            "www.youtube-nocookie.com",
        )

        fun extractVideoId(rawInput: String): String {
            var value = rawInput.trim()
            if (VIDEO_ID_REGEX.matches(value)) return value
            if (!value.startsWith("http://") && !value.startsWith("https://")) {
                value = "https://$value"
            }

            val uri = Uri.parse(value)
            val host = (uri.host ?: "").lowercase()
            if (host !in ALLOWED_HOSTS) {
                throw IllegalArgumentException("Please enter a valid YouTube link or 11-character video ID.")
            }

            if (host.endsWith("youtu.be")) {
                val seg = uri.pathSegments.firstOrNull().orEmpty()
                if (VIDEO_ID_REGEX.matches(seg)) return seg
            }

            val queryV = uri.getQueryParameter("v")
            if (queryV != null && VIDEO_ID_REGEX.matches(queryV)) return queryV

            val segs = uri.pathSegments
            for (marker in listOf("shorts", "embed", "live", "v")) {
                val idx = segs.indexOf(marker)
                if (idx >= 0 && idx + 1 < segs.size && VIDEO_ID_REGEX.matches(segs[idx + 1])) {
                    return segs[idx + 1]
                }
            }

            throw IllegalArgumentException("Could not find a YouTube video ID in that link.")
        }
    }

    suspend fun fetchVideoInfo(videoId: String): YouTubeVideoInfo = withContext(Dispatchers.IO) {
        val clients = listOf(
            JSONObject().apply {
                put("clientName", "ANDROID")
                put("clientVersion", "20.10.38")
                put("androidSdkVersion", 34)
                put("hl", "en")
                put("gl", "US")
            },
            JSONObject().apply {
                put("clientName", "IOS")
                put("clientVersion", "20.10.4")
                put("deviceModel", "iPhone16,2")
                put("osName", "iPhone")
                put("osVersion", "18.3.0.22D63")
                put("hl", "en")
                put("gl", "US")
            },
        )

        var lastError: String = "Unable to fetch video metadata from YouTube."
        for (clientObj in clients) {
            try {
                val body = JSONObject().apply {
                    put("context", JSONObject().put("client", clientObj))
                    put("videoId", videoId)
                }
                val req = Request.Builder()
                    .url("https://www.youtube.com/youtubei/v1/player?prettyPrint=false")
                    .post(body.toString().toRequestBody(jsonType))
                    .header("User-Agent", "Mozilla/5.0")
                    .build()

                client.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) {
                        lastError = "YouTube returned HTTP ${resp.code}"
                        return@use
                    }
                    val json = JSONObject(resp.body?.string().orEmpty())
                    val status = json.optJSONObject("playabilityStatus")?.optString("status").orEmpty()
                    if (status != "OK") {
                        val reason = json.optJSONObject("playabilityStatus")?.optString("reason").orEmpty()
                        lastError = reason.ifBlank { "Video not playable ($status)" }
                        return@use
                    }

                    val details = json.optJSONObject("videoDetails")
                    val title = details?.optString("title")?.ifBlank { null } ?: "YouTube Video ($videoId)"
                    val lengthSec = details?.optString("lengthSeconds")?.toDoubleOrNull()

                    val captionTracks = mutableListOf<YouTubeCaptionTrack>()
                    val capArr = json.optJSONObject("captions")
                        ?.optJSONObject("playerCaptionsTracklistRenderer")
                        ?.optJSONArray("captionTracks")
                    if (capArr != null) {
                        for (i in 0 until capArr.length()) {
                            val obj = capArr.optJSONObject(i) ?: continue
                            val baseUrl = obj.optString("baseUrl")
                            val lang = obj.optString("languageCode", "en")
                            if (baseUrl.isNotBlank()) {
                                captionTracks.add(YouTubeCaptionTrack(languageCode = lang, baseUrl = baseUrl))
                            }
                        }
                    }

                    val audioStreams = mutableListOf<YouTubeAudioStream>()
                    val formats = json.optJSONObject("streamingData")?.optJSONArray("adaptiveFormats")
                    if (formats != null) {
                        for (i in 0 until formats.length()) {
                            val f = formats.optJSONObject(i) ?: continue
                            val mime = f.optString("mimeType")
                            val url = f.optString("url")
                            if (mime.startsWith("audio/") && url.isNotBlank()) {
                                audioStreams.add(
                                    YouTubeAudioStream(
                                        url = url,
                                        mimeType = mime,
                                        contentLength = f.optString("contentLength").toLongOrNull() ?: -1L,
                                    )
                                )
                            }
                        }
                    }

                    // Prefer audio/mp4 (AAC) for universal Android MediaCodec compatibility
                    val sortedAudio = audioStreams.sortedWith(
                        compareByDescending<YouTubeAudioStream> { it.mimeType.startsWith("audio/mp4") }
                            .thenBy { if (it.contentLength > 0) it.contentLength else Long.MAX_VALUE }
                    )

                    if (captionTracks.isNotEmpty() || sortedAudio.isNotEmpty()) {
                        return@withContext YouTubeVideoInfo(
                            videoId = videoId,
                            title = title,
                            durationSeconds = lengthSec,
                            captionTracks = captionTracks,
                            audioStreams = sortedAudio,
                        )
                    }
                    lastError = "No captions or playable audio stream available for this video."
                }
            } catch (e: Exception) {
                lastError = e.message ?: lastError
            }
        }
        throw IOException(lastError)
    }

    suspend fun fetchCaptions(
        info: YouTubeVideoInfo,
        preferredLanguage: String?,
    ): Pair<List<TranscriptSegment>, String>? = withContext(Dispatchers.IO) {
        if (info.captionTracks.isEmpty()) return@withContext null
        val pref = preferredLanguage?.trim()?.lowercase()?.ifEmpty { null }
        val track = if (pref != null) {
            info.captionTracks.firstOrNull { it.languageCode.lowercase().startsWith(pref) }
                ?: info.captionTracks.first()
        } else {
            info.captionTracks.firstOrNull { it.languageCode.lowercase().startsWith("en") }
                ?: info.captionTracks.first()
        }

        val req = Request.Builder()
            .url(track.baseUrl)
            .header("User-Agent", "Mozilla/5.0")
            .get()
            .build()

        runCatching {
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                val body = resp.body?.string().orEmpty()
                val segments = parseCaptionPayload(body)
                if (segments.isEmpty()) null else segments to track.languageCode
            }
        }.getOrNull()
    }

    suspend fun downloadAudioStream(
        info: YouTubeVideoInfo,
        outputDir: File,
        onProgress: (Int, String) -> Unit,
    ): File = withContext(Dispatchers.IO) {
        val stream = info.audioStreams.firstOrNull()
            ?: throw IOException("No downloadable audio stream found for this YouTube video.")

        outputDir.mkdirs()
        val ext = if (stream.mimeType.contains("webm")) "webm" else "m4a"
        val outFile = File(outputDir, "${info.videoId}.$ext")

        val req = Request.Builder()
            .url(stream.url)
            .header("User-Agent", "Mozilla/5.0")
            .get()
            .build()

        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) {
                throw IOException("Audio download failed (HTTP ${resp.code}).")
            }
            val totalBytes = resp.body?.contentLength()?.takeIf { it > 0 } ?: stream.contentLength
            val input = resp.body?.byteStream() ?: throw IOException("Empty audio response.")
            input.use { src ->
                FileOutputStream(outFile).use { dst ->
                    val buf = ByteArray(64 * 1024)
                    var read: Int
                    var downloaded = 0L
                    var lastPct = -1
                    while (src.read(buf).also { read = it } != -1) {
                        dst.write(buf, 0, read)
                        downloaded += read
                        if (totalBytes > 0) {
                            val ratio = (downloaded.toDouble() / totalBytes.toDouble()).coerceIn(0.0, 1.0)
                            val pct = 10 + (ratio * 16).toInt()
                            if (pct != lastPct) {
                                lastPct = pct
                                onProgress(pct, "Downloading YouTube audio (${(ratio * 100).toInt()}%)...")
                            }
                        }
                    }
                    dst.flush()
                }
            }
        }
        outFile
    }

    private fun parseCaptionPayload(raw: String): List<TranscriptSegment> {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return emptyList()
        return if (trimmed.startsWith("{")) {
            parseJson3(trimmed)
        } else {
            parseTimedTextXml(trimmed)
        }
    }

    private fun parseJson3(raw: String): List<TranscriptSegment> {
        val out = mutableListOf<TranscriptSegment>()
        val events: JSONArray = JSONObject(raw).optJSONArray("events") ?: return out
        for (i in 0 until events.length()) {
            val ev = events.optJSONObject(i) ?: continue
            val segs = ev.optJSONArray("segs") ?: continue
            val startMs = ev.optLong("tStartMs", 0L)
            val durMs = ev.optLong("dDurationMs", 0L)
            val sb = StringBuilder()
            for (j in 0 until segs.length()) {
                sb.append(segs.optJSONObject(j)?.optString("utf8").orEmpty())
            }
            val text = sb.toString().replace("\n", " ").trim()
            if (text.isNotEmpty()) {
                out.add(TranscriptSegment(startMs / 1000.0, (startMs + durMs) / 1000.0, text))
            }
        }
        return out
    }

    private fun parseTimedTextXml(raw: String): List<TranscriptSegment> {
        val out = mutableListOf<TranscriptSegment>()

        // Format 3: <p t="1200" d="2160">text</p>
        val pPattern = Pattern.compile("<p\\s+[^>]*t=\"(\\d+)\"[^>]*?(?:d=\"(\\d+)\")?[^>]*>(.*?)</p>", Pattern.DOTALL)
        val pMatcher = pPattern.matcher(raw)
        while (pMatcher.find()) {
            val startMs = pMatcher.group(1)?.toLongOrNull() ?: 0L
            val durMs = pMatcher.group(2)?.toLongOrNull() ?: 0L
            val rawText = pMatcher.group(3).orEmpty().replace(Regex("<[^>]+>"), " ")
            val decoded = Html.fromHtml(rawText, Html.FROM_HTML_MODE_LEGACY).toString()
                .replace(Regex("\\s+"), " ")
                .trim()
            if (decoded.isNotEmpty()) {
                out.add(TranscriptSegment(startMs / 1000.0, (startMs + durMs) / 1000.0, decoded))
            }
        }
        if (out.isNotEmpty()) return out

        // Legacy format: <text start="1.2" dur="2.1">text</text>
        val tPattern = Pattern.compile("<text\\s+[^>]*start=\"([0-9.]+)\"[^>]*?(?:dur=\"([0-9.]+)\")?[^>]*>(.*?)</text>", Pattern.DOTALL)
        val tMatcher = tPattern.matcher(raw)
        while (tMatcher.find()) {
            val startSec = tMatcher.group(1)?.toDoubleOrNull() ?: 0.0
            val durSec = tMatcher.group(2)?.toDoubleOrNull() ?: 0.0
            val rawText = tMatcher.group(3).orEmpty()
            val decoded = Html.fromHtml(rawText, Html.FROM_HTML_MODE_LEGACY).toString()
                .replace(Regex("\\s+"), " ")
                .trim()
            if (decoded.isNotEmpty()) {
                out.add(TranscriptSegment(startSec, startSec + durSec, decoded))
            }
        }
        return out
    }
}
