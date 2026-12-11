package com.example.data.local

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Junction
import androidx.room.PrimaryKey
import androidx.room.Relation
import com.example.data.model.Track

@Entity(
    tableName = "tracks",
    indices = [
        Index(value = ["isFavorite"]),
        Index(value = ["downloadedAt"]),
        Index(value = ["lastPlayedAt"])
    ]
)
data class TrackEntity(
    @PrimaryKey val id: String,
    val title: String,
    val artist: String,
    val coverUrl: String = "",
    val durationSec: Int = 0,
    val hqUrl: String = "",
    val lqUrl: String = "",
    val type: String = "song",
    val lyric: String = "",
    val isFavorite: Boolean = false,
    val favoriteAddedAt: Long = 0L,
    val localFileUri: String = "",
    val downloadQuality: String = "",
    val downloadedAt: Long = 0L,
    val lastPlayedAt: Long = 0L,
    val cachedAt: Long = System.currentTimeMillis()
)

fun TrackEntity.toDomain(): Track = Track(
    id = id,
    title = title,
    artist = artist,
    coverUrl = coverUrl,
    durationSec = durationSec,
    hqUrl = hqUrl,
    lqUrl = lqUrl,
    type = type,
    lyric = lyric,
    isFavorite = isFavorite,
    localFileUri = localFileUri,
    downloadQuality = downloadQuality,
    downloadedAt = downloadedAt,
    lastPlayedAt = lastPlayedAt
)

fun Track.toEntity(existing: TrackEntity? = null): TrackEntity = TrackEntity(
    id = id,
    title = title.ifBlank { existing?.title ?: "Untitled" },
    artist = artist.ifBlank { existing?.artist ?: "Radio Javan" },
    coverUrl = coverUrl.ifBlank { existing?.coverUrl ?: "" },
    durationSec = if (durationSec > 0) durationSec else (existing?.durationSec ?: 0),
    hqUrl = hqUrl.ifBlank { existing?.hqUrl ?: "" },
    lqUrl = lqUrl.ifBlank { existing?.lqUrl ?: "" },
    type = type.ifBlank { existing?.type ?: "song" },
    lyric = lyric.ifBlank { existing?.lyric ?: "" },
    isFavorite = existing?.isFavorite ?: isFavorite,
    favoriteAddedAt = existing?.favoriteAddedAt ?: if (isFavorite) System.currentTimeMillis() else 0L,
    localFileUri = localFileUri.ifBlank { existing?.localFileUri ?: "" },
    downloadQuality = downloadQuality.ifBlank { existing?.downloadQuality ?: "" },
    downloadedAt = if (downloadedAt > 0L) downloadedAt else (existing?.downloadedAt ?: 0L),
    lastPlayedAt = if (lastPlayedAt > 0L) lastPlayedAt else (existing?.lastPlayedAt ?: 0L),
    cachedAt = existing?.cachedAt ?: System.currentTimeMillis()
)

@Entity(tableName = "playlists")
data class PlaylistEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "playlist_tracks",
    primaryKeys = ["playlistId", "trackId"],
    indices = [Index(value = ["trackId"])]
)
data class PlaylistTrackCrossRef(
    val playlistId: Long,
    val trackId: String,
    val addedAt: Long = System.currentTimeMillis()
)

data class PlaylistWithTracks(
    @Embedded val playlist: PlaylistEntity,
    @Relation(
        parentColumn = "id",
        entityColumn = "id",
        associateBy = Junction(
            value = PlaylistTrackCrossRef::class,
            parentColumn = "playlistId",
            entityColumn = "trackId"
        )
    )
    val tracks: List<TrackEntity>
)

@Entity(tableName = "search_history")
data class SearchHistoryEntity(
    @PrimaryKey val query: String,
    val searchedAt: Long = System.currentTimeMillis()
)
