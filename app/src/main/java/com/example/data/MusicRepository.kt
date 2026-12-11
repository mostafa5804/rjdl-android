package com.example.data

import android.net.Uri
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import com.example.data.model.ArtistProfile
import com.example.data.model.AudioQuality
import com.example.data.model.PodcastShow
import com.example.data.model.SearchResponse
import com.example.data.model.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.net.URI
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

object MusicRepository {

    private const val CF_WORKER_URL = "https://player.foadtoonak.workers.dev"

    val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    fun proxyUrl(url: String?): String {
        if (url.isNullOrBlank()) return ""
        if (url.startsWith("data:") || url.startsWith("blob:") || url.startsWith("content:") || url.startsWith("file:")) {
            return url
        }
        if (url.startsWith(CF_WORKER_URL)) return url
        val encoded = URLEncoder.encode(url, "UTF-8")
        return "$CF_WORKER_URL/?kind=file&url=$encoded"
    }

    fun getPodcastShows(): List<PodcastShow> = listOf(
        PodcastShow("SHOW_Abo Atash", "Abo Atash", "آب و آتش (Abo Atash)", "دی‌جی تبا • DJ Taba"),
        PodcastShow("SHOW_Mystery Box", "Mystery Box", "جعبه اسرار (Mystery Box)", "دی‌جی پی‌اس • DJ PS"),
        PodcastShow("SHOW_Tehrangeles", "Tehrangeles", "تهرانجلس (Tehrangeles)", "رادیو جوان • Radio Javan"),
        PodcastShow("SHOW_Mixx", "Mixx", "میکس (Mixx)", "دی‌جی معین • DJ Moein"),
        PodcastShow("SHOW_RJ Countdown", "RJ Countdown", "شمارش معکوس (RJ Countdown)", "رادیو جوان • Radio Javan"),
        PodcastShow("SHOW_Shabe Jomeh", "Shabe Jomeh", "شب جمعه (Shabe Jomeh)", "رادیو جوان • Radio Javan"),
        PodcastShow("SHOW_Club Mix", "Club Mix", "کلاب میکس (Club Mix)", "دی‌جی ممسی • DJ Mamsi"),
        PodcastShow("SHOW_Trance Form", "Trance Form", "ترنس‌فرم (Trance Form)", "رادیو جوان • Radio Javan"),
        PodcastShow("SHOW_Bass", "Bass", "بیس (Bass)", "دی‌جی مانی • DJ Mani"),
        PodcastShow("SHOW_Euphoria", "Euphoria", "یوفوریا (Euphoria)", "دی‌جی کوروش • DJ Kourosh")
    )

    suspend fun getFeaturedSongs(page: Int = 1): List<Track> = withContext(Dispatchers.IO) {
        val targetUrl = "https://rj-deskcloud.com/api2/mp3s?url=mp3s&type=featured&page=$page&_t=${System.currentTimeMillis()}"
        val fetchUrl = "$CF_WORKER_URL/?kind=file&url=${URLEncoder.encode(targetUrl, "UTF-8")}"
        fetchTracksFromEndpoint(fetchUrl, isPodcast = false)
    }

    suspend fun getNewPodcasts(page: Int = 1): List<Track> = withContext(Dispatchers.IO) {
        val targetUrl = "https://rj-deskcloud.com/api2/podcasts?url=podcasts&type=featured&page=$page&_t=${System.currentTimeMillis()}"
        val fetchUrl = "$CF_WORKER_URL/?kind=file&url=${URLEncoder.encode(targetUrl, "UTF-8")}"
        fetchTracksFromEndpoint(fetchUrl, isPodcast = true)
    }

