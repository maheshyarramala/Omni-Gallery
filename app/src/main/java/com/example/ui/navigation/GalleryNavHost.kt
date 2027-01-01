package com.example.ui.navigation

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Label
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Label
import androidx.compose.material.icons.outlined.LibraryMusic
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScaffoldDefaults
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import android.app.Activity
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.core.view.WindowCompat
import com.example.data.prefs.ThemeMode
import com.example.ui.player.BackgroundAudioController
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.data.audio.AudioPlaylistStore
import com.example.data.audio.AudioTrack
import com.example.data.prefs.LockMethod
import com.example.ui.GalleryViewModel
import com.example.ui.audio.AddToPlaylistSheet
import com.example.ui.audio.AudioMiniPlayerBar
import com.example.ui.audio.AudioPlayerController
import com.example.ui.audio.AudioScreen
import com.example.ui.audio.NowPlayingModalSheet
import com.example.ui.components.FloatingPillNavBar
import com.example.ui.components.PillNavItem
import com.example.ui.screens.AlbumsScreen
import com.example.ui.screens.CollectionDetailScreen
import com.example.ui.screens.FavoritesScreen
import com.example.ui.screens.HiddenFoldersScreen
import com.example.ui.screens.LockScreen
import com.example.ui.screens.PhotoEditorScreen
import com.example.ui.screens.PhotoViewerScreen
import com.example.ui.screens.PhotosScreen
import com.example.ui.screens.PrivateVaultScreen
import com.example.ui.screens.RecycleBinScreen
import com.example.ui.screens.SearchScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.TagsScreen
import com.example.ui.screens.VideoPlayerScreen
import com.example.ui.screens.VideosScreen
import kotlinx.coroutines.flow.collectLatest

sealed class GalleryRoute(val route: String) {
    data object Photos : GalleryRoute("photos")
    data object Albums : GalleryRoute("albums")
    data object Videos : GalleryRoute("videos")
    data object Tags : GalleryRoute("tags")
    data object Audio : GalleryRoute("audio")
    data object Favorites : GalleryRoute("favorites")
    data object Settings : GalleryRoute("settings")
    data object Search : GalleryRoute("search")
    data object RecycleBin : GalleryRoute("recycle_bin")
    data object PrivateVault : GalleryRoute("private_vault")
    data object HiddenFolders : GalleryRoute("hidden_folders")

    data object AlbumDetail : GalleryRoute("album_detail/{bucketId}/{title}") {
        fun create(bucketId: Long, title: String) = "album_detail/$bucketId/${Uri.encode(title)}"
    }

    data object TagDetail : GalleryRoute("tag_detail/{tagId}/{title}") {
        fun create(tagId: Long, title: String) = "tag_detail/$tagId/${Uri.encode(title)}"
    }

    data object HighlightDetail : GalleryRoute("highlight_detail")

    data object Viewer : GalleryRoute("viewer/{mediaId}") {
        fun create(mediaId: Long) = "viewer/$mediaId"
    }

    data object VideoPlayer : GalleryRoute("video_player/{mediaId}") {
        fun create(mediaId: Long) = "video_player/$mediaId"
    }

    data object Editor : GalleryRoute("editor/{mediaId}") {
        fun create(mediaId: Long) = "editor/$mediaId"
    }

    data object SetupLock : GalleryRoute("setup_lock/{method}") {
        fun create(method: LockMethod) = "setup_lock/${method.name}"
    }
}

