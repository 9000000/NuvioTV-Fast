package com.nuvio.tv.ui.components

import android.content.Context
import android.graphics.PixelFormat
import android.media.MediaPlayer
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.os.Process
import android.util.Log
import android.view.SurfaceControl
import android.view.SurfaceHolder
import android.view.SurfaceView
import android.view.View
import androidx.annotation.DrawableRes
import androidx.annotation.RawRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.EaseOutCubic
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.nuvio.tv.R
import com.nuvio.tv.ui.theme.NuvioTheme
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

private const val CRYSTAL_VIDEO_MAX_TIMEOUT_MS = 5000L
private const val CRYSTAL_WINDOW_ENTER_TIMEOUT_MS = 500L
private const val CRYSTAL_SURFACE_FADE_OUT_MS = 280f
private const val CRYSTAL_SURFACE_DETACH_WAIT_MS = 150L
private const val CRYSTAL_3D_DURATION_MS = 1650
private const val CRYSTAL_3D_OPENING_HOLD_MS = 120L
private const val CRYSTAL_CAMERA_DISTANCE_FACTOR = 12f
private const val CRYSTAL_EMERGE_END = 0.34f
private const val CRYSTAL_SLIDE_START = 0.30f
private const val CRYSTAL_SLIDE_END = 0.68f
private const val CRYSTAL_SWEEP_START = 0.56f
private const val CRYSTAL_SWEEP_END = 0.96f

private val CrystalEmblemSize = 276.dp
private val CrystalWordmarkHeight = 76.dp
private val CrystalEmblemSlideX = 152.dp
private val CrystalWordmarkTargetX = 86.dp
private val CrystalWordmarkStartX = 148.dp
private val CrystalSpinnerOffset = 124.dp

internal enum class CrystalSplashStyle(
    val attrValue: Int,
    @param:RawRes val videoRes: Int
) {
    PRISM(1, R.raw.splash_crystal_3d),
    GOLD(2, R.raw.splash_crystal_gold_3d),
    GOLD_ECLIPSE(3, R.raw.splash_gold_eclipse);

    companion object {
        fun fromAttrValue(value: Int): CrystalSplashStyle? =
            entries.firstOrNull { it.attrValue == value }
    }
}

private data class Crystal3DPalette(
    @param:DrawableRes val emblemRes: Int,
    val backgroundOuter: Color,
    val backgroundCenter: Color,
    val primaryGlow: Color,
    val secondaryGlow: Color,
    val wordmarkTint: Color,
    val wordmarkDepthColor: Color,
    val sweepStops: Array<Pair<Float, Color>>,
    val particleTints: List<Color>
)

private val Prism3DPalette = Crystal3DPalette(
    emblemRes = R.drawable.ic_splash_logo_crystal,
    backgroundOuter = Color(0xFF020307),
    backgroundCenter = Color(0xFF101833),
    primaryGlow = Color(0xFF5AEBFF),
    secondaryGlow = Color(0xFFC77CFF),
    wordmarkTint = Color(0xFFF3FAFF),
    wordmarkDepthColor = Color(0x665CD6FF),
    sweepStops = arrayOf(
        0.00f to Color.Transparent,
        0.28f to Color(0x285EEBFF),
        0.48f to Color(0x66FFFFFF),
        0.62f to Color(0x3CD580FF),
        0.82f to Color(0x1C7BB2FF),
        1.00f to Color.Transparent
    ),
    particleTints = listOf(
        Color(0xFFBDF9FF),
        Color(0xFFE7C8FF),
        Color(0xFFFFFFFF),
        Color(0xFF8CD8FF)
    )
)