    suspend fun getPodcastShowEpisodes(showId: String): List<Track> = withContext(Dispatchers.IO) {
        val showName = showId.removePrefix("SHOW_")
        val cleanName = showName.replace("-", " ")
        val slug = cleanName.lowercase().replace(" ", "-")

        val directShowUrl = "https://rj-deskcloud.com/api2/podcast_show?id=${URLEncoder.encode(slug, "UTF-8")}"
        val directItems = fetchTracksFromEndpoint(
            "$CF_WORKER_URL/?kind=file&url=${URLEncoder.encode(directShowUrl, "UTF-8")}",
            isPodcast = true
        )
        if (directItems.isNotEmpty()) return@withContext directItems

        val showQueryUrl = "https://rj-deskcloud.com/api2/podcasts?show=${URLEncoder.encode(cleanName, "UTF-8")}"
        val showQueryItems = fetchTracksFromEndpoint(
            "$CF_WORKER_URL/?kind=file&url=${URLEncoder.encode(showQueryUrl, "UTF-8")}",
            isPodcast = true
        )
        if (showQueryItems.isNotEmpty()) return@withContext showQueryItems

        val searched = searchOrResolve(cleanName).tracks.filter { track ->
            track.isPodcast ||
                track.title.contains(cleanName, ignoreCase = true) ||
                track.artist.contains(cleanName, ignoreCase = true)
        }
        if (searched.isNotEmpty()) return@withContext searched

        getNewPodcasts(1).filter { track ->
            track.title.contains(cleanName, ignoreCase = true) ||
                track.artist.contains(cleanName, ignoreCase = true)
        }
    }

    suspend fun searchOrResolve(rawQuery: String): SearchResponse = withContext(Dispatchers.IO) {
        val trimmed = rawQuery.trim()
        if (trimmed.isBlank()) return@withContext SearchResponse(query = "")

        var resolvedQuery = trimmed
        if (isShortRJLink(resolvedQuery)) {
            resolveShortLink(resolvedQuery)?.let { resolvedQuery = it }
        }

        val linkInfo = detectRJLink(resolvedQuery)
        if (linkInfo != null) {
            return@withContext when (linkInfo.first) {
                "playlist" -> {
                    val json = fetchJsonObject("$CF_WORKER_URL/?kind=playlist&id=${URLEncoder.encode(linkInfo.second, "UTF-8")}")
                    val tracks = extractTracksFromJsonObject(json, isPodcast = false)
                    SearchResponse(query = trimmed, tracks = tracks)
                }
                "podcast_show" -> {
                    val json = fetchJsonObject("$CF_WORKER_URL/?kind=podcast&id=${URLEncoder.encode(linkInfo.second, "UTF-8")}")
                    val tracks = extractTracksFromJsonObject(json, isPodcast = true)
                    SearchResponse(query = trimmed, tracks = tracks)
                }
                "artist" -> fetchArtistDiscography(linkInfo.second)
                else -> {
                    val isPod = linkInfo.first == "podcast"
                    val json = fetchJsonObject("$CF_WORKER_URL/?kind=${linkInfo.first}&id=${URLEncoder.encode(linkInfo.second, "UTF-8")}")
                    val tracks = if (json != null && (json.optString("type") == "show" || json.has("podcasts"))) {
                        extractTracksFromJsonObject(json, isPodcast = true)
                    } else {
                        listOfNotNull(json?.let { parseTrack(it, isPodcast = isPod) })
                    }
                    SearchResponse(query = trimmed, tracks = tracks)
                }
            }
        }

        val fetchUrl = "$CF_WORKER_URL/?kind=search&query=${URLEncoder.encode(trimmed, "UTF-8")}"
        val json = fetchJsonObject(fetchUrl) ?: return@withContext SearchResponse(query = trimmed)

        var featuredArtist: ArtistProfile? = null
        val artists = json.optJSONArray("artists")
        if (artists != null && artists.length() > 0) {
            val a = artists.optJSONObject(0)
            if (a != null) {
                val name = a.optString("name").ifBlank { a.optString("title") }
                val q = a.optString("query").ifBlank { name }
                val photo = a.optString("photo").ifBlank { a.optString("photo_player") }
                if (name.isNotBlank()) {
                    featuredArtist = ArtistProfile(name = name, query = q, photoUrl = photo)
                }
            }
        } else {
            val shows = json.optJSONArray("shows")
            if (shows != null && shows.length() > 0) {
                val s = shows.optJSONObject(0)
                if (s != null) {
                    val name = s.optString("title").ifBlank { s.optString("name") }
                    if (name.isNotBlank()) {
                        featuredArtist = ArtistProfile(name = name, query = name, photoUrl = s.optString("photo"))
                    }
                }
            }
        }

        val collected = mutableListOf<Track>()
        json.optJSONArray("mp3s")?.let { arr ->
            for (i in 0 until arr.length()) {
                arr.optJSONObject(i)?.let { parseTrack(it, isPodcast = false)?.let(collected::add) }
            }
        }
        json.optJSONArray("songs")?.let { arr ->
            for (i in 0 until arr.length()) {
                arr.optJSONObject(i)?.let { parseTrack(it, isPodcast = false)?.let(collected::add) }
            }
        }
        json.optJSONArray("podcasts")?.let { arr ->
            for (i in 0 until arr.length()) {
                arr.optJSONObject(i)?.let { parseTrack(it, isPodcast = true)?.let(collected::add) }
            }
        }

        val seen = HashSet<String>()
        val deduped = collected.filter { seen.add(it.id) }
        SearchResponse(query = trimmed, featuredArtist = featuredArtist, tracks = deduped)
    }

