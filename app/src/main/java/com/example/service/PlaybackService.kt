package com.example.service

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.net.wifi.WifiManager
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.session.CommandButton
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.LibraryResult
import androidx.media3.session.MediaLibraryService
import androidx.media3.session.MediaSession
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionResult
import com.example.MainActivity
import com.example.R
import com.example.cache.MediaCacheManager
import com.example.data.LibraryRepository
import com.example.data.MusicRepository
import com.example.data.local.UserPreferences
import com.example.data.model.AudioQuality
import com.google.common.collect.ImmutableList
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.SettableFuture
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import java.util.concurrent.ConcurrentHashMap

object PlaybackRuntimeState {
    private val _sleepTimerRemainingMs = MutableStateFlow(0L)
    val sleepTimerRemainingMs: StateFlow<Long> = _sleepTimerRemainingMs.asStateFlow()

    internal fun updateSleepRemaining(ms: Long) {
        _sleepTimerRemainingMs.value = ms.coerceAtLeast(0L)
    }
}

@OptIn(UnstableApi::class)
class PlaybackService : MediaLibraryService() {

    private var mediaSession: MediaLibrarySession? = null
    private lateinit var exoPlayer: ExoPlayer
    private lateinit var libraryRepository: LibraryRepository
    private lateinit var userPreferences: UserPreferences
    private val audioEffects = AudioEffectsController()

    private val serviceScope = CoroutineScope(Dispatchers.Main + SupervisorJob())
    private var sleepTimerJob: Job? = null

    private var wakeLock: PowerManager.WakeLock? = null
    private var wifiLock: WifiManager.WifiLock? = null
    private lateinit var prefs: SharedPreferences

    private var preferredQuality: AudioQuality = AudioQuality.Q128
    private var savedPodcastSpeed: Float = 1.0f

    private val categoryItemsCache = ConcurrentHashMap<String, List<MediaItem>>()
    private val searchResultsCache = ConcurrentHashMap<String, List<MediaItem>>()
    private val allKnownItemsMap = ConcurrentHashMap<String, MediaItem>()

    companion object {
        const val ROOT_ID = "[ROOT]"
        const val TAB_FEATURED_SONGS = "TAB_FEATURED_SONGS"
        const val TAB_PODCASTS = "TAB_PODCASTS"
        const val TAB_PODCAST_SHOWS = "TAB_PODCAST_SHOWS"
        const val TAB_FAVORITES = "TAB_FAVORITES"
        const val TAB_OFFLINE = "TAB_OFFLINE"

        const val LEGACY_ROOT_ID = "root_radio_javan"
        const val LEGACY_ID_FEATURED_SONGS = "root_featured_songs"
        const val LEGACY_ID_NEW_PODCASTS = "root_new_podcasts"

        const val ACTION_REWIND_10 = "ACTION_REWIND_10"
        const val ACTION_FORWARD_30 = "ACTION_FORWARD_30"
        const val ACTION_SET_SLEEP_TIMER = "ACTION_SET_SLEEP_TIMER"
        const val EXTRA_SLEEP_MINUTES = "sleep_minutes"

        private const val PREFS_NAME = "rj_playback_prefs"
        private const val KEY_LAST_MEDIA_ID = "last_media_id"
        private const val KEY_LAST_POSITION = "last_position"
        private const val KEY_LAST_INDEX = "last_index"
        private const val KEY_LAST_QUEUE_JSON = "last_queue_json"

        const val CHANNEL_ID = "radio_javan_playback_channel"
        private const val NETWORK_TIMEOUT_MS = 15_000L
    }

    override fun onCreate() {
        super.onCreate()
        prefs = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        libraryRepository = LibraryRepository(applicationContext)
        userPreferences = UserPreferences(applicationContext)

        createNotificationChannel()
        initLocks()
        initializePlayer()
        initializeSession()
        setupNotificationProvider()
        observeUserPreferences()
    }

