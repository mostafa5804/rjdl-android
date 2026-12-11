package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.FolderZip
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.ArtistProfile
import com.example.data.model.Track
import com.example.ui.PlaybackUiState
import com.example.ui.SearchUiState
import com.example.ui.components.StudioEmptyState
import com.example.ui.components.TrackArtwork
import com.example.ui.components.TrackListItem
import com.example.ui.components.TrackSkeletonList
import com.example.ui.util.toFaDigits

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SearchScreen(
    state: SearchUiState,
    history: List<String>,
    playback: PlaybackUiState,
    favoriteIds: Set<String>,
    downloadedIds: Set<String>,
    onQueryChange: (String) -> Unit,
    onExecuteSearch: (String) -> Unit,
    onOpenArtist: (ArtistProfile) -> Unit,
    onPlayTrack: (Track, List<Track>) -> Unit,
    onFavoriteTrack: (Track) -> Unit,
    onTrackMore: (Track) -> Unit,
    onToggleSelect: (String) -> Unit,
    onSelectAll: () -> Unit,
    onClearSelection: () -> Unit,
    onDownloadZip: (List<Track>) -> Unit,
    onDeleteHistoryItem: (String) -> Unit,
    onClearHistory: () -> Unit,
    bottomContentPadding: PaddingValues
) {
    val clipboard = LocalClipboardManager.current
    val keyboard = LocalSoftwareKeyboardController.current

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
        item(key = "search_bar") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "جستجو و دریافت مستقیم",
                    style = MaterialTheme.typography.headlineSmall
                )
                OutlinedTextField(
                    value = state.query,
                    onValueChange = onQueryChange,
                    placeholder = {
                        Text(
                            text = stringResource(R.string.search_placeholder),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    leadingIcon = {
                        Icon(Icons.Rounded.Search, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    },
                    trailingIcon = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (state.query.isNotEmpty()) {
                                IconButton(
                                    onClick = { onQueryChange("") },
                                    modifier = Modifier.testTag("search_clear_input_button")
                                ) {
                                    Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.cd_close))
                                }
                            }
                            IconButton(
                                onClick = {
                                    val pasted = clipboard.getText()?.text?.trim().orEmpty()
                                    if (pasted.isNotBlank()) {
                                        keyboard?.hide()
                                        onExecuteSearch(pasted)
                                    }
                                },
                                modifier = Modifier.testTag("search_paste_link_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.ContentPaste,
                                    contentDescription = stringResource(R.string.search_paste_link),
                                    tint = MaterialTheme.colorScheme.secondary
                                )
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(
                        onSearch = {
                            keyboard?.hide()
                            onExecuteSearch(state.query)
                        }
                    ),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surface,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                        focusedBorderColor = MaterialTheme.colorScheme.primary,
                        unfocusedBorderColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("search_query_input")
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = {
                            keyboard?.hide()
                            onExecuteSearch(state.query)
                        },
                        enabled = state.query.isNotBlank(),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(46.dp)
                            .testTag("search_submit_button")
                    ) {
                        Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("جستجو / دریافت لینک")
                    }
                    OutlinedButton(
                        onClick = {
                            val pasted = clipboard.getText()?.text?.trim().orEmpty()
                            if (pasted.isNotBlank()) {
                                keyboard?.hide()
                                onExecuteSearch(pasted)
                            }
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.height(46.dp)
                    ) {
                        Icon(Icons.Rounded.ContentPaste, contentDescription = null, modifier = Modifier.size(17.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(stringResource(R.string.search_paste_link))
                    }
                }
            }
        }

        if (history.isNotEmpty() && state.results.isEmpty() && !state.isLoading) {
            item(key = "search_history") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.History,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = stringResource(R.string.search_recent),
                                style = MaterialTheme.typography.titleSmall
                            )
                        }
                        TextButton(onClick = onClearHistory) {
                            Text(stringResource(R.string.search_clear_all))
                        }
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        history.forEach { q ->
                            InputChip(
                                selected = false,
                                onClick = {
                                    keyboard?.hide()
                                    onExecuteSearch(q)
                                },
                                label = { Text(q, style = MaterialTheme.typography.bodyMedium) },
                                trailingIcon = {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = stringResource(R.string.cd_close),
                                        modifier = Modifier
                                            .size(16.dp)
                                            .clickable { onDeleteHistoryItem(q) }
                                    )
                                }
                            )
                        }
                    }
                }
            }
        }

        if (state.isLoading) {
            item(key = "search_skeleton") { TrackSkeletonList(5) }
        } else {
            state.featuredArtist?.let { artist ->
                item(key = "featured_artist") {
                    FeaturedArtistCard(artist = artist, onClick = { onOpenArtist(artist) })
                }
            }

            if (state.results.isNotEmpty()) {
                item(key = "batch_toolbar") {
                    BatchSelectionBar(
                        totalCount = state.results.size,
                        selectedCount = state.selectedIds.size,
                        selectionMode = state.selectionMode,
                        fromOfflineCache = state.fromOfflineCache,
                        onToggleSelectionMode = {
                            if (state.selectionMode) onClearSelection() else onSelectAll()
                        },
                        onSelectAll = onSelectAll,
                        onClearSelection = onClearSelection,
                        onDownloadZip = {
                            val chosen = state.results.filter { it.id in state.selectedIds }
                            onDownloadZip(if (chosen.isNotEmpty()) chosen else state.results)
                        }
                    )
                }

                items(state.results, key = { "sr_${it.id}" }) { track ->
                    TrackListItem(
                        track = track,
                        isCurrent = playback.currentTrack?.id == track.id,
                        isPlaying = playback.isPlaying,
                        isFavorite = track.id in favoriteIds,
                        isDownloaded = track.id in downloadedIds,
                        selectable = state.selectionMode,
                        isSelected = track.id in state.selectedIds,
                        onSelectToggle = { onToggleSelect(track.id) },
                        onClick = { onPlayTrack(track, state.results) },
                        onFavoriteClick = { onFavoriteTrack(track) },
                        onMoreClick = { onTrackMore(track) }
                    )
                }
            } else if (state.executedQuery.isNotBlank()) {
                item(key = "no_results") {
                    StudioEmptyState(
                        icon = Icons.Rounded.Search,
                        title = stringResource(R.string.search_no_results),
                        description = state.error ?: "عبارت یا پیوند دیگری را امتحان کنید."
                    )
                }
            } else {
                item(key = "initial_empty") {
                    StudioEmptyState(
                        icon = Icons.Rounded.LibraryMusic,
                        title = stringResource(R.string.search_empty_title),
                        description = stringResource(R.string.search_empty_desc)
                    )
                }
            }
        }
    }
}