private data class NavTab(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

private val BottomTabs = listOf(
    NavTab(GalleryRoute.Photos.route, "Photos", Icons.Filled.PhotoLibrary, Icons.Outlined.PhotoLibrary, "nav_photos"),
    NavTab(GalleryRoute.Albums.route, "Albums", Icons.Filled.Folder, Icons.Outlined.Folder, "nav_albums"),
    NavTab(GalleryRoute.Videos.route, "Videos", Icons.Filled.VideoLibrary, Icons.Outlined.VideoLibrary, "nav_videos"),
    NavTab(GalleryRoute.Tags.route, "Tags", Icons.Filled.Label, Icons.Outlined.Label, "nav_tags"),
    NavTab(GalleryRoute.Audio.route, "Audio", Icons.Filled.LibraryMusic, Icons.Outlined.LibraryMusic, "nav_audio")
)

private val RailTabs = BottomTabs + NavTab(
    GalleryRoute.Favorites.route, "Saved", Icons.Filled.Favorite, Icons.Outlined.FavoriteBorder, "nav_favorites"
) + NavTab(
    GalleryRoute.Settings.route, "Settings", Icons.Filled.Settings, Icons.Outlined.Settings, "nav_settings"
)

@Composable
fun TagVaultAppRoot(
    viewModel: GalleryViewModel,
    onRequestPermissions: () -> Unit,
    onPickPhotos: () -> Unit,
    onOpenAppSettings: () -> Unit
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val isAppUnlocked by viewModel.isAppUnlocked.collectAsStateWithLifecycle()
    val isBgAudioActive by BackgroundAudioController.isSessionActive.collectAsStateWithLifecycle()
    val isLocked = settings.appLockEnabled && settings.lockMethod != LockMethod.NONE && !isAppUnlocked

    if (isLocked && !isBgAudioActive) {
        LockScreen(
            title = "Unlock Omni Gallery",
            subtitle = "Enter your ${settings.lockMethod.name.lowercase()} to open your gallery",
            method = settings.lockMethod,
            expectedHash = settings.lockSecretHash,
            salt = settings.lockSalt,
            biometricEnabled = settings.biometricEnabled,
            onUnlockSuccess = { viewModel.unlockApp() }
        )
        return
    }

    Box(modifier = Modifier.fillMaxSize()) {
    val context = LocalContext.current
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }
    var activeViewerOrder by remember { mutableStateOf<List<Long>>(emptyList()) }
    var activeHighlightTitle by remember { mutableStateOf("Highlights") }
    var activeHighlightIds by remember { mutableStateOf<List<Long>>(emptyList()) }
    val audioState by AudioPlayerController.state.collectAsStateWithLifecycle()
    var showFullAudioPlayer by remember { mutableStateOf(false) }
    var playlistPickerTrack by remember { mutableStateOf<AudioTrack?>(null) }
    val audioPlaylistStore = remember(context) { AudioPlaylistStore(context) }

    val openAudioSignal by com.example.ui.player.BackgroundAudioController.openPlayerRequests.collectAsStateWithLifecycle()
    LaunchedEffect(openAudioSignal) {
        if (openAudioSignal > 0 && audioState.currentTrack != null) {
            showFullAudioPlayer = true
        }
    }

    val deleteConsentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        viewModel.onDeleteConsentResult(approved = result.resultCode == android.app.Activity.RESULT_OK)
    }

    LaunchedEffect(Unit) {
        viewModel.snackbar.collectLatest { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    LaunchedEffect(Unit) {
        viewModel.pendingDeleteSender.collectLatest { sender ->
            viewModel.suppressNextBackgroundLock()
            runCatching {
                deleteConsentLauncher.launch(IntentSenderRequest.Builder(sender).build())
            }
        }
    }

    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val bottomTabRoutes = remember { BottomTabs.map { it.route }.toSet() }
    val railTabRoutes = remember { RailTabs.map { it.route }.toSet() }
    val showBottomBar = currentRoute in bottomTabRoutes
    val showRail = currentRoute in railTabRoutes
    val isImmersiveRoute = currentRoute == GalleryRoute.VideoPlayer.route ||
        currentRoute == GalleryRoute.Viewer.route ||
        currentRoute == GalleryRoute.Editor.route

    val systemDark = isSystemInDarkTheme()
    val appUsesDarkTheme = when (settings.themeMode) {
        ThemeMode.SYSTEM -> systemDark
        ThemeMode.LIGHT -> false
        ThemeMode.DARK, ThemeMode.AMOLED -> true
    }
    val view = LocalView.current
    DisposableEffect(isImmersiveRoute, appUsesDarkTheme, view) {
        val window = (context as? Activity)?.window
        if (window != null) {
            val controller = WindowCompat.getInsetsController(window, view)
            val useLightIcons = !isImmersiveRoute && !appUsesDarkTheme
            controller.isAppearanceLightStatusBars = useLightIcons
            controller.isAppearanceLightNavigationBars = useLightIcons
        }
        onDispose { }
    }

    fun openMedia(mediaId: Long, isVideo: Boolean, orderedIds: List<Long>) {
        activeViewerOrder = orderedIds
        if (isVideo) {
            navController.navigate(GalleryRoute.VideoPlayer.create(mediaId))
        } else {
            navController.navigate(GalleryRoute.Viewer.create(mediaId))
        }
    }

    fun navigateToTab(route: String) {
        viewModel.clearSelection()
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            snackbarHost = {
                SnackbarHost(
                    hostState = snackbarHostState,
                    modifier = if (isImmersiveRoute) {
                        Modifier
                            .navigationBarsPadding()
                            .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal))
                            .padding(bottom = 84.dp)
                    } else {
                        Modifier
                    }
                )
            },
            containerColor = if (isImmersiveRoute) Color.Black else MaterialTheme.colorScheme.background,
            contentWindowInsets = if (isImmersiveRoute) WindowInsets(0, 0, 0, 0) else ScaffoldDefaults.contentWindowInsets,
            bottomBar = {
                if (!isImmersiveRoute) {
                    val showMiniPlayer = audioState.currentTrack != null && (if (useRail) showRail else showBottomBar)
                    Column {
                        if (showMiniPlayer) {
                            AudioMiniPlayerBar(
                                state = audioState,
                                onOpenFullPlayer = { showFullAudioPlayer = true }
                            )
                        }
                        if (!useRail && showBottomBar) {
                            val pillItems = remember {
                                BottomTabs.map { tab ->
                                    PillNavItem(
                                        route = tab.route,
                                        label = tab.label,
                                        selectedIcon = tab.selectedIcon,
                                        unselectedIcon = tab.unselectedIcon,
                                        testTag = tab.testTag
                                    )
                                }
                            }
                            FloatingPillNavBar(
                                items = pillItems,
                                currentRoute = currentRoute,
                                onSelect = { navigateToTab(it) }
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (showRail && useRail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier
                            .fillMaxHeight()
                            .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Start))
                    ) {
                        RailTabs.forEach { tab ->
                            val selected = currentRoute == tab.route
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateToTab(tab.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.label
                                    )
                                },
                                label = { Text(tab.label, maxLines = 1) },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = MaterialTheme.colorScheme.primary,
                                    selectedTextColor = MaterialTheme.colorScheme.primary,
                                    indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                ),
                                modifier = Modifier.testTag(tab.testTag)
                            )
                        }
                    }
                }

                NavHost(
                    navController = navController,
                    startDestination = GalleryRoute.Photos.route,
                    enterTransition = {
                        fadeIn(tween(220)) + scaleIn(initialScale = 0.97f, animationSpec = tween(220))
                    },
                    exitTransition = {
                        fadeOut(tween(150))
                    },
                    popEnterTransition = {
                        fadeIn(tween(200)) + scaleIn(initialScale = 0.98f, animationSpec = tween(200))
                    },
                    popExitTransition = {
                        fadeOut(tween(160)) + scaleOut(targetScale = 0.97f, animationSpec = tween(160))
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    composable(GalleryRoute.Photos.route) {
                        val selectedIds by viewModel.selectedIds.collectAsStateWithLifecycle()
                        BackHandler(enabled = selectedIds.isNotEmpty()) {
                            viewModel.clearSelection()
                        }
                        PhotosScreen(
                            viewModel = viewModel,
                            onOpenSearch = { navController.navigate(GalleryRoute.Search.route) },
                            onOpenSettings = { navController.navigate(GalleryRoute.Settings.route) },
                            onOpenMedia = { item, order -> openMedia(item.id, item.isVideo, order) },
                            onRequestPermissions = onRequestPermissions,
                            onPickPhotos = onPickPhotos,
                            onOpenAppSettings = onOpenAppSettings,
                            onOpenFavorites = { navController.navigate(GalleryRoute.Favorites.route) },
                            onOpenHighlight = { title, ids ->
                                activeHighlightTitle = title
                                activeHighlightIds = ids
                                navController.navigate(GalleryRoute.HighlightDetail.route)
                            }
                        )
                    }
                    composable(GalleryRoute.Albums.route) {
                        BackHandler { navigateToTab(GalleryRoute.Photos.route) }
                        AlbumsScreen(
                            viewModel = viewModel,
                            onOpenAlbum = { id, name ->
                                navController.navigate(GalleryRoute.AlbumDetail.create(id, name))
                            },
                            onOpenSearch = { navController.navigate(GalleryRoute.Search.route) }
                        )
                    }
                    composable(GalleryRoute.Videos.route) {
                        val selectedIds by viewModel.selectedIds.collectAsStateWithLifecycle()
                        BackHandler {
                            if (selectedIds.isNotEmpty()) viewModel.clearSelection()
                            else navigateToTab(GalleryRoute.Photos.route)
                        }
                        VideosScreen(
                            viewModel = viewModel,
                            onOpenVideo = { video, order ->
                                openMedia(video.id, true, order)
                            },
                            onOpenSearch = { navController.navigate(GalleryRoute.Search.route) }
                        )
                    }
                    composable(GalleryRoute.Tags.route) {
                        BackHandler { navigateToTab(GalleryRoute.Photos.route) }
                        TagsScreen(
                            viewModel = viewModel,
                            onOpenTag = { tagId, name ->
                                navController.navigate(GalleryRoute.TagDetail.create(tagId, name))
                            },
                            onOpenSearch = { navController.navigate(GalleryRoute.Search.route) }
                        )
                    }
                    composable(GalleryRoute.Audio.route) {
                        BackHandler { navigateToTab(GalleryRoute.Photos.route) }
                        AudioScreen(
                            onRequestPermissionSuppressLock = { viewModel.suppressNextBackgroundLock() },
                            onMessage = { viewModel.emitMessage(it) },
                            onAddToPlaylistRequest = { track -> playlistPickerTrack = track },
                            onOpenFullPlayer = { showFullAudioPlayer = true }
                        )
                    }
                    composable(GalleryRoute.Favorites.route) {
                        val selectedIds by viewModel.selectedIds.collectAsStateWithLifecycle()
                        BackHandler {
                            if (selectedIds.isNotEmpty()) viewModel.clearSelection()
                            else navigateToTab(GalleryRoute.Photos.route)
                        }
                        FavoritesScreen(
                            viewModel = viewModel,
                            onOpenMedia = { item, order -> openMedia(item.id, item.isVideo, order) },
                            onOpenSearch = { navController.navigate(GalleryRoute.Search.route) }
                        )
                    }
                    composable(GalleryRoute.Settings.route) {
                        BackHandler {
                            if (!navController.popBackStack()) navigateToTab(GalleryRoute.Photos.route)
                        }
                        SettingsScreen(
                            viewModel = viewModel,
                            onBack = if (!useRail) {
                                { if (!navController.popBackStack()) navigateToTab(GalleryRoute.Photos.route) }
                            } else null,
                            onOpenRecycleBin = { navController.navigate(GalleryRoute.RecycleBin.route) },
                            onOpenPrivateVault = { navController.navigate(GalleryRoute.PrivateVault.route) },
                            onOpenHiddenFolders = { navController.navigate(GalleryRoute.HiddenFolders.route) },
                            onOpenTags = { navigateToTab(GalleryRoute.Tags.route) },
                            onSetupLock = { method ->
                                navController.navigate(GalleryRoute.SetupLock.create(method))
                            }
                        )
                    }
                    composable(GalleryRoute.Search.route) {
                        BackHandler { navController.popBackStack() }
                        SearchScreen(
                            viewModel = viewModel,
                            onBack = { navController.popBackStack() },
                            onOpenMedia = { item, order -> openMedia(item.id, item.isVideo, order) }
                        )
                    }
                    composable(
                        route = GalleryRoute.AlbumDetail.route,
                        arguments = listOf(
                            navArgument("bucketId") { type = NavType.LongType },
                            navArgument("title") { type = NavType.StringType }
                        )
                    ) { entry ->
                        val bucketId = entry.arguments?.getLong("bucketId") ?: 0L
                        val title = entry.arguments?.getString("title") ?: "Album"
                        val allMedia by viewModel.allEnrichedMedia.collectAsStateWithLifecycle()
                        val selectedIds by viewModel.selectedIds.collectAsStateWithLifecycle()
                        val albumItems = remember(allMedia, bucketId) {
                            allMedia.filter { it.bucketId == bucketId && !it.isPrivate }
                        }
                        BackHandler {
                            if (selectedIds.isNotEmpty()) {
                                viewModel.clearSelection()
                            } else {
                                navController.popBackStack()
                            }
                        }
                        CollectionDetailScreen(
                            title = title,
                            items = albumItems,
                            viewModel = viewModel,
                            onBack = {
                                viewModel.clearSelection()
                                navController.popBackStack()
                            },
                            onOpenMedia = { item, order -> openMedia(item.id, item.isVideo, order) }
                        )
                    }
                    composable(
                        route = GalleryRoute.TagDetail.route,
                        arguments = listOf(
                            navArgument("tagId") { type = NavType.LongType },
                            navArgument("title") { type = NavType.StringType }
                        )
                    ) { entry ->
                        val tagId = entry.arguments?.getLong("tagId") ?: 0L
                        val title = entry.arguments?.getString("title") ?: "Tag"
                        val allMedia by viewModel.allEnrichedMedia.collectAsStateWithLifecycle()
                        val selectedIds by viewModel.selectedIds.collectAsStateWithLifecycle()
                        val tagItems = remember(allMedia, tagId) {
                            allMedia.filter { !it.isPrivate && it.tags.any { t -> t.tagId == tagId } }
                        }
                        BackHandler {
                            if (selectedIds.isNotEmpty()) {
                                viewModel.clearSelection()
                            } else {
                                navController.popBackStack()
                            }
                        }
                        CollectionDetailScreen(
                            title = "#$title",
                            items = tagItems,
                            viewModel = viewModel,
                            tagIdContext = tagId,
                            onBack = {
                                viewModel.clearSelection()
                                navController.popBackStack()
                            },
                            onOpenMedia = { item, order -> openMedia(item.id, item.isVideo, order) }
                        )
                    }
                    composable(GalleryRoute.HighlightDetail.route) {
                        val allMedia by viewModel.allEnrichedMedia.collectAsStateWithLifecycle()
                        val selectedIds by viewModel.selectedIds.collectAsStateWithLifecycle()
                        val highlightItems = remember(allMedia, activeHighlightIds) {
                            val byId = allMedia.associateBy { it.id }
                            activeHighlightIds.mapNotNull { byId[it] }
                        }
                        BackHandler {
                            if (selectedIds.isNotEmpty()) {
                                viewModel.clearSelection()
                            } else {
                                navController.popBackStack()
                            }
                        }
                        CollectionDetailScreen(
                            title = activeHighlightTitle,
                            items = highlightItems,
                            viewModel = viewModel,
                            onBack = {
                                viewModel.clearSelection()
                                navController.popBackStack()
                            },
                            onOpenMedia = { item, order -> openMedia(item.id, item.isVideo, order) }
                        )
                    }
                    composable(
                        route = GalleryRoute.Viewer.route,
                        arguments = listOf(navArgument("mediaId") { type = NavType.LongType })
                    ) { entry ->
                        val mediaId = entry.arguments?.getLong("mediaId") ?: 0L
                        PhotoViewerScreen(
                            initialMediaId = mediaId,
                            orderedMediaIds = activeViewerOrder,
                            viewModel = viewModel,
                            onBack = { navController.popBackStack() },
                            onOpenEditor = { id -> navController.navigate(GalleryRoute.Editor.create(id)) },
                            onOpenVideoPlayer = { id -> navController.navigate(GalleryRoute.VideoPlayer.create(id)) },
                            onNavigateToTag = { tagId, name ->
                                navController.navigate(GalleryRoute.TagDetail.create(tagId, name))
                            }
                        )
                    }
                    composable(
                        route = GalleryRoute.VideoPlayer.route,
                        arguments = listOf(navArgument("mediaId") { type = NavType.LongType }),
                        enterTransition = { fadeIn(tween(150)) },
                        exitTransition = { fadeOut(tween(120)) },
                        popEnterTransition = { fadeIn(tween(120)) },
                        popExitTransition = { fadeOut(tween(120)) }
                    ) { entry ->
                        val mediaId = entry.arguments?.getLong("mediaId") ?: 0L
                        VideoPlayerScreen(
                            mediaId = mediaId,
                            orderedMediaIds = activeViewerOrder,
                            viewModel = viewModel,
                            onBack = { navController.popBackStack() }
                        )
                    }
                    composable(
                        route = GalleryRoute.Editor.route,
                        arguments = listOf(navArgument("mediaId") { type = NavType.LongType })
                    ) { entry ->
                        val mediaId = entry.arguments?.getLong("mediaId") ?: 0L
                        PhotoEditorScreen(
                            mediaId = mediaId,
                            viewModel = viewModel,
                            onBack = { navController.popBackStack() }
                        )
                    }
                    composable(GalleryRoute.RecycleBin.route) {
                        BackHandler { navController.popBackStack() }
                        RecycleBinScreen(
                            viewModel = viewModel,
                            onBack = { navController.popBackStack() }
                        )
                    }
                    composable(GalleryRoute.PrivateVault.route) {
                        PrivateVaultScreen(
                            viewModel = viewModel,
                            onBack = { navController.popBackStack() },
                            onOpenMedia = { item, order -> openMedia(item.id, item.isVideo, order) }
                        )
                    }
                    composable(GalleryRoute.HiddenFolders.route) {
                        BackHandler { navController.popBackStack() }
                        HiddenFoldersScreen(
                            viewModel = viewModel,
                            onBack = { navController.popBackStack() }
                        )
                    }
                    composable(
                        route = GalleryRoute.SetupLock.route,
                        arguments = listOf(navArgument("method") { type = NavType.StringType })
                    ) { entry ->
                        val methodStr = entry.arguments?.getString("method") ?: LockMethod.PIN.name
                        val method = runCatching { LockMethod.valueOf(methodStr) }.getOrDefault(LockMethod.PIN)
                        LockScreen(
                            title = "Set ${method.name.lowercase().replaceFirstChar { it.uppercase() }} Lock",
                            subtitle = "Protect your gallery and Private Vault",
                            method = method,
                            expectedHash = "",
                            salt = "",
                            biometricEnabled = false,
                            isSetupMode = true,
                            onUnlockSuccess = { secret ->
                                viewModel.configureLock(
                                    method = method,
                                    secret = secret,
                                    enableBiometric = true
                                )
                                navController.popBackStack()
                            },
                            onCancel = { navController.popBackStack() }
                        )
                    }
                }
            }
        }
    }
    if (isLocked && isBgAudioActive) {
        LockScreen(
            title = "Unlock Omni Gallery",
            subtitle = "Enter your ${settings.lockMethod.name.lowercase()} to open your gallery",
            method = settings.lockMethod,
            expectedHash = settings.lockSecretHash,
            salt = settings.lockSalt,
            biometricEnabled = settings.biometricEnabled,
            onUnlockSuccess = { viewModel.unlockApp() },
            modifier = Modifier.zIndex(10f)
        )
    }
    AnimatedVisibility(
        visible = showFullAudioPlayer && audioState.currentTrack != null,
        enter = slideInVertically(initialOffsetY = { it }, animationSpec = tween(260)) + fadeIn(tween(180)),
        exit = slideOutVertically(targetOffsetY = { it }, animationSpec = tween(220)) + fadeOut(tween(160)),
        modifier = Modifier.zIndex(20f)
    ) {
        NowPlayingModalSheet(
            state = audioState,
            onAddToPlaylist = { track -> playlistPickerTrack = track },
            onDismiss = { showFullAudioPlayer = false }
        )
    }
    playlistPickerTrack?.let { track ->
        AddToPlaylistSheet(
            track = track,
            playlistStore = audioPlaylistStore,
            onMessage = { viewModel.emitMessage(it) },
            onDismiss = { playlistPickerTrack = null }
        )
    }
    }
}
