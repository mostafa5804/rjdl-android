package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FilterList
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.QueueMusic
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.LibraryRepository
import com.example.data.model.PlaylistSummary
import com.example.data.model.Track
import com.example.ui.LibraryCategory
import com.example.ui.PlaybackUiState
import com.example.ui.components.StudioEmptyState
import com.example.ui.components.TrackArtwork
import com.example.ui.components.TrackListItem
import com.example.ui.util.toFaDigits

@Composable
fun LibraryScreen(
    downloads: List<Track>,
    favorites: List<Track>,
    playlists: List<PlaylistSummary>,
    recentlyPlayed: List<Track>,
    playback: PlaybackUiState,
    favoriteIds: Set<String>,
    downloadedIds: Set<String>,
    libraryRepository: LibraryRepository,
    onPlayTrack: (Track, List<Track>) -> Unit,
    onFavoriteTrack: (Track) -> Unit,
    onTrackMore: (Track) -> Unit,
    onCreatePlaylist: (String) -> Unit,
    onDeletePlaylist: (Long) -> Unit,
    onRemoveFromPlaylist: (Long, String) -> Unit,
    bottomContentPadding: PaddingValues
) {
    var selectedCategory by rememberSaveable { mutableStateOf(LibraryCategory.DOWNLOADS) }
    var filterQuery by rememberSaveable { mutableStateOf("") }
    var openPlaylistId by rememberSaveable { mutableStateOf<Long?>(null) }
    var showCreatePlaylistDialog by remember { mutableStateOf(false) }

    if (openPlaylistId != null) {
        BackHandler { openPlaylistId = null }
        val playlistPair by libraryRepository
            .observePlaylistTracks(openPlaylistId!!)
            .collectAsStateWithLifecycle(initialValue = null)

        PlaylistDetailView(
            playlistId = openPlaylistId!!,
            playlistName = playlistPair?.first ?: "پلی‌لیست",
            tracks = playlistPair?.second ?: emptyList(),
            playback = playback,
            favoriteIds = favoriteIds,
            downloadedIds = downloadedIds,
            onBack = { openPlaylistId = null },
            onPlayTrack = onPlayTrack,
            onFavoriteTrack = onFavoriteTrack,
            onTrackMore = onTrackMore,
            onRemoveTrack = { trackId -> onRemoveFromPlaylist(openPlaylistId!!, trackId) },
            bottomContentPadding = bottomContentPadding
        )
        return
    }

    val filteredList: List<Track> = remember(selectedCategory, filterQuery, downloads, favorites, recentlyPlayed) {
        val base = when (selectedCategory) {
            LibraryCategory.DOWNLOADS -> downloads
            LibraryCategory.FAVORITES -> favorites
            LibraryCategory.RECENT -> recentlyPlayed
            LibraryCategory.PLAYLISTS -> emptyList()
        }
        val q = filterQuery.trim().lowercase()
        if (q.isBlank()) base
        else base.filter { it.title.lowercase().contains(q) || it.artist.lowercase().contains(q) }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = 12.dp,
            bottom = bottomContentPadding.calculateBottomPadding() + 16.dp
        ),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item(key = "lib_header") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = stringResource(R.string.library_title),
                        style = MaterialTheme.typography.headlineSmall
                    )
                    Text(
                        text = "آرشیو آفلاین، نشان‌شده‌ها و پلی‌لیست‌های شخصی",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (selectedCategory == LibraryCategory.PLAYLISTS) {
                    Button(
                        onClick = { showCreatePlaylistDialog = true },
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        modifier = Modifier.testTag("create_playlist_header_button")
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(stringResource(R.string.create_playlist))
                    }
                }
            }
        }

        item(key = "lib_stats") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                StatCard(
                    value = downloads.size.toFaDigits(),
                    label = "فایل آفلاین",
                    accent = MaterialTheme.colorScheme.tertiary,
                    modifier = Modifier.weight(1f)
                )
                StatCard(
                    value = favorites.size.toFaDigits(),
                    label = "نشان‌شده",
                    accent = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f)
                )
                StatCard(
                    value = playlists.size.toFaDigits(),
                    label = "پلی‌لیست",
                    accent = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        item(key = "lib_tabs") {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    LibraryTabPill("دانلودها", selectedCategory == LibraryCategory.DOWNLOADS, { selectedCategory = LibraryCategory.DOWNLOADS }, "lib_tab_downloads", Modifier.weight(1f))
                    LibraryTabPill("نشان‌شده", selectedCategory == LibraryCategory.FAVORITES, { selectedCategory = LibraryCategory.FAVORITES }, "lib_tab_favorites", Modifier.weight(1f))
                    LibraryTabPill("پلی‌لیست", selectedCategory == LibraryCategory.PLAYLISTS, { selectedCategory = LibraryCategory.PLAYLISTS }, "lib_tab_playlists", Modifier.weight(1f))
                    LibraryTabPill("اخیر", selectedCategory == LibraryCategory.RECENT, { selectedCategory = LibraryCategory.RECENT }, "lib_tab_recent", Modifier.weight(1f))
                }
            }
        }

        if (selectedCategory != LibraryCategory.PLAYLISTS) {
            item(key = "lib_filter") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = filterQuery,
                        onValueChange = { filterQuery = it },
                        placeholder = { Text(stringResource(R.string.library_filter_hint)) },
                        leadingIcon = { Icon(Icons.Rounded.FilterList, contentDescription = null) },
                        trailingIcon = {
                            if (filterQuery.isNotEmpty()) {
                                IconButton(onClick = { filterQuery = "" }) {
                                    Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.cd_close))
                                }
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = MaterialTheme.colorScheme.surface,
                            unfocusedContainerColor = MaterialTheme.colorScheme.surface
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("library_filter_input")
                    )
                    if (filteredList.isNotEmpty()) {
                        Button(
                            onClick = { onPlayTrack(filteredList.first(), filteredList) },
                            shape = RoundedCornerShape(14.dp),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 14.dp),
                            modifier = Modifier.testTag("library_play_all_button")
                        ) {
                            Icon(Icons.Rounded.PlayArrow, contentDescription = stringResource(R.string.action_play_all))
                        }
                    }
                }
            }

            if (filteredList.isEmpty()) {
                item(key = "lib_empty") {
                    val (icon, title, desc) = when (selectedCategory) {
                        LibraryCategory.DOWNLOADS -> Triple(
                            Icons.Rounded.DownloadDone,
                            "هنوز فایلی دانلود نشده است",
                            "قطعاتی که دانلود می‌کنید در حافظه ذخیره شده و کاملاً بدون اینترنت قابل پخش هستند."
                        )
                        LibraryCategory.FAVORITES -> Triple(
                            Icons.Rounded.Favorite,
                            "لیست نشان‌شده‌ها خالی است",
                            "با لمس قلب روی هر آهنگ یا پادکست، آن را به اینجا اضافه کنید."
                        )
                        else -> Triple(
                            Icons.Rounded.History,
                            "هنوز قطعه‌ای پخش نشده است",
                            "آهنگ‌ها و پادکست‌هایی که گوش می‌دهید در این بخش ثبت می‌شوند."
                        )
                    }
                    StudioEmptyState(icon = icon, title = title, description = desc)
                }
            } else {
                items(filteredList, key = { "lib_${selectedCategory.name}_${it.id}" }) { track ->
                    TrackListItem(
                        track = track,
                        isCurrent = playback.currentTrack?.id == track.id,
                        isPlaying = playback.isPlaying,
                        isFavorite = track.id in favoriteIds,
                        isDownloaded = track.id in downloadedIds,
                        onClick = { onPlayTrack(track, filteredList) },
                        onFavoriteClick = { onFavoriteTrack(track) },
                        onMoreClick = { onTrackMore(track) }
                    )
                }
            }
        } else {
            if (playlists.isEmpty()) {
                item(key = "playlists_empty") {
                    StudioEmptyState(
                        icon = Icons.Rounded.QueueMusic,
                        title = "هنوز پلی‌لیستی نساخته‌اید",
                        description = "پلی‌لیست‌های دلخواه خود را بسازید و آهنگ‌های محبوبتان را دسته‌بندی کنید.",
                        actionLabel = stringResource(R.string.create_playlist),
                        onAction = { showCreatePlaylistDialog = true }
                    )
                }
            } else {
                items(playlists, key = { "pl_${it.id}" }) { pl ->
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .clickable { openPlaylistId = pl.id }
                            .testTag("playlist_card_${pl.id}"),
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            TrackArtwork(
                                coverUrl = if (pl.coverUrl.isNotBlank()) com.example.data.MusicRepository.proxyUrl(pl.coverUrl) else "",
                                contentDescription = pl.name,
                                cornerRadius = 12.dp,
                                modifier = Modifier.size(54.dp)
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(pl.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    text = "${pl.trackCount.toFaDigits()} قطعه",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            IconButton(
                                onClick = { onDeletePlaylist(pl.id) },
                                modifier = Modifier.testTag("delete_playlist_${pl.id}")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.DeleteOutline,
                                    contentDescription = "حذف پلی‌لیست",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCreatePlaylistDialog) {
        var name by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showCreatePlaylistDialog = false },
            title = { Text(stringResource(R.string.create_playlist)) },
            text = {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    placeholder = { Text(stringResource(R.string.playlist_name_hint)) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("create_playlist_dialog_input")
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (name.isNotBlank()) {
                            onCreatePlaylist(name.trim())
                            showCreatePlaylistDialog = false
                        }
                    },
                    enabled = name.isNotBlank()
                ) {
                    Text("ساخت")
                }
            },
            dismissButton = {
                TextButton(onClick = { showCreatePlaylistDialog = false }) { Text("لغو") }
            }
        )
    }
}

@Composable
private fun PlaylistDetailView(
    playlistId: Long,
    playlistName: String,
    tracks: List<Track>,
    playback: PlaybackUiState,
    favoriteIds: Set<String>,
    downloadedIds: Set<String>,
    onBack: () -> Unit,
    onPlayTrack: (Track, List<Track>) -> Unit,
    onFavoriteTrack: (Track) -> Unit,
    onTrackMore: (Track) -> Unit,
    onRemoveTrack: (String) -> Unit,
    bottomContentPadding: PaddingValues
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = 12.dp,
            bottom = bottomContentPadding.calculateBottomPadding() + 16.dp
        ),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item(key = "pl_detail_header") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack, modifier = Modifier.testTag("playlist_back_button")) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.cd_back))
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(playlistName, style = MaterialTheme.typography.titleLarge)
                    Text(
                        text = "${tracks.size.toFaDigits()} قطعه",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (tracks.isNotEmpty()) {
                    Button(
                        onClick = { onPlayTrack(tracks.first(), tracks) },
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(stringResource(R.string.action_play_all))
                    }
                }
            }
        }

        if (tracks.isEmpty()) {
            item(key = "pl_empty") {
                StudioEmptyState(
                    icon = Icons.Rounded.QueueMusic,
                    title = "این پلی‌لیست خالی است",
                    description = "از منوی سه‌نقطه هر آهنگ گزینه «افزودن به پلی‌لیست» را انتخاب کنید."
                )
            }
        } else {
            items(tracks, key = { "pl_${playlistId}_${it.id}" }) { track ->
                TrackListItem(
                    track = track,
                    isCurrent = playback.currentTrack?.id == track.id,
                    isPlaying = playback.isPlaying,
                    isFavorite = track.id in favoriteIds,
                    isDownloaded = track.id in downloadedIds,
                    onClick = { onPlayTrack(track, tracks) },
                    onFavoriteClick = { onFavoriteTrack(track) },
                    onMoreClick = { onTrackMore(track) }
                )
            }
        }
    }
}

@Composable
private fun StatCard(
    value: String,
    label: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
    ) {
        Column(
            modifier = Modifier.padding(vertical = 12.dp, horizontal = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(text = value, style = MaterialTheme.typography.headlineSmall, color = accent)
            Text(text = label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun LibraryTabPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .height(42.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .testTag(testTag),
        shape = RoundedCornerShape(12.dp),
        color = if (selected) MaterialTheme.colorScheme.primary else Color.Transparent
    ) {
        Row(
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                ),
                color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
        }
    }
}
