package com.example.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.audio.StageAudioEngine
import com.example.data.advisor.AdvisorResult
import com.example.data.advisor.LocalPlaceholderMusicAdvisorRepository
import com.example.data.advisor.MusicAdvisorRepository
import com.example.data.local.ImportedAudioFile
import com.example.data.local.StageCueDatabase
import com.example.data.local.StageCueRepository
import com.example.data.local.StagePreferencesRepository
import com.example.model.AdvisorMessage
import com.example.model.AdvisorRecommendation
import com.example.model.CueBehavior
import com.example.model.MoodCategory
import com.example.model.SceneCue
import com.example.model.SoundboardFilter
import com.example.model.StageTab
import com.example.model.SynthPreset
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.UUID

data class StageUiState(
    val cues: List<SceneCue> = emptyList(),
    val activeCueIds: Set<String> = emptySet(),
    val masterVolume: Float = 0.80f,
    val selectedTab: StageTab = StageTab.ADVISOR,
    val soundboardFilter: SoundboardFilter = SoundboardFilter.ALL,
    val advisorMessages: List<AdvisorMessage> = emptyList(),
    val isAdvisorThinking: Boolean = false,
    val isCreateModalOpen: Boolean = false,
    val importedAudio: ImportedAudioFile? = null,
    val isImportingAudio: Boolean = false,
    val rtlOverride: Boolean? = null,
    val statusMessage: String? = null
)

class StageViewModel(application: Application) : AndroidViewModel(application) {
    private val database = StageCueDatabase.getInstance(application)
    private val cueRepository = StageCueRepository(application, database.stageCueDao())
    private val prefsRepository = StagePreferencesRepository(application)
    private val advisorRepository: MusicAdvisorRepository = LocalPlaceholderMusicAdvisorRepository()
    private val audioEngine = StageAudioEngine()

    private val _selectedTab = MutableStateFlow(StageTab.ADVISOR)
    private val _soundboardFilter = MutableStateFlow(SoundboardFilter.ALL)
    private val _isAdvisorThinking = MutableStateFlow(false)
    private val _isCreateModalOpen = MutableStateFlow(false)
    private val _importedAudio = MutableStateFlow<ImportedAudioFile?>(null)
    private val _isImportingAudio = MutableStateFlow(false)
    private val _statusMessage = MutableStateFlow<String?>(null)

    private val baseDataFlow = combine(
        cueRepository.cues,
        audioEngine.activeCueIds,
        prefsRepository.masterVolume,
        cueRepository.advisorMessages,
        prefsRepository.rtlOverride
    ) { cues, activeIds, volume, messages, rtl ->
        BaseData(cues, activeIds, volume, messages, rtl)
    }

    private val uiControlsFlow = combine(
        _selectedTab,
        _soundboardFilter,
        _isAdvisorThinking,
        _isCreateModalOpen,
        _importedAudio
    ) { tab, filter, thinking, modalOpen, imported ->
        UiControls(tab, filter, thinking, modalOpen, imported)
    }