private val Gold3DPalette = Crystal3DPalette(
    emblemRes = R.drawable.ic_splash_logo_crystal_gold,
    backgroundOuter = Color(0xFF040301),
    backgroundCenter = Color(0xFF23190B),
    primaryGlow = Color(0xFFFFD86B),
    secondaryGlow = Color(0xFFE89B35),
    wordmarkTint = Color(0xFFFFF6DE),
    wordmarkDepthColor = Color(0x6CE6A83A),
    sweepStops = arrayOf(
        0.00f to Color.Transparent,
        0.28f to Color(0x2AFFD86B),
        0.48f to Color(0x6CFFFDF0),
        0.62f to Color(0x3EFFAE42),
        0.82f to Color(0x1EE0A43E),
        1.00f to Color.Transparent
    ),
    particleTints = listOf(
        Color(0xFFFFF3C4),
        Color(0xFFFFDA75),
        Color(0xFFFFFFFF),
        Color(0xFFFFC15E)
    )
)

private val GoldEclipse3DPalette = Crystal3DPalette(
    emblemRes = R.drawable.ic_splash_logo_gold_eclipse,
    backgroundOuter = Color(0xFF040302),
    backgroundCenter = Color(0xFF211606),
    primaryGlow = Color(0xFFFFC038),
    secondaryGlow = Color(0xFFE67E17),
    wordmarkTint = Color(0xFFFFF3CE),
    wordmarkDepthColor = Color(0x70E68E1E),
    sweepStops = arrayOf(
        0.00f to Color.Transparent,
        0.28f to Color(0x2EFFC038),
        0.48f to Color(0x72FFF6D6),
        0.62f to Color(0x42FF9526),
        0.82f to Color(0x20D67E1A),
        1.00f to Color.Transparent
    ),
    particleTints = listOf(
        Color(0xFFFFF4CC),
        Color(0xFFFFC742),
        Color(0xFFFFFFFF),
        Color(0xFFFA9824)
    )
)

private data class Crystal3DParticleSpec(
    val angleRad: Float,
    val maxRadiusFraction: Float,
    val baseSizeDp: Float,
    val depthFactor: Float,
    val startDelay: Float
)

private val Crystal3DParticles = listOf(
    Crystal3DParticleSpec(0.35f, 0.34f, 4.5f, 1.0f, 0.04f),
    Crystal3DParticleSpec(0.92f, 0.28f, 3.2f, 0.8f, 0.08f),
    Crystal3DParticleSpec(1.48f, 0.38f, 5.0f, 1.15f, 0.02f),
    Crystal3DParticleSpec(2.05f, 0.30f, 3.6f, 0.9f, 0.10f),
    Crystal3DParticleSpec(2.62f, 0.36f, 4.2f, 1.05f, 0.05f),
    Crystal3DParticleSpec(3.18f, 0.32f, 3.4f, 0.75f, 0.12f),
    Crystal3DParticleSpec(3.75f, 0.40f, 5.2f, 1.2f, 0.03f),
    Crystal3DParticleSpec(4.32f, 0.29f, 3.0f, 0.85f, 0.11f),
    Crystal3DParticleSpec(4.88f, 0.35f, 4.6f, 1.0f, 0.06f),
    Crystal3DParticleSpec(5.45f, 0.33f, 3.8f, 0.95f, 0.09f),
    Crystal3DParticleSpec(5.98f, 0.37f, 4.4f, 1.1f, 0.04f),
    Crystal3DParticleSpec(0.64f, 0.24f, 2.8f, 0.7f, 0.15f),
    Crystal3DParticleSpec(2.34f, 0.25f, 3.0f, 0.75f, 0.14f),
    Crystal3DParticleSpec(4.02f, 0.26f, 3.2f, 0.8f, 0.13f)
)

private data class Crystal3DGlintSpec(
    val offsetXFraction: Float,
    val offsetYFraction: Float,
    val radiusDp: Float,
    val peakProgress: Float,
    val windowWidth: Float
)