    suspend fun fetchArtistDiscography(artistQuery: String): SearchResponse = withContext(Dispatchers.IO) {
        val clean = artistQuery.trim()
        val url = "$CF_WORKER_URL/?kind=artist&query=${URLEncoder.encode(clean, "UTF-8")}"
        val json = fetchJsonObject(url) ?: return@withContext SearchResponse(query = clean)
        val name = json.optString("name").ifBlank { json.optString("query").ifBlank { clean.replace("-", " ") } }
        val photo = json.optString("photo").ifBlank { json.optString("photo_player") }
        val tracks = mutableListOf<Track>()
        json.optJSONArray("mp3s")?.let { arr ->
            for (i in 0 until arr.length()) {
                arr.optJSONObject(i)?.let { parseTrack(it, isPodcast = false)?.let(tracks::add) }
            }
        }
        json.optJSONArray("podcasts")?.let { arr ->
            for (i in 0 until arr.length()) {
                arr.optJSONObject(i)?.let { parseTrack(it, isPodcast = true)?.let(tracks::add) }
            }
        }
        if (tracks.isEmpty()) {
            tracks.addAll(extractTracksFromJsonObject(json, isPodcast = false))
        }
        val seen = HashSet<String>()
        SearchResponse(
            query = name,
            featuredArtist = ArtistProfile(name = name, query = clean, photoUrl = photo),
            tracks = tracks.filter { seen.add(it.id) }
        )
    }

    suspend fun fetchTrackDetails(id: String, isPodcast: Boolean): Track? = withContext(Dispatchers.IO) {
        val kind = if (isPodcast) "podcast" else "song"
        val url = "$CF_WORKER_URL/?kind=$kind&id=${URLEncoder.encode(id.trim(), "UTF-8")}"
        val json = fetchJsonObject(url) ?: return@withContext null
        parseTrack(json, isPodcast = isPodcast)
    }

    suspend fun fetchLyrics(track: Track): String = withContext(Dispatchers.IO) {
        if (track.lyric.isNotBlank()) return@withContext track.lyric
        val detail = fetchTrackDetails(track.id, track.isPodcast)
        detail?.lyric.orEmpty()
    }

    // ---- Android Auto / MediaLibraryService Helpers ----

    suspend fun getFeaturedSongMediaItems(quality: AudioQuality = AudioQuality.Q128): List<MediaItem> =
        getFeaturedSongs(1).map { it.toMediaItem(quality, localAvailable = false) }

    suspend fun getNewPodcastMediaItems(quality: AudioQuality = AudioQuality.Q128): List<MediaItem> =
        getNewPodcasts(1).map { it.toMediaItem(quality, localAvailable = false) }

