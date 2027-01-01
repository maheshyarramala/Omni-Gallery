package com.example

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.media.MediaAccessLevel
import com.example.data.media.MediaStoreObserver
import com.example.ui.GalleryViewModel
import com.example.ui.navigation.TagVaultAppRoot
import com.example.ui.player.ActivePipController
import com.example.ui.theme.TagVaultTheme

class MainActivity : FragmentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handlePlaybackIntent(intent)

        setContent {
            val viewModel: GalleryViewModel = viewModel()
            val settings by viewModel.settings.collectAsStateWithLifecycle()
            val observerScope = rememberCoroutineScope()

            val permissionLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.RequestMultiplePermissions()
            ) {
                viewModel.refreshMediaAccessAndScan()
            }

            val photoPickerLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 50)
            ) { uris ->
                if (uris.isNotEmpty()) {
                    viewModel.importPickedUris(uris)
                }
            }

            val mediaStoreObserver = remember(applicationContext, observerScope) {
                MediaStoreObserver(
                    context = applicationContext,
                    scope = observerScope,
                    onMediaChanged = {
                        if (viewModel.mediaAccess.value != MediaAccessLevel.NONE) {
                            viewModel.syncMediaIfChanged()
                        }
                    }
                )
            }

            // Re-check permissions on resume and keep a debounced MediaStore observer active while started.
            val lifecycleOwner = LocalLifecycleOwner.current
            DisposableEffect(lifecycleOwner, mediaStoreObserver) {
                val observer = LifecycleEventObserver { _, event ->
                    when (event) {
                        Lifecycle.Event.ON_START -> mediaStoreObserver.register()
                        Lifecycle.Event.ON_RESUME -> viewModel.refreshMediaAccessAndScan()
                        Lifecycle.Event.ON_STOP -> {
                            mediaStoreObserver.unregister()
                            if (!isChangingConfigurations) {
                                viewModel.onAppBackgrounded()
                            }
                        }
                        else -> Unit
                    }
                }
                lifecycleOwner.lifecycle.addObserver(observer)
                onDispose {
                    mediaStoreObserver.unregister()
                    lifecycleOwner.lifecycle.removeObserver(observer)
                }
            }

            TagVaultTheme(
                themeMode = settings.themeMode,
                dynamicColors = settings.dynamicColors,
                accentPreset = settings.accentPreset
            ) {
                TagVaultAppRoot(
                    viewModel = viewModel,
                    onRequestPermissions = {
                        viewModel.suppressNextBackgroundLock()
                        permissionLauncher.launch(viewModel.repository.requiredPermissions())
                    },
                    onPickPhotos = {
                        viewModel.suppressNextBackgroundLock()
                        photoPickerLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)
                        )
                    },
                    onOpenAppSettings = {
                        viewModel.suppressNextBackgroundLock()
                        val intent = Intent(
                            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                            Uri.fromParts("package", packageName, null)
                        )
                        startActivity(intent)
                    }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handlePlaybackIntent(intent)
    }

    private fun handlePlaybackIntent(intent: Intent?) {
        if (intent?.getBooleanExtra(com.example.ui.player.BackgroundAudioService.EXTRA_OPEN_AUDIO_PLAYER, false) == true) {
            com.example.ui.player.BackgroundAudioController.requestOpenPlayer()
        }
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (Build.VERSION.SDK_INT in Build.VERSION_CODES.O until Build.VERSION_CODES.S) {
            ActivePipController.requestEnterPipOnUserLeave()
        }
    }
}