private val Crystal3DGlints = listOf(
    Crystal3DGlintSpec(-0.37f, -0.22f, 24f, 0.26f, 0.26f),
    Crystal3DGlintSpec(-0.18f, 0.00f, 28f, 0.48f, 0.28f),
    Crystal3DGlintSpec(-0.36f, 0.23f, 22f, 0.62f, 0.26f),
    Crystal3DGlintSpec(-0.26f, -0.14f, 20f, 0.76f, 0.24f),
    Crystal3DGlintSpec(0.06f, -0.11f, 24f, 0.74f, 0.26f),
    Crystal3DGlintSpec(0.41f, -0.12f, 28f, 0.85f, 0.26f)
)

/**
 * Plays the 3D/VFX splash MP4 using the platform hardware video decoder ([MediaPlayer] / MediaCodec)
 * on a dedicated [SurfaceView] above the Activity window (`setZOrderOnTop(true)`), keeping playback
 * completely isolated from cold-start Main Thread & Compose RenderThread work across Android 7–16.
 * Falls back cleanly to the GPU Compose 3D renderer if hardware video playback fails.
 */
@Composable
internal fun Crystal3DSplashAnimation(
    state: LaunchAnimationState,
    style: CrystalSplashStyle,
    fadingOut: Boolean = false,
    modifier: Modifier = Modifier
) {
    val palette = remember(style) {
        when (style) {
            CrystalSplashStyle.PRISM -> Prism3DPalette
            CrystalSplashStyle.GOLD -> Gold3DPalette
            CrystalSplashStyle.GOLD_ECLIPSE -> GoldEclipse3DPalette
        }
    }
    HardwareVideoSplash(
        state = state,
        videoResId = style.videoRes,
        backdropColor = palette.backgroundOuter,
        fadingOut = fadingOut,
        fallback = {
            LegacyComposeCrystal3DSplash(state = state, palette = palette, modifier = modifier)
        },
        modifier = modifier
    )
}

/**
 * Serializes all [MediaPlayer] Binder IPC calls onto a dedicated high-priority [HandlerThread]
 * so cold-start UI composition never blocks hardware video preparation, start, or teardown.
 */
