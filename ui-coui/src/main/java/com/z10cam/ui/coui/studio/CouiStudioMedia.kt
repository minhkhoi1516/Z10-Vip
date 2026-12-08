package com.z10cam.ui.coui.studio

import android.app.WallpaperManager
import android.content.Context
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.graphics.SurfaceTexture
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.view.Surface
import android.view.TextureView
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.graphics.drawable.toBitmap
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.z10cam.core.model.StudioCustomization
import com.z10cam.core.util.MediaBackdropStore
import com.z10cam.core.util.UserActivityMonitor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.File

internal fun buildStudioColorMatrix(
    brightness: Float,
    contrast: Float,
    saturation: Float,
): ColorMatrix {
    val satMat = ColorMatrix().apply { setToSaturation(saturation.coerceIn(0f, 2f)) }
    val c = contrast.coerceIn(0.5f, 1.8f)
    val t = (-0.5f * c + 0.5f + brightness.coerceIn(-0.4f, 0.4f)) * 255f
    val conMat = ColorMatrix(
        floatArrayOf(
            c, 0f, 0f, 0f, t,
            0f, c, 0f, 0f, t,
            0f, 0f, c, 0f, t,
            0f, 0f, 0f, 1f, 0f,
        ),
    )
    satMat.timesAssign(conMat)
    return satMat
}

@Composable
fun rememberStudioFileBitmap(fileName: String): ImageBitmap? {
    val context = LocalContext.current
    var bitmap by remember(fileName) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(fileName) {
        if (fileName.isBlank()) {
            bitmap = null
            return@LaunchedEffect
        }
        bitmap = withContext(Dispatchers.IO) {
            runCatching {
                val f = MediaBackdropStore.resolveFile(context, fileName) ?: return@withContext null
                BitmapFactory.decodeFile(f.absolutePath)?.asImageBitmap()
            }.getOrNull()
        }
    }
    return bitmap
}

@Composable
fun rememberStudioTabBitmaps(customTabIcons: Map<Int, String>): Map<Int, ImageBitmap> {
    val context = LocalContext.current
    var result by remember { mutableStateOf<Map<Int, ImageBitmap>>(emptyMap()) }
    LaunchedEffect(customTabIcons) {
        if (customTabIcons.isEmpty()) {
            result = emptyMap()
            return@LaunchedEffect
        }
        result = withContext(Dispatchers.IO) {
            buildMap {
                for ((idx, name) in customTabIcons) {
                    val f = MediaBackdropStore.resolveFile(context, name) ?: continue
                    val bmp = runCatching {
                        BitmapFactory.decodeFile(f.absolutePath)?.asImageBitmap()
                    }.getOrNull()
                    if (bmp != null) put(idx, bmp)
                }
            }
        }
    }
    return result
}

@Composable
fun CouiStudioBackdropLayer(
    studio: StudioCustomization,
    isDark: Boolean,
    backdropActive: Boolean = false,
    modifier: Modifier = Modifier,
) {
    if (!studio.hasActiveBackground) return
    val context = LocalContext.current
    val colorFilter = remember(studio.bgBrightness, studio.bgContrast, studio.bgSaturation) {
        ColorFilter.colorMatrix(
            buildStudioColorMatrix(studio.bgBrightness, studio.bgContrast, studio.bgSaturation),
        )
    }
    val blurModifier = if (studio.bgBlurRadius > 0.5f) {
        Modifier.blur(studio.bgBlurRadius.coerceIn(0f, 40f).dp)
    } else {
        Modifier
    }

    Box(modifier = modifier.fillMaxSize()) {
        when (studio.bgMode) {
            1 -> {
                var sysBmp by remember { mutableStateOf<ImageBitmap?>(null) }
                LaunchedEffect(Unit) {
                    sysBmp = withContext(Dispatchers.IO) {
                        runCatching {
                            val wm = WallpaperManager.getInstance(context)
                            wm.fastDrawable?.toBitmap(720, 1440)?.asImageBitmap()
                        }.getOrNull()
                    }
                }
                sysBmp?.let { bmp ->
                    Image(
                        bitmap = bmp,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        colorFilter = colorFilter,
                        modifier = Modifier.fillMaxSize().then(blurModifier),
                    )
                }
            }

            2 -> {
                val bmp = rememberStudioFileBitmap(studio.bgImageFile)
                bmp?.let {
                    Image(
                        bitmap = it,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        colorFilter = colorFilter,
                        modifier = Modifier.fillMaxSize().then(blurModifier),
                    )
                }
            }

            3 -> {
                val videoFile = remember(studio.bgVideoFile) {
                    MediaBackdropStore.resolveFile(context, studio.bgVideoFile)
                }
                if (videoFile != null) {
                    StudioLoopingVideoSurface(
                        videoFile = videoFile,
                        muted = studio.bgVideoMuted,
                        fillCrop = studio.bgVideoScaleMode != 0,
                        speed = studio.bgVideoSpeed,
                        needsLocalBlurSync = studio.bgBlurRadius > 0.5f,
                        needsBackdropClock = backdropActive || studio.bgBlurRadius > 0.5f,
                        modifier = Modifier.fillMaxSize().then(blurModifier),
                    )
                }
            }
        }

        val dimBase = if (isDark) Color.Black else Color.White
        if (studio.bgDimAlpha > 0.01f) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(dimBase.copy(alpha = studio.bgDimAlpha.coerceIn(0f, 0.85f))),
            )
        }
    }
}