@Composable
private fun FeaturedArtistCard(
    artist: ArtistProfile,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .clickable(onClick = onClick)
            .testTag("featured_artist_card"),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.45f))
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.horizontalGradient(
                        listOf(
                            MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.5f),
                            MaterialTheme.colorScheme.surface
                        )
                    )
                )
                .padding(14.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                TrackArtwork(
                    coverUrl = artist.resolvedPhotoUrl(),
                    contentDescription = artist.name,
                    cornerRadius = 16.dp,
                    modifier = Modifier.size(72.dp)
                )
                Spacer(modifier = Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "صفحهٔ رسمی هنرمند",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.secondary
                    )
                    Text(
                        text = artist.name,
                        style = MaterialTheme.typography.titleLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = stringResource(R.string.artist_discography),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
    }
}

@Composable
private fun BatchSelectionBar(
    totalCount: Int,
    selectedCount: Int,
    selectionMode: Boolean,
    fromOfflineCache: Boolean,
    onToggleSelectionMode: () -> Unit,
    onSelectAll: () -> Unit,
    onClearSelection: () -> Unit,
    onDownloadZip: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = if (selectionMode) {
                        "${selectedCount.toFaDigits()} از ${totalCount.toFaDigits()} انتخاب‌شده"
                    } else if (fromOfflineCache) {
                        "${totalCount.toFaDigits()} نتیجه (حافظه آفلاین)"
                    } else {
                        "${totalCount.toFaDigits()} نتیجه یافت شد"
                    },
                    style = MaterialTheme.typography.titleSmall
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (selectionMode) {
                        TextButton(onClick = onSelectAll) { Text(stringResource(R.string.select_all)) }
                        TextButton(onClick = onClearSelection) { Text(stringResource(R.string.select_none)) }
                    } else {
                        OutlinedButton(
                            onClick = onToggleSelectionMode,
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            modifier = Modifier.testTag("toggle_batch_select_button")
                        ) {
                            Icon(Icons.Rounded.Checklist, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("انتخاب گروهی", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            }

            Button(
                onClick = onDownloadZip,
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("download_batch_zip_button")
            ) {
                Icon(Icons.Rounded.FolderZip, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = if (selectedCount > 0) {
                        "دانلود ZIP (${selectedCount.toFaDigits()} قطعه انتخابی)"
                    } else {
                        "دانلود یکجای همه نتایج (ZIP)"
                    }
                )
            }
        }
    }
}