private class HardwareSplashVideoController(
    context: Context,
    @param:RawRes private val videoResId: Int,
    private val onFirstFrame: () -> Unit,
    private val onFinished: () -> Unit,
    private val onFailed: () -> Unit
) : SurfaceHolder.Callback {

    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private val thread = HandlerThread("CrystalSplashVideo", Process.THREAD_PRIORITY_DISPLAY).apply { start() }
    private val handler = Handler(thread.looper)

    @Volatile
    private var released = false

    // Touched strictly on [handler].
    private var mediaPlayer: MediaPlayer? = null
    private var prepared = false
    private var prepareStarted = false
    private var playbackAllowed = false
    private var started = false
    private var completed = false
    private var failed = false

    init {
        handler.post(::initializePlayer)
    }

    private fun initializePlayer() {
        if (released) return
        var player: MediaPlayer? = null
        try {
            val afd = appContext.resources.openRawResourceFd(videoResId)
            if (afd == null) {
                reportFailure("openRawResourceFd returned null for res=$videoResId")
                return
            }
            val created = MediaPlayer()
            player = created
            try {
                // setDataSource MUST come first (Idle -> Initialized) before setVideoScalingMode/setVolume.
                created.setDataSource(afd.fileDescriptor, afd.startOffset, afd.length)
            } finally {
                runCatching { afd.close() }
            }
            created.isLooping = false
            created.setOnPreparedListener { mp ->
                handler.post {
                    if (released || failed) return@post
                    runCatching { mp.setVolume(0f, 0f) }
                    runCatching { mp.setVideoScalingMode(MediaPlayer.VIDEO_SCALING_MODE_SCALE_TO_FIT) }
                    prepared = true
                    Log.i(TAG, "Hardware splash prepared (${mp.videoWidth}x${mp.videoHeight}, ${mp.duration}ms)")
                    maybeStartPlayback()
                }
            }
            created.setOnInfoListener { _, what, _ ->
                if (what == MediaPlayer.MEDIA_INFO_VIDEO_RENDERING_START) {
                    Log.i(TAG, "Hardware splash first frame rendered")
                    mainHandler.post(onFirstFrame)
                }
                false
            }
            created.setOnCompletionListener {
                handler.post {
                    if (released || completed) return@post
                    completed = true
                    Log.i(TAG, "Hardware splash playback completed")
                    mainHandler.post(onFinished)
                }
            }
            created.setOnErrorListener { _, what, extra ->
                handler.post {
                    reportFailure("MediaPlayer error what=$what extra=$extra")
                }
                true
            }
            mediaPlayer = created
        } catch (t: Throwable) {
            if (mediaPlayer == null) {
                runCatching { player?.release() }
            }
            reportFailure("MediaPlayer init failed: ${t.message}", t)
        }
    }

    fun allowStart() {
        handler.post {
            if (released || failed) return@post
            playbackAllowed = true
            maybeStartPlayback()
        }
    }

    private fun maybeStartPlayback() {
        if (released || failed || started || !prepared || !playbackAllowed) return
        val player = mediaPlayer ?: return
        try {
            started = true
            player.start()
        } catch (t: Throwable) {
            reportFailure("MediaPlayer start failed: ${t.message}", t)
        }
    }

    override fun surfaceCreated(holder: SurfaceHolder) {
        handler.post {
            if (released || failed) return@post
            val player = mediaPlayer ?: return@post
            try {
                // Attach Surface before prepareAsync so Amlogic/MediaTek OMX codecs bind
                // directly to the zero-copy SurfaceFlinger hardware overlay buffer.
                player.setDisplay(holder)
                if (!prepareStarted) {
                    prepareStarted = true
                    player.prepareAsync()
                }
            } catch (t: Throwable) {
                reportFailure("MediaPlayer attach/prepareAsync failed: ${t.message}", t)
            }
        }
    }

    override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) = Unit

    override fun surfaceDestroyed(holder: SurfaceHolder) {
        if (!thread.isAlive) return
        val detached = CountDownLatch(1)
        val posted = runCatching {
            handler.post {
                try {
                    mediaPlayer?.setDisplay(null)
                } catch (_: Throwable) {
                } finally {
                    detached.countDown()
                }
            }
        }.getOrDefault(false)
        if (posted) {
            runCatching { detached.await(CRYSTAL_SURFACE_DETACH_WAIT_MS, TimeUnit.MILLISECONDS) }
        }
    }

    fun release() {
        if (released) return
        released = true
        handler.post {
            releasePlayerInternal()
            thread.quitSafely()
        }
    }

    private fun reportFailure(message: String, cause: Throwable? = null) {
        if (failed) return
        failed = true
        Log.w(TAG, message, cause)
        releasePlayerInternal()
        if (!released) {
            mainHandler.post(onFailed)
        }
    }

    private companion object {
        const val TAG = "CrystalSplashVideo"
    }

    private fun releasePlayerInternal() {
        val player = mediaPlayer ?: return
        mediaPlayer = null
        runCatching { player.setOnPreparedListener(null) }
        runCatching { player.setOnInfoListener(null) }
        runCatching { player.setOnCompletionListener(null) }
        runCatching { player.setOnErrorListener(null) }
        runCatching { player.setDisplay(null) }
        runCatching { if (player.isPlaying) player.stop() }
        runCatching { player.release() }
    }
}

