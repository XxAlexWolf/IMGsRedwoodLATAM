package com.example.ui

import android.app.Application
import android.content.Intent
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.CommunitySettings
import com.example.data.ExportAndShareManager
import com.example.data.RedwoodPreferencesRepository
import com.example.data.ThemeMode
import com.example.extractor.ExtractionPack
import com.example.extractor.ExtractionProgress
import com.example.extractor.InspectedRom
import com.example.extractor.RedwoodPartitions
import com.example.extractor.RomExtractorEngine
import com.example.ui.i18n.AppLanguage
import com.example.ui.i18n.AppStrings
import com.example.ui.i18n.stringsFor
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import java.util.UUID

sealed interface InspectionState {
    data object Idle : InspectionState
    data object Inspecting : InspectionState
    data class Ready(
        val romUri: Uri,
        val rom: InspectedRom,
        val selectedPartitions: Set<String>
    ) : InspectionState
    data class Error(val message: String) : InspectionState
}

sealed interface ExtractionRunState {
    data object Idle : ExtractionRunState
    data class Running(val progress: ExtractionProgress) : ExtractionRunState
    data class Completed(val pack: ExtractionPack) : ExtractionRunState
    data class Error(val message: String) : ExtractionRunState
}

sealed interface UiEvent {
    data class ShowMessage(val text: String) : UiEvent
    data class LaunchIntent(val intent: Intent) : UiEvent
    data class CopyToClipboard(val label: String, val text: String) : UiEvent
}

data class RedwoodUiState(
    val inspection: InspectionState = InspectionState.Idle,
    val extraction: ExtractionRunState = ExtractionRunState.Idle,
    val isBuildingZip: Boolean = false,
    val isExportingDownloads: Boolean = false
)

class RedwoodViewModel(application: Application) : AndroidViewModel(application) {

    private val engine = RomExtractorEngine(application)
    private val exportManager = ExportAndShareManager(application)
    private val prefsRepo = RedwoodPreferencesRepository(application)

    private val _uiState = MutableStateFlow(RedwoodUiState())
    val uiState: StateFlow<RedwoodUiState> = _uiState.asStateFlow()

