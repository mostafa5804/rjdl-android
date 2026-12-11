package com.example.data

import android.content.Context
import android.net.Uri
import com.example.data.local.AppDatabase
import com.example.data.local.PlaylistEntity
import com.example.data.local.PlaylistTrackCrossRef
import com.example.data.local.SearchHistoryEntity
import com.example.data.local.toDomain
import com.example.data.local.toEntity
import com.example.data.model.PlaylistSummary
import com.example.data.model.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

class LibraryRepository(context: Context) {

    private val appContext = context.applicationContext
    private val dao = AppDatabase.getInstance(appContext).libraryDao()

    val favorites: Flow<List<Track>> = dao.observeFavorites().map { list -> list.map { it.toDomain() } }
    val favoriteIds: Flow<Set<String>> = dao.observeFavoriteIds().map { it.toSet() }
    val downloadedTracks: Flow<List<Track>> = dao.observeDownloadedTracks().map { list -> list.map { it.toDomain() } }
    val downloadedIds: Flow<Set<String>> = dao.observeDownloadedIds().map { it.toSet() }
    val recentlyPlayed: Flow<List<Track>> = dao.observeRecentlyPlayed().map { list -> list.map { it.toDomain() } }
    val cachedTracks: Flow<List<Track>> = dao.observeAllCachedTracks().map { list -> list.map { it.toDomain() } }
    val searchHistory: Flow<List<String>> = dao.observeSearchHistory().map { list -> list.map { it.query } }

    val playlists: Flow<List<PlaylistSummary>> = dao.observePlaylistsWithTracks().map { rows ->
        rows.map { row ->
            PlaylistSummary(
                id = row.playlist.id,
                name = row.playlist.name,
                createdAt = row.playlist.createdAt,
                trackCount = row.tracks.size,
                coverUrl = row.tracks.firstOrNull { it.coverUrl.isNotBlank() }?.coverUrl.orEmpty()
            )
        }
    }

    fun observePlaylistTracks(playlistId: Long): Flow<Pair<String, List<Track>>?> {
        return dao.observePlaylistWithTracks(playlistId).map { row ->
            row?.let { it.playlist.name to it.tracks.map { entity -> entity.toDomain() } }
        }
    }

    suspend fun getTrackById(id: String): Track? = dao.getTrackById(id)?.toDomain()

    suspend fun getFavoritesOnce(): List<Track> = dao.getFavoritesOnce().map { it.toDomain() }

    suspend fun getDownloadedTracksOnce(): List<Track> = dao.getDownloadedTracksOnce().map { it.toDomain() }

    suspend fun cacheTracks(tracks: List<Track>) = withContext(Dispatchers.IO) {
        tracks.forEach { track ->
            val existing = dao.getTrackById(track.id)
            dao.upsertTrack(track.toEntity(existing))
        }
    }

    suspend fun enrichWithLocalState(tracks: List<Track>): List<Track> = withContext(Dispatchers.IO) {
        tracks.map { track ->
            val existing = dao.getTrackById(track.id)
            if (existing == null) track
            else track.copy(
                isFavorite = existing.isFavorite,
                localFileUri = existing.localFileUri,
                downloadQuality = existing.downloadQuality,
                downloadedAt = existing.downloadedAt,
                lastPlayedAt = existing.lastPlayedAt,
                lyric = track.lyric.ifBlank { existing.lyric }
            )
        }
    }

    suspend fun toggleFavorite(track: Track): Boolean = withContext(Dispatchers.IO) {
        val existing = dao.getTrackById(track.id)
        val newFav = !(existing?.isFavorite ?: track.isFavorite)
        val now = if (newFav) System.currentTimeMillis() else 0L
        if (existing == null) {
            dao.upsertTrack(track.toEntity().copy(isFavorite = newFav, favoriteAddedAt = now))
        } else {
            dao.setFavorite(track.id, newFav, now)
        }
        newFav
    }