@Composable
internal fun HardwareVideoSplash(
    state: LaunchAnimationState,
    @RawRes videoResId: Int,
    backdropColor: Color,
    fadingOut: Boolean,
    fallback: @Composable () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var firstFrameRendered by remember(state, videoResId) { mutableStateOf(false) }
    var playbackFailed by remember(state, videoResId) { mutableStateOf(false) }
    var hideSurfaceForLegacyFade by remember(state, videoResId) { mutableStateOf(false) }
    val surfaceViewRef = remember(state, videoResId) { arrayOfNulls<SurfaceView>(1) }
    val finishedSignal = remember(state, videoResId) { CompletableDeferred<Unit>() }

    if (playbackFailed) {
        fallback()
        return
    }

    val controller = remember(state, videoResId) {
        HardwareSplashVideoController(
            context = context.applicationContext,
            videoResId = videoResId,
            onFirstFrame = {
                firstFrameRendered = true
                state.firstFrameRendered.complete(Unit)
            },
            onFinished = {
                state.firstFrameRendered.complete(Unit)
                finishedSignal.complete(Unit)
                state.playing = false
            },
            onFailed = {
                state.firstFrameRendered.complete(Unit)
                finishedSignal.complete(Unit)
                playbackFailed = true
            }
        )
    }

    DisposableEffect(controller) {
        onDispose {
            val view = surfaceViewRef[0]
            surfaceViewRef[0] = null
            view?.visibility = View.GONE
            view?.holder?.removeCallback(controller)
            controller.release()
        }
    }

    LaunchedEffect(controller, state, lifecycle) {
        lifecycle.currentStateFlow.first { it == Lifecycle.State.RESUMED }
        // Start hardware video immediately once the first Compose frame binds the SurfaceView;
        // do not stall waiting for Android's window enter animation callback.
        withFrameNanos { }
        controller.allowStart()
        withTimeoutOrNull(CRYSTAL_VIDEO_MAX_TIMEOUT_MS) { finishedSignal.await() }
        state.firstFrameRendered.complete(Unit)
        if (!playbackFailed) {
            state.playing = false
        }
    }

    LaunchedEffect(fadingOut) {
        if (!fadingOut) return@LaunchedEffect
        val surfaceView = surfaceViewRef[0]
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && surfaceView != null) {
            val startNanos = withFrameNanos { it }
            while (true) {
                val nowNanos = withFrameNanos { it }
                val progress = ((nowNanos - startNanos) / 1_000_000f / CRYSTAL_SURFACE_FADE_OUT_MS).coerceIn(0f, 1f)
                val alpha = 1f - progress
                val sc = surfaceView.surfaceControl
                if (sc != null && sc.isValid) {
                    runCatching {
                        SurfaceControl.Transaction().setAlpha(sc, alpha).apply()
                    }
                }
                if (progress >= 1f) break
            }
            surfaceView.visibility = View.GONE
            surfaceView.holder.removeCallback(controller)
            controller.release()
        } else {
            // Android 7-9 (API 24-28): SurfaceView above the window cannot alpha-fade via SurfaceControl;
            // detach it immediately so StartupSplashOverlay's dark veil fades cleanly into Home.
            surfaceView?.visibility = View.GONE
            surfaceView?.holder?.removeCallback(controller)
            hideSurfaceForLegacyFade = true
            controller.release()
        }
    }

    // On API 29+ keep Compose transparent once the hardware surface is showing so SurfaceControl's
    // alpha fade reveals Home cleanly without double-darkening. On API 24-28 keep the matching
    // dark background behind SurfaceView so fadingOut reveals Home through a smooth dark veil.
    val drawComposeBackdrop = Build.VERSION.SDK_INT < Build.VERSION_CODES.Q || !firstFrameRendered
    Box(
        modifier = modifier
            .fillMaxSize()
            .then(if (drawComposeBackdrop) Modifier.background(backdropColor) else Modifier),
        contentAlignment = Alignment.Center
    ) {
        if (!hideSurfaceForLegacyFade) {
            AndroidView(
                factory = { viewContext ->
                    SurfaceView(viewContext).apply {
                        setZOrderOnTop(true)
                        holder.setFormat(PixelFormat.OPAQUE)
                        holder.addCallback(controller)
                        surfaceViewRef[0] = this
                    }
                },
                modifier = Modifier.fillMaxSize()
            )
        }
        AnimatedVisibility(
            visible = !state.playing && (!firstFrameRendered || hideSurfaceForLegacyFade),
            modifier = Modifier.offset(y = CrystalSpinnerOffset),
            enter = fadeIn(tween(delayMillis = 280))
        ) {
            LoadingIndicator(modifier = Modifier.size(NuvioTheme.spacing.xxxl))
        }
    }
}