    fun getPodcastShowMediaItems(): List<MediaItem> = getPodcastShows().map { show ->
        val metadata = MediaMetadata.Builder()
            .setTitle(show.persianTitle)
            .setArtist(show.host)
            .setIsBrowsable(true)
            .setIsPlayable(false)
            .setMediaType(MediaMetadata.MEDIA_TYPE_FOLDER_PODCASTS)
            .build()
        MediaItem.Builder()
            .setMediaId(show.id)
            .setMediaMetadata(metadata)
            .build()
    }

    suspend fun getPodcastShowEpisodeMediaItems(showId: String, quality: AudioQuality = AudioQuality.Q128): List<MediaItem> =
        getPodcastShowEpisodes(showId).map { it.toMediaItem(quality, localAvailable = false) }

    suspend fun searchMediaItems(query: String, quality: AudioQuality = AudioQuality.Q128): List<MediaItem> {
        val response = searchOrResolve(query)
        val result = response.tracks.toMutableList()
        if (result.isEmpty() && response.featuredArtist != null) {
            result.addAll(fetchArtistDiscography(response.featuredArtist.query).tracks)
        }
        return result.map { it.toMediaItem(quality, localAvailable = false) }
    }

    suspend fun getMediaItemById(kind: String, id: String, quality: AudioQuality = AudioQuality.Q128): MediaItem? =
        fetchTrackDetails(id, isPodcast = (kind == "podcast"))?.toMediaItem(quality, localAvailable = false)

    suspend fun resolveDirectMediaItem(item: MediaItem, quality: AudioQuality = AudioQuality.Q128): MediaItem =
        withContext(Dispatchers.IO) {
            val currentUri = item.requestMetadata.mediaUri ?: item.localConfiguration?.uri
            val uriStr = currentUri?.toString().orEmpty()
            if (uriStr.startsWith("content:") || uriStr.startsWith("file:") || uriStr.contains(".mp3") || uriStr.contains("media.rj")) {
                return@withContext item
            }
            val searchQuery = item.requestMetadata.searchQuery
            if (!searchQuery.isNullOrBlank()) {
                val results = searchMediaItems(searchQuery, quality)
                if (results.isNotEmpty()) return@withContext results.first()
            }
            val isPodcast = item.mediaMetadata.mediaType == MediaMetadata.MEDIA_TYPE_PODCAST_EPISODE ||
                item.mediaMetadata.artist?.contains("Podcast", ignoreCase = true) == true
            fetchTrackDetails(item.mediaId, isPodcast)?.toMediaItem(quality, localAvailable = false) ?: item
        }

    // ---- Internal Network & Parsing Helpers ----

    private fun toAbsoluteUrl(raw: String): String {
        val t = raw.trim()
        if (t.startsWith("http://", true) || t.startsWith("https://", true)) return t
        if (t.matches(Regex("^[a-zA-Z0-9-]+(\\.[a-zA-Z0-9-]+)+(/.*)?$"))) return "https://$t"
        return t
    }

    private fun isShortRJLink(raw: String): Boolean {
        return try {
            val host = URI(toAbsoluteUrl(raw)).host ?: return false
            host.equals("rj.app", ignoreCase = true)
        } catch (_: Exception) {
            false
        }
    }

    private fun resolveShortLink(raw: String): String? {
        val url = "$CF_WORKER_URL/?kind=resolve&url=${URLEncoder.encode(toAbsoluteUrl(raw), "UTF-8")}"
        val json = fetchJsonObject(url) ?: return null
        return json.optString("url").takeIf { it.isNotBlank() }
    }

    private fun detectRJLink(raw: String): Pair<String, String>? {
        val uri = try {
            URI(toAbsoluteUrl(raw))
        } catch (_: Exception) {
            return null
        }
        val host = uri.host ?: return null
        if (!host.contains("radiojavan", ignoreCase = true)) return null
        val path = uri.path.orEmpty().lowercase()
        val segs = uri.path.orEmpty().split('/').filter { it.isNotBlank() }
        val last = segs.lastOrNull() ?: return null
        return when {
            path.contains("/playlist/mp3/") || path.contains("/playlist/") -> "playlist" to last
            path.contains("/podcast/show/") || path.contains("/podcasts/show/") || path.contains("/show/") -> "podcast_show" to last
            path.contains("/podcast/") || path.contains("/podcasts/") -> "podcast" to last
            path.contains("/song/") || path.contains("/mp3s/mp3/") || path.contains("/mp3/") -> "song" to last
            path.contains("/artist/") -> "artist" to last
            else -> null
        }
    }