    val savedPacks: StateFlow<List<ExtractionPack>> = prefsRepo.packsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val communitySettings: StateFlow<CommunitySettings> = prefsRepo.communitySettingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), CommunitySettings())

    private val _events = MutableSharedFlow<UiEvent>()
    val events: SharedFlow<UiEvent> = _events.asSharedFlow()

    private var activeExtractionJob: Job? = null

    private fun currentStrings(): AppStrings = stringsFor(communitySettings.value.language)

    fun onRomFileSelected(uri: Uri) {
        activeExtractionJob?.cancel()
        _uiState.update {
            it.copy(
                inspection = InspectionState.Inspecting,
                extraction = ExtractionRunState.Idle
            )
        }

        viewModelScope.launch {
            runCatching {
                engine.inspectRom(uri)
            }.onSuccess { inspected ->
                val availableNames = inspected.partitions.map { it.name }.toSet()
                val defaultCore = RedwoodPartitions.CORE_ORDER.filter { it in availableNames }.toSet()
                val initialSelection = defaultCore.ifEmpty {
                    inspected.partitions.take(3).map { it.name }.toSet()
                }
                _uiState.update {
                    it.copy(
                        inspection = InspectionState.Ready(
                            romUri = uri,
                            rom = inspected,
                            selectedPartitions = initialSelection
                        )
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        inspection = InspectionState.Error(
                            err.message ?: currentStrings().msgInspectFailed
                        )
                    )
                }
            }
        }
    }

    fun togglePartitionSelection(partitionName: String) {
        _uiState.update { state ->
            val ready = state.inspection as? InspectionState.Ready ?: return@update state
            val updated = if (partitionName in ready.selectedPartitions) {
                ready.selectedPartitions - partitionName
            } else {
                ready.selectedPartitions + partitionName
            }
            state.copy(inspection = ready.copy(selectedPartitions = updated))
        }
    }

    fun selectRedwoodThreeOnly() {
        _uiState.update { state ->
            val ready = state.inspection as? InspectionState.Ready ?: return@update state
            val available = ready.rom.partitions.map { it.name }.toSet()
            val three = RedwoodPartitions.CORE_ORDER.filter { it in available }.toSet()
            state.copy(inspection = ready.copy(selectedPartitions = three))
        }
    }

    fun startExtraction() {
        val ready = _uiState.value.inspection as? InspectionState.Ready ?: return
        val orderedTargets = ready.rom.partitions
            .map { it.name }
            .filter { it in ready.selectedPartitions }

        if (orderedTargets.isEmpty()) {
            viewModelScope.launch {
                _events.emit(UiEvent.ShowMessage(currentStrings().msgSelectAtLeastOne))
            }
            return
        }

        activeExtractionJob?.cancel()
        activeExtractionJob = viewModelScope.launch {
            val s = currentStrings()
            _uiState.update {
                it.copy(
                    extraction = ExtractionRunState.Running(
                        ExtractionProgress(
                            currentPartition = orderedTargets.first(),
                            currentPartitionIndex = 0,
                            totalPartitions = orderedTargets.size,
                            partitionFraction = 0f,
                            overallFraction = 0.02f,
                            statusMessage = s.msgPreparingExtraction(orderedTargets.size)
                        )
                    )
                )
            }

            try {
                val (folderName, outputDir) = exportManager.createPackDirectory(ready.rom.displayName)
                val extractedImages = engine.extractPartitions(
                    uri = ready.romUri,
                    inspected = ready.rom,
                    selectedPartitions = orderedTargets,
                    outputDir = outputDir
                ) { progress ->
                    _uiState.update { state ->
                        state.copy(extraction = ExtractionRunState.Running(progress))
                    }
                }

                var pack = ExtractionPack(
                    id = UUID.randomUUID().toString(),
                    romDisplayName = ready.rom.displayName,
                    folderName = folderName,
                    timestampMillis = System.currentTimeMillis(),
                    deviceTag = ready.rom.metadata.preDevice,
                    images = extractedImages,
                    exportedToDownloads = false
                )

                if (communitySettings.value.autoExportDownloads) {
                    _uiState.update { state ->
                        state.copy(
                            extraction = ExtractionRunState.Running(
                                ExtractionProgress(
                                    currentPartition = "Downloads",
                                    currentPartitionIndex = orderedTargets.size,
                                    totalPartitions = orderedTargets.size,
                                    partitionFraction = 1f,
                                    overallFraction = 0.97f,
                                    statusMessage = currentStrings().msgSavingDownloads
                                )
                            )
                        )
                    }
                    val (exportedImgs, relativePath) = exportManager.exportPackToDownloads(pack)
                    pack = pack.copy(
                        images = exportedImgs,
                        exportedToDownloads = true,
                        downloadsRelativePath = relativePath
                    )
                }

                prefsRepo.savePack(pack)
                _uiState.update { it.copy(extraction = ExtractionRunState.Completed(pack)) }
                val doneStrings = currentStrings()
                _events.emit(
                    UiEvent.ShowMessage(
                        if (pack.exportedToDownloads && !pack.downloadsRelativePath.isNullOrBlank()) {
                            doneStrings.msgDoneExported(pack.images.size, pack.downloadsRelativePath)
                        } else {
                            doneStrings.msgDoneLocal(pack.images.size)
                        }
                    )
                )
            } catch (_: CancellationException) {
                _uiState.update { it.copy(extraction = ExtractionRunState.Idle) }
                _events.emit(UiEvent.ShowMessage(currentStrings().msgExtractionCancelled))
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        extraction = ExtractionRunState.Error(
                            e.message ?: currentStrings().msgExtractionFailed
                        )
                    )
                }
            }
        }
    }

    fun cancelExtraction() {
        activeExtractionJob?.cancel()
    }

    fun resetExtractor() {
        activeExtractionJob?.cancel()
        _uiState.update {
            it.copy(
                inspection = InspectionState.Idle,
                extraction = ExtractionRunState.Idle
            )
        }
    }

    fun exportPackToDownloads(pack: ExtractionPack) {
        if (_uiState.value.isExportingDownloads) return
        viewModelScope.launch {
            _uiState.update { it.copy(isExportingDownloads = true) }
            runCatching {
                exportManager.exportPackToDownloads(pack)
            }.onSuccess { (updatedImgs, path) ->
                val updatedPack = pack.copy(
                    images = updatedImgs,
                    exportedToDownloads = true,
                    downloadsRelativePath = path
                )
                prefsRepo.updatePack(updatedPack)
                val currentCompleted = _uiState.value.extraction as? ExtractionRunState.Completed
                if (currentCompleted?.pack?.id == pack.id) {
                    _uiState.update { it.copy(extraction = ExtractionRunState.Completed(updatedPack)) }
                }
                _events.emit(UiEvent.ShowMessage(currentStrings().msgExportedDownloads(path)))
            }.onFailure { err ->
                _events.emit(UiEvent.ShowMessage(currentStrings().msgExportError(err.message ?: "")))
            }
            _uiState.update { it.copy(isExportingDownloads = false) }
        }
    }

    fun sharePackImages(pack: ExtractionPack) {
        viewModelScope.launch {
            val intent = exportManager.createShareMultipleImagesIntent(pack)
            if (intent != null) {
                _events.emit(UiEvent.LaunchIntent(intent))
            } else {
                _events.emit(UiEvent.ShowMessage(currentStrings().msgImgsUnavailable))
            }
        }
    }

    fun shareSingleImage(filePath: String, fileName: String) {
        viewModelScope.launch {
            val file = File(filePath)
            if (!file.exists()) {
                _events.emit(UiEvent.ShowMessage(currentStrings().msgFileNotFound(fileName)))
                return@launch
            }
            val intent = exportManager.createShareSingleFileIntent(
                file = file,
                mimeType = "application/octet-stream",
                title = fileName
            )
            _events.emit(UiEvent.LaunchIntent(intent))
        }
    }

    fun sharePackAsZip(pack: ExtractionPack) {
        if (_uiState.value.isBuildingZip) return
        viewModelScope.launch {
            _uiState.update { it.copy(isBuildingZip = true) }
            runCatching {
                exportManager.buildShareableZipPack(pack)
            }.onSuccess { zipFile ->
                val intent = exportManager.createShareSingleFileIntent(
                    file = zipFile,
                    mimeType = "application/zip",
                    title = "${pack.romDisplayName}.zip"
                )
                _events.emit(UiEvent.LaunchIntent(intent))
            }.onFailure { err ->
                _events.emit(UiEvent.ShowMessage(currentStrings().msgZipError(err.message ?: "")))
            }
            _uiState.update { it.copy(isBuildingZip = false) }
        }
    }

    fun copyCommand(label: String, command: String) {
        viewModelScope.launch {
            _events.emit(UiEvent.CopyToClipboard(label, command))
            _events.emit(UiEvent.ShowMessage(currentStrings().msgCopiedClipboard))
        }
    }

    fun deletePack(pack: ExtractionPack) {
        viewModelScope.launch {
            exportManager.deletePackFiles(pack)
            prefsRepo.removePack(pack.id)
            val currentCompleted = _uiState.value.extraction as? ExtractionRunState.Completed
            if (currentCompleted?.pack?.id == pack.id) {
                _uiState.update { it.copy(extraction = ExtractionRunState.Idle) }
            }
            _events.emit(UiEvent.ShowMessage(currentStrings().msgPackDeleted))
        }
    }

    fun saveCommunitySettings(name: String, groupUrl: String, channelUrl: String) {
        viewModelScope.launch {
            prefsRepo.updateCommunityLinks(name, groupUrl, channelUrl)
            _events.emit(UiEvent.ShowMessage(currentStrings().msgCommunitySaved))
        }
    }

    fun setAutoExportDownloads(enabled: Boolean) {
        viewModelScope.launch {
            prefsRepo.setAutoExportDownloads(enabled)
        }
    }

    fun setUseDynamicColor(enabled: Boolean) {
        viewModelScope.launch {
            prefsRepo.setUseDynamicColor(enabled)
        }
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch {
            prefsRepo.setThemeMode(mode)
        }
    }

    fun setLanguage(language: AppLanguage) {
        viewModelScope.launch {
            prefsRepo.setLanguage(language)
        }
    }
}