@Composable
private fun LegacyComposeCrystal3DSplash(
    state: LaunchAnimationState,
    palette: Crystal3DPalette,
    modifier: Modifier = Modifier
) {
    val progress = remember(state) { Animatable(0f) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val ambientTransition = rememberInfiniteTransition(label = "crystal_3d_ambient")
    val ambientPulse by ambientTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2600, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "crystal_ambient_pulse"
    )

    LaunchedEffect(state, lifecycle) {
        lifecycle.currentStateFlow.first { it == Lifecycle.State.RESUMED }
        val opening = launch {
            withFrameNanos { }
            delay(CRYSTAL_3D_OPENING_HOLD_MS)
        }
        withTimeoutOrNull(CRYSTAL_WINDOW_ENTER_TIMEOUT_MS) { state.windowEntered.await() }
        opening.join()
        progress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = CRYSTAL_3D_DURATION_MS, easing = LinearEasing)
        )
        state.playing = false
    }

    val p = progress.value
    val density = LocalDensity.current
    val cameraDist = CRYSTAL_CAMERA_DISTANCE_FACTOR * density.density

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(palette.backgroundOuter),
        contentAlignment = Alignment.Center
    ) {
        Crystal3DBackdropCanvas(
            progress = p,
            ambientPulse = ambientPulse,
            palette = palette
        )
        Crystal3DWordmarkLayer(
            progress = p,
            cameraDistance = cameraDist,
            palette = palette
        )
        Crystal3DEmblemLayer(
            progress = p,
            cameraDistance = cameraDist,
            palette = palette
        )
        Crystal3DSpecularOverlay(
            progress = p,
            palette = palette
        )
        AnimatedVisibility(
            visible = !state.playing,
            modifier = Modifier.offset(y = CrystalSpinnerOffset),
            enter = fadeIn(tween(delayMillis = 320))
        ) {
            LoadingIndicator(modifier = Modifier.size(NuvioTheme.spacing.xxxl))
        }
    }
}

@Composable
private fun Crystal3DBackdropCanvas(
    progress: Float,
    ambientPulse: Float,
    palette: Crystal3DPalette
) {
    Canvas(modifier = Modifier.fillMaxSize()) {
        val center = Offset(size.width * 0.5f, size.height * 0.5f)
        val minDim = size.minDimension
        val bloomT = EaseOutCubic.transform((progress / 0.45f).coerceIn(0f, 1f))
        val haloRadius = minDim * (0.34f + 0.24f * bloomT + 0.03f * ambientPulse)

        drawRect(
            brush = Brush.radialGradient(
                colorStops = arrayOf(
                    0.0f to palette.backgroundCenter,
                    0.68f to palette.backgroundOuter,
                    1.0f to palette.backgroundOuter
                ),
                center = center,
                radius = minDim * 0.85f
            )
        )

        drawCircle(
            brush = Brush.radialGradient(
                colorStops = arrayOf(
                    0.0f to palette.primaryGlow.copy(alpha = 0.22f * bloomT),
                    0.45f to palette.secondaryGlow.copy(alpha = 0.13f * bloomT),
                    1.0f to Color.Transparent
                ),
                center = center,
                radius = haloRadius
            ),
            radius = haloRadius,
            center = center
        )

        Crystal3DParticles.forEachIndexed { idx, spec ->
            val local = ((progress - spec.startDelay) / 0.78f).coerceIn(0f, 1f)
            if (local > 0.01f && local < 0.99f) {
                val eased = EaseOutCubic.transform(local)
                val dist = minDim * spec.maxRadiusFraction * eased * spec.depthFactor
                val px = center.x + cos(spec.angleRad) * dist
                val py = center.y + sin(spec.angleRad) * dist * 0.72f
                val alpha = sin(local * PI.toFloat()).coerceIn(0f, 1f) * 0.75f
                val radiusPx = spec.baseSizeDp.dp.toPx() * (0.5f + 0.65f * eased)
                val tint = palette.particleTints[idx % palette.particleTints.size]
                drawCircle(
                    color = tint.copy(alpha = alpha),
                    radius = radiusPx,
                    center = Offset(px, py)
                )
            }
        }
    }
}

