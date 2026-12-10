package com.pro.aifitnesstracker.ui.screens

import android.content.Context
import android.media.AudioManager
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import com.pro.aifitnesstracker.R
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import coil.imageLoader
import coil.request.CachePolicy
import coil.request.ImageRequest
import com.pro.aifitnesstracker.data.workout.ExerciseVideo
import com.pro.aifitnesstracker.data.workout.ExerciseVideoCache
import com.pro.aifitnesstracker.data.workout.ExerciseVideoRepository

/**
 * Starts downloading the thumbnails and demo videos of [exercises] in the background, in
 * workout order, so they are ready (or partly ready) by the time each exercise comes up.
 */
@Composable
internal fun PreloadExerciseMedia(exercises: List<Exercise>) {
    val context = LocalContext.current.applicationContext
    val names = exercises.map { it.name }
    LaunchedEffect(names) {
        val videos = ExerciseVideoRepository.videosFor(names)
        // Thumbnails are small, so fetch them first: they fill the screen while a video loads.
        // Only the download matters here (it lands in the disk cache); decode small and keep
        // the bitmaps out of the memory cache, which the screen's own images need.
        videos.mapNotNull { it.thumbnailUrl }.forEach { url ->
            context.imageLoader.enqueue(
                ImageRequest.Builder(context)
                    .data(url)
                    .size(256)
                    .memoryCachePolicy(CachePolicy.DISABLED)
                    .build()
            )
        }
        ExerciseVideoCache.queue(context, videos.map { it.videoUrl })
    }
}

/**
 * True when other sound (usually the user's own music) is already playing as the screen
 * opens. The demo video then stays silent instead of talking over it: the video player
 * does not pause other apps' audio. Checked once, before the workout's own beeps start.
 */
@Composable
internal fun rememberOtherAudioPlaying(): Boolean {
    val context = LocalContext.current
    return remember {
        (context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager)?.isMusicActive == true
    }
}

/** Backdrop behind the video, like a regular video player. */
private val VideoBg = Color(0xFF111111)

/**
 * The picture area above an exercise. With an uploaded demo video it is a real video
 * player filling the whole area (looping, running only while [playing]); without one, or
 * when the video can't be played, it shows the exercise's muscle map.
 */
@Composable
internal fun ExerciseMedia(
    exercise: Exercise?,
    playing: Boolean,
    modifier: Modifier = Modifier,
    /** Sound level of the demo video, 0f (silent) to 1f. */
    volume: Float = 1f,
    /** Told whether the muscle map is showing, so a screen can skip showing it twice. */
    onShowingMuscleMap: (Boolean) -> Unit = {}
) {
    // Remembered per exercise, but the last URL is kept while the next one is looked up so
    // the player is not torn down between sets or exercises.
    var video by remember { mutableStateOf<ExerciseVideo?>(null) }
    var lookedUp by remember { mutableStateOf(false) }
    LaunchedEffect(exercise?.name) {
        video = exercise?.let { ExerciseVideoRepository.videoFor(it.name) }
        lookedUp = true
    }

    // A clip that cannot be played (e.g. removed from storage) falls back to the image
    // instead of spinning forever.
    var failedUrl by remember { mutableStateOf<String?>(null) }

    val current = video
    val showVideo = current != null && current.videoUrl != failedUrl
    val currentOnShowingMap by rememberUpdatedState(onShowingMuscleMap)
    val showingMap = lookedUp && !showVideo && exercise != null
    LaunchedEffect(showingMap) { currentOnShowingMap(showingMap) }

    if (showVideo && current != null) {
        ExerciseVideoPlayer(
            video = current,
            playing = playing,
            volume = volume,
            onError = { failedUrl = current.videoUrl },
            modifier = modifier
        )
    } else {
        Box(modifier = modifier.background(ExercisePhotoBg)) {
            if (exercise != null) {
                // White card in the middle: the maps are drawn on white, and the player's
                // white buttons on the right stay readable on the lavender around it.
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 72.dp, vertical = 16.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color.White)
                        .padding(8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    ExerciseMuscleMap(exercise = exercise, modifier = Modifier.fillMaxSize())
                }
            }
            if (!lookedUp) {
                CircularProgressIndicator(
                    color = ExercisePhotoBg,
                    strokeWidth = 2.dp,
                    modifier = Modifier
                        .align(Alignment.Center)
                        .size(28.dp)
                )
            }
        }
    }
}

