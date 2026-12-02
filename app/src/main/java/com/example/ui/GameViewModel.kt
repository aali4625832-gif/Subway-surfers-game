package com.example.ui

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.GameCatalog
import com.example.data.GameRepository
import com.example.data.HoverboardSkin
import com.example.data.PlayerProfile
import com.example.data.RunRecord
import com.example.data.RunnerSkin
import com.example.data.UpgradeType
import com.example.game.GameEngine
import com.example.game.HudSnapshot
import com.example.game.MetroAudio
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

class GameViewModel(
    private val repository: GameRepository,
    private val currentUserId: String,
    appContext: Context
) : ViewModel() {

    private val audio = MetroAudio()
    private val vibrator: Vibrator? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        (appContext.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
    } else {
        @Suppress("DEPRECATION")
        appContext.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
    }

    private val _isMuted = MutableStateFlow(false)
    val isMuted: StateFlow<Boolean> = _isMuted.asStateFlow()

    private val _isNewHighScore = MutableStateFlow(false)
    val isNewHighScore: StateFlow<Boolean> = _isNewHighScore.asStateFlow()

    private val _actionMessage = MutableStateFlow<String?>(null)
    val actionMessage: StateFlow<String?> = _actionMessage.asStateFlow()

    private val _isShopOpen = MutableStateFlow(false)
    val isShopOpen: StateFlow<Boolean> = _isShopOpen.asStateFlow()

    val engine: GameEngine = GameEngine(
        audio = audio,
        onHapticEvent = { kind -> triggerHaptic(kind) },
        onRunFinished = { score, distance, coins, maxCombo ->
            handleRunFinished(score, distance, coins, maxCombo)
        }
    )

    val hudState: StateFlow<HudSnapshot> = engine.hudState

    val profileState: StateFlow<UiState<PlayerProfile>> = repository.observeProfile(currentUserId)
        .map<PlayerProfile?, UiState<PlayerProfile>> { profile ->
            val resolved = profile ?: PlayerProfile(
                userId = currentUserId,
                displayName = Firebase.auth.currentUser?.displayName ?: "Metro Runner"
            )
            engine.applyProfileConfig(
                runnerId = resolved.selectedRunnerId,
                boardId = resolved.selectedBoardId,
                magnetLvl = resolved.magnetLevel.toInt(),
                jetpackLvl = resolved.jetpackLevel.toInt(),
                multiplierLvl = resolved.multiplierLevel.toInt()
            )
            UiState.Success(resolved)
        }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val rootError = firestoreError ?: error
            Log.w(TAG, "Error observing player profile", rootError)
            emit(UiState.Error(rootError.localizedMessage ?: "Failed to load runner profile"))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = UiState.Loading
        )

    val recentRunsState: StateFlow<UiState<List<RunRecord>>> = repository.observeRecentRuns(currentUserId)
        .map<List<RunRecord>, UiState<List<RunRecord>>> { UiState.Success(it) }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val rootError = firestoreError ?: error
            Log.w(TAG, "Error observing recent runs", rootError)
            emit(UiState.Error(rootError.localizedMessage ?: "Failed to load run history"))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = UiState.Loading
        )

    init {
        viewModelScope.launch {
            val defaultName = Firebase.auth.currentUser?.displayName ?: "Metro Runner"
            val result = repository.ensureProfileInitialized(currentUserId, defaultName)
            result.onFailure { err ->
                _actionMessage.value = err.localizedMessage ?: "Could not initialize player profile"
            }
        }
    }

    fun startRun() {
        _isNewHighScore.value = false
        _isShopOpen.value = false
        engine.startNewRun()
    }

    fun pauseRun() {
        engine.pauseGame()
    }

    fun resumeRun() {
        engine.resumeGame()
    }

    fun returnToMenu() {
        engine.returnToMenu()
    }

    fun openShop(open: Boolean) {
        _isShopOpen.value = open
    }

    fun toggleMute() {
        val next = !_isMuted.value
        _isMuted.value = next
        audio.isMuted = next
    }

    fun dismissMessage() {
        _actionMessage.value = null
    }

    fun selectOrUnlockRunner(runner: RunnerSkin) {
        val profile = (profileState.value as? UiState.Success)?.data ?: return
        viewModelScope.launch {
            val result = repository.unlockOrEquipRunner(currentUserId, profile, runner)
            result.onFailure { err ->
                _actionMessage.value = err.localizedMessage ?: "Unable to unlock ${runner.name}"
            }
        }
    }

    fun selectOrUnlockBoard(board: HoverboardSkin) {
        val profile = (profileState.value as? UiState.Success)?.data ?: return
        viewModelScope.launch {
            val result = repository.unlockOrEquipBoard(currentUserId, profile, board)
            result.onFailure { err ->
                _actionMessage.value = err.localizedMessage ?: "Unable to unlock ${board.name}"
            }
        }
    }

    fun upgradePowerUp(type: UpgradeType) {
        val profile = (profileState.value as? UiState.Success)?.data ?: return
        viewModelScope.launch {
            val result = repository.upgradePowerUp(currentUserId, profile, type)
            result.onFailure { err ->
                _actionMessage.value = err.localizedMessage ?: "Upgrade failed"
            }
        }
    }

    private fun handleRunFinished(score: Long, distanceMeters: Long, coins: Long, maxCombo: Int) {
        viewModelScope.launch {
            val currentProfile = (profileState.value as? UiState.Success)?.data
            val prevBest = currentProfile?.highScore ?: 0L
            _isNewHighScore.value = score > prevBest && score > 0L

            val runnerId = currentProfile?.selectedRunnerId ?: GameCatalog.runners.first().id
            val boardId = currentProfile?.selectedBoardId ?: GameCatalog.boards.first().id

            val result = repository.recordCompletedRun(
                userId = currentUserId,
                currentHighScore = prevBest,
                score = score,
                distanceMeters = distanceMeters,
                coinsCollected = coins,
                runnerId = runnerId,
                boardId = boardId,
                maxCombo = maxCombo.toLong()
            )
            result.onFailure { err ->
                _actionMessage.value = err.localizedMessage ?: "Failed to save run to cloud"
            }
        }
    }

    private fun triggerHaptic(kind: GameEngine.HapticKind) {
        val vib = vibrator ?: return
        if (!vib.hasVibrator()) return
        val durationMs = when (kind) {
            GameEngine.HapticKind.SWIPE -> 12L
            GameEngine.HapticKind.POWERUP -> 35L
            GameEngine.HapticKind.SHIELD_BREAK -> 60L
            GameEngine.HapticKind.CRASH -> 110L
        }
        val amp = when (kind) {
            GameEngine.HapticKind.SWIPE -> 55
            GameEngine.HapticKind.POWERUP -> 140
            GameEngine.HapticKind.SHIELD_BREAK -> 210
            GameEngine.HapticKind.CRASH -> 255
        }
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vib.vibrate(VibrationEffect.createOneShot(durationMs, amp))
            } else {
                @Suppress("DEPRECATION")
                vib.vibrate(durationMs)
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        audio.release()
    }

    private companion object {
        const val TAG = "GameViewModel"
    }
}
