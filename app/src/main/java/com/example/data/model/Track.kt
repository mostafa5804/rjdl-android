package com.example.data.model

import android.net.Uri
import android.os.Bundle
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import com.example.data.MusicRepository

enum class AppThemeMode(val key: String) {
    DARK("dark"),
    LIGHT("light"),
    SYSTEM("system");

    companion object {
        fun fromKey(key: String?): AppThemeMode = entries.firstOrNull { it.key == key } ?: DARK
    }
}

enum class AudioQuality(val kbps: String, val labelFa: String) {
    Q128("128", "۱۲۸ kbps (استاندارد)"),
    Q320("320", "۳۲۰ kbps (بالاترین کیفیت)");

    companion object {
        fun fromKbps(kbps: String?): AudioQuality = if (kbps == "320") Q320 else Q128
    }
}

enum class EqPreset(val id: String, val titleFa: String, val bandLevels: List<Short>) {
    NORMAL("normal", "طبیعی", listOf(0, 0, 0, 0, 0)),
    BASS_BOOST("bass", "بیس عمیق", listOf(550, 350, 0, 100, 200)),
    POP("pop", "پاپ شفاف", listOf(-100, 200, 400, 250, -50)),
    DRIVE("drive", "حالت خودرو", listOf(450, 250, 150, 300, 400)),
    VOCAL_PODCAST("vocal", "وکال و پادکست", listOf(-250, 100, 450, 350, 100));

    companion object {
        fun fromId(id: String?): EqPreset = entries.firstOrNull { it.id == id } ?: NORMAL
    }
}

data class Track(
    val id: String,
    val title: String,
    val artist: String,
    val coverUrl: String = "",
    val durationSec: Int = 0,
    val hqUrl: String = "",
    val lqUrl: String = "",
    val type: String = "song",
    val lyric: String = "",
    val isFavorite: Boolean = false,
    val localFileUri: String = "",
    val downloadQuality: String = "",
    val downloadedAt: Long = 0L,
    val lastPlayedAt: Long = 0L
) {
    val isPodcast: Boolean
        get() = type.equals("podcast", ignoreCase = true)

    val isDownloaded: Boolean
        get() = localFileUri.isNotBlank()

    fun preferredRawStreamUrl(quality: AudioQuality): String {
        val chosen = when (quality) {
            AudioQuality.Q128 -> lqUrl.ifBlank { hqUrl }
            AudioQuality.Q320 -> hqUrl.ifBlank { lqUrl }
        }
        if (chosen.isNotBlank()) return chosen
        return if (isPodcast) {
            "https://media.rj-deskcloud.com/media/podcast/mp3-128/$id.mp3"
        } else {
            "https://media.rj-deskcloud.com/media/mp3/mp3-128/$id.mp3"
        }
    }

    fun resolvedPlayableUri(quality: AudioQuality, preferLocal: Boolean = true): Uri {
        if (preferLocal && localFileUri.isNotBlank()) {
            return Uri.parse(localFileUri)
        }
        return Uri.parse(MusicRepository.proxyUrl(preferredRawStreamUrl(quality)))
    }

    fun resolvedCoverUrl(): String {
        return if (coverUrl.isBlank()) "" else MusicRepository.proxyUrl(coverUrl)
    }

    fun toMediaItem(quality: AudioQuality, localAvailable: Boolean = isDownloaded): MediaItem {
        val extras = Bundle().apply {
            putString("track_type", type)
            putString("hq_url", hqUrl)
            putString("lq_url", lqUrl)
            putString("raw_cover", coverUrl)
            putInt("duration_sec", durationSec)
            putBoolean("is_local", localAvailable && localFileUri.isNotBlank())
        }
        val proxiedCover = resolvedCoverUrl()
        val metadata = MediaMetadata.Builder()
            .setTitle(title)
            .setArtist(artist)
            .setArtworkUri(if (proxiedCover.isNotBlank()) Uri.parse(proxiedCover) else null)
            .setIsPlayable(true)
            .setIsBrowsable(false)
            .setMediaType(if (isPodcast) MediaMetadata.MEDIA_TYPE_PODCAST_EPISODE else MediaMetadata.MEDIA_TYPE_MUSIC)
            .setExtras(extras)
            .build()

        return MediaItem.Builder()
            .setMediaId(id)
            .setUri(resolvedPlayableUri(quality, preferLocal = localAvailable))
            .setMediaMetadata(metadata)
            .build()
    }
}

data class ArtistProfile(
    val name: String,
    val query: String,
    val photoUrl: String = ""
) {
    fun resolvedPhotoUrl(): String = if (photoUrl.isBlank()) "" else MusicRepository.proxyUrl(photoUrl)
}

data class PodcastShow(
    val id: String,
    val queryName: String,
    val persianTitle: String,
    val host: String
)

data class SearchResponse(
    val query: String,
    val featuredArtist: ArtistProfile? = null,
    val tracks: List<Track> = emptyList(),
    val fromOfflineCache: Boolean = false
)

data class PlaylistSummary(
    val id: Long,
    val name: String,
    val createdAt: Long,
    val trackCount: Int,
    val coverUrl: String
)