/**
 * The exercise's muscle picture, or the drawn diagram when it has none. The picture files
 * are several thousand pixels wide, so Coil decodes them at the size shown instead of in full.
 */
@Composable
internal fun ExerciseMuscleMap(exercise: Exercise, modifier: Modifier = Modifier) {
    val photo = WorkoutCatalog.photoFor(exercise)
    if (photo != null) {
        AsyncImage(
            model = photo,
            contentDescription = stringResource(R.string.muscle_map_description, exercise.name),
            contentScale = ContentScale.Fit,
            modifier = modifier
        )
    } else {
        MuscleDiagram(
            areas = exercise.focusAreas,
            highlight = WorkoutAccent,
            modifier = modifier
        )
    }
}

@OptIn(UnstableApi::class)
@Composable
private fun ExerciseVideoPlayer(
    video: ExerciseVideo,
    playing: Boolean,
    volume: Float,
    onError: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val url = video.videoUrl
    // One player for the whole screen; switching exercise only swaps the clip.
    val player = remember {
        ExerciseVideoCache.newPlayer(context).apply {
            repeatMode = Player.REPEAT_MODE_ONE
        }
    }
    val currentOnError by rememberUpdatedState(onError)
    var buffering by remember { mutableStateOf(true) }
    // Stop when the app goes to the background; carry on when it comes back.
    val lifecycleState by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    val visible = lifecycleState.isAtLeast(Lifecycle.State.STARTED)
    // The server's thumbnail covers the player until this clip's first frame is drawn.
    var firstFrameShown by remember(url) { mutableStateOf(false) }

    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(state: Int) {
                buffering = state == Player.STATE_BUFFERING || state == Player.STATE_IDLE
            }

            override fun onRenderedFirstFrame() {
                firstFrameShown = true
            }

            override fun onPlayerError(error: PlaybackException) {
                currentOnError()
            }

            // Background downloads give this player the whole connection while it loads.
            override fun onIsLoadingChanged(isLoading: Boolean) {
                ExerciseVideoCache.setPlayerLoading(context, isLoading)
            }
        }
        player.addListener(listener)
        onDispose {
            player.removeListener(listener)
            player.release()
            ExerciseVideoCache.setPlayerLoading(context, false)
        }
    }
    LaunchedEffect(url) {
        player.setMediaItem(MediaItem.fromUri(url))
        player.prepare()
    }
    LaunchedEffect(playing, visible) { player.playWhenReady = playing && visible }
    LaunchedEffect(volume) { player.volume = volume.coerceIn(0f, 1f) }

    Box(modifier = modifier.background(VideoBg)) {
        AndroidView(
            factory = { ctx ->
                // Inflated from XML because the TextureView surface can only be chosen there.
                // A SurfaceView punches through Compose and drew the video over titles and
                // other content, especially inside scrolling screens.
                (LayoutInflater.from(ctx).inflate(R.layout.exercise_player_view, null) as PlayerView).apply {
                    layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                    // Show the whole movement (no cropping of head or feet).
                    resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                    setShutterBackgroundColor(VideoBg.toArgb())
                    setBackgroundColor(VideoBg.toArgb())
                    this.player = player
                }
            },
            onRelease = { it.player = null },
            modifier = Modifier
                .fillMaxSize()
                .clipToBounds()
        )
        if (!firstFrameShown) {
            video.thumbnailUrl?.let { thumb ->
                AsyncImage(
                    model = thumb,
                    contentDescription = null,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
        if (buffering) {
            CircularProgressIndicator(
                color = Color.White,
                strokeWidth = 2.dp,
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(28.dp)
            )
        }
    }
}
