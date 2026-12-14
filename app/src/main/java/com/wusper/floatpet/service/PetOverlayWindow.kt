package com.wusper.floatpet.service

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.SurfaceTexture
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.GestureDetector
import android.view.Gravity
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.TextureView
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.ImageView
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import com.wusper.floatpet.data.MediaStorageHelper
import com.wusper.floatpet.model.MediaType
import com.wusper.floatpet.model.PetConfig
import com.wusper.floatpet.model.ResolutionPreset
import java.io.File
import kotlin.math.abs
import kotlin.math.roundToInt

class PetOverlayWindow(
    private val context: Context,
    private val windowManager: WindowManager,
    initialConfig: PetConfig,
    private val onTransformCommit: (petId: String, xPx: Int, yPx: Int, widthDp: Int, heightDp: Int) -> Unit,
    private val onTap: (petId: String) -> Unit,
    private val onDoubleTap: (petId: String) -> Unit,
    private val onLongPress: (petId: String) -> Unit,
) {
    private var config: PetConfig = initialConfig
    private val density = context.resources.displayMetrics.density
    private val handler = Handler(Looper.getMainLooper())

    private val container = FrameLayout(context).apply {
        setBackgroundColor(Color.TRANSPARENT)
        alpha = 1.0f
        isClickable = true
        isFocusable = false
    }

    private var imageView: ImageView? = null
    private var currentBitmap: Bitmap? = null
    private var textureView: TextureView? = null
    private var exoPlayer: ExoPlayer? = null
    private var loopDelayRunnable: Runnable? = null

    private var attached = false
    private val layoutParams = buildLayoutParams(initialConfig)

    private var currentMediaKey = ""

    private fun buildFlags(touchPassthrough: Boolean): Int {
        var flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
            WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED
        if (touchPassthrough) {
            flags = flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
        }
        return flags
    }

    private fun buildLayoutParams(cfg: PetConfig): WindowManager.LayoutParams {
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }
        return WindowManager.LayoutParams(
            (cfg.widthDp * density).roundToInt().coerceAtLeast(64),
            (cfg.heightDp * density).roundToInt().coerceAtLeast(64),
            type,
            buildFlags(cfg.touchPassthrough),
            PixelFormat.RGBA_8888,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = cfg.xPx
            y = cfg.yPx
            alpha = 1.0f
            dimAmount = 0f
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                // Anchor strictly to physical display coordinates; ignore status bar, nav bar, and IME shifts.
                fitInsetsTypes = 0
                layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
    }

    private fun applyMediaOpacity(opacity: Float) {
        val clamped = opacity.coerceIn(0.05f, 1.0f)
        // Keep root window & container at full 1.0f alpha so toggling FLAG_NOT_TOUCHABLE
        // never triggers double-layer or SurfaceFlinger alpha attenuation.
        layoutParams.alpha = 1.0f
        layoutParams.dimAmount = 0f
        container.alpha = 1.0f
        imageView?.imageAlpha = (clamped * 255f).roundToInt().coerceIn(13, 255)
        textureView?.alpha = clamped
    }

    @SuppressLint("ClickableViewAccessibility")
    fun attach() {
        if (attached) return
        setupTouchHandling()
        bindMedia(config)
        applyMediaOpacity(config.opacity)
        try {
            windowManager.addView(container, layoutParams)
            attached = true
        } catch (_: Exception) {
        }
    }

    fun update(newConfig: PetConfig) {
        val old = config
        config = newConfig

        layoutParams.flags = buildFlags(newConfig.touchPassthrough)
        layoutParams.x = newConfig.xPx
        layoutParams.y = newConfig.yPx
        layoutParams.width = (newConfig.widthDp * density).roundToInt().coerceAtLeast(64)
        layoutParams.height = (newConfig.heightDp * density).roundToInt().coerceAtLeast(64)
        layoutParams.alpha = 1.0f
        layoutParams.dimAmount = 0f

        applyMediaOpacity(newConfig.opacity)

        if (attached) {
            try {
                windowManager.updateViewLayout(container, layoutParams)
            } catch (_: Exception) {
            }
        }

        val mediaKey = "${newConfig.mediaPath}|${newConfig.mediaType}|${newConfig.resolution}"
        if (mediaKey != currentMediaKey) {
            bindMedia(newConfig)
            applyMediaOpacity(newConfig.opacity)
        } else if (newConfig.mediaType == MediaType.VIDEO) {
            applyVideoLoopAndVolume(newConfig, old)
        }
    }

    /**
     * Keeps the floating pet visible within current screen bounds after orientation
     * or multi-window changes without overwriting saved portrait/landscape preferences.
     */
    fun clampToDisplayBounds(screenWidthPx: Int, screenHeightPx: Int) {
        if (!attached || screenWidthPx <= 0 || screenHeightPx <= 0) return
        val maxX = (screenWidthPx - layoutParams.width).coerceAtLeast(0)
        val maxY = (screenHeightPx - layoutParams.height).coerceAtLeast(0)
        val clampedX = config.xPx.coerceIn(0, maxX)
        val clampedY = config.yPx.coerceIn(0, maxY)
        if (layoutParams.x != clampedX || layoutParams.y != clampedY) {
            layoutParams.x = clampedX
            layoutParams.y = clampedY
            try {
                windowManager.updateViewLayout(container, layoutParams)
            } catch (_: Exception) {
            }
        }
    }

    fun controlVideo(command: String) {
        val player = exoPlayer ?: return
        handler.post {
            when (command.lowercase()) {
                "play" -> player.play()
                "pause" -> player.pause()
                "restart" -> {
                    player.seekTo(0)
                    player.play()
                }
                else -> {
                    if (player.isPlaying) player.pause() else player.play()
                }
            }
        }
    }

    fun detach() {
        cancelLoopDelay()
        releaseMedia()
        if (attached) {
            try {
                windowManager.removeView(container)
            } catch (_: Exception) {
            }
            attached = false
        }
    }

    private fun bindMedia(cfg: PetConfig) {
        cancelLoopDelay()
        releaseMedia()
        container.removeAllViews()
        currentMediaKey = "${cfg.mediaPath}|${cfg.mediaType}|${cfg.resolution}"

        if (cfg.mediaPath.isBlank() || !File(cfg.mediaPath).exists()) return

        if (cfg.mediaType == MediaType.IMAGE) {
            val iv = ImageView(context).apply {
                scaleType = ImageView.ScaleType.FIT_CENTER
                setBackgroundColor(Color.TRANSPARENT)
                layoutParams = FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT,
                )
            }
            val bmp = MediaStorageHelper.decodeBitmapForResolution(cfg.mediaPath, cfg.resolution)
            currentBitmap = bmp
            iv.setImageBitmap(bmp)
            iv.imageAlpha = (cfg.opacity * 255f).roundToInt().coerceIn(13, 255)
            imageView = iv
            container.addView(iv)
        } else {
            val tv = TextureView(context).apply {
                isOpaque = false
                alpha = cfg.opacity
                layoutParams = FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT,
                )
            }
            textureView = tv
            container.addView(tv)

            val trackSelector = DefaultTrackSelector(context).apply {
                val paramsBuilder = buildUponParameters()
                when (cfg.resolution) {
                    ResolutionPreset.P720 -> paramsBuilder.setMaxVideoSize(1280, 720)
                    ResolutionPreset.P1080 -> paramsBuilder.setMaxVideoSize(1920, 1080)
                    ResolutionPreset.ORIGINAL -> paramsBuilder.clearVideoSizeConstraints()
                }
                setParameters(paramsBuilder)
            }

            val player = ExoPlayer.Builder(context)
                .setTrackSelector(trackSelector)
                .build()
            exoPlayer = player
            player.volume = if (cfg.videoMuted) 0f else 1f
            player.repeatMode = if (cfg.videoLoop && cfg.loopGapMs == 0) {
                Player.REPEAT_MODE_ONE
            } else {
                Player.REPEAT_MODE_OFF
            }
            player.addListener(object : Player.Listener {
                override fun onPlaybackStateChanged(playbackState: Int) {
                    if (playbackState == Player.STATE_ENDED && config.videoLoop && config.loopGapMs > 0) {
                        cancelLoopDelay()
                        textureView?.alpha = (config.opacity * 0.2f).coerceAtLeast(0.05f)
                        val runnable = Runnable {
                            textureView?.alpha = config.opacity
                            exoPlayer?.seekTo(0)
                            exoPlayer?.play()
                        }
                        loopDelayRunnable = runnable
                        handler.postDelayed(runnable, config.loopGapMs.toLong())
                    }
                }
            })

            tv.surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                override fun onSurfaceTextureAvailable(surface: SurfaceTexture, width: Int, height: Int) {
                    exoPlayer?.setVideoTextureView(tv)
                }

                override fun onSurfaceTextureSizeChanged(surface: SurfaceTexture, width: Int, height: Int) {}
                override fun onSurfaceTextureDestroyed(surface: SurfaceTexture): Boolean = true
                override fun onSurfaceTextureUpdated(surface: SurfaceTexture) {}
            }

            player.setVideoTextureView(tv)
            player.setMediaItem(MediaItem.fromUri(Uri.fromFile(File(cfg.mediaPath))))
            player.prepare()
            player.playWhenReady = true
        }
    }

    private fun applyVideoLoopAndVolume(newCfg: PetConfig, oldCfg: PetConfig) {
        val player = exoPlayer ?: return
        player.volume = if (newCfg.videoMuted) 0f else 1f
        if (newCfg.videoLoop != oldCfg.videoLoop || newCfg.loopGapMs != oldCfg.loopGapMs) {
            cancelLoopDelay()
            textureView?.alpha = newCfg.opacity
            player.repeatMode = if (newCfg.videoLoop && newCfg.loopGapMs == 0) {
                Player.REPEAT_MODE_ONE
            } else {
                Player.REPEAT_MODE_OFF
            }
            if (newCfg.videoLoop && player.playbackState == Player.STATE_ENDED) {
                player.seekTo(0)
                player.play()
            }
        }
    }

    private fun cancelLoopDelay() {
        loopDelayRunnable?.let { handler.removeCallbacks(it) }
        loopDelayRunnable = null
    }

    private fun releaseMedia() {
        exoPlayer?.release()
        exoPlayer = null
        textureView = null
        imageView = null
        currentBitmap?.recycle()
        currentBitmap = null
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun setupTouchHandling() {
        var startRawX = 0f
        var startRawY = 0f
        var startWinX = 0
        var startWinY = 0
        var dragging = false
        var scaling = false

        val gestureDetector = GestureDetector(
            context,
            object : GestureDetector.SimpleOnGestureListener() {
                override fun onSingleTapConfirmed(e: MotionEvent): Boolean {
                    onTap(config.id)
                    return true
                }

                override fun onDoubleTap(e: MotionEvent): Boolean {
                    onDoubleTap(config.id)
                    return true
                }

                override fun onLongPress(e: MotionEvent) {
                    if (!dragging && !scaling) {
                        onLongPress(config.id)
                    }
                }
            },
        )

        val scaleDetector = ScaleGestureDetector(
            context,
            object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
                override fun onScaleBegin(detector: ScaleGestureDetector): Boolean {
                    if (!config.allowDirectTransform) return false
                    scaling = true
                    return true
                }

                override fun onScale(detector: ScaleGestureDetector): Boolean {
                    if (!config.allowDirectTransform) return false
                    val factor = detector.scaleFactor
                    val minPx = (48 * density).roundToInt()
                    val maxPx = (720 * density).roundToInt()
                    val newW = (layoutParams.width * factor).roundToInt().coerceIn(minPx, maxPx)
                    val newH = (layoutParams.height * factor).roundToInt().coerceIn(minPx, maxPx)
                    layoutParams.width = newW
                    layoutParams.height = newH
                    if (attached) {
                        try {
                            windowManager.updateViewLayout(container, layoutParams)
                        } catch (_: Exception) {
                        }
                    }
                    return true
                }

                override fun onScaleEnd(detector: ScaleGestureDetector) {
                    scaling = false
                    commitCurrentBounds()
                }
            },
        )

        container.setOnTouchListener { _: View, event: MotionEvent ->
            if (config.touchPassthrough) return@setOnTouchListener false

            scaleDetector.onTouchEvent(event)
            gestureDetector.onTouchEvent(event)

            if (!config.allowDirectTransform) {
                return@setOnTouchListener true
            }

            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    startRawX = event.rawX
                    startRawY = event.rawY
                    startWinX = layoutParams.x
                    startWinY = layoutParams.y
                    dragging = false
                }
                MotionEvent.ACTION_MOVE -> {
                    if (!scaling && event.pointerCount == 1) {
                        val dx = (event.rawX - startRawX).roundToInt()
                        val dy = (event.rawY - startRawY).roundToInt()
                        if (!dragging && (abs(dx) > 8 || abs(dy) > 8)) {
                            dragging = true
                        }
                        if (dragging) {
                            layoutParams.x = startWinX + dx
                            layoutParams.y = startWinY + dy
                            if (attached) {
                                try {
                                    windowManager.updateViewLayout(container, layoutParams)
                                } catch (_: Exception) {
                                }
                            }
                        }
                    }
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    if (dragging) {
                        dragging = false
                        commitCurrentBounds()
                    }
                }
            }
            true
        }
    }

    private fun commitCurrentBounds() {
        val wDp = (layoutParams.width / density).roundToInt().coerceIn(48, 720)
        val hDp = (layoutParams.height / density).roundToInt().coerceIn(48, 720)
        onTransformCommit(config.id, layoutParams.x, layoutParams.y, wDp, hDp)
    }
}