    private fun fetchJsonObject(url: String): JSONObject? {
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", "RJDL-Android/1.4")
            .get()
            .build()
        return try {
            httpClient.newCall(req).execute().use { res ->
                if (!res.isSuccessful) return null
                val body = res.body?.string()?.trim() ?: return null
                if (!body.startsWith("{")) return null
                JSONObject(body)
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun fetchTracksFromEndpoint(url: String, isPodcast: Boolean): List<Track> {
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", "RJDL-Android/1.4")
            .get()
            .build()
        return try {
            httpClient.newCall(req).execute().use { res ->
                if (!res.isSuccessful) return emptyList()
                val body = res.body?.string()?.trim() ?: return emptyList()
                when {
                    body.startsWith("[") -> {
                        val arr = JSONArray(body)
                        (0 until arr.length()).mapNotNull { i ->
                            arr.optJSONObject(i)?.let { parseTrack(it, isPodcast) }
                        }
                    }
                    body.startsWith("{") -> extractTracksFromJsonObject(JSONObject(body), isPodcast)
                    else -> emptyList()
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun extractTracksFromJsonObject(json: JSONObject?, isPodcast: Boolean): List<Track> {
        if (json == null) return emptyList()
        val array = json.optJSONArray("items")
            ?: json.optJSONArray("mp3s")
            ?: json.optJSONArray("podcasts")
            ?: json.optJSONArray("songs")
            ?: return emptyList()
        return (0 until array.length()).mapNotNull { i ->
            array.optJSONObject(i)?.let { parseTrack(it, isPodcast) }
        }
    }

    fun parseTrack(json: JSONObject, isPodcast: Boolean): Track? {
        var id = json.optString("permlink").ifBlank {
            json.optString("id").ifBlank { json.optString("title") }
        }.trim()
        if (id.contains("/")) {
            id = id.split('/').filter { it.isNotBlank() }.lastOrNull().orEmpty()
        }
        if (id.isBlank()) return null

        val title = json.optString("title").ifBlank {
            json.optString("song").ifBlank { json.optString("name", "Radio Javan") }
        }.trim()

        val artist = json.optString("podcast_artist").ifBlank {
            json.optString("artist").ifBlank {
                json.optString("artist_name", if (isPodcast) "پادکست رادیوجوان" else "رادیوجوان")
            }
        }.trim()

        val coverUrl = json.optString("photo_player").ifBlank {
            json.optString("photo_large").ifBlank {
                json.optString("photo").ifBlank {
                    json.optString("thumbnail").ifBlank { json.optString("thumb") }
                }
            }
        }.trim()

        val rawHq = json.optString("hq_link").ifBlank {
            json.optString("link").takeIf { it.startsWith("http") }.orEmpty().ifBlank {
                json.optString("audio_url")
            }
        }.trim()

        val rawLq = json.optString("lq_link").ifBlank {
            if (rawHq.contains("/320/")) rawHq.replace("/320/", "/128/") else rawHq
        }.trim()

        val durationSec = json.optDouble("duration", 0.0).toInt().coerceAtLeast(0)
        val lyric = json.optString("lyric").ifBlank { json.optString("lyrics") }.trim()
        val type = when {
            isPodcast || json.optString("type").equals("podcast", true) || json.optString("podcast_artist").isNotBlank() -> "podcast"
            else -> "song"
        }

        return Track(
            id = id,
            title = title,
            artist = artist,
            coverUrl = coverUrl,
            durationSec = durationSec,
            hqUrl = rawHq,
            lqUrl = rawLq,
            type = type,
            lyric = lyric
        )
    }
}
