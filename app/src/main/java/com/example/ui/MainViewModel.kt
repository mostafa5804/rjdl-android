package com.example.ui

import android.app.Application
import android.content.ComponentName
import android.os.Bundle
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionToken
import com.example.cache.MediaCacheManager
import com.example.data.LibraryRepository
import com.example.data.MusicRepository
import com.example.data.local.UserPreferences
import com.example.data.local.UserPrefsSnapshot
import com.example.data.model.AppThemeMode
import com.example.data.model.ArtistProfile
import com.example.data.model.AudioQuality
import com.example.data.model.EqPreset
import com.example.data.model.PlaylistSummary
import com.example.data.model.PodcastShow
import com.example.data.model.Track
import com.example.service.ActiveDownloadState
import com.example.service.DownloadEngine
import com.example.service.PlaybackRuntimeState
import com.example.service.PlaybackService
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.MoreExecutors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class MainTab { DISCOVER, SEARCH, LIBRARY, SETTINGS }
enum class DiscoverCategory { SONGS, PODCASTS, SHOWS }
enum class LibraryCategory { DOWNLOADS, FAVORITES, PLAYLISTS, RECENT }

data class PlaybackUiState(
    val currentTrack: Track? = null,
    val queue: List<Track> = emptyList(),
    val currentIndex: Int = 0,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val shuffleEnabled: Boolean = false,
    val repeatMode: Int = Player.REPEAT_MODE_OFF,
    val playbackSpeed: Float = 1.0f,
    val isPlayingLocalFile: Boolean = false
)

data class DiscoverUiState(
    val category: DiscoverCategory = DiscoverCategory.SONGS,
    val songs: List<Track> = emptyList(),
    val songsPage: Int = 1,
    val songsLoading: Boolean = false,
    val songsEndReached: Boolean = false,
    val songsError: String? = null,
    val podcasts: List<Track> = emptyList(),
    val podcastsPage: Int = 1,
    val podcastsLoading: Boolean = false,
    val podcastsEndReached: Boolean = false,
    val podcastsError: String? = null,
    val shows: List<PodcastShow> = MusicRepository.getPodcastShows(),
    val activeShow: PodcastShow? = null,
    val showEpisodes: List<Track> = emptyList(),
    val showEpisodesLoading: Boolean = false
)

data class SearchUiState(
    val query: String = "",
    val executedQuery: String = "",
    val featuredArtist: ArtistProfile? = null,
    val results: List<Track> = emptyList(),
    val isLoading: Boolean = false,
    val fromOfflineCache: Boolean = false,
    val error: String? = null,
    val selectedIds: Set<String> = emptySet(),
    val selectionMode: Boolean = false
)