@Composable
fun CouiStudioHeroMediaLayer(
    studio: StudioCustomization,
    modifier: Modifier = Modifier,
) {
    if (!studio.hasActiveHeroMedia) return
    val context = LocalContext.current
    Box(modifier = modifier.fillMaxSize()) {
        when (studio.heroCardBgMode) {
            1 -> {
                val bmp = rememberStudioFileBitmap(studio.heroCardImageFile)
                bmp?.let {
                    Image(
                        bitmap = it,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }

            2 -> {
                val vf = remember(studio.heroCardVideoFile) {
                    MediaBackdropStore.resolveFile(context, studio.heroCardVideoFile)
                }
                if (vf != null) {
                    StudioLoopingVideoSurface(
                        videoFile = vf,
                        muted = true,
                        fillCrop = true,
                        speed = studio.heroCardVideoSpeed,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        }
        if (studio.heroCardDimAlpha > 0.01f) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = studio.heroCardDimAlpha.coerceIn(0f, 0.85f))),
            )
        }
    }
}

/**
 * Draw-phase invalidation clock ticked ONLY when glass backdrop or blur actually needs redrawing.
 * Throttled to ~12fps so HWUI/Vulkan blur never fights the main UI or Recents swipe animation.
 */
internal object CouiVideoFrameClock {
    private val tickState = mutableLongStateOf(0L)
    @Volatile
    private var lastNotifyMs: Long = 0L
    val frameTick: Long
        get() = tickState.longValue

    fun notifyFrame() {
        if (!UserActivityMonitor.isWindowFocused.value) return
        val now = android.os.SystemClock.uptimeMillis()
        if (now - lastNotifyMs < 80L) return
        lastNotifyMs = now
        tickState.longValue = tickState.longValue + 1L
    }
}

/**
 * Hardware-decoded MP4 video background using opaque TextureView + MediaPlayer.
 * Pauses IMMEDIATELY on window focus loss (swipe to Recents) and ON_PAUSE so BBKLauncher2
 * gets full GPU/CPU headroom during recents gestures with zero codec/Binder stalls.
 */
@Composable
internal fun StudioLoopingVideoSurface(
    videoFile: File,
    muted: Boolean,
    fillCrop: Boolean,
    speed: Float,
    needsLocalBlurSync: Boolean = false,
    needsBackdropClock: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val lifecycleOwner = LocalLifecycleOwner.current
    val playerHolder = remember(videoFile.absolutePath) { VideoPlayerHolder() }
    val windowFocused by UserActivityMonitor.isWindowFocused.collectAsState()
    var isResumed by remember(lifecycleOwner) {
        mutableStateOf(lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED))
    }

    LaunchedEffect(windowFocused, isResumed, videoFile.absolutePath) {
        if (windowFocused && isResumed) {
            playerHolder.resume()
        } else {
            playerHolder.pause()
        }
    }

    LaunchedEffect(muted, speed, videoFile.absolutePath) {
        playerHolder.updatePlayback(muted, speed)
    }

    DisposableEffect(lifecycleOwner, videoFile.absolutePath) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> {
                    isResumed = true
                    if (UserActivityMonitor.isWindowFocused.value) playerHolder.resume()
                }
                Lifecycle.Event.ON_PAUSE,
                Lifecycle.Event.ON_STOP -> {
                    isResumed = false
                    playerHolder.pause()
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            playerHolder.release()
        }
    }

    val viewModifier = if (needsLocalBlurSync) {
        modifier.drawWithContent {
            CouiVideoFrameClock.frameTick
            drawContent()
        }
    } else {
        modifier
    }

    AndroidView(
        modifier = viewModifier,
        factory = { ctx: Context ->
            TextureView(ctx).apply {
                isOpaque = true
                this.keepScreenOn = false
                surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                    override fun onSurfaceTextureAvailable(st: SurfaceTexture, w: Int, h: Int) {
                        playerHolder.attach(
                            tv = this@apply,
                            surf = Surface(st),
                            file = videoFile,
                            muted = muted,
                            fillCrop = fillCrop,
                            speed = speed,
                            shouldPlay = UserActivityMonitor.isWindowFocused.value &&
                                lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED),
                        )
                    }

                    override fun onSurfaceTextureSizeChanged(st: SurfaceTexture, w: Int, h: Int) {
                        playerHolder.applyScaleTransform(this@apply, fillCrop)
                    }

                    override fun onSurfaceTextureDestroyed(st: SurfaceTexture): Boolean {
                        playerHolder.release()
                        return true
                    }

                    override fun onSurfaceTextureUpdated(st: SurfaceTexture) {
                        if (playerHolder.notifyBackdropClock) {
                            CouiVideoFrameClock.notifyFrame()
                        }
                    }
                }
            }
        },
        update = { tv ->
            playerHolder.notifyBackdropClock = needsBackdropClock
            playerHolder.applyScaleTransform(tv, fillCrop)
            playerHolder.updatePlayback(muted, speed)
        },
    )
}

