package com.example.ui.game

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.HeroSaveEntity
import com.example.data.model.CombatLog
import com.example.data.repository.GameSaveRepository
import com.example.engine.EngineEvent
import com.example.engine.HudSnapshot
import com.example.engine.WorldSimulation
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface GameLoadState {
    data object Loading : GameLoadState
    data class Ready(val save: HeroSaveEntity) : GameLoadState
    data class Error(val message: String) : GameLoadState
}

sealed interface CombatLogsUiState {
    data object Loading : CombatLogsUiState
    data class Success(val logs: List<CombatLog>) : CombatLogsUiState
    data class Error(val message: String) : CombatLogsUiState
}

enum class SyncStatus {
    SYNCING,
    CLOUD_SYNCED,
    LOCAL_CACHED
}

class GameViewModel(
    private val repository: GameSaveRepository,
    private val currentUserId: String,
    private val defaultHeroName: String
) : ViewModel() {

    val simulation = WorldSimulation()

    private val _loadState = MutableStateFlow<GameLoadState>(GameLoadState.Loading)
    val loadState: StateFlow<GameLoadState> = _loadState.asStateFlow()

    private val _hudSnapshot = MutableStateFlow(HudSnapshot(heroName = defaultHeroName))
    val hudSnapshot: StateFlow<HudSnapshot> = _hudSnapshot.asStateFlow()

    private val _syncStatus = MutableStateFlow(SyncStatus.SYNCING)
    val syncStatus: StateFlow<SyncStatus> = _syncStatus.asStateFlow()

    private val _isPaused = MutableStateFlow(false)
    val isPaused: StateFlow<Boolean> = _isPaused.asStateFlow()

    private val _cameraSensitivity = MutableStateFlow(1.0f)
    val cameraSensitivity: StateFlow<Float> = _cameraSensitivity.asStateFlow()

    private val _saveToastMessage = MutableStateFlow<String?>(null)
    val saveToastMessage: StateFlow<String?> = _saveToastMessage.asStateFlow()

    private var activeSaveBase: HeroSaveEntity = HeroSaveEntity(
        userId = currentUserId,
        heroName = defaultHeroName.take(30).ifBlank { "Aldric" }
    )

    val combatLogsState: StateFlow<CombatLogsUiState> = repository.observeCloudCombatLogs(currentUserId)
        .map<List<CombatLog>, CombatLogsUiState> { CombatLogsUiState.Success(it) }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val rootError = firestoreError ?: error
            Log.w(TAG, "Error observing combat logs", rootError)
            emit(CombatLogsUiState.Error(rootError.message ?: "Failed to load combat logs"))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = CombatLogsUiState.Loading
        )

    private var lastHudEmitMs = 0L

    init {
        viewModelScope.launch {
            val result = repository.loadOrInitializeHero(currentUserId, defaultHeroName)
            result.fold(
                onSuccess = { loaded ->
                    activeSaveBase = loaded
                    simulation.applyLoadedSave(loaded)
                    _cameraSensitivity.value = loaded.cameraSensitivity
                    _hudSnapshot.value = simulation.buildHudSnapshot()
                    _loadState.value = GameLoadState.Ready(loaded)
                    _syncStatus.value = if (loaded.lastSyncedEpochMs > 0L) {
                        SyncStatus.CLOUD_SYNCED
                    } else {
                        SyncStatus.LOCAL_CACHED
                    }
                },
                onFailure = { err ->
                    _loadState.value = GameLoadState.Error(err.localizedMessage ?: "Unable to load hero chronicle")
                }
            )
        }

        // Periodic auto-save every 15 seconds while in-world
        viewModelScope.launch {
            while (true) {
                delay(15_000L)
                if (_loadState.value is GameLoadState.Ready && !_isPaused.value) {
                    persistCurrentProgress(showBanner = false)
                }
            }
        }
    }

    fun onRenderFrameTick() {
        val now = System.currentTimeMillis()
        if (now - lastHudEmitMs >= 32L) {
            lastHudEmitMs = now
            _hudSnapshot.value = simulation.buildHudSnapshot()
        }

        val events = simulation.pollEvents()
        if (events.isNotEmpty()) {
            viewModelScope.launch {
                var shouldSave = false
                for (ev in events) {
                    when (ev) {
                        is EngineEvent.EnemyDefeated -> {
                            shouldSave = true
                            repository.recordCombatVictory(
                                userId = currentUserId,
                                enemyType = ev.enemyType,
                                xpEarned = ev.xpEarned,
                                goldEarned = ev.goldEarned,
                                heroLevel = ev.heroLevel
                            )
                        }
                        is EngineEvent.LevelUp -> {
                            shouldSave = true
                        }
                    }
                }
                if (shouldSave) {
                    persistCurrentProgress(showBanner = false)
                }
            }
        }
    }

    fun setPaused(paused: Boolean) {
        _isPaused.value = paused
        if (paused) {
            viewModelScope.launch {
                persistCurrentProgress(showBanner = false)
            }
        }
    }

    fun updateCameraSensitivity(value: Float) {
        val clamped = value.coerceIn(0.3f, 2.5f)
        _cameraSensitivity.value = clamped
        simulation.setCameraSensitivity(clamped)
    }

    fun manualSave() {
        viewModelScope.launch {
            persistCurrentProgress(showBanner = true)
        }
    }

    fun respawnAtShrine() {
        simulation.respawnAtShrine()
        _hudSnapshot.value = simulation.buildHudSnapshot()
        _isPaused.value = false
        viewModelScope.launch {
            persistCurrentProgress(showBanner = true)
        }
    }

    fun clearSaveToast() {
        _saveToastMessage.value = null
    }

    private suspend fun persistCurrentProgress(showBanner: Boolean) {
        _syncStatus.value = SyncStatus.SYNCING
        val snapshotEntity = simulation.exportSaveSnapshot(activeSaveBase)
        val result = repository.saveProgress(snapshotEntity)
        result.fold(
            onSuccess = { synced ->
                activeSaveBase = synced
                _syncStatus.value = SyncStatus.CLOUD_SYNCED
                if (showBanner) _saveToastMessage.value = "Saved locally & synced to Cloud"
            },
            onFailure = {
                activeSaveBase = snapshotEntity
                _syncStatus.value = SyncStatus.LOCAL_CACHED
                if (showBanner) _saveToastMessage.value = "Saved locally (cloud sync pending)"
            }
        )
    }

    companion object {
        private const val TAG = "GameViewModel"
        private const val STOP_TIMEOUT_MILLIS = 5000L
    }
}
