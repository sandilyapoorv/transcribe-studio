package com.transcribestudio.app.viewmodel

import android.app.Application
import android.content.ContentResolver
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.transcribestudio.app.data.AppSettings
import com.transcribestudio.app.data.AppTab
import com.transcribestudio.app.data.HistoryStore
import com.transcribestudio.app.data.InputMode
import com.transcribestudio.app.data.LocalTranscript
import com.transcribestudio.app.data.SelectedMediaFile
import com.transcribestudio.app.data.SettingsStore
import com.transcribestudio.app.engine.AudioDecoder
import com.transcribestudio.app.engine.WhisperBridge
import com.transcribestudio.app.engine.YouTubeExtractor
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import java.time.Instant
import java.util.UUID

data class MainUiState(
    val activeTab: AppTab = AppTab.HOME,
    val inputMode: InputMode = InputMode.YOUTUBE,
    val youtubeUrl: String = "",
    val selectedFile: SelectedMediaFile? = null,
    val settings: AppSettings,
    val showEngineInfoDialog: Boolean = false,
    val isBusy: Boolean = false,
    val jobTitle: String = "",
    val jobStage: String = "",
    val jobProgress: Int = 0,
    val errorMessage: String? = null,
    val activeTranscript: LocalTranscript? = null,
    val history: List<LocalTranscript> = emptyList(),
    val statusBanner: String? = null,
)

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val appContext = application.applicationContext
    private val settingsStore = SettingsStore(application)
    private val historyStore = HistoryStore(application)
    private val youtubeExtractor = YouTubeExtractor()
    private val whisperBridge = WhisperBridge(application)

    private val _uiState = MutableStateFlow(
        MainUiState(
            settings = settingsStore.load(),
            history = historyStore.loadAll(),
        )
    )
    val uiState: StateFlow<MainUiState> = _uiState.asStateFlow()

    private var activeJob: Job? = null

    fun selectTab(tab: AppTab) {
        _uiState.update { it.copy(activeTab = tab, errorMessage = null) }
    }

    fun selectInputMode(mode: InputMode) {
        _uiState.update { it.copy(inputMode = mode, errorMessage = null) }
    }

    fun updateYouTubeUrl(url: String) {
        _uiState.update { it.copy(youtubeUrl = url, errorMessage = null) }
    }

    fun updatePreferCaptions(prefer: Boolean) {
        updateSettings { it.copy(preferCaptions = prefer) }
    }

    fun updateIncludeTimestamps(include: Boolean) {
        updateSettings { it.copy(includeTimestamps = include) }
    }

    fun updateLanguage(language: String) {
        updateSettings { it.copy(language = language) }
    }

    fun openEngineInfo() {
        _uiState.update { it.copy(showEngineInfoDialog = true) }
    }

    fun closeEngineInfo() {
        _uiState.update { it.copy(showEngineInfoDialog = false) }
    }

    fun clearError() {
        _uiState.update { it.copy(errorMessage = null) }
    }

    fun clearBanner() {
        _uiState.update { it.copy(statusBanner = null) }
    }

    fun showBanner(message: String) {
        _uiState.update { it.copy(statusBanner = message) }
    }

    fun openTranscript(item: LocalTranscript) {
        _uiState.update { it.copy(activeTranscript = item, errorMessage = null) }
    }

    fun closeTranscript() {
        _uiState.update { it.copy(activeTranscript = null) }
    }

    fun deleteTranscript(id: String) {
        val updated = historyStore.delete(id)
        _uiState.update {
            it.copy(
                history = updated,
                activeTranscript = if (it.activeTranscript?.id == id) null else it.activeTranscript,
                statusBanner = "Removed from library",
            )
        }
    }

    fun handleSharedText(sharedText: String) {
        val urlRegex = Regex("""https?://\S+""")
        val extracted = urlRegex.find(sharedText)?.value ?: sharedText.trim()
        _uiState.update {
            it.copy(
                activeTab = AppTab.HOME,
                inputMode = InputMode.YOUTUBE,
                youtubeUrl = extracted,
                activeTranscript = null,
                errorMessage = null,
                statusBanner = "Link imported from Share sheet",
            )
        }
    }

    fun handleSelectedMedia(uri: Uri, resolver: ContentResolver, switchToHome: Boolean = false) {
        val meta = queryMediaMetadata(resolver, uri)
        _uiState.update {
            it.copy(
                activeTab = if (switchToHome) AppTab.HOME else it.activeTab,
                inputMode = InputMode.FILE,
                selectedFile = meta,
                activeTranscript = if (switchToHome) null else it.activeTranscript,
                errorMessage = null,
            )
        }
    }

    fun clearSelectedFile() {
        _uiState.update { it.copy(selectedFile = null) }
    }

    fun startTranscription() {
        val state = _uiState.value
        if (state.isBusy) return
        when (state.inputMode) {
            InputMode.YOUTUBE -> startYouTubeTranscription(state)
            InputMode.FILE -> startFileTranscription(state)
        }
    }

    fun cancelActiveJob() {
        activeJob?.cancel()
        activeJob = null
        _uiState.update { it.copy(isBusy = false, jobStage = "", jobProgress = 0, jobTitle = "") }
    }

    fun prepareShareFile(item: LocalTranscript, showTimestamps: Boolean): File {
        return historyStore.writeShareableTxt(item, showTimestamps)
    }

    private fun startYouTubeTranscription(state: MainUiState) {
        val rawUrl = state.youtubeUrl.trim()
        if (rawUrl.isEmpty()) {
            _uiState.update { it.copy(errorMessage = "Paste a YouTube video link first.") }
            return
        }

        activeJob?.cancel()
        activeJob = viewModelScope.launch {
            var downloadedFile: File? = null
            try {
                val videoId = YouTubeExtractor.extractVideoId(rawUrl)
                updateProgress(title = "YouTube Video ($videoId)", progress = 5, stage = "Fetching video info from YouTube...")

                val info = youtubeExtractor.fetchVideoInfo(videoId)
                updateProgress(title = info.title, progress = 10, stage = "Checking available captions...")

                if (state.settings.preferCaptions) {
                    val captionResult = youtubeExtractor.fetchCaptions(info, state.settings.language)
                    if (captionResult != null) {
                        val (segments, lang) = captionResult
                        val estDuration = info.durationSeconds ?: segments.lastOrNull()?.end
                        saveAndOpenTranscript(
                            title = info.title,
                            sourceType = "youtube",
                            sourceLabel = "https://www.youtube.com/watch?v=$videoId",
                            method = "YouTube captions",
                            language = lang,
                            durationSeconds = estDuration,
                            segments = segments,
                            includeTimestamps = state.settings.includeTimestamps,
                        )
                        return@launch
                    }
                }

                updateProgress(title = info.title, progress = 12, stage = "Downloading YouTube audio stream...")
                val workDir = File(appContext.cacheDir, "yt_work")
                downloadedFile = youtubeExtractor.downloadAudioStream(info, workDir) { pct, stage ->
                    updateProgress(title = info.title, progress = pct, stage = stage)
                }

                val decoded = AudioDecoder.decodeFromFile(downloadedFile) { pct, stage ->
                    updateProgress(title = info.title, progress = pct, stage = stage)
                }

                val whisperResult = whisperBridge.transcribe(
                    samples = decoded.samples,
                    language = state.settings.language,
                ) { pct, stage ->
                    updateProgress(title = info.title, progress = pct, stage = stage)
                }

                saveAndOpenTranscript(
                    title = info.title,
                    sourceType = "youtube",
                    sourceLabel = "https://www.youtube.com/watch?v=$videoId",
                    method = "whisper.cpp (base-q5_1)",
                    language = whisperResult.detectedLanguage,
                    durationSeconds = info.durationSeconds ?: decoded.durationSeconds,
                    segments = whisperResult.segments,
                    includeTimestamps = state.settings.includeTimestamps,
                )
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        errorMessage = e.message ?: "YouTube transcription failed.",
                    )
                }
            } finally {
                runCatching { downloadedFile?.delete() }
            }
        }
    }

    private fun startFileTranscription(state: MainUiState) {
        val file = state.selectedFile
        if (file == null) {
            _uiState.update { it.copy(errorMessage = "Pick an audio or video file first.") }
            return
        }

        val cleanTitle = file.name.substringBeforeLast('.').replace('_', ' ').trim().ifBlank { file.name }
        activeJob?.cancel()
        activeJob = viewModelScope.launch {
            try {
                updateProgress(title = cleanTitle, progress = 8, stage = "Opening selected media file...")
                val decoded = AudioDecoder.decodeFromUri(appContext, Uri.parse(file.uriString)) { pct, stage ->
                    updateProgress(title = cleanTitle, progress = pct, stage = stage)
                }

                val whisperResult = whisperBridge.transcribe(
                    samples = decoded.samples,
                    language = state.settings.language,
                ) { pct, stage ->
                    updateProgress(title = cleanTitle, progress = pct, stage = stage)
                }

                saveAndOpenTranscript(
                    title = cleanTitle,
                    sourceType = "file",
                    sourceLabel = file.name,
                    method = "whisper.cpp (base-q5_1)",
                    language = whisperResult.detectedLanguage,
                    durationSeconds = decoded.durationSeconds,
                    segments = whisperResult.segments,
                    includeTimestamps = state.settings.includeTimestamps,
                )
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        errorMessage = e.message ?: "Failed to transcribe selected file.",
                    )
                }
            }
        }
    }

    private fun updateProgress(title: String, progress: Int, stage: String) {
        _uiState.update {
            it.copy(
                isBusy = true,
                jobTitle = title,
                jobProgress = progress.coerceIn(0, 100),
                jobStage = stage,
                errorMessage = null,
            )
        }
    }

    private fun saveAndOpenTranscript(
        title: String,
        sourceType: String,
        sourceLabel: String,
        method: String,
        language: String,
        durationSeconds: Double?,
        segments: List<com.transcribestudio.app.data.TranscriptSegment>,
        includeTimestamps: Boolean,
    ) {
        val (plain, ts) = WhisperBridge.buildTranscriptTexts(segments)
        val words = if (plain.isBlank()) 0 else plain.trim().split(Regex("\\s+")).size
        val localItem = LocalTranscript(
            id = UUID.randomUUID().toString().replace("-", "").take(12),
            title = title,
            sourceType = sourceType,
            sourceLabel = sourceLabel,
            method = method,
            language = language,
            durationSeconds = durationSeconds,
            wordCount = words,
            plainText = plain,
            timestampedText = ts,
            includeTimestamps = includeTimestamps,
            createdAt = Instant.now().toString(),
        )
        val updatedHistory = historyStore.save(localItem)
        _uiState.update {
            it.copy(
                isBusy = false,
                jobProgress = 100,
                jobStage = "Completed",
                history = updatedHistory,
                activeTranscript = localItem,
                statusBanner = "Transcript ready — saved to Library",
            )
        }
    }

    private fun updateSettings(transform: (AppSettings) -> AppSettings) {
        val next = transform(_uiState.value.settings)
        settingsStore.save(next)
        _uiState.update { it.copy(settings = next) }
    }

    private fun queryMediaMetadata(resolver: ContentResolver, uri: Uri): SelectedMediaFile {
        var displayName = "media_file"
        var size = -1L
        resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)
            ?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (nameIdx >= 0 && !cursor.isNull(nameIdx)) {
                        displayName = cursor.getString(nameIdx)
                    }
                    if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) {
                        size = cursor.getLong(sizeIdx)
                    }
                }
            }
        val mime = resolver.getType(uri) ?: "application/octet-stream"
        return SelectedMediaFile(
            uriString = uri.toString(),
            name = displayName,
            mimeType = mime,
            sizeBytes = size,
        )
    }

    override fun onCleared() {
        activeJob?.cancel()
        whisperBridge.release()
        super.onCleared()
    }
}
