package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Podcasts
import androidx.compose.material.icons.rounded.Radio
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.AudioQuality
import com.example.data.model.PodcastShow
import com.example.data.model.Track
import com.example.ui.DiscoverCategory
import com.example.ui.DiscoverUiState
import com.example.ui.PlaybackUiState
import com.example.ui.components.StudioEmptyState
import com.example.ui.components.TrackListItem
import com.example.ui.components.TrackSkeletonList
import com.example.ui.theme.SpaceGroteskFontFamily
import com.example.ui.util.toFaDigits

@Composable
fun DiscoverScreen(
    state: DiscoverUiState,
    playback: PlaybackUiState,
    quality: AudioQuality,
    favoriteIds: Set<String>,
    downloadedIds: Set<String>,
    onSelectCategory: (DiscoverCategory) -> Unit,
    onToggleQuality: () -> Unit,
    onPlayTrack: (Track, List<Track>) -> Unit,
    onFavoriteTrack: (Track) -> Unit,
    onTrackMore: (Track) -> Unit,
    onLoadMoreSongs: () -> Unit,
    onRetrySongs: () -> Unit,
    onLoadMorePodcasts: () -> Unit,
    onRetryPodcasts: () -> Unit,
    onOpenShow: (PodcastShow) -> Unit,
    onCloseShow: () -> Unit,
    bottomContentPadding: PaddingValues
) {
    if (state.activeShow != null) {
        BackHandler(onBack = onCloseShow)
        PodcastShowDetailView(
            show = state.activeShow,
            episodes = state.showEpisodes,
            isLoading = state.showEpisodesLoading,
            playback = playback,
            favoriteIds = favoriteIds,
            downloadedIds = downloadedIds,
            onBack = onCloseShow,
            onPlayTrack = { track -> onPlayTrack(track, state.showEpisodes) },
            onFavoriteTrack = onFavoriteTrack,
            onTrackMore = onTrackMore,
            bottomContentPadding = bottomContentPadding
        )
        return
    }

    val activeTracks = when (state.category) {
        DiscoverCategory.SONGS -> state.songs
        DiscoverCategory.PODCASTS -> state.podcasts
        DiscoverCategory.SHOWS -> emptyList()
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
        item(key = "hero_banner") {
            DiscoverHeroBanner(
                quality = quality,
                canPlayAll = activeTracks.isNotEmpty(),
                onToggleQuality = onToggleQuality,
                onPlayAll = {
                    activeTracks.firstOrNull()?.let { onPlayTrack(it, activeTracks) }
                }
            )
        }

        item(key = "category_pills") {
            DiscoverSegmentedBar(
                selected = state.category,
                onSelect = onSelectCategory
            )
        }

        when (state.category) {
            DiscoverCategory.SONGS -> {
                if (state.songsLoading && state.songs.isEmpty()) {
                    item(key = "songs_skeleton") { TrackSkeletonList(6) }
                } else if (state.songsError != null && state.songs.isEmpty()) {
                    item(key = "songs_error") {
                        StudioEmptyState(
                            icon = Icons.Rounded.WifiOff,
                            title = "خطا در دریافت داغ‌ترین‌ها",
                            description = state.songsError,
                            actionLabel = stringResource(R.string.action_retry),
                            onAction = onRetrySongs
                        )
                    }
                } else {
                    item(key = "songs_header") {
                        SectionCounterRow(
                            title = "برترین تک‌آهنگ‌های هفته",
                            count = state.songs.size
                        )
                    }
                    items(state.songs, key = { "song_${it.id}" }) { track ->
                        TrackListItem(
                            track = track,
                            isCurrent = playback.currentTrack?.id == track.id,
                            isPlaying = playback.isPlaying,
                            isFavorite = track.id in favoriteIds,
                            isDownloaded = track.id in downloadedIds,
                            onClick = { onPlayTrack(track, state.songs) },
                            onFavoriteClick = { onFavoriteTrack(track) },
                            onMoreClick = { onTrackMore(track) }
                        )
                    }
                    if (!state.songsEndReached && state.songs.isNotEmpty()) {
                        item(key = "songs_load_more") {
                            LoadMoreButton(
                                isLoading = state.songsLoading,
                                onClick = onLoadMoreSongs,
                                testTag = "load_more_songs_button"
                            )
                        }
                    }
                }
            }

            DiscoverCategory.PODCASTS -> {
                if (state.podcastsLoading && state.podcasts.isEmpty()) {
                    item(key = "podcasts_skeleton") { TrackSkeletonList(6) }
                } else if (state.podcastsError != null && state.podcasts.isEmpty()) {
                    item(key = "podcasts_error") {
                        StudioEmptyState(
                            icon = Icons.Rounded.WifiOff,
                            title = "خطا در دریافت پادکست‌ها",
                            description = state.podcastsError,
                            actionLabel = stringResource(R.string.action_retry),
                            onAction = onRetryPodcasts
                        )
                    }
                } else {
                    item(key = "podcasts_header") {
                        SectionCounterRow(
                            title = "تازه‌ترین قسمت‌های پادکست",
                            count = state.podcasts.size
                        )
                    }
                    items(state.podcasts, key = { "pod_${it.id}" }) { track ->
                        TrackListItem(
                            track = track,
                            isCurrent = playback.currentTrack?.id == track.id,
                            isPlaying = playback.isPlaying,
                            isFavorite = track.id in favoriteIds,
                            isDownloaded = track.id in downloadedIds,
                            onClick = { onPlayTrack(track, state.podcasts) },
                            onFavoriteClick = { onFavoriteTrack(track) },
                            onMoreClick = { onTrackMore(track) }
                        )
                    }
                    if (!state.podcastsEndReached && state.podcasts.isNotEmpty()) {
                        item(key = "podcasts_load_more") {
                            LoadMoreButton(
                                isLoading = state.podcastsLoading,
                                onClick = onLoadMorePodcasts,
                                testTag = "load_more_podcasts_button"
                            )
                        }
                    }
                }
            }

            DiscoverCategory.SHOWS -> {
                item(key = "shows_header") {
                    SectionCounterRow(
                        title = "آرشیو شوهای اختصاصی رادیوجوان",
                        count = state.shows.size
                    )
                }
                items(state.shows.chunked(2), key = { pair -> pair.joinToString("_") { it.id } }) { pair ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        pair.forEach { show ->
                            PodcastShowCard(
                                show = show,
                                onClick = { onOpenShow(show) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                        if (pair.size == 1) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DiscoverHeroBanner(
    quality: AudioQuality,
    canPlayAll: Boolean,
    onToggleQuality: () -> Unit,
    onPlayAll: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(178.dp)
            .clip(RoundedCornerShape(24.dp))
    ) {
        Image(
            painter = painterResource(id = R.drawable.img_studio_hero),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.horizontalGradient(
                        listOf(
                            Color(0xE60E0E11),
                            Color(0x990E0E11),
                            Color(0x550E0E11)
                        )
                    )
                )
        )
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(18.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(99.dp),
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.22f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.55f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.GraphicEq,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = stringResource(R.string.discover_eyebrow),
                            style = MaterialTheme.typography.labelMedium,
                            color = Color(0xFFF5F2EB)
                        )
                    }
                }

                Surface(
                    modifier = Modifier
                        .clip(RoundedCornerShape(99.dp))
                        .clickable(onClick = onToggleQuality)
                        .testTag("hero_quality_toggle"),
                    shape = RoundedCornerShape(99.dp),
                    color = Color(0xCC18181E),
                    border = BorderStroke(1.dp, Color(0x55F2C97D))
                ) {
                    Text(
                        text = "${quality.kbps} KBPS",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = SpaceGroteskFontFamily),
                        color = Color(0xFFF2C97D),
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.discover_title),
                        style = MaterialTheme.typography.headlineMedium,
                        color = Color(0xFFF5F2EB)
                    )
                    Text(
                        text = stringResource(R.string.discover_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFFC8C2B8),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (canPlayAll) {
                    Spacer(modifier = Modifier.width(10.dp))
                    Button(
                        onClick = onPlayAll,
                        shape = RoundedCornerShape(14.dp),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                        modifier = Modifier.testTag("discover_play_all_button")
                    ) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(stringResource(R.string.action_play_all), style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }
    }
}

@Composable
private fun DiscoverSegmentedBar(
    selected: DiscoverCategory,
    onSelect: (DiscoverCategory) -> Unit
) {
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
            CategoryPill(
                label = stringResource(R.string.tab_featured_songs),
                icon = Icons.Rounded.LocalFireDepartment,
                selected = selected == DiscoverCategory.SONGS,
                onClick = { onSelect(DiscoverCategory.SONGS) },
                testTag = "discover_tab_songs",
                modifier = Modifier.weight(1f)
            )
            CategoryPill(
                label = stringResource(R.string.tab_new_podcasts),
                icon = Icons.Rounded.Podcasts,
                selected = selected == DiscoverCategory.PODCASTS,
                onClick = { onSelect(DiscoverCategory.PODCASTS) },
                testTag = "discover_tab_podcasts",
                modifier = Modifier.weight(1f)
            )
            CategoryPill(
                label = stringResource(R.string.tab_podcast_shows),
                icon = Icons.Rounded.Radio,
                selected = selected == DiscoverCategory.SHOWS,
                onClick = { onSelect(DiscoverCategory.SHOWS) },
                testTag = "discover_tab_shows",
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun CategoryPill(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .height(44.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .testTag(testTag),
        shape = RoundedCornerShape(12.dp),
        color = if (selected) MaterialTheme.colorScheme.primary else Color.Transparent
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 6.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                ),
                color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun PodcastShowCard(
    show: PodcastShow,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .height(116.dp)
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .testTag("podcast_show_${show.id}"),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.3f))
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.linearGradient(
                        listOf(
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                            MaterialTheme.colorScheme.surface,
                            MaterialTheme.colorScheme.secondary.copy(alpha = 0.10f)
                        )
                    )
                )
                .padding(14.dp)
        ) {
            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.2f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Radio,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Column {
                    Text(
                        text = show.persianTitle,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = show.host,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun PodcastShowDetailView(
    show: PodcastShow,
    episodes: List<Track>,
    isLoading: Boolean,
    playback: PlaybackUiState,
    favoriteIds: Set<String>,
    downloadedIds: Set<String>,
    onBack: () -> Unit,
    onPlayTrack: (Track) -> Unit,
    onFavoriteTrack: (Track) -> Unit,
    onTrackMore: (Track) -> Unit,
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
        item(key = "show_top_bar") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.testTag("show_back_button")
                ) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.cd_back))
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(show.persianTitle, style = MaterialTheme.typography.titleLarge)
                    Text(show.host, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (episodes.isNotEmpty()) {
                    Button(
                        onClick = { onPlayTrack(episodes.first()) },
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(stringResource(R.string.action_play_all))
                    }
                }
            }
        }

        if (isLoading) {
            item(key = "show_loading") { TrackSkeletonList(6) }
        } else if (episodes.isEmpty()) {
            item(key = "show_empty") {
                StudioEmptyState(
                    icon = Icons.Rounded.Podcasts,
                    title = "قسمتی یافت نشد",
                    description = "در حال حاضر قسمتی برای این شو دریافت نشد."
                )
            }
        } else {
            items(episodes, key = { "ep_${it.id}" }) { ep ->
                TrackListItem(
                    track = ep,
                    isCurrent = playback.currentTrack?.id == ep.id,
                    isPlaying = playback.isPlaying,
                    isFavorite = ep.id in favoriteIds,
                    isDownloaded = ep.id in downloadedIds,
                    onClick = { onPlayTrack(ep) },
                    onFavoriteClick = { onFavoriteTrack(ep) },
                    onMoreClick = { onTrackMore(ep) }
                )
            }
        }
    }
}

@Composable
private fun SectionCounterRow(title: String, count: Int) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text = title, style = MaterialTheme.typography.titleMedium)
        Text(
            text = "${count.toFaDigits()} مورد",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun LoadMoreButton(
    isLoading: Boolean,
    onClick: () -> Unit,
    testTag: String
) {
    OutlinedButton(
        onClick = onClick,
        enabled = !isLoading,
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
            .testTag(testTag)
    ) {
        if (isLoading) {
            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
        } else {
            Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text(stringResource(R.string.action_load_more))
        }
    }
}
