package com.example.ui.navigation

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Label
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Label
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.data.prefs.LockMethod
import com.example.ui.AiViewModel
import com.example.ui.GalleryViewModel
import com.example.ui.screens.AiHubScreen
import com.example.ui.screens.AlbumsScreen
import com.example.ui.screens.BackgroundRemovalScreen
import com.example.ui.screens.CleanerScreen
import com.example.ui.screens.CollectionDetailScreen
import com.example.ui.screens.FavoritesScreen
import com.example.ui.screens.HiddenFoldersScreen
import com.example.ui.screens.LockScreen
import com.example.ui.screens.PeopleScreen
import com.example.ui.screens.PersonDetailScreen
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

    data object AiHub : GalleryRoute("ai_hub")
    data object AiPeople : GalleryRoute("ai_people")
    data object AiCleaner : GalleryRoute("ai_cleaner")

    data object AiPersonDetail : GalleryRoute("ai_person_detail/{personId}/{title}") {
        fun create(personId: Long, title: String) = "ai_person_detail/$personId/${Uri.encode(title)}"
    }

    data object AiBackgroundRemoval : GalleryRoute("ai_bg_removal/{mediaId}") {
        fun create(mediaId: Long) = "ai_bg_removal/$mediaId"
    }
}

private data class NavTab(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

private val PrimaryTabs = listOf(
    NavTab(GalleryRoute.Photos.route, "Photos", Icons.Filled.PhotoLibrary, Icons.Outlined.PhotoLibrary, "nav_photos"),
    NavTab(GalleryRoute.Albums.route, "Albums", Icons.Filled.Folder, Icons.Outlined.Folder, "nav_albums"),
    NavTab(GalleryRoute.Videos.route, "Videos", Icons.Filled.VideoLibrary, Icons.Outlined.VideoLibrary, "nav_videos"),
    NavTab(GalleryRoute.Tags.route, "Tags", Icons.Filled.Label, Icons.Outlined.Label, "nav_tags"),
    NavTab(GalleryRoute.Favorites.route, "Favorites", Icons.Filled.Favorite, Icons.Outlined.FavoriteBorder, "nav_favorites"),
    NavTab(GalleryRoute.Settings.route, "Settings", Icons.Filled.Settings, Icons.Outlined.Settings, "nav_settings")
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

    if (settings.appLockEnabled && settings.lockMethod != LockMethod.NONE && !isAppUnlocked) {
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

    val navController = rememberNavController()
    val aiViewModel: AiViewModel = viewModel()
    val snackbarHostState = remember { SnackbarHostState() }
    var activeViewerOrder by remember { mutableStateOf<List<Long>>(emptyList()) }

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
        aiViewModel.snackbar.collectLatest { msg ->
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
    val showChrome = currentRoute in PrimaryTabs.map { it.route }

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
            snackbarHost = { SnackbarHost(snackbarHostState) },
            containerColor = MaterialTheme.colorScheme.background,
            bottomBar = {
                if (showChrome && !useRail) {
                    NavigationBar(
                        modifier = Modifier.windowInsetsPadding(WindowInsets.navigationBars)
                    ) {
                        PrimaryTabs.forEach { tab ->
                            val selected = currentRoute == tab.route
                            NavigationBarItem(
                                selected = selected,
                                onClick = { navigateToTab(tab.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.label
                                    )
                                },
                                label = {
                                    Text(
                                        text = tab.label,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                },
                                alwaysShowLabel = true,
                                modifier = Modifier.testTag(tab.testTag)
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
                if (showChrome && useRail) {
                    NavigationRail(modifier = Modifier.fillMaxHeight()) {
                        PrimaryTabs.forEach { tab ->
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
                                modifier = Modifier.testTag(tab.testTag)
                            )
                        }
                    }
                }

                NavHost(
                    navController = navController,
                    startDestination = GalleryRoute.Photos.route,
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
                            onOpenMedia = { item, order -> openMedia(item.id, item.isVideo, order) },
                            onRequestPermissions = onRequestPermissions,
                            onPickPhotos = onPickPhotos,
                            onOpenAppSettings = onOpenAppSettings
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
                            onOpenVideo = { video ->
                                openMedia(video.id, true, listOf(video.id))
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
                        BackHandler { navigateToTab(GalleryRoute.Photos.route) }
                        SettingsScreen(
                            viewModel = viewModel,
                            onOpenRecycleBin = { navController.navigate(GalleryRoute.RecycleBin.route) },
                            onOpenPrivateVault = { navController.navigate(GalleryRoute.PrivateVault.route) },
                            onOpenHiddenFolders = { navController.navigate(GalleryRoute.HiddenFolders.route) },
                            onOpenTags = { navigateToTab(GalleryRoute.Tags.route) },
                            onOpenAiHub = { navController.navigate(GalleryRoute.AiHub.route) },
                            onOpenPeople = { navController.navigate(GalleryRoute.AiPeople.route) },
                            onOpenCleaner = { navController.navigate(GalleryRoute.AiCleaner.route) },
                            onSetupLock = { method ->
                                navController.navigate(GalleryRoute.SetupLock.create(method))
                            }
                        )
                    }
                    composable(GalleryRoute.Search.route) {
                        BackHandler { navController.popBackStack() }
                        SearchScreen(
                            viewModel = viewModel,
                            aiViewModel = aiViewModel,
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
                    composable(
                        route = GalleryRoute.Viewer.route,
                        arguments = listOf(navArgument("mediaId") { type = NavType.LongType })
                    ) { entry ->
                        val mediaId = entry.arguments?.getLong("mediaId") ?: 0L
                        PhotoViewerScreen(
                            initialMediaId = mediaId,
                            orderedMediaIds = activeViewerOrder,
                            viewModel = viewModel,
                            aiViewModel = aiViewModel,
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
                        arguments = listOf(navArgument("mediaId") { type = NavType.LongType })
                    ) { entry ->
                        val mediaId = entry.arguments?.getLong("mediaId") ?: 0L
                        VideoPlayerScreen(
                            mediaId = mediaId,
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
                            onBack = { navController.popBackStack() },
                            onOpenBackgroundRemoval = { id ->
                                navController.navigate(GalleryRoute.AiBackgroundRemoval.create(id))
                            }
                        )
                    }
                    composable(GalleryRoute.AiHub.route) {
                        AiHubScreen(
                            galleryViewModel = viewModel,
                            aiViewModel = aiViewModel,
                            onBack = { navController.popBackStack() },
                            onOpenPeople = { navController.navigate(GalleryRoute.AiPeople.route) },
                            onOpenCleaner = { navController.navigate(GalleryRoute.AiCleaner.route) }
                        )
                    }
                    composable(GalleryRoute.AiPeople.route) {
                        PeopleScreen(
                            galleryViewModel = viewModel,
                            aiViewModel = aiViewModel,
                            onBack = { navController.popBackStack() },
                            onOpenPerson = { id, title ->
                                navController.navigate(GalleryRoute.AiPersonDetail.create(id, title))
                            }
                        )
                    }
                    composable(
                        route = GalleryRoute.AiPersonDetail.route,
                        arguments = listOf(
                            navArgument("personId") { type = NavType.LongType },
                            navArgument("title") { type = NavType.StringType }
                        )
                    ) { entry ->
                        val personId = entry.arguments?.getLong("personId") ?: 0L
                        val title = entry.arguments?.getString("title") ?: "Person"
                        PersonDetailScreen(
                            personId = personId,
                            initialTitle = title,
                            galleryViewModel = viewModel,
                            aiViewModel = aiViewModel,
                            onBack = { navController.popBackStack() },
                            onOpenMedia = { item, order -> openMedia(item.id, item.isVideo, order) }
                        )
                    }
                    composable(GalleryRoute.AiCleaner.route) {
                        CleanerScreen(
                            galleryViewModel = viewModel,
                            aiViewModel = aiViewModel,
                            onBack = { navController.popBackStack() },
                            onOpenMedia = { item, order -> openMedia(item.id, item.isVideo, order) }
                        )
                    }
                    composable(
                        route = GalleryRoute.AiBackgroundRemoval.route,
                        arguments = listOf(navArgument("mediaId") { type = NavType.LongType })
                    ) { entry ->
                        val mediaId = entry.arguments?.getLong("mediaId") ?: 0L
                        BackgroundRemovalScreen(
                            mediaId = mediaId,
                            viewModel = viewModel,
                            aiViewModel = aiViewModel,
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
}