    val uiState: StateFlow<StageUiState> = combine(
        baseDataFlow,
        uiControlsFlow,
        _isImportingAudio,
        _statusMessage
    ) { base, controls, importing, status ->
        StageUiState(
            cues = base.cues,
            activeCueIds = base.activeIds,
            masterVolume = base.volume,
            selectedTab = controls.tab,
            soundboardFilter = controls.filter,
            advisorMessages = base.messages,
            isAdvisorThinking = controls.thinking,
            isCreateModalOpen = controls.modalOpen,
            importedAudio = controls.imported,
            isImportingAudio = importing,
            rtlOverride = base.rtl,
            statusMessage = status
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = StageUiState()
    )

    init {
        viewModelScope.launch {
            cueRepository.seedDefaultsIfEmpty()
        }
        viewModelScope.launch {
            prefsRepository.masterVolume.collect { vol ->
                audioEngine.setMasterVolume(vol)
            }
        }
    }

    fun selectTab(tab: StageTab) {
        _selectedTab.value = tab
    }

    fun selectFilter(filter: SoundboardFilter) {
        _soundboardFilter.value = filter
    }

    fun setMasterVolume(volume: Float) {
        val clamped = volume.coerceIn(0f, 1f)
        audioEngine.setMasterVolume(clamped)
        viewModelScope.launch {
            prefsRepository.setMasterVolume(clamped)
        }
    }

    fun toggleCue(cue: SceneCue) {
        audioEngine.toggleCue(cue)
    }

    fun stopAll() {
        audioEngine.stopAll()
    }

    fun openCreateModal() {
        _importedAudio.value = null
        _isCreateModalOpen.value = true
    }

    fun closeCreateModal() {
        audioEngine.stopCue("__preview__")
        _isCreateModalOpen.value = false
        _importedAudio.value = null
    }

    fun previewPreset(preset: SynthPreset, behavior: CueBehavior) {
        audioEngine.previewPreset(preset, behavior, "__preview__")
    }

    fun stopPreview() {
        audioEngine.stopCue("__preview__")
    }

    fun importAudioFile(uri: Uri) {
        viewModelScope.launch {
            _isImportingAudio.value = true
            cueRepository.importLocalAudioFile(uri)
                .onSuccess { imported ->
                    _importedAudio.value = imported
                    _statusMessage.value = "Loaded audio: ${imported.displayName}"
                }
                .onFailure { err ->
                    _statusMessage.value = err.localizedMessage ?: "Failed to import audio file."
                }
            _isImportingAudio.value = false
        }
    }

    fun clearImportedAudio() {
        _importedAudio.value = null
    }

    fun createCustomCue(
        title: String,
        description: String,
        behavior: CueBehavior,
        useCustomFile: Boolean,
        preset: SynthPreset
    ) {
        val cleanTitle = title.trim()
        if (cleanTitle.isEmpty()) return

        val imported = _importedAudio.value
        if (useCustomFile && imported == null) {
            _statusMessage.value = "Please choose an MP3 or WAV audio file."
            return
        }

        val cleanDesc = description.trim().ifEmpty {
            if (useCustomFile && imported != null) {
                "Custom audio file: ${imported.displayName}"
            } else {
                preset.summary
            }
        }

        val cue = SceneCue(
            id = "cue_${UUID.randomUUID()}",
            title = cleanTitle,
            description = cleanDesc,
            behavior = behavior,
            preset = if (useCustomFile) null else preset,
            customAudioPath = if (useCustomFile) imported?.localPath else null,
            customAudioName = if (useCustomFile) imported?.displayName else null,
            bpmHint = if (useCustomFile) {
                if (behavior == CueBehavior.LOOP) "Custom Loop" else "Custom SFX"
            } else {
                preset.defaultBpm
            },
            category = if (useCustomFile) MoodCategory.CUSTOM else preset.defaultCategory,
            isDefault = false,
            createdAt = System.currentTimeMillis()
        )

        viewModelScope.launch {
            cueRepository.saveCue(cue)
            closeCreateModal()
            _selectedTab.value = StageTab.SOUNDBOARD
            _statusMessage.value = "\"$cleanTitle\" added to Soundboard."
        }
    }

    fun deleteCue(cueId: String) {
        audioEngine.stopCue(cueId)
        viewModelScope.launch {
            cueRepository.deleteCue(cueId)
        }
    }

    fun sendScenePrompt(prompt: String) {
        val cleanPrompt = prompt.trim()
        if (cleanPrompt.isEmpty() || _isAdvisorThinking.value) return

        viewModelScope.launch {
            _isAdvisorThinking.value = true
            val userMsg = AdvisorMessage(
                id = UUID.randomUUID().toString(),
                isFromUser = true,
                text = cleanPrompt,
                createdAt = System.currentTimeMillis()
            )
            cueRepository.addAdvisorMessage(userMsg)

            when (val result = advisorRepository.analyzeScene(cleanPrompt)) {
                is AdvisorResult.Success -> {
                    val assistantMsg = AdvisorMessage(
                        id = UUID.randomUUID().toString(),
                        isFromUser = false,
                        text = result.replyText,
                        recommendation = result.recommendation,
                        isAddedToBoard = false,
                        isSampleMode = result.isSamplePlaceholder,
                        createdAt = System.currentTimeMillis()
                    )
                    cueRepository.addAdvisorMessage(assistantMsg)
                }

                is AdvisorResult.Error -> {
                    _statusMessage.value = result.message
                }
            }
            _isAdvisorThinking.value = false
        }
    }

    fun addRecommendationToSoundboard(messageId: String, recommendation: AdvisorRecommendation) {
        viewModelScope.launch {
            val newCue = SceneCue(
                id = "adv_${UUID.randomUUID()}",
                title = recommendation.cueTitle,
                description = recommendation.cueDescription,
                behavior = recommendation.behavior,
                preset = recommendation.preset,
                bpmHint = recommendation.bpmRange,
                category = recommendation.category,
                isDefault = false,
                createdAt = System.currentTimeMillis()
            )
            cueRepository.saveCue(newCue)
            cueRepository.markRecommendationAdded(messageId)
            _statusMessage.value = "\"${recommendation.cueTitle}\" added to Soundboard."
        }
    }

    fun clearAdvisorChat() {
        viewModelScope.launch {
            cueRepository.clearAdvisorHistory()
        }
    }

    fun toggleRtl(currentIsRtl: Boolean) {
        viewModelScope.launch {
            prefsRepository.setRtlOverride(!currentIsRtl)
        }
    }

    fun clearStatusMessage() {
        _statusMessage.value = null
    }

    override fun onCleared() {
        super.onCleared()
        audioEngine.release()
    }

    private data class BaseData(
        val cues: List<SceneCue>,
        val activeIds: Set<String>,
        val volume: Float,
        val messages: List<AdvisorMessage>,
        val rtl: Boolean?
    )

    private data class UiControls(
        val tab: StageTab,
        val filter: SoundboardFilter,
        val thinking: Boolean,
        val modalOpen: Boolean,
        val imported: ImportedAudioFile?
    )
}