    suspend fun markTrackPlayed(track: Track) = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val existing = dao.getTrackById(track.id)
        if (existing == null) {
            dao.upsertTrack(track.toEntity().copy(lastPlayedAt = now))
        } else {
            dao.upsertTrack(track.toEntity(existing).copy(lastPlayedAt = now))
        }
    }

    suspend fun saveDownloadRecord(track: Track, localUri: String, quality: String) = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val existing = dao.getTrackById(track.id)
        if (existing == null) {
            dao.upsertTrack(
                track.toEntity().copy(
                    localFileUri = localUri,
                    downloadQuality = quality,
                    downloadedAt = now
                )
            )
        } else {
            dao.markDownloaded(track.id, localUri, quality, now)
        }
    }

    suspend fun removeDownload(track: Track) = withContext(Dispatchers.IO) {
        if (track.localFileUri.isNotBlank()) {
            try {
                appContext.contentResolver.delete(Uri.parse(track.localFileUri), null, null)
            } catch (_: Exception) {
            }
        }
        dao.clearDownloadRecord(track.id)
    }

    suspend fun isLocalFileReadable(uriString: String): Boolean = withContext(Dispatchers.IO) {
        if (uriString.isBlank()) return@withContext false
        try {
            appContext.contentResolver.openAssetFileDescriptor(Uri.parse(uriString), "r")?.use {
                return@withContext true
            }
            false
        } catch (_: Exception) {
            false
        }
    }

    suspend fun resolvePlayableTrack(track: Track): Pair<Track, Boolean> = withContext(Dispatchers.IO) {
        val existing = dao.getTrackById(track.id)?.toDomain()
        val merged = if (existing != null) {
            track.copy(
                hqUrl = track.hqUrl.ifBlank { existing.hqUrl },
                lqUrl = track.lqUrl.ifBlank { existing.lqUrl },
                coverUrl = track.coverUrl.ifBlank { existing.coverUrl },
                lyric = track.lyric.ifBlank { existing.lyric },
                isFavorite = existing.isFavorite,
                localFileUri = existing.localFileUri,
                downloadQuality = existing.downloadQuality,
                downloadedAt = existing.downloadedAt
            )
        } else track

        if (merged.localFileUri.isNotBlank() && isLocalFileReadable(merged.localFileUri)) {
            return@withContext merged to true
        }
        if (merged.localFileUri.isNotBlank()) {
            dao.clearDownloadRecord(merged.id)
        }
        merged.copy(localFileUri = "") to false
    }

    suspend fun saveLyric(trackId: String, lyric: String) = withContext(Dispatchers.IO) {
        if (lyric.isNotBlank()) {
            dao.updateLyric(trackId, lyric)
        }
    }

    suspend fun searchOfflineCache(query: String): List<Track> = withContext(Dispatchers.IO) {
        dao.searchCachedTracks(query.trim()).map { it.toDomain() }
    }

    // Playlists
    suspend fun createPlaylist(name: String): Long = withContext(Dispatchers.IO) {
        dao.insertPlaylist(PlaylistEntity(name = name.trim()))
    }

    suspend fun deletePlaylist(playlistId: Long) = withContext(Dispatchers.IO) {
        dao.clearPlaylistTracks(playlistId)
        dao.deletePlaylist(playlistId)
    }

    suspend fun addTrackToPlaylist(playlistId: Long, track: Track) = withContext(Dispatchers.IO) {
        val existing = dao.getTrackById(track.id)
        dao.upsertTrack(track.toEntity(existing))
        dao.addTrackToPlaylist(PlaylistTrackCrossRef(playlistId = playlistId, trackId = track.id))
    }

    suspend fun removeTrackFromPlaylist(playlistId: Long, trackId: String) = withContext(Dispatchers.IO) {
        dao.removeTrackFromPlaylist(playlistId, trackId)
    }

    // Search history
    suspend fun recordSearch(query: String) = withContext(Dispatchers.IO) {
        val clean = query.trim()
        if (clean.isNotBlank() && !clean.startsWith("http", true)) {
            dao.upsertSearchHistory(SearchHistoryEntity(query = clean, searchedAt = System.currentTimeMillis()))
        }
    }

    suspend fun deleteSearchQuery(query: String) = withContext(Dispatchers.IO) {
        dao.deleteSearchHistoryItem(query)
    }

    suspend fun clearSearchHistory() = withContext(Dispatchers.IO) {
        dao.clearSearchHistory()
    }
}
