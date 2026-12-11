package com.example.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.LibraryMusic
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.MusicRepository
import com.example.data.model.AudioQuality
import com.example.data.model.Track
import com.example.ui.components.AddToPlaylistDialog
import com.example.ui.components.DownloadProgressBanner
import com.example.ui.components.TrackActionSheet
import com.example.ui.player.EqualizerBottomSheet
import com.example.ui.player.FullPlayerScreen
import com.example.ui.player.LyricsBottomSheet
import com.example.ui.player.MiniPlayer
import com.example.ui.player.QueueBottomSheet
import com.example.ui.player.SleepTimerBottomSheet
import com.example.ui.screens.DiscoverScreen
import com.example.ui.screens.LibraryScreen
import com.example.ui.screens.SearchScreen
import com.example.ui.screens.SettingsScreen

private data class NavDestination(
    val tab: MainTab,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

private val NAV_ITEMS = listOf(
    NavDestination(MainTab.DISCOVER, R.string.nav_discover, Icons.Rounded.Explore, Icons.Outlined.Explore, "nav_discover"),
    NavDestination(MainTab.SEARCH, R.string.nav_search, Icons.Rounded.Search, Icons.Outlined.Search, "nav_search"),
    NavDestination(MainTab.LIBRARY, R.string.nav_library, Icons.Rounded.LibraryMusic, Icons.Outlined.LibraryMusic, "nav_library"),
    NavDestination(MainTab.SETTINGS, R.string.nav_settings, Icons.Rounded.Settings, Icons.Outlined.Settings, "nav_settings")
)

@Composable
fun RJStudioApp(viewModel: MainViewModel) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current

    val prefs by viewModel.preferences.collectAsStateWithLifecycle()
    val playback by viewModel.playback.collectAsStateWithLifecycle()
    val discover by viewModel.discover.collectAsStateWithLifecycle()
    val search by viewModel.search.collectAsStateWithLifecycle()
    val favorites by viewModel.favorites.collectAsStateWithLifecycle()
    val favoriteIds by viewModel.favoriteIds.collectAsStateWithLifecycle()
    val downloads by viewModel.downloadedTracks.collectAsStateWithLifecycle()
    val downloadedIds by viewModel.downloadedIds.collectAsStateWithLifecycle()
    val recentlyPlayed by viewModel.recentlyPlayed.collectAsStateWithLifecycle()
    val playlists by viewModel.playlists.collectAsStateWithLifecycle()
    val searchHistory by viewModel.searchHistory.collectAsStateWithLifecycle()
    val activeDownload by viewModel.activeDownload.collectAsStateWithLifecycle()
    val lyricsState by viewModel.lyrics.collectAsStateWithLifecycle()
    val cacheUsageBytes by viewModel.cacheUsageBytes.collectAsStateWithLifecycle()
    val sleepTimerRemainingMs by viewModel.sleepTimerRemainingMs.collectAsStateWithLifecycle()

    var currentTab by rememberSaveable { mutableStateOf(MainTab.DISCOVER) }
    var fullPlayerOpen by rememberSaveable { mutableStateOf(false) }
    var queueSheetOpen by remember { mutableStateOf(false) }
    var equalizerSheetOpen by remember { mutableStateOf(false) }
    var sleepTimerSheetOpen by remember { mutableStateOf(false) }
    var actionSheetTrack by remember { mutableStateOf<Track?>(null) }
    var addToPlaylistTrack by remember { mutableStateOf<Track?>(null) }

    val snackbarHostState = remember { SnackbarHostState() }

    // Request POST_NOTIFICATIONS cleanly in Compose on Android 13+
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
        onResult = { }
    )
    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    LaunchedEffect(Unit) {
        viewModel.messages.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    LaunchedEffect(currentTab) {
        if (currentTab == MainTab.SETTINGS) {
            viewModel.refreshCacheUsage()
        }
    }

    if (currentTab != MainTab.DISCOVER && !fullPlayerOpen) {
        BackHandler { currentTab = MainTab.DISCOVER }
    }

    val shareTrack: (Track) -> Unit = { track ->
        val rawUrl = track.preferredRawStreamUrl(prefs.quality)
        val shareUrl = MusicRepository.proxyUrl(rawUrl)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "${track.artist} - ${track.title}")
            putExtra(Intent.EXTRA_TEXT, "🎵 ${track.title} — ${track.artist}\n$shareUrl")
        }
        try {
            context.startActivity(Intent.createChooser(intent, "اشتراک‌گذاری قطعه"))
        } catch (_: Exception) {
            viewModel.showMessage("برنامه‌ای برای اشتراک‌گذاری یافت نشد")
        }
    }

    val copyTrackLink: (Track) -> Unit = { track ->
        val link = MusicRepository.proxyUrl(track.preferredRawStreamUrl(prefs.quality))
        clipboard.setText(AnnotatedString(link))
        viewModel.showMessage("لینک مستقیم در حافظه کپی شد")
    }

    val speedOptions = listOf(0.75f, 1.0f, 1.25f, 1.5f, 1.75f, 2.0f)

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        val isWideScreen = maxWidth >= 720.dp

        val mainContent: @Composable (PaddingValues) -> Unit = { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = innerPadding.calculateTopPadding()),
                contentAlignment = Alignment.TopCenter
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = 840.dp)
                ) {
                    val listBottomPadding = PaddingValues(
                        bottom = innerPadding.calculateBottomPadding() +
                            (if (playback.currentTrack != null) 84.dp else 0.dp) +
                            (if (activeDownload.isRunning) 76.dp else 0.dp)
                    )

                    when (currentTab) {
                        MainTab.DISCOVER -> DiscoverScreen(
                            state = discover,
                            playback = playback,
                            quality = prefs.quality,
                            favoriteIds = favoriteIds,
                            downloadedIds = downloadedIds,
                            onSelectCategory = viewModel::selectDiscoverCategory,
                            onToggleQuality = {
                                val next = if (prefs.quality == AudioQuality.Q320) AudioQuality.Q128 else AudioQuality.Q320
                                viewModel.setQuality(next)
                            },
                            onPlayTrack = viewModel::playTrack,
                            onFavoriteTrack = viewModel::toggleFavorite,
                            onTrackMore = { actionSheetTrack = it },
                            onLoadMoreSongs = { viewModel.loadFeaturedSongs(reset = false) },
                            onRetrySongs = { viewModel.loadFeaturedSongs(reset = true) },
                            onLoadMorePodcasts = { viewModel.loadNewPodcasts(reset = false) },
                            onRetryPodcasts = { viewModel.loadNewPodcasts(reset = true) },
                            onOpenShow = viewModel::openPodcastShow,
                            onCloseShow = viewModel::closePodcastShow,
                            bottomContentPadding = listBottomPadding
                        )

                        MainTab.SEARCH -> SearchScreen(
                            state = search,
                            history = searchHistory,
                            playback = playback,
                            favoriteIds = favoriteIds,
                            downloadedIds = downloadedIds,
                            onQueryChange = viewModel::updateSearchQuery,
                            onExecuteSearch = viewModel::executeSearch,
                            onOpenArtist = viewModel::openArtistDiscography,
                            onPlayTrack = viewModel::playTrack,
                            onFavoriteTrack = viewModel::toggleFavorite,
                            onTrackMore = { actionSheetTrack = it },
                            onToggleSelect = viewModel::toggleTrackSelection,
                            onSelectAll = viewModel::selectAllSearchResults,
                            onClearSelection = viewModel::clearSearchSelection,
                            onDownloadZip = viewModel::downloadTracksAsZip,
                            onDeleteHistoryItem = viewModel::deleteSearchHistoryItem,
                            onClearHistory = viewModel::clearSearchHistory,
                            bottomContentPadding = listBottomPadding
                        )

                        MainTab.LIBRARY -> LibraryScreen(
                            downloads = downloads,
                            favorites = favorites,
                            playlists = playlists,
                            recentlyPlayed = recentlyPlayed,
                            playback = playback,
                            favoriteIds = favoriteIds,
                            downloadedIds = downloadedIds,
                            libraryRepository = viewModel.libraryRepository,
                            onPlayTrack = viewModel::playTrack,
                            onFavoriteTrack = viewModel::toggleFavorite,
                            onTrackMore = { actionSheetTrack = it },
                            onCreatePlaylist = { name -> viewModel.createPlaylist(name) },
                            onDeletePlaylist = viewModel::deletePlaylist,
                            onRemoveFromPlaylist = viewModel::removeTrackFromPlaylist,
                            bottomContentPadding = listBottomPadding
                        )

                        MainTab.SETTINGS -> SettingsScreen(
                            prefs = prefs,
                            cacheUsageBytes = cacheUsageBytes,
                            onSelectQuality = viewModel::setQuality,
                            onSelectTheme = viewModel::setThemeMode,
                            onOpenEqualizer = { equalizerSheetOpen = true },
                            onClearCache = viewModel::clearAudioCache,
                            onClearSearchHistory = viewModel::clearSearchHistory,
                            bottomContentPadding = listBottomPadding
                        )
                    }

                    // Bottom overlays: Download progress + MiniPlayer
                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .padding(bottom = innerPadding.calculateBottomPadding())
                    ) {
                        DownloadProgressBanner(
                            state = activeDownload,
                            onCancel = viewModel.downloadEngine::cancelActiveDownload
                        )
                        AnimatedVisibility(
                            visible = playback.currentTrack != null && !fullPlayerOpen,
                            enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
                            exit = slideOutVertically(targetOffsetY = { it }) + fadeOut()
                        ) {
                            MiniPlayer(
                                playback = playback,
                                onExpand = { fullPlayerOpen = true },
                                onTogglePlay = viewModel::togglePlayPause,
                                onNext = viewModel::skipNext
                            )
                        }
                    }
                }
            }
        }

        if (isWideScreen) {
            Row(modifier = Modifier.fillMaxSize()) {
                NavigationRail(
                    containerColor = MaterialTheme.colorScheme.surface,
                    modifier = Modifier
                        .fillMaxHeight()
                        .statusBarsPadding()
                        .navigationBarsPadding()
                ) {
                    NAV_ITEMS.forEach { dest ->
                        val selected = currentTab == dest.tab
                        NavigationRailItem(
                            selected = selected,
                            onClick = { currentTab = dest.tab },
                            icon = {
                                Icon(
                                    imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                    contentDescription = stringResource(dest.labelRes)
                                )
                            },
                            label = { Text(stringResource(dest.labelRes)) },
                            colors = NavigationRailItemDefaults.colors(
                                selectedIconColor = MaterialTheme.colorScheme.primary,
                                selectedTextColor = MaterialTheme.colorScheme.primary,
                                indicatorColor = MaterialTheme.colorScheme.primaryContainer
                            ),
                            modifier = Modifier.testTag(dest.testTag)
                        )
                    }
                }
                Scaffold(
                    modifier = Modifier.weight(1f),
                    containerColor = MaterialTheme.colorScheme.background,
                    contentWindowInsets = WindowInsets.safeDrawing,
                    snackbarHost = {
                        SnackbarHost(snackbarHostState) { data ->
                            Snackbar(
                                snackbarData = data,
                                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                contentColor = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    },
                    content = mainContent
                )
            }
        } else {
            Scaffold(
                modifier = Modifier.fillMaxSize(),
                containerColor = MaterialTheme.colorScheme.background,
                contentWindowInsets = WindowInsets.safeDrawing,
                snackbarHost = {
                    SnackbarHost(snackbarHostState) { data ->
                        Snackbar(
                            snackbarData = data,
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            contentColor = MaterialTheme.colorScheme.onSurface
                        )
                    }
                },
                bottomBar = {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surface,
                        tonalElevation = 4.dp
                    ) {
                        NAV_ITEMS.forEach { dest ->
                            val selected = currentTab == dest.tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = { currentTab = dest.tab },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = stringResource(dest.labelRes)
                                    )
                                },
                                label = { Text(stringResource(dest.labelRes)) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = MaterialTheme.colorScheme.primary,
                                    selectedTextColor = MaterialTheme.colorScheme.primary,
                                    indicatorColor = MaterialTheme.colorScheme.primaryContainer
                                ),
                                modifier = Modifier.testTag(dest.testTag)
                            )
                        }
                    }
                },
                content = mainContent
            )
        }

        // Full Cinematic Player Overlay
        AnimatedVisibility(
            visible = fullPlayerOpen && playback.currentTrack != null,
            enter = slideInVertically(
                initialOffsetY = { it },
                animationSpec = spring(stiffness = Spring.StiffnessMediumLow)
            ) + fadeIn(),
            exit = slideOutVertically(
                targetOffsetY = { it },
                animationSpec = spring(stiffness = Spring.StiffnessMedium)
            ) + fadeOut()
        ) {
            val activeTrack = playback.currentTrack
            if (activeTrack != null) {
                FullPlayerScreen(
                    playback = playback,
                    quality = prefs.quality,
                    isFavorite = activeTrack.id in favoriteIds,
                    isDownloaded = activeTrack.id in downloadedIds,
                    sleepTimerRemainingMs = sleepTimerRemainingMs,
                    onClose = { fullPlayerOpen = false },
                    onTogglePlay = viewModel::togglePlayPause,
                    onNext = viewModel::skipNext,
                    onPrevious = viewModel::skipPrevious,
                    onSeekTo = viewModel::seekTo,
                    onSeekRelative = viewModel::seekRelative,
                    onToggleShuffle = viewModel::toggleShuffle,
                    onCycleRepeat = viewModel::cycleRepeatMode,
                    onCycleSpeed = {
                        val curIdx = speedOptions.indexOfFirst { kotlin.math.abs(it - playback.playbackSpeed) < 0.05f }
                        val nextSpeed = speedOptions[(curIdx + 1) % speedOptions.size]
                        viewModel.setPlaybackSpeed(nextSpeed)
                    },
                    onToggleFavorite = viewModel::toggleFavorite,
                    onDownload = { t ->
                        if (t.id in downloadedIds) {
                            viewModel.showMessage("این قطعه هم‌اکنون در کتابخانه آفلاین ذخیره شده است")
                        } else {
                            viewModel.downloadTrack(t)
                        }
                    },
                    onOpenLyrics = viewModel::openLyrics,
                    onOpenQueue = { queueSheetOpen = true },
                    onOpenEqualizer = { equalizerSheetOpen = true },
                    onOpenSleepTimer = { sleepTimerSheetOpen = true },
                    onShare = shareTrack
                )
            }
        }
    }

    // Bottom Sheets & Dialogs
    actionSheetTrack?.let { track ->
        TrackActionSheet(
            track = track,
            isFavorite = track.id in favoriteIds,
            isDownloaded = track.id in downloadedIds,
            onDismiss = { actionSheetTrack = null },
            onToggleFavorite = { viewModel.toggleFavorite(track) },
            onDownload = { viewModel.downloadTrack(track) },
            onDeleteDownload = { viewModel.removeDownload(track) },
            onAddToPlaylist = { addToPlaylistTrack = track },
            onOpenLyrics = { viewModel.openLyrics(track) },
            onShare = { shareTrack(track) },
            onCopyLink = { copyTrackLink(track) }
        )
    }

    addToPlaylistTrack?.let { track ->
        AddToPlaylistDialog(
            track = track,
            playlists = playlists,
            onDismiss = { addToPlaylistTrack = null },
            onSelectPlaylist = { playlistId -> viewModel.addTrackToPlaylist(playlistId, track) },
            onCreateAndAdd = { name -> viewModel.createPlaylist(name, initialTrack = track) }
        )
    }

    if (lyricsState.track != null) {
        LyricsBottomSheet(
            state = lyricsState,
            onDismiss = viewModel::closeLyrics
        )
    }

    if (queueSheetOpen && playback.queue.isNotEmpty()) {
        QueueBottomSheet(
            queue = playback.queue,
            currentIndex = playback.currentIndex,
            isPlaying = playback.isPlaying,
            onDismiss = { queueSheetOpen = false },
            onJumpTo = viewModel::jumpToQueueIndex,
            onMove = viewModel::moveQueueItem,
            onRemove = viewModel::removeFromQueue
        )
    }

    if (equalizerSheetOpen) {
        EqualizerBottomSheet(
            activePreset = prefs.eqPreset,
            bassBoostStrength = prefs.bassBoostStrength,
            onSelectPreset = viewModel::setEqPreset,
            onBassBoostChange = viewModel::setBassBoost,
            onDismiss = { equalizerSheetOpen = false }
        )
    }

    if (sleepTimerSheetOpen) {
        SleepTimerBottomSheet(
            remainingMs = sleepTimerRemainingMs,
            onSelectMinutes = viewModel::setSleepTimer,
            onDismiss = { sleepTimerSheetOpen = false }
        )
    }
}