data class LyricsUiState(
    val track: Track? = null,
    val text: String = "",
    val isLoading: Boolean = false
)

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val appContext = application.applicationContext
    val libraryRepository = LibraryRepository(appContext)
    val userPreferences = UserPreferences(appContext)
    val downloadEngine = DownloadEngine(appContext, libraryRepository)

    val preferences: StateFlow<UserPrefsSnapshot> = userPreferences.preferencesFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UserPrefsSnapshot())

    val favorites: StateFlow<List<Track>> = libraryRepository.favorites
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val favoriteIds: StateFlow<Set<String>> = libraryRepository.favoriteIds
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptySet())

    val downloadedTracks: StateFlow<List<Track>> = libraryRepository.downloadedTracks
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val downloadedIds: StateFlow<Set<String>> = libraryRepository.downloadedIds
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptySet())

    val recentlyPlayed: StateFlow<List<Track>> = libraryRepository.recentlyPlayed
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val playlists: StateFlow<List<PlaylistSummary>> = libraryRepository.playlists
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val searchHistory: StateFlow<List<String>> = libraryRepository.searchHistory
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val activeDownload: StateFlow<ActiveDownloadState> = downloadEngine.state
    val sleepTimerRemainingMs: StateFlow<Long> = PlaybackRuntimeState.sleepTimerRemainingMs

    private val _playback = MutableStateFlow(PlaybackUiState())
    val playback: StateFlow<PlaybackUiState> = _playback.asStateFlow()

    private val _discover = MutableStateFlow(DiscoverUiState())
    val discover: StateFlow<DiscoverUiState> = _discover.asStateFlow()

    private val _search = MutableStateFlow(SearchUiState())
    val search: StateFlow<SearchUiState> = _search.asStateFlow()

    private val _lyrics = MutableStateFlow(LyricsUiState())
    val lyrics: StateFlow<LyricsUiState> = _lyrics.asStateFlow()

    private val _cacheUsageBytes = MutableStateFlow(0L)
    val cacheUsageBytes: StateFlow<Long> = _cacheUsageBytes.asStateFlow()

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 16)
    val messages: SharedFlow<String> = _messages.asSharedFlow()

    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var mediaController: MediaController? = null
    private var progressJob: Job? = null
    private val knownTracksById = HashMap<String, Track>()

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) = syncFromController()
        override fun onPlaybackStateChanged(playbackState: Int) = syncFromController()
        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            syncFromController()
            mediaItem?.let { recordCurrentlyPlaying(it) }
        }
        override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) = syncFromController()
        override fun onRepeatModeChanged(repeatMode: Int) = syncFromController()
        override fun onPlaybackParametersChanged(playbackParameters: PlaybackParameters) = syncFromController()
        override fun onTimelineChanged(timeline: androidx.media3.common.Timeline, reason: Int) = syncFromController()
    }

    init {
        connectController()
        startProgressTicker()
        loadFeaturedSongs(reset = true)
        refreshCacheUsage()
        viewModelScope.launch {
            downloadEngine.messages.collect { msg -> _messages.tryEmit(msg) }
        }
    }

    private fun connectController() {
        val token = SessionToken(appContext, ComponentName(appContext, PlaybackService::class.java))
        controllerFuture = MediaController.Builder(appContext, token).buildAsync()
        controllerFuture?.addListener({
            try {
                mediaController = controllerFuture?.get()
                mediaController?.addListener(playerListener)
                syncFromController()
            } catch (_: Exception) {
            }
        }, MoreExecutors.directExecutor())
    }

    private fun startProgressTicker() {
        progressJob?.cancel()
        progressJob = viewModelScope.launch {
            while (isActive) {
                val ctrl = mediaController
                if (ctrl != null && (ctrl.isPlaying || ctrl.playbackState == Player.STATE_BUFFERING)) {
                    val pos = ctrl.currentPosition.coerceAtLeast(0L)
                    val dur = ctrl.duration.takeIf { it > 0L } ?: _playback.value.durationMs
                    _playback.update { it.copy(positionMs = pos, durationMs = dur) }
                }
                delay(350L)
            }
        }
    }

    private fun syncFromController() {
        val ctrl = mediaController ?: return
        val count = ctrl.mediaItemCount
        val queueTracks = (0 until count).map { idx ->
            mediaItemToTrack(ctrl.getMediaItemAt(idx))
        }
        val currentIdx = ctrl.currentMediaItemIndex.coerceIn(0, (queueTracks.size - 1).coerceAtLeast(0))
        val currentItem = ctrl.currentMediaItem
        val currentTrack = currentItem?.let { mediaItemToTrack(it) }
        val isLocal = currentItem?.mediaMetadata?.extras?.getBoolean("is_local", false) ?: false

        _playback.update {
            it.copy(
                currentTrack = currentTrack,
                queue = queueTracks,
                currentIndex = currentIdx,
                isPlaying = ctrl.isPlaying,
                isBuffering = ctrl.playbackState == Player.STATE_BUFFERING,
                positionMs = ctrl.currentPosition.coerceAtLeast(0L),
                durationMs = ctrl.duration.takeIf { d -> d > 0L } ?: ((currentTrack?.durationSec ?: 0) * 1000L),
                shuffleEnabled = ctrl.shuffleModeEnabled,
                repeatMode = ctrl.repeatMode,
                playbackSpeed = ctrl.playbackParameters.speed,
                isPlayingLocalFile = isLocal
            )
        }
    }

    private fun mediaItemToTrack(item: MediaItem): Track {
        knownTracksById[item.mediaId]?.let { return it }
        val meta = item.mediaMetadata
        val extras = meta.extras
        return Track(
            id = item.mediaId,
            title = meta.title?.toString().orEmpty().ifBlank { "Radio Javan" },
            artist = meta.artist?.toString().orEmpty().ifBlank { "Radio Javan" },
            coverUrl = extras?.getString("raw_cover").orEmpty().ifBlank { meta.artworkUri?.toString().orEmpty() },
            durationSec = extras?.getInt("duration_sec", 0) ?: 0,
            hqUrl = extras?.getString("hq_url").orEmpty(),
            lqUrl = extras?.getString("lq_url").orEmpty(),
            type = extras?.getString("track_type").orEmpty().ifBlank {
                if (meta.mediaType == androidx.media3.common.MediaMetadata.MEDIA_TYPE_PODCAST_EPISODE) "podcast" else "song"
            }
        )
    }

    private fun recordCurrentlyPlaying(item: MediaItem) {
        val track = mediaItemToTrack(item)
        viewModelScope.launch {
            libraryRepository.markTrackPlayed(track)
        }
    }

    // ---- Discover Actions ----

    fun selectDiscoverCategory(category: DiscoverCategory) {
        _discover.update { it.copy(category = category, activeShow = null) }
        if (category == DiscoverCategory.SONGS && _discover.value.songs.isEmpty()) {
            loadFeaturedSongs(reset = true)
        } else if (category == DiscoverCategory.PODCASTS && _discover.value.podcasts.isEmpty()) {
            loadNewPodcasts(reset = true)
        }
    }

    fun loadFeaturedSongs(reset: Boolean = false) {
        val st = _discover.value
        if (st.songsLoading || (!reset && st.songsEndReached)) return
        val nextPage = if (reset) 1 else st.songsPage
        _discover.update { it.copy(songsLoading = true, songsError = null) }
        viewModelScope.launch {
            val fetched = MusicRepository.getFeaturedSongs(nextPage)
            if (fetched.isEmpty()) {
                _discover.update {
                    it.copy(
                        songsLoading = false,
                        songsEndReached = if (reset) false else true,
                        songsError = if (reset && it.songs.isEmpty()) "ارتباط با سرور برقرار نشد" else null
                    )
                }
            } else {
                libraryRepository.cacheTracks(fetched)
                val enriched = libraryRepository.enrichWithLocalState(fetched)
                enriched.forEach { knownTracksById[it.id] = it }
                _discover.update { cur ->
                    val merged = if (reset) enriched else (cur.songs + enriched).distinctBy { it.id }
                    cur.copy(
                        songs = merged,
                        songsPage = nextPage + 1,
                        songsLoading = false,
                        songsEndReached = false,
                        songsError = null
                    )
                }
            }
        }
    }

    fun loadNewPodcasts(reset: Boolean = false) {
        val st = _discover.value
        if (st.podcastsLoading || (!reset && st.podcastsEndReached)) return
        val nextPage = if (reset) 1 else st.podcastsPage
        _discover.update { it.copy(podcastsLoading = true, podcastsError = null) }
        viewModelScope.launch {
            val fetched = MusicRepository.getNewPodcasts(nextPage)
            if (fetched.isEmpty()) {
                _discover.update {
                    it.copy(
                        podcastsLoading = false,
                        podcastsEndReached = if (reset) false else true,
                        podcastsError = if (reset && it.podcasts.isEmpty()) "ارتباط با سرور برقرار نشد" else null
                    )
                }
            } else {
                libraryRepository.cacheTracks(fetched)
                val enriched = libraryRepository.enrichWithLocalState(fetched)
                enriched.forEach { knownTracksById[it.id] = it }
                _discover.update { cur ->
                    val merged = if (reset) enriched else (cur.podcasts + enriched).distinctBy { it.id }
                    cur.copy(
                        podcasts = merged,
                        podcastsPage = nextPage + 1,
                        podcastsLoading = false,
                        podcastsEndReached = false,
                        podcastsError = null
                    )
                }
            }
        }
    }

    fun openPodcastShow(show: PodcastShow) {
        _discover.update { it.copy(activeShow = show, showEpisodes = emptyList(), showEpisodesLoading = true) }
        viewModelScope.launch {
            val episodes = MusicRepository.getPodcastShowEpisodes(show.id)
            libraryRepository.cacheTracks(episodes)
            val enriched = libraryRepository.enrichWithLocalState(episodes)
            enriched.forEach { knownTracksById[it.id] = it }
            _discover.update { it.copy(showEpisodes = enriched, showEpisodesLoading = false) }
        }
    }

    fun closePodcastShow() {
        _discover.update { it.copy(activeShow = null, showEpisodes = emptyList(), showEpisodesLoading = false) }
    }

    // ---- Search Actions ----

    fun updateSearchQuery(query: String) {
        _search.update { it.copy(query = query) }
    }

    fun executeSearch(rawQuery: String = _search.value.query) {
        val clean = rawQuery.trim()
        if (clean.isBlank()) return
        _search.update {
            it.copy(
                query = clean,
                executedQuery = clean,
                isLoading = true,
                error = null,
                fromOfflineCache = false,
                selectedIds = emptySet(),
                selectionMode = false
            )
        }
        viewModelScope.launch {
            libraryRepository.recordSearch(clean)
            val response = MusicRepository.searchOrResolve(clean)
            if (response.tracks.isNotEmpty() || response.featuredArtist != null) {
                libraryRepository.cacheTracks(response.tracks)
                val enriched = libraryRepository.enrichWithLocalState(response.tracks)
                enriched.forEach { knownTracksById[it.id] = it }
                _search.update {
                    it.copy(
                        featuredArtist = response.featuredArtist,
                        results = enriched,
                        isLoading = false,
                        fromOfflineCache = false,
                        error = null
                    )
                }
            } else {
                val offline = libraryRepository.searchOfflineCache(clean)
                offline.forEach { knownTracksById[it.id] = it }
                _search.update {
                    it.copy(
                        featuredArtist = null,
                        results = offline,
                        isLoading = false,
                        fromOfflineCache = offline.isNotEmpty(),
                        error = if (offline.isEmpty()) "نتیجه‌ای یافت نشد یا اینترنت قطع است" else null
                    )
                }
                if (offline.isNotEmpty()) {
                    _messages.tryEmit("نتایج از حافظه آفلاین دستگاه بارگذاری شد")
                }
            }
        }
    }

    fun openArtistDiscography(artist: ArtistProfile) {
        _search.update {
            it.copy(
                query = artist.name,
                executedQuery = artist.name,
                isLoading = true,
                error = null,
                selectedIds = emptySet(),
                selectionMode = false
            )
        }
        viewModelScope.launch {
            val response = MusicRepository.fetchArtistDiscography(artist.query)
            libraryRepository.cacheTracks(response.tracks)
            val enriched = libraryRepository.enrichWithLocalState(response.tracks)
            enriched.forEach { knownTracksById[it.id] = it }
            _search.update {
                it.copy(
                    featuredArtist = response.featuredArtist ?: artist,
                    results = enriched,
                    isLoading = false,
                    fromOfflineCache = false
                )
            }
        }
    }

    fun toggleTrackSelection(trackId: String) {
        _search.update { cur ->
            val next = cur.selectedIds.toMutableSet()
            if (!next.add(trackId)) next.remove(trackId)
            cur.copy(selectedIds = next, selectionMode = next.isNotEmpty())
        }
    }

    fun selectAllSearchResults() {
        _search.update { cur ->
            val ids = cur.results.map { it.id }.toSet()
            cur.copy(selectedIds = ids, selectionMode = ids.isNotEmpty())
        }
    }

    fun clearSearchSelection() {
        _search.update { it.copy(selectedIds = emptySet(), selectionMode = false) }
    }

    fun deleteSearchHistoryItem(query: String) {
        viewModelScope.launch { libraryRepository.deleteSearchQuery(query) }
    }

    fun clearSearchHistory() {
        viewModelScope.launch {
            libraryRepository.clearSearchHistory()
            _messages.tryEmit("تاریخچه جستجو پاک شد")
        }
    }

    // ---- Playback Controls ----

    fun playTrack(track: Track, queue: List<Track> = listOf(track)) {
        val ctrl = mediaController ?: run {
            _messages.tryEmit("سرویس پخش در حال آماده‌سازی است…")
            return
        }
        viewModelScope.launch {
            val quality = preferences.value.quality
            val effectiveQueue = if (queue.any { it.id == track.id }) queue else listOf(track) + queue
            val resolvedPairs = effectiveQueue.map { item ->
                val pair = libraryRepository.resolvePlayableTrack(item)
                knownTracksById[pair.first.id] = pair.first
                pair
            }
            val startIdx = resolvedPairs.indexOfFirst { it.first.id == track.id }.coerceAtLeast(0)
            val mediaItems = resolvedPairs.map { (resolved, isLocal) ->
                resolved.toMediaItem(quality, localAvailable = isLocal)
            }
            ctrl.setMediaItems(mediaItems, startIdx, 0L)
            ctrl.prepare()
            ctrl.play()
            libraryRepository.markTrackPlayed(resolvedPairs[startIdx].first)
            syncFromController()
        }
    }

    fun togglePlayPause() {
        val ctrl = mediaController ?: return
        if (ctrl.isPlaying) ctrl.pause() else ctrl.play()
    }

    fun skipNext() {
        val ctrl = mediaController ?: return
        if (ctrl.hasNextMediaItem()) ctrl.seekToNextMediaItem()
    }

    fun skipPrevious() {
        val ctrl = mediaController ?: return
        if (ctrl.currentPosition > 3500L) {
            ctrl.seekTo(0L)
        } else if (ctrl.hasPreviousMediaItem()) {
            ctrl.seekToPreviousMediaItem()
        } else {
            ctrl.seekTo(0L)
        }
    }

    fun seekTo(positionMs: Long) {
        mediaController?.seekTo(positionMs.coerceAtLeast(0L))
        _playback.update { it.copy(positionMs = positionMs.coerceAtLeast(0L)) }
    }

    fun seekRelative(deltaMs: Long) {
        val ctrl = mediaController ?: return
        val maxDur = ctrl.duration.takeIf { it > 0L } ?: Long.MAX_VALUE
        val target = (ctrl.currentPosition + deltaMs).coerceIn(0L, maxDur)
        ctrl.seekTo(target)
        _playback.update { it.copy(positionMs = target) }
    }

    fun jumpToQueueIndex(index: Int) {
        val ctrl = mediaController ?: return
        if (index in 0 until ctrl.mediaItemCount) {
            ctrl.seekToDefaultPosition(index)
            ctrl.play()
        }
    }

    fun removeFromQueue(index: Int) {
        val ctrl = mediaController ?: return
        if (index in 0 until ctrl.mediaItemCount && ctrl.mediaItemCount > 1) {
            ctrl.removeMediaItem(index)
            syncFromController()
        }
    }

    fun moveQueueItem(fromIndex: Int, toIndex: Int) {
        val ctrl = mediaController ?: return
        if (fromIndex in 0 until ctrl.mediaItemCount && toIndex in 0 until ctrl.mediaItemCount && fromIndex != toIndex) {
            ctrl.moveMediaItem(fromIndex, toIndex)
            syncFromController()
        }
    }

    fun toggleShuffle() {
        val ctrl = mediaController ?: return
        ctrl.shuffleModeEnabled = !ctrl.shuffleModeEnabled
        syncFromController()
    }

    fun cycleRepeatMode() {
        val ctrl = mediaController ?: return
        val next = when (ctrl.repeatMode) {
            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
            Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
            else -> Player.REPEAT_MODE_OFF
        }
        ctrl.repeatMode = next
        syncFromController()
    }

    fun setPlaybackSpeed(speed: Float) {
        val clamped = speed.coerceIn(0.75f, 2.0f)
        mediaController?.playbackParameters = PlaybackParameters(clamped)
        viewModelScope.launch {
            if (_playback.value.currentTrack?.isPodcast == true) {
                userPreferences.setPodcastSpeed(clamped)
            }
        }
        syncFromController()
    }

    fun setSleepTimer(minutes: Int) {
        val ctrl = mediaController ?: return
        val args = Bundle().apply { putInt(PlaybackService.EXTRA_SLEEP_MINUTES, minutes) }
        ctrl.sendCustomCommand(SessionCommand(PlaybackService.ACTION_SET_SLEEP_TIMER, Bundle.EMPTY), args)
        val msg = if (minutes > 0) "تایمر خواب روی $minutes دقیقه تنظیم شد" else "تایمر خواب خاموش شد"
        _messages.tryEmit(msg)
    }

    // ---- Library, Downloads, Lyrics & Settings ----

    fun toggleFavorite(track: Track) {
        viewModelScope.launch {
            val added = libraryRepository.toggleFavorite(track)
            _messages.tryEmit(if (added) "به نشان‌شده‌ها اضافه شد" else "از نشان‌شده‌ها حذف شد")
        }
    }

    fun downloadTrack(track: Track) {
        downloadEngine.downloadSingleTrack(track, preferences.value.quality)
    }

    fun downloadTracksAsZip(tracks: List<Track>) {
        downloadEngine.downloadBatchZip(tracks, preferences.value.quality)
    }

    fun removeDownload(track: Track) {
        viewModelScope.launch {
            libraryRepository.removeDownload(track)
            _messages.tryEmit("فایل آفلاین «${track.title}» حذف شد")
        }
    }

    fun createPlaylist(name: String, initialTrack: Track? = null) {
        if (name.isBlank()) return
        viewModelScope.launch {
            val id = libraryRepository.createPlaylist(name)
            if (initialTrack != null) {
                libraryRepository.addTrackToPlaylist(id, initialTrack)
                _messages.tryEmit("پلی‌لیست «$name» ساخته و قطعه اضافه شد")
            } else {
                _messages.tryEmit("پلی‌لیست «$name» ساخته شد")
            }
        }
    }

    fun deletePlaylist(playlistId: Long) {
        viewModelScope.launch {
            libraryRepository.deletePlaylist(playlistId)
            _messages.tryEmit("پلی‌لیست حذف شد")
        }
    }

    fun addTrackToPlaylist(playlistId: Long, track: Track) {
        viewModelScope.launch {
            libraryRepository.addTrackToPlaylist(playlistId, track)
            _messages.tryEmit("به پلی‌لیست اضافه شد")
        }
    }

    fun removeTrackFromPlaylist(playlistId: Long, trackId: String) {
        viewModelScope.launch {
            libraryRepository.removeTrackFromPlaylist(playlistId, trackId)
        }
    }

    fun openLyrics(track: Track) {
        _lyrics.value = LyricsUiState(track = track, text = track.lyric, isLoading = track.lyric.isBlank())
        if (track.lyric.isBlank()) {
            viewModelScope.launch {
                val cached = libraryRepository.getTrackById(track.id)?.lyric.orEmpty()
                if (cached.isNotBlank()) {
                    _lyrics.value = LyricsUiState(track = track, text = cached, isLoading = false)
                } else {
                    val fetched = MusicRepository.fetchLyrics(track)
                    if (fetched.isNotBlank()) {
                        libraryRepository.saveLyric(track.id, fetched)
                    }
                    _lyrics.value = LyricsUiState(track = track, text = fetched, isLoading = false)
                }
            }
        }
    }

    fun closeLyrics() {
        _lyrics.value = LyricsUiState()
    }

    fun setQuality(quality: AudioQuality) {
        viewModelScope.launch {
            userPreferences.setQuality(quality)
            _messages.tryEmit("کیفیت روی ${quality.kbps} kbps تنظیم شد")
        }
    }

    fun setThemeMode(mode: AppThemeMode) {
        viewModelScope.launch {
            userPreferences.setThemeMode(mode)
        }
    }

    fun setEqPreset(preset: EqPreset) {
        viewModelScope.launch {
            userPreferences.setEqPreset(preset)
        }
    }

    fun setBassBoost(strength: Int) {
        viewModelScope.launch {
            userPreferences.setBassBoostStrength(strength)
        }
    }

    fun refreshCacheUsage() {
        viewModelScope.launch {
            val bytes = withContext(Dispatchers.IO) { MediaCacheManager.getCacheUsageBytes(appContext) }
            _cacheUsageBytes.value = bytes
        }
    }

    fun clearAudioCache() {
        viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) { MediaCacheManager.clearCache(appContext) }
            refreshCacheUsage()
            _messages.tryEmit(if (ok) "کش صوتی با موفقیت پاک‌سازی شد" else "خطا در پاک‌سازی کش")
        }
    }

    fun showMessage(msg: String) {
        _messages.tryEmit(msg)
    }

    override fun onCleared() {
        progressJob?.cancel()
        mediaController?.removeListener(playerListener)
        controllerFuture?.let { MediaController.releaseFuture(it) }
        super.onCleared()
    }
}