@Composable
private fun Crystal3DEmblemLayer(
    progress: Float,
    cameraDistance: Float,
    palette: Crystal3DPalette
) {
    val density = LocalDensity.current
    val slidePx = with(density) { CrystalEmblemSlideX.toPx() }

    val emergeT = EaseOutCubic.transform((progress / CRYSTAL_EMERGE_END).coerceIn(0f, 1f))
    val slideT = FastOutSlowInEasing.transform(
        ((progress - CRYSTAL_SLIDE_START) / (CRYSTAL_SLIDE_END - CRYSTAL_SLIDE_START)).coerceIn(0f, 1f)
    )

    val emergeScale = if (emergeT < 0.78f) {
        lerp(0.54f, 1.07f, emergeT / 0.78f)
    } else {
        lerp(1.07f, 1.0f, (emergeT - 0.78f) / 0.22f)
    }
    val spinRotY = if (emergeT < 0.75f) {
        lerp(-62f, 14f, emergeT / 0.75f)
    } else {
        lerp(14f, 0f, (emergeT - 0.75f) / 0.25f)
    }
    val slideBankY = -18f * sin(slideT * PI.toFloat())
    val spinRotX = lerp(20f, 0f, emergeT)
    val emblemAlpha = (progress / 0.14f).coerceIn(0f, 1f)

    Image(
        painter = painterResource(palette.emblemRes),
        contentDescription = stringResource(R.string.cd_nuvio_logo),
        modifier = Modifier
            .size(CrystalEmblemSize)
            .graphicsLayer {
                this.cameraDistance = cameraDistance
                translationX = -slidePx * slideT
                scaleX = emergeScale
                scaleY = emergeScale
                rotationY = spinRotY + slideBankY
                rotationX = spinRotX
                alpha = emblemAlpha
            },
        contentScale = ContentScale.Fit
    )
}

@Composable
private fun Crystal3DWordmarkLayer(
    progress: Float,
    cameraDistance: Float,
    palette: Crystal3DPalette
) {
    val revealRaw = ((progress - CRYSTAL_SLIDE_START) / (CRYSTAL_SLIDE_END - CRYSTAL_SLIDE_START))
        .coerceIn(0f, 1f)
    if (revealRaw <= 0.01f) return

    val density = LocalDensity.current
    val startX = with(density) { CrystalWordmarkStartX.toPx() }
    val targetX = with(density) { CrystalWordmarkTargetX.toPx() }
    val depthOffsetX = with(density) { 2.5.dp.toPx() }
    val depthOffsetY = with(density) { 3.dp.toPx() }
    val eased = EaseOutCubic.transform(revealRaw)

    val tx = lerp(startX, targetX, eased)
    val scale = lerp(0.84f, 1.0f, eased)
    val rotY = lerp(34f, 0f, eased)
    val rotX = lerp(10f, 0f, eased)
    val wordAlpha = (revealRaw / 0.45f).coerceIn(0f, 1f)

    Image(
        painter = painterResource(R.drawable.splash_wordmark_nuvio),
        contentDescription = null,
        colorFilter = ColorFilter.tint(palette.wordmarkDepthColor),
        modifier = Modifier
            .height(CrystalWordmarkHeight)
            .graphicsLayer {
                this.cameraDistance = cameraDistance
                translationX = tx + depthOffsetX
                translationY = depthOffsetY
                scaleX = scale
                scaleY = scale
                rotationY = rotY
                rotationX = rotX
                alpha = wordAlpha * 0.72f
            },
        contentScale = ContentScale.Fit
    )

    Image(
        painter = painterResource(R.drawable.splash_wordmark_nuvio),
        contentDescription = stringResource(R.string.cd_nuvio_logo),
        colorFilter = ColorFilter.tint(palette.wordmarkTint),
        modifier = Modifier
            .height(CrystalWordmarkHeight)
            .graphicsLayer {
                this.cameraDistance = cameraDistance
                translationX = tx
                scaleX = scale
                scaleY = scale
                rotationY = rotY
                rotationX = rotX
                alpha = wordAlpha
            },
        contentScale = ContentScale.Fit
    )
}

