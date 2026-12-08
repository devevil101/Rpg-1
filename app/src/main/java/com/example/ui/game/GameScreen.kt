package com.example.ui.game

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.credentials.CredentialManager
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.room.Room
import com.example.R
import com.example.data.local.AethelgardDatabase
import com.example.data.repository.GameSaveRepository
import com.example.engine.AethelgardGLSurfaceView
import com.example.engine.AethelgardRenderer
import com.example.ui.auth.signOutFromGoogle
import com.example.ui.theme.ObsidianNight
import com.example.ui.theme.ParchmentWhite
import com.example.ui.theme.RadiantGold
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.delay

@Composable
fun GameScreen(
    currentUserId: String,
    heroDisplayName: String
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val viewModel: GameViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val databaseId = app.getString(R.string.firestore_database_id)
                val firestore = FirebaseFirestore.getInstance(databaseId)
                val roomDb = Room.databaseBuilder(
                    app,
                    AethelgardDatabase::class.java,
                    "aethelgard_saves.db"
                ).build()
                val repository = GameSaveRepository(firestore, roomDb.gameDao())
                GameViewModel(
                    repository = repository,
                    currentUserId = currentUserId,
                    defaultHeroName = heroDisplayName
                )
            }
        }
    )

    val loadState by viewModel.loadState.collectAsStateWithLifecycle()
    val hud by viewModel.hudSnapshot.collectAsStateWithLifecycle()
    val syncStatus by viewModel.syncStatus.collectAsStateWithLifecycle()
    val isPaused by viewModel.isPaused.collectAsStateWithLifecycle()
    val cameraSensitivity by viewModel.cameraSensitivity.collectAsStateWithLifecycle()
    val combatLogsState by viewModel.combatLogsState.collectAsStateWithLifecycle()
    val saveToast by viewModel.saveToastMessage.collectAsStateWithLifecycle()

    LaunchedEffect(saveToast) {
        if (!saveToast.isNullOrBlank()) {
            delay(2400L)
            viewModel.clearSaveToast()
        }
    }

    val renderer = remember(viewModel) {
        AethelgardRenderer(
            simulation = viewModel.simulation,
            onHudTick = { viewModel.onRenderFrameTick() }
        )
    }

    LaunchedEffect(isPaused) {
        renderer.isPaused = isPaused
    }

    val glSurfaceView = remember(context, renderer) {
        AethelgardGLSurfaceView(context, renderer)
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, glSurfaceView) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> glSurfaceView.onResume()
                Lifecycle.Event.ON_PAUSE -> {
                    glSurfaceView.onPause()
                    viewModel.setPaused(true)
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            glSurfaceView.onPause()
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        // 3D OpenGL ES Viewport
        AndroidView(
            factory = { glSurfaceView },
            modifier = Modifier.fillMaxSize()
        )

        // Touch Camera Orbit & Pinch Zoom Layer
        CameraGestureLayer(
            onOrbitDrag = { dx, dy -> viewModel.simulation.onCameraDrag(dx, dy) },
            onPinchZoom = { zoom -> viewModel.simulation.onCameraZoom(zoom) }
        )

        // Animated Fantasy HUD
        GameHudOverlay(
            hud = hud,
            syncStatus = syncStatus,
            saveToast = saveToast,
            onMoveJoystick = { x, y -> viewModel.simulation.setJoystickInput(x, y) },
            onAttack = { viewModel.simulation.triggerAttack() },
            onDodge = { viewModel.simulation.triggerDodge() },
            onJump = { viewModel.simulation.triggerJump() },
            onGuardChanged = { guarding -> viewModel.simulation.setGuarding(guarding) },
            onOpenPause = { viewModel.setPaused(true) }
        )

        // Pause & Dual-Save Chronicle Modal
        PauseSanctuarySheet(
            visible = isPaused,
            hud = hud,
            syncStatus = syncStatus,
            cameraSensitivity = cameraSensitivity,
            combatLogsState = combatLogsState,
            onSensitivityChanged = { viewModel.updateCameraSensitivity(it) },
            onSaveNow = { viewModel.manualSave() },
            onRespawnAtShrine = { viewModel.respawnAtShrine() },
            onResume = { viewModel.setPaused(false) },
            onSignOut = {
                signOutFromGoogle(
                    credentialManager = credentialManager,
                    scope = scope
                )
            }
        )

        if (loadState is GameLoadState.Loading) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxSize()
                    .background(ObsidianNight.copy(alpha = 0.85f))
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    CircularProgressIndicator(color = RadiantGold)
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = stringResource(R.string.loading_realm),
                        style = MaterialTheme.typography.titleLarge,
                        color = ParchmentWhite
                    )
                }
            }
        }
    }
}
