package com.pro.aifitnesstracker.data.workout

import android.content.Context
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.CacheWriter
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File

/**
 * Exercise videos are kept on disk once downloaded, so loops, later sets and later
 * workouts play from the phone instead of streaming the clip from S3 again.
 */
@OptIn(UnstableApi::class)
object ExerciseVideoCache {
    /** Lives in the cache folder, which Android trims when storage runs low; 200 MB holds plenty of clips. */
    private const val MaxBytes = 200L * 1024 * 1024

    @Volatile
    private var cache: SimpleCache? = null

    private fun cache(context: Context): SimpleCache = cache ?: synchronized(this) {
        cache ?: SimpleCache(
            File(context.applicationContext.cacheDir, "exercise_videos"),
            LeastRecentlyUsedCacheEvictor(MaxBytes),
            StandaloneDatabaseProvider(context.applicationContext)
        ).also { cache = it }
    }

    private fun dataSourceFactory(context: Context): CacheDataSource.Factory =
        CacheDataSource.Factory()
            .setCache(cache(context))
            .setUpstreamDataSourceFactory(
                DefaultHttpDataSource.Factory()
                    .setAllowCrossProtocolRedirects(true)
                    .setConnectTimeoutMs(15_000)
                    .setReadTimeoutMs(20_000)
            )
            .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)

    /**
     * A player that reads through the disk cache, starting as soon as ~1s is buffered.
     * It does not take audio focus, so the user's own music keeps playing during a workout,
     * and it pauses if headphones are unplugged instead of switching to the loudspeaker.
     */
    fun newPlayer(context: Context): ExoPlayer =
        ExoPlayer.Builder(context.applicationContext)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
                    .build(),
                /* handleAudioFocus = */ false
            )
            .setHandleAudioBecomingNoisy(true)
            .setMediaSourceFactory(DefaultMediaSourceFactory(dataSourceFactory(context)))
            .setLoadControl(
                DefaultLoadControl.Builder()
                    .setBufferDurationsMs(
                        /* minBufferMs = */ 15_000,
                        /* maxBufferMs = */ 60_000,
                        /* bufferForPlaybackMs = */ 1_000,
                        /* bufferForPlaybackAfterRebufferMs = */ 2_000
                    )
                    .build()
            )
            .build()

    /** Downloads [urls] into the cache one by one; already cached parts are skipped. */
    // ---- Background download queue ----
    // Runs app-wide (not tied to a screen), so a download started on the workout detail
    // screen keeps going after Start is tapped. It steps aside whenever a player is loading,
    // so the clip on screen never shares the (slow) connection with a background download.

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val pending = ArrayDeque<String>()
    private var worker: Job? = null

    @Volatile
    private var writer: CacheWriter? = null

    @Volatile
    private var playerLoading = false

    /** Downloads [urls] in this order, replacing whatever was queued before. */
    fun queue(context: Context, urls: List<String>) {
        synchronized(this) {
            pending.clear()
            pending.addAll(urls.distinct())
        }
        startWorker(context.applicationContext)
    }

    /** Called by the player: background downloads pause while it is loading video. */
    fun setPlayerLoading(context: Context, loading: Boolean) {
        playerLoading = loading
        if (loading) writer?.cancel() else startWorker(context.applicationContext)
    }

    private fun startWorker(app: Context) = synchronized(this) {
        if (worker?.isActive == true) return@synchronized
        worker = scope.launch {
            val factory = dataSourceFactory(app)
            while (isActive && !playerLoading) {
                val url = synchronized(this@ExerciseVideoCache) { pending.firstOrNull() } ?: break
                val job = CacheWriter(factory.createDataSource(), DataSpec(Uri.parse(url)), null, null)
                writer = job
                if (playerLoading) job.cancel()
                // Already cached bytes are skipped, so a paused download resumes where it stopped.
                val finished = runCatching { job.cache() }.isSuccess
                writer = null
                if (!finished && playerLoading) break // paused for the player; keep it queued
                // Done, or failed (e.g. offline): move on; the player streams it if needed.
                synchronized(this@ExerciseVideoCache) { pending.remove(url) }
            }
        }
    }
}