    private fun observeUserPreferences() {
        serviceScope.launch {
            userPreferences.preferencesFlow.collectLatest { snap ->
                preferredQuality = snap.quality
                savedPodcastSpeed = snap.podcastSpeed
                audioEffects.attachToSession(
                    audioSessionId = exoPlayer.audioSessionId,
                    preset = snap.eqPreset,
                    bassStrength = snap.bassBoostStrength
                )
                applySpeedForCurrentItem(exoPlayer.currentMediaItem)
            }
        }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.app_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "پخش پس‌زمینه موزیک و پادکست RJ DL"
                setShowBadge(false)
            }
            val notificationManager = getSystemService(NotificationManager::class.java)
            notificationManager?.createNotificationChannel(channel)
        }
    }

    private fun initLocks() {
        try {
            val powerManager = getSystemService(Context.POWER_SERVICE) as? PowerManager
            wakeLock = powerManager?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "RJDL:PlaybackWakeLock")?.apply {
                setReferenceCounted(false)
            }
            val wifiManager = applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
            val wifiMode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                WifiManager.WIFI_MODE_FULL_LOW_LATENCY
            } else {
                @Suppress("DEPRECATION")
                WifiManager.WIFI_MODE_FULL_HIGH_PERF
            }
            wifiLock = wifiManager?.createWifiLock(wifiMode, "RJDL:PlaybackWifiLock")?.apply {
                setReferenceCounted(false)
            }
        } catch (_: Exception) {
        }
    }

    private fun acquireLocks() {
        try {
            if (wakeLock?.isHeld == false) wakeLock?.acquire(12 * 60 * 60 * 1000L)
            if (wifiLock?.isHeld == false) wifiLock?.acquire()
        } catch (_: Exception) {
        }
    }

    private fun releaseLocks() {
        try {
            if (wakeLock?.isHeld == true) wakeLock?.release()
            if (wifiLock?.isHeld == true) wifiLock?.release()
        } catch (_: Exception) {
        }
    }

    private fun initializePlayer() {
        val audioAttributes = AudioAttributes.Builder()
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .setUsage(C.USAGE_MEDIA)
            .build()

        val cacheDataSourceFactory = MediaCacheManager.createCacheDataSourceFactory(this)
        val mediaSourceFactory = DefaultMediaSourceFactory(cacheDataSourceFactory)

        exoPlayer = ExoPlayer.Builder(this)
            .setMediaSourceFactory(mediaSourceFactory)
            .setAudioAttributes(audioAttributes, /* handleAudioFocus= */ true)
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .build()

        exoPlayer.addListener(object : Player.Listener {
            override fun onAudioSessionIdChanged(audioSessionId: Int) {
                serviceScope.launch {
                    val snap = userPreferences.getSnapshot()
                    audioEffects.attachToSession(audioSessionId, snap.eqPreset, snap.bassBoostStrength)
                }
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                if (isPlaying) {
                    acquireLocks()
                } else {
                    releaseLocks()
                    savePlaybackState()
                }
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_ENDED || playbackState == Player.STATE_IDLE) {
                    releaseLocks()
                }
            }

            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                savePlaybackState()
                updateCustomPodcastLayout(mediaItem)
                applySpeedForCurrentItem(mediaItem)
            }
        })
    }

    private fun initializeSession() {
        val sessionActivityIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val sessionActivityPendingIntent = PendingIntent.getActivity(
            this,
            0,
            sessionActivityIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        // Direct ExoPlayer integration — eliminates the old Next/Prev broadcast loop
        mediaSession = MediaLibrarySession.Builder(this, exoPlayer, LibrarySessionCallback())
            .setSessionActivity(sessionActivityPendingIntent)
            .build()
    }

    private fun setupNotificationProvider() {
        val notificationProvider = DefaultMediaNotificationProvider.Builder(this)
            .setChannelId(CHANNEL_ID)
            .setChannelName(R.string.app_name)
            .build()
        setMediaNotificationProvider(notificationProvider)
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaLibrarySession? = mediaSession

    private fun applySpeedForCurrentItem(mediaItem: MediaItem?) {
        val isPodcast = isPodcastItem(mediaItem)
        val targetSpeed = if (isPodcast) savedPodcastSpeed else 1.0f
        if (exoPlayer.playbackParameters.speed != targetSpeed) {
            exoPlayer.playbackParameters = PlaybackParameters(targetSpeed)
        }
    }

    private fun isPodcastItem(mediaItem: MediaItem?): Boolean {
        if (mediaItem == null) return false
        return mediaItem.mediaMetadata.mediaType == MediaMetadata.MEDIA_TYPE_PODCAST_EPISODE ||
            mediaItem.mediaMetadata.extras?.getString("track_type").equals("podcast", ignoreCase = true) ||
            mediaItem.mediaMetadata.artist?.contains("Podcast", ignoreCase = true) == true
    }

    private fun setSleepTimer(minutes: Int) {
        sleepTimerJob?.cancel()
        if (minutes <= 0) {
            exoPlayer.volume = 1.0f
            PlaybackRuntimeState.updateSleepRemaining(0L)
            return
        }
        val totalMs = minutes * 60_000L
        PlaybackRuntimeState.updateSleepRemaining(totalMs)
        sleepTimerJob = serviceScope.launch {
            var remaining = totalMs
            while (remaining > 0L) {
                delay(1000L)
                remaining = (remaining - 1000L).coerceAtLeast(0L)
                PlaybackRuntimeState.updateSleepRemaining(remaining)
                if (remaining in 1L..5000L) {
                    exoPlayer.volume = (remaining / 5000f).coerceIn(0.15f, 1f)
                }
            }
            exoPlayer.pause()
            exoPlayer.volume = 1.0f
            PlaybackRuntimeState.updateSleepRemaining(0L)
        }
    }

    private fun savePlaybackState() {
        try {
            val currentItem = exoPlayer.currentMediaItem ?: return
            val pos = exoPlayer.currentPosition
            val index = exoPlayer.currentMediaItemIndex

            val mediaIds = mutableListOf<String>()
            for (i in 0 until exoPlayer.mediaItemCount) {
                mediaIds.add(exoPlayer.getMediaItemAt(i).mediaId)
            }

            prefs.edit()
                .putString(KEY_LAST_MEDIA_ID, currentItem.mediaId)
                .putLong(KEY_LAST_POSITION, maxOf(0L, pos))
                .putInt(KEY_LAST_INDEX, index)
                .putString(KEY_LAST_QUEUE_JSON, JSONArray(mediaIds).toString())
                .apply()
        } catch (_: Exception) {
        }
    }

    private fun updateCustomPodcastLayout(mediaItem: MediaItem?) {
        val session = mediaSession ?: return
        if (isPodcastItem(mediaItem)) {
            val rewind10Button = CommandButton.Builder(CommandButton.ICON_SKIP_BACK_10)
                .setDisplayName("۱۰ ثانیه قبل")
                .setCustomIconResId(R.drawable.ic_replay_10)
                .setSessionCommand(SessionCommand(ACTION_REWIND_10, Bundle.EMPTY))
                .build()

            val forward30Button = CommandButton.Builder(CommandButton.ICON_SKIP_FORWARD_30)
                .setDisplayName("۳۰ ثانیه بعد")
                .setCustomIconResId(R.drawable.ic_forward_30)
                .setSessionCommand(SessionCommand(ACTION_FORWARD_30, Bundle.EMPTY))
                .build()

            session.setCustomLayout(ImmutableList.of(rewind10Button, forward30Button))
        } else {
            session.setCustomLayout(ImmutableList.of())
        }
    }

    override fun onDestroy() {
        sleepTimerJob?.cancel()
        PlaybackRuntimeState.updateSleepRemaining(0L)
        savePlaybackState()
        releaseLocks()
        audioEffects.release()
        mediaSession?.run {
            exoPlayer.release()
            release()
            mediaSession = null
        }
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        val p = mediaSession?.player
        if (p == null || !p.playWhenReady || p.mediaItemCount == 0 || p.playbackState == Player.STATE_ENDED) {
            stopSelf()
        }
    }

    private inner class LibrarySessionCallback : MediaLibrarySession.Callback {

        override fun onConnect(
            session: MediaSession,
            controller: MediaSession.ControllerInfo
        ): MediaSession.ConnectionResult {
            val connectionResult = super.onConnect(session, controller)
            val availablePlayerCommands = connectionResult.availablePlayerCommands.buildUpon()
                .add(Player.COMMAND_PLAY_PAUSE)
                .add(Player.COMMAND_PREPARE)
                .add(Player.COMMAND_STOP)
                .add(Player.COMMAND_SEEK_TO_DEFAULT_POSITION)
                .add(Player.COMMAND_SEEK_IN_CURRENT_MEDIA_ITEM)
                .add(Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM)
                .add(Player.COMMAND_SEEK_TO_PREVIOUS)
                .add(Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM)
                .add(Player.COMMAND_SEEK_TO_NEXT)
                .add(Player.COMMAND_SEEK_BACK)
                .add(Player.COMMAND_SEEK_FORWARD)
                .add(Player.COMMAND_SET_SPEED_AND_PITCH)
                .add(Player.COMMAND_SET_SHUFFLE_MODE)
                .add(Player.COMMAND_SET_REPEAT_MODE)
                .add(Player.COMMAND_GET_CURRENT_MEDIA_ITEM)
                .add(Player.COMMAND_GET_TIMELINE)
                .add(Player.COMMAND_GET_METADATA)
                .add(Player.COMMAND_CHANGE_MEDIA_ITEMS)
                .build()

            val availableSessionCommands = connectionResult.availableSessionCommands.buildUpon()
                .add(SessionCommand(ACTION_REWIND_10, Bundle.EMPTY))
                .add(SessionCommand(ACTION_FORWARD_30, Bundle.EMPTY))
                .add(SessionCommand(ACTION_SET_SLEEP_TIMER, Bundle.EMPTY))
                .build()

            return MediaSession.ConnectionResult.AcceptedResultBuilder(session)
                .setAvailablePlayerCommands(availablePlayerCommands)
                .setAvailableSessionCommands(availableSessionCommands)
                .build()
        }

        override fun onCustomCommand(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
            customCommand: SessionCommand,
            args: Bundle
        ): ListenableFuture<SessionResult> {
            when (customCommand.customAction) {
                ACTION_REWIND_10 -> {
                    exoPlayer.seekTo(maxOf(0L, exoPlayer.currentPosition - 10_000L))
                    return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
                }
                ACTION_FORWARD_30 -> {
                    val dur = if (exoPlayer.duration > 0) exoPlayer.duration else Long.MAX_VALUE
                    exoPlayer.seekTo(minOf(dur, exoPlayer.currentPosition + 30_000L))
                    return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
                }
                ACTION_SET_SLEEP_TIMER -> {
                    val minutes = args.getInt(EXTRA_SLEEP_MINUTES, 0)
                    setSleepTimer(minutes)
                    return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
                }
            }
            return super.onCustomCommand(session, controller, customCommand, args)
        }

        override fun onPlaybackResumption(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo
        ): ListenableFuture<MediaSession.MediaItemsWithStartPosition> {
            val future = SettableFuture.create<MediaSession.MediaItemsWithStartPosition>()
            serviceScope.launch {
                try {
                    val lastMediaId = prefs.getString(KEY_LAST_MEDIA_ID, null)
                    val lastPos = prefs.getLong(KEY_LAST_POSITION, 0L)
                    val lastIndex = prefs.getInt(KEY_LAST_INDEX, 0)
                    val lastQueueJson = prefs.getString(KEY_LAST_QUEUE_JSON, null)

                    if (!lastMediaId.isNullOrEmpty()) {
                        val fullQueue = findQueueContaining(lastMediaId)
                            ?: if (!lastQueueJson.isNullOrEmpty()) {
                                val arr = JSONArray(lastQueueJson)
                                (0 until arr.length()).mapNotNull { idx ->
                                    val id = arr.optString(idx)
                                    allKnownItemsMap[id] ?: libraryRepository.getTrackById(id)?.let { t ->
                                        val (resolved, isLocal) = libraryRepository.resolvePlayableTrack(t)
                                        resolved.toMediaItem(preferredQuality, isLocal)
                                    }
                                }
                            } else null

                        if (!fullQueue.isNullOrEmpty()) {
                            val resolvedIdx = fullQueue.indexOfFirst { it.mediaId == lastMediaId }
                                .let { if (it >= 0) it else lastIndex.coerceIn(0, fullQueue.size - 1) }
                            future.set(MediaSession.MediaItemsWithStartPosition(fullQueue, resolvedIdx, lastPos))
                            return@launch
                        }

                        val localTrack = libraryRepository.getTrackById(lastMediaId)
                        if (localTrack != null) {
                            val (resolved, isLocal) = libraryRepository.resolvePlayableTrack(localTrack)
                            future.set(
                                MediaSession.MediaItemsWithStartPosition(
                                    listOf(resolved.toMediaItem(preferredQuality, isLocal)),
                                    0,
                                    lastPos
                                )
                            )
                            return@launch
                        }

                        val remote = withTimeoutOrNull(NETWORK_TIMEOUT_MS) {
                            MusicRepository.getMediaItemById("song", lastMediaId, preferredQuality)
                                ?: MusicRepository.getMediaItemById("podcast", lastMediaId, preferredQuality)
                        }
                        if (remote != null) {
                            future.set(MediaSession.MediaItemsWithStartPosition(listOf(remote), 0, lastPos))
                            return@launch
                        }
                    }

                    val offlineFallback = libraryRepository.getDownloadedTracksOnce().map {
                        it.toMediaItem(preferredQuality, localAvailable = true)
                    }
                    val defaultSongs = offlineFallback.ifEmpty {
                        categoryItemsCache[TAB_FEATURED_SONGS]
                            ?: MusicRepository.getFeaturedSongMediaItems(preferredQuality)
                    }
                    future.set(MediaSession.MediaItemsWithStartPosition(defaultSongs, 0, 0L))
                } catch (_: Exception) {
                    future.set(MediaSession.MediaItemsWithStartPosition(emptyList(), 0, 0L))
                }
            }
            return future
        }

        override fun onGetLibraryRoot(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            params: LibraryParams?
        ): ListenableFuture<LibraryResult<MediaItem>> {
            val rootItem = createCategoryTabItem(
                id = ROOT_ID,
                title = getString(R.string.app_name),
                mediaType = MediaMetadata.MEDIA_TYPE_FOLDER_MIXED
            )
            return Futures.immediateFuture(LibraryResult.ofItem(rootItem, params))
        }

        override fun onGetChildren(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            parentId: String,
            page: Int,
            pageSize: Int,
            params: LibraryParams?
        ): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> {
            val future = SettableFuture.create<LibraryResult<ImmutableList<MediaItem>>>()

            when {
                parentId == ROOT_ID || parentId == LEGACY_ROOT_ID -> {
                    val rootItems = ImmutableList.of(
                        createCategoryTabItem(TAB_FEATURED_SONGS, getString(R.string.auto_tab_featured_songs), MediaMetadata.MEDIA_TYPE_FOLDER_ALBUMS),
                        createCategoryTabItem(TAB_PODCASTS, getString(R.string.auto_tab_new_podcasts), MediaMetadata.MEDIA_TYPE_FOLDER_PODCASTS),
                        createCategoryTabItem(TAB_PODCAST_SHOWS, getString(R.string.auto_tab_podcast_shows), MediaMetadata.MEDIA_TYPE_FOLDER_PODCASTS),
                        createCategoryTabItem(TAB_FAVORITES, getString(R.string.auto_tab_favorites), MediaMetadata.MEDIA_TYPE_FOLDER_PLAYLISTS),
                        createCategoryTabItem(TAB_OFFLINE, getString(R.string.auto_tab_offline), MediaMetadata.MEDIA_TYPE_FOLDER_ALBUMS)
                    )
                    future.set(LibraryResult.ofItemList(rootItems, params))
                }

                parentId == TAB_FEATURED_SONGS || parentId == LEGACY_ID_FEATURED_SONGS -> {
                    loadOrFetchCategory(TAB_FEATURED_SONGS, future, params) {
                        MusicRepository.getFeaturedSongMediaItems(preferredQuality)
                    }
                }

                parentId == TAB_PODCASTS || parentId == LEGACY_ID_NEW_PODCASTS -> {
                    loadOrFetchCategory(TAB_PODCASTS, future, params) {
                        MusicRepository.getNewPodcastMediaItems(preferredQuality)
                    }
                }

                parentId == TAB_PODCAST_SHOWS -> {
                    val shows = MusicRepository.getPodcastShowMediaItems()
                    categoryItemsCache[TAB_PODCAST_SHOWS] = shows
                    future.set(LibraryResult.ofItemList(ImmutableList.copyOf(shows), params))
                }

                parentId == TAB_FAVORITES -> {
                    serviceScope.launch {
                        val favs = libraryRepository.getFavoritesOnce().map { track ->
                            val (resolved, isLocal) = libraryRepository.resolvePlayableTrack(track)
                            resolved.toMediaItem(preferredQuality, isLocal)
                        }
                        categoryItemsCache[TAB_FAVORITES] = favs
                        favs.forEach { allKnownItemsMap[it.mediaId] = it }
                        future.set(LibraryResult.ofItemList(ImmutableList.copyOf(favs), params))
                    }
                }

                parentId == TAB_OFFLINE -> {
                    serviceScope.launch {
                        val offline = libraryRepository.getDownloadedTracksOnce().mapNotNull { track ->
                            val (resolved, isLocal) = libraryRepository.resolvePlayableTrack(track)
                            if (isLocal) resolved.toMediaItem(preferredQuality, true) else null
                        }
                        categoryItemsCache[TAB_OFFLINE] = offline
                        offline.forEach { allKnownItemsMap[it.mediaId] = it }
                        future.set(LibraryResult.ofItemList(ImmutableList.copyOf(offline), params))
                    }
                }

                parentId.startsWith("SHOW_") -> {
                    loadOrFetchCategory(parentId, future, params) {
                        MusicRepository.getPodcastShowEpisodeMediaItems(parentId, preferredQuality)
                    }
                }

                else -> future.set(LibraryResult.ofItemList(ImmutableList.of(), params))
            }

            return future
        }

        private fun loadOrFetchCategory(
            cacheKey: String,
            future: SettableFuture<LibraryResult<ImmutableList<MediaItem>>>,
            params: LibraryParams?,
            fetcher: suspend () -> List<MediaItem>
        ) {
            val cached = categoryItemsCache[cacheKey]
            if (!cached.isNullOrEmpty()) {
                future.set(LibraryResult.ofItemList(ImmutableList.copyOf(cached), params))
                return
            }
            serviceScope.launch {
                try {
                    val items = withTimeoutOrNull(NETWORK_TIMEOUT_MS) { fetcher() } ?: emptyList()
                    if (items.isNotEmpty()) {
                        categoryItemsCache[cacheKey] = items
                        items.forEach { allKnownItemsMap[it.mediaId] = it }
                    }
                    future.set(LibraryResult.ofItemList(ImmutableList.copyOf(items), params))
                } catch (_: Exception) {
                    future.set(LibraryResult.ofItemList(ImmutableList.of(), params))
                }
            }
        }

        override fun onSearch(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            query: String,
            params: LibraryParams?
        ): ListenableFuture<LibraryResult<Void>> {
            serviceScope.launch {
                try {
                    val results = withTimeoutOrNull(NETWORK_TIMEOUT_MS) {
                        MusicRepository.searchMediaItems(query, preferredQuality)
                    } ?: emptyList()
                    searchResultsCache[query] = results
                    results.forEach { allKnownItemsMap[it.mediaId] = it }
                    session.notifySearchResultChanged(browser, query, results.size, params)
                } catch (_: Exception) {
                    searchResultsCache[query] = emptyList()
                    session.notifySearchResultChanged(browser, query, 0, params)
                }
            }
            return Futures.immediateFuture(LibraryResult.ofVoid())
        }

        override fun onGetSearchResult(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            query: String,
            page: Int,
            pageSize: Int,
            params: LibraryParams?
        ): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> {
            val future = SettableFuture.create<LibraryResult<ImmutableList<MediaItem>>>()
            val cached = searchResultsCache[query]
            if (cached != null) {
                future.set(LibraryResult.ofItemList(ImmutableList.copyOf(cached), params))
            } else {
                serviceScope.launch {
                    val results = withTimeoutOrNull(NETWORK_TIMEOUT_MS) {
                        MusicRepository.searchMediaItems(query, preferredQuality)
                    } ?: emptyList()
                    searchResultsCache[query] = results
                    results.forEach { allKnownItemsMap[it.mediaId] = it }
                    future.set(LibraryResult.ofItemList(ImmutableList.copyOf(results), params))
                }
            }
            return future
        }

        override fun onGetItem(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            mediaId: String
        ): ListenableFuture<LibraryResult<MediaItem>> {
            val cached = allKnownItemsMap[mediaId]
            if (cached != null) {
                return Futures.immediateFuture(LibraryResult.ofItem(cached, null))
            }
            val future = SettableFuture.create<LibraryResult<MediaItem>>()
            serviceScope.launch {
                val local = libraryRepository.getTrackById(mediaId)
                if (local != null) {
                    val (resolved, isLocal) = libraryRepository.resolvePlayableTrack(local)
                    val item = resolved.toMediaItem(preferredQuality, isLocal)
                    allKnownItemsMap[mediaId] = item
                    future.set(LibraryResult.ofItem(item, null))
                    return@launch
                }
                val item = withTimeoutOrNull(NETWORK_TIMEOUT_MS) {
                    MusicRepository.getMediaItemById("song", mediaId, preferredQuality)
                        ?: MusicRepository.getMediaItemById("podcast", mediaId, preferredQuality)
                }
                if (item != null) {
                    allKnownItemsMap[mediaId] = item
                    future.set(LibraryResult.ofItem(item, null))
                } else {
                    future.set(LibraryResult.ofError(LibraryResult.RESULT_ERROR_BAD_VALUE))
                }
            }
            return future
        }

        override fun onSetMediaItems(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
            mediaItems: MutableList<MediaItem>,
            startIndex: Int,
            startPositionMs: Long
        ): ListenableFuture<MediaSession.MediaItemsWithStartPosition> {
            val future = SettableFuture.create<MediaSession.MediaItemsWithStartPosition>()
            serviceScope.launch {
                try {
                    if (mediaItems.size == 1 && mediaItems[0].localConfiguration?.uri == null) {
                        val clickedId = mediaItems[0].mediaId
                        val fullQueue = findQueueContaining(clickedId)
                        if (!fullQueue.isNullOrEmpty()) {
                            val idx = fullQueue.indexOfFirst { it.mediaId == clickedId }.coerceAtLeast(0)
                            future.set(MediaSession.MediaItemsWithStartPosition(fullQueue, idx, maxOf(0L, startPositionMs)))
                            return@launch
                        }
                    }
                    val resolvedItems = resolveMediaItemsList(mediaItems)
                    val safeIdx = startIndex.coerceIn(0, (resolvedItems.size - 1).coerceAtLeast(0))
                    future.set(MediaSession.MediaItemsWithStartPosition(resolvedItems, safeIdx, maxOf(0L, startPositionMs)))
                } catch (_: Exception) {
                    future.set(MediaSession.MediaItemsWithStartPosition(mediaItems, startIndex, startPositionMs))
                }
            }
            return future
        }

        override fun onAddMediaItems(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
            mediaItems: List<MediaItem>
        ): ListenableFuture<List<MediaItem>> {
            val future = SettableFuture.create<List<MediaItem>>()
            serviceScope.launch {
                try {
                    future.set(resolveMediaItemsList(mediaItems))
                } catch (_: Exception) {
                    future.set(mediaItems)
                }
            }
            return future
        }

        private suspend fun resolveMediaItemsList(items: List<MediaItem>): List<MediaItem> {
            return items.map { item ->
                val uri = item.localConfiguration?.uri ?: item.requestMetadata.mediaUri
                if (uri != null && uri.toString().isNotBlank()) {
                    allKnownItemsMap[item.mediaId] = item
                    item
                } else {
                    allKnownItemsMap[item.mediaId] ?: run {
                        val fetched = withTimeoutOrNull(NETWORK_TIMEOUT_MS) {
                            MusicRepository.resolveDirectMediaItem(item, preferredQuality)
                        }
                        fetched?.also { allKnownItemsMap[item.mediaId] = it } ?: item
                    }
                }
            }
        }

        private fun findQueueContaining(mediaId: String): List<MediaItem>? {
            categoryItemsCache.values.forEach { list ->
                if (list.any { it.mediaId == mediaId }) return list
            }
            searchResultsCache.values.forEach { list ->
                if (list.any { it.mediaId == mediaId }) return list
            }
            return null
        }
    }

    private fun createCategoryTabItem(id: String, title: String, mediaType: Int): MediaItem {
        val metadata = MediaMetadata.Builder()
            .setTitle(title)
            .setIsBrowsable(true)
            .setIsPlayable(false)
            .setMediaType(mediaType)
            .build()
        return MediaItem.Builder()
            .setMediaId(id)
            .setMediaMetadata(metadata)
            .build()
    }
}
