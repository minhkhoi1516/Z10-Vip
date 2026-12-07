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
                        keepScreenOn = studio.keepScreenOn,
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
 * Pure draw-phase invalidation clock ticked ONLY when TextureView delivers a new video frame.
 * Invalidates Compose GraphicsLayers (layerBackdrop & Modifier.blur) with ZERO recomposition so
 * background/hero videos never visually freeze during notifications, ADB taps, or idle windows.
 */
internal object CouiVideoFrameClock {
    private val tickState = mutableLongStateOf(0L)
    @Volatile
    private var lastNotifyMs: Long = 0L
    val frameTick: Long
        get() = tickState.longValue

    fun notifyFrame() {
        // Throttle full-screen Vulkan backdrop blur re-invalidation to ~24fps (TextureView stays native FPS)
        val now = android.os.SystemClock.uptimeMillis()
        if (now - lastNotifyMs < 40L) return
        lastNotifyMs = now
        tickState.longValue = tickState.longValue + 1L
    }
}

/**
 * Ultra-lightweight hardware-decoded MP4 video background using TextureView + MediaPlayer.
 * Automatically pauses on ON_STOP and releases on dispose -> ZERO background battery drain.
 */
@Composable
internal fun StudioLoopingVideoSurface(
    videoFile: File,
    muted: Boolean,
    fillCrop: Boolean,
    speed: Float,
    keepScreenOn: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val lifecycleOwner = LocalLifecycleOwner.current
    val playerHolder = remember(videoFile.absolutePath) { VideoPlayerHolder() }
    val lastTouchMs by UserActivityMonitor.lastInteractionElapsedMs.collectAsState()

    // Ensure playback resumes seamlessly whenever focus/interaction returns (e.g. after transient system overlay)
    LaunchedEffect(lastTouchMs, videoFile.absolutePath) {
        playerHolder.resume()
    }

    LaunchedEffect(muted, speed) {
        playerHolder.updatePlayback(muted, speed)
    }

    DisposableEffect(lifecycleOwner, videoFile.absolutePath) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> {
                    playerHolder.resume()
                }
                Lifecycle.Event.ON_PAUSE,
                Lifecycle.Event.ON_STOP -> playerHolder.pause()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            playerHolder.release()
        }
    }

    AndroidView(
        modifier = modifier.drawWithContent {
            CouiVideoFrameClock.frameTick
            drawContent()
        },
        factory = { ctx: Context ->
            TextureView(ctx).apply {
                isOpaque = false
                this.keepScreenOn = false
                surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                    override fun onSurfaceTextureAvailable(st: SurfaceTexture, w: Int, h: Int) {
                        playerHolder.attach(this@apply, Surface(st), videoFile, muted, fillCrop, speed)
                    }

                    override fun onSurfaceTextureSizeChanged(st: SurfaceTexture, w: Int, h: Int) {
                        playerHolder.applyScaleTransform(this@apply, fillCrop)
                    }

                    override fun onSurfaceTextureDestroyed(st: SurfaceTexture): Boolean {
                        playerHolder.release()
                        return true
                    }

                    override fun onSurfaceTextureUpdated(st: SurfaceTexture) {
                        this@apply.invalidate()
                        CouiVideoFrameClock.notifyFrame()
                    }
                }
            }
        },
        update = { tv ->
            tv.keepScreenOn = false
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

    fun attach(
        tv: TextureView,
        surf: Surface,
        file: File,
        muted: Boolean,
        fillCrop: Boolean,
        speed: Float,
    ) {
        release()
        surface = surf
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
                    runCatching {
                        ready.playbackParams = ready.playbackParams.setSpeed(speed.coerceIn(0.25f, 2.5f))
                    }
                    ready.start()
                }
                setOnCompletionListener { done ->
                    runCatching {
                        done.seekTo(0)
                        done.start()
                    }
                }
                prepareAsync()
            }
            mediaPlayer = mp
        }
    }

    fun updatePlayback(muted: Boolean, speed: Float) {
        val mp = mediaPlayer ?: return
        runCatching {
            val vol = if (muted) 0f else 0.75f
            mp.setVolume(vol, vol)
            if (prepared) {
                mp.playbackParams = mp.playbackParams.setSpeed(speed.coerceIn(0.25f, 2.5f))
            }
        }
    }

    fun applyScaleTransform(tv: TextureView, fillCrop: Boolean) {
        val vw = videoW.toFloat()
        val vh = videoH.toFloat()
        val tw = tv.width.toFloat()
        val th = tv.height.toFloat()
        if (vw <= 0f || vh <= 0f || tw <= 0f || th <= 0f) return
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
        val matrix = Matrix().apply {
            setScale(sx, sy, tw / 2f, th / 2f)
        }
        tv.setTransform(matrix)
    }

    fun pause() {
        runCatching { if (prepared && mediaPlayer?.isPlaying == true) mediaPlayer?.pause() }
    }

    fun resume() {
        runCatching { if (prepared && mediaPlayer?.isPlaying == false) mediaPlayer?.start() }
    }

    fun release() {
        prepared = false
        runCatching { mediaPlayer?.stop() }
        runCatching { mediaPlayer?.release() }
        mediaPlayer = null
        runCatching { surface?.release() }
        surface = null
    }
}
