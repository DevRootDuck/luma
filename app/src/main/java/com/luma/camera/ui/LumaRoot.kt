package com.luma.camera.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.core.tween
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.luma.camera.LumaApp
import com.luma.camera.camera.CameraScreen
import com.luma.camera.camera.CameraViewModel
import com.luma.camera.gallery.GalleryScreen
import com.luma.camera.gallery.GalleryViewModel
import com.luma.camera.gallery.MediaViewerScreen
import com.luma.camera.settings.AppSettings
import com.luma.camera.settings.SettingsScreen
import com.luma.camera.settings.SettingsViewModel
import com.luma.camera.ui.theme.LumaTheme

private sealed interface Screen {
    data object Camera : Screen
    data object Gallery : Screen
    data class Viewer(val mediaId: Long) : Screen
    data object Settings : Screen
}

@Composable
fun LumaRoot() {
    val context = LocalContext.current
    val app = context.applicationContext as LumaApp
    val container = app.container

    val settings by container.settingsRepository.settings.collectAsStateWithLifecycle(initialValue = AppSettings())

    fun has(permission: String) =
        ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

    var cameraGranted by remember { mutableStateOf(has(Manifest.permission.CAMERA)) }
    var micGranted by remember { mutableStateOf(has(Manifest.permission.RECORD_AUDIO)) }
    var asked by rememberSaveable { mutableStateOf(false) }

    // O usuário pode conceder a permissão pelas configurações do sistema.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        cameraGranted = has(Manifest.permission.CAMERA)
        micGranted = has(Manifest.permission.RECORD_AUDIO)
    }

    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        asked = true
        cameraGranted = has(Manifest.permission.CAMERA)
        micGranted = has(Manifest.permission.RECORD_AUDIO)
    }

    val cameraVm: CameraViewModel = viewModel(factory = viewModelFactory {
        initializer { CameraViewModel(app, container) }
    })
    val galleryVm: GalleryViewModel = viewModel(factory = viewModelFactory {
        initializer { GalleryViewModel(container.mediaRepository) }
    })
    val settingsVm: SettingsViewModel = viewModel(factory = viewModelFactory {
        initializer { SettingsViewModel(container.settingsRepository, container.mediaRepository) }
    })

    LaunchedEffect(micGranted) { cameraVm.setMicGranted(micGranted) }

    var screen by remember { mutableStateOf<Screen>(Screen.Camera) }
    BackHandler(enabled = screen != Screen.Camera) {
        screen = if (screen is Screen.Viewer) Screen.Gallery else Screen.Camera
    }

    LumaTheme(settings.themeMode) {
        Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
            if (!cameraGranted) {
                val activity = context.findActivity()
                val permanentlyDenied = asked && activity != null &&
                    !ActivityCompat.shouldShowRequestPermissionRationale(activity, Manifest.permission.CAMERA)
                PermissionScreen(
                    permanentlyDenied = permanentlyDenied,
                    onRequest = {
                        launcher.launch(arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO))
                    },
                    onOpenSettings = {
                        context.startActivity(
                            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)),
                        )
                    },
                )
            } else {
                AnimatedContent(
                    targetState = screen,
                    transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(160)) },
                    label = "screens",
                ) { target ->
                    when (target) {
                        Screen.Camera -> CameraScreen(
                            vm = cameraVm,
                            onOpenGallery = { screen = Screen.Gallery },
                            onOpenSettings = { screen = Screen.Settings },
                        )
                        Screen.Gallery -> GalleryScreen(
                            vm = galleryVm,
                            onBack = { screen = Screen.Camera },
                            onOpen = { screen = Screen.Viewer(it.id) },
                        )
                        is Screen.Viewer -> MediaViewerScreen(
                            vm = galleryVm,
                            startId = target.mediaId,
                            shareUri = { container.storage.shareUri(it) },
                            motionPhotoFile = { poster, video, offset -> container.storage.motionPhoto(poster, video, offset) },
                            onBack = { screen = Screen.Gallery },
                        )
                        Screen.Settings -> SettingsScreen(
                            vm = settingsVm,
                            onBack = { screen = Screen.Camera },
                        )
                    }
                }
            }
        }
    }
}