private class VideoPlayerHolder {
    private var mediaPlayer: MediaPlayer? = null
    private var surface: Surface? = null
    private var videoW: Int = 0
    private var videoH: Int = 0
    private var prepared = false
    private var desiredPlaying = true
    private var lastMuted: Boolean? = null
    private var lastSpeed: Float = 1f
    private var lastViewW: Int = -1
    private var lastViewH: Int = -1
    private var lastVideoW: Int = -1
    private var lastVideoH: Int = -1
    private var lastFillCrop: Boolean? = null
    private val transformMatrix = Matrix()
    @Volatile
    var notifyBackdropClock: Boolean = false

    fun attach(
        tv: TextureView,
        surf: Surface,
        file: File,
        muted: Boolean,
        fillCrop: Boolean,
        speed: Float,
        shouldPlay: Boolean,
    ) {
        release()
        surface = surf
        desiredPlaying = shouldPlay
        lastMuted = muted
        val targetSpeed = speed.coerceIn(0.25f, 2.5f)
        lastSpeed = targetSpeed
        runCatching {
            val mp = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MOVIE)
                        .build(),
                )
                setScreenOnWhilePlaying(false)
                setDataSource(file.absolutePath)
                setSurface(surf)
                isLooping = true
                val vol = if (muted) 0f else 0.75f
                setVolume(vol, vol)
                setOnVideoSizeChangedListener { _, w, h ->
                    videoW = w
                    videoH = h
                    applyScaleTransform(tv, fillCrop)
                }
                setOnPreparedListener { ready ->
                    prepared = true
                    if (kotlin.math.abs(lastSpeed - 1f) > 0.01f) {
                        runCatching {
                            ready.playbackParams = ready.playbackParams.setSpeed(lastSpeed)
                        }
                    }
                    if (desiredPlaying) {
                        ready.start()
                    }
                }
                setOnCompletionListener { done ->
                    if (desiredPlaying) {
                        runCatching {
                            done.seekTo(0)
                            done.start()
                        }
                    }
                }
                prepareAsync()
            }
            mediaPlayer = mp
        }
    }

    fun updatePlayback(muted: Boolean, speed: Float) {
        val mp = mediaPlayer ?: return
        val clampedSpeed = speed.coerceIn(0.25f, 2.5f)
        if (lastMuted != muted) {
            lastMuted = muted
            val vol = if (muted) 0f else 0.75f
            runCatching { mp.setVolume(vol, vol) }
        }
        if (prepared && kotlin.math.abs(clampedSpeed - lastSpeed) > 0.01f) {
            lastSpeed = clampedSpeed
            runCatching {
                mp.playbackParams = mp.playbackParams.setSpeed(clampedSpeed)
            }
        } else if (!prepared) {
            lastSpeed = clampedSpeed
        }
    }

    fun applyScaleTransform(tv: TextureView, fillCrop: Boolean) {
        val twInt = tv.width
        val thInt = tv.height
        if (videoW <= 0 || videoH <= 0 || twInt <= 0 || thInt <= 0) return
        if (twInt == lastViewW && thInt == lastViewH &&
            videoW == lastVideoW && videoH == lastVideoH &&
            lastFillCrop == fillCrop
        ) {
            return
        }
        lastViewW = twInt
        lastViewH = thInt
        lastVideoW = videoW
        lastVideoH = videoH
        lastFillCrop = fillCrop

        val vw = videoW.toFloat()
        val vh = videoH.toFloat()
        val tw = twInt.toFloat()
        val th = thInt.toFloat()
        val videoAspect = vw / vh
        val viewAspect = tw / th
        val sx: Float
        val sy: Float
        if (fillCrop) {
            if (videoAspect > viewAspect) {
                sx = videoAspect / viewAspect
                sy = 1f
            } else {
                sx = 1f
                sy = viewAspect / videoAspect
            }
        } else {
            if (videoAspect > viewAspect) {
                sx = 1f
                sy = viewAspect / videoAspect
            } else {
                sx = videoAspect / viewAspect
                sy = 1f
            }
        }
        transformMatrix.reset()
        transformMatrix.setScale(sx, sy, tw / 2f, th / 2f)
        tv.setTransform(transformMatrix)
    }

    fun pause() {
        desiredPlaying = false
        runCatching { if (prepared && mediaPlayer?.isPlaying == true) mediaPlayer?.pause() }
    }

    fun resume() {
        desiredPlaying = true
        runCatching { if (prepared && mediaPlayer?.isPlaying == false) mediaPlayer?.start() }
    }

    fun release() {
        prepared = false
        desiredPlaying = false
        lastMuted = null
        lastViewW = -1
        lastViewH = -1
        lastVideoW = -1
        lastVideoH = -1
        lastFillCrop = null
        runCatching { mediaPlayer?.stop() }
        runCatching { mediaPlayer?.release() }
        mediaPlayer = null
        runCatching { surface?.release() }
        surface = null
    }
}