@Composable
private fun Crystal3DSpecularOverlay(
    progress: Float,
    palette: Crystal3DPalette
) {
    val starPath = remember { Path() }
    val lockupWidth = 468.dp
    val lockupHeight = 260.dp

    Canvas(modifier = Modifier.size(lockupWidth, lockupHeight)) {
        val w = size.width
        val h = size.height

        val sweepT = ((progress - CRYSTAL_SWEEP_START) / (CRYSTAL_SWEEP_END - CRYSTAL_SWEEP_START))
            .coerceIn(0f, 1f)
        if (sweepT > 0.01f && sweepT < 0.99f) {
            val bandW = w * 0.34f
            val startX = lerp(-bandW, w + bandW, FastOutSlowInEasing.transform(sweepT))
            drawRect(
                brush = Brush.linearGradient(
                    colorStops = palette.sweepStops,
                    start = Offset(startX, 0f),
                    end = Offset(startX + bandW, h)
                )
            )
        }

        Crystal3DGlints.forEachIndexed { idx, spec ->
            val dist = kotlin.math.abs(progress - spec.peakProgress)
            val half = spec.windowWidth * 0.5f
            if (dist < half) {
                val normalized = 1f - (dist / half)
                val intensity = sin(normalized * PI.toFloat() * 0.5f).let { it * it }
                val cx = w * (0.5f + spec.offsetXFraction)
                val cy = h * (0.5f + spec.offsetYFraction)
                val radiusPx = spec.radiusDp.dp.toPx() * (0.4f + 0.7f * intensity)
                val tint = palette.particleTints[idx % palette.particleTints.size]
                drawSplashDiamondGlint(
                    path = starPath,
                    center = Offset(cx, cy),
                    radius = radiusPx,
                    alpha = intensity,
                    angleDeg = (progress - spec.peakProgress) * 140f,
                    tint = tint
                )
            }
        }
    }
}

private fun DrawScope.drawSplashDiamondGlint(
    path: Path,
    center: Offset,
    radius: Float,
    alpha: Float,
    angleDeg: Float,
    tint: Color
) {
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(
                Color.White.copy(alpha = alpha * 0.72f),
                tint.copy(alpha = alpha * 0.32f),
                Color.Transparent
            ),
            center = center,
            radius = radius * 1.25f
        ),
        radius = radius * 1.25f,
        center = center
    )

    val inner = radius * 0.14f
    path.reset()
    path.moveTo(center.x, center.y - radius)
    path.lineTo(center.x + inner, center.y - inner)
    path.lineTo(center.x + radius, center.y)
    path.lineTo(center.x + inner, center.y + inner)
    path.lineTo(center.x, center.y + radius)
    path.lineTo(center.x - inner, center.y + inner)
    path.lineTo(center.x - radius, center.y)
    path.lineTo(center.x - inner, center.y - inner)
    path.close()

    rotate(degrees = angleDeg, pivot = center) {
        drawPath(path = path, color = tint.copy(alpha = alpha))
        drawCircle(
            color = Color.White.copy(alpha = alpha),
            radius = inner * 1.4f,
            center = center
        )
    }
}
