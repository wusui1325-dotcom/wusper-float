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
import com.wusper.floatpet.engine.CutoutProcessor
import com.wusper.floatpet.model.MediaType
import com.wusper.floatpet.model.PetConfig
import com.wusper.floatpet.model.ResolutionPreset
import java.io.File
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt

class PetOverlayWindow(
    private val context: Context,
    private val windowManager: WindowManager,
    initialConfig: PetConfig,
    val useAccessibilityOverlay: Boolean = false,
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
    private val layoutParams = buildLayoutParams(initialConfig, forceNotTouchable = false)

    private var currentMediaKey = ""

    // Irregular non-rectangular hitbox support for transparent/cutout images:
    // When hitBands is non-empty and touchPassthrough is false, the visual container
    // is FLAG_NOT_TOUCHABLE (so transparent blank areas pass touches straight through),
    // while lightweight invisible proxy strips cover ONLY the opaque silhouette bands.
    private var hitBands: List<CutoutProcessor.NormalizedBand> = emptyList()
    private var bitmapWidth: Int = 0
    private var bitmapHeight: Int = 0
    private val touchProxies = mutableListOf<Pair<View, WindowManager.LayoutParams>>()
    private var sharedTouchListener: View.OnTouchListener? = null

    private fun shouldUseIrregularHitbox(): Boolean =
        config.mediaType == MediaType.IMAGE && hitBands.isNotEmpty() && !config.touchPassthrough

    private fun resolveOverlayType(): Int = when {
        useAccessibilityOverlay -> WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.O -> WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        else -> @Suppress("DEPRECATION") WindowManager.LayoutParams.TYPE_PHONE
    }

    private fun buildFlags(notTouchable: Boolean): Int {
        var flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
            WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED
        if (notTouchable) {
            flags = flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
        }
        return flags
    }

    private fun buildLayoutParams(cfg: PetConfig, forceNotTouchable: Boolean): WindowManager.LayoutParams {
        return WindowManager.LayoutParams(
            (cfg.widthDp * density).roundToInt().coerceAtLeast(64),
            (cfg.heightDp * density).roundToInt().coerceAtLeast(64),
            resolveOverlayType(),
            buildFlags(cfg.touchPassthrough || forceNotTouchable),
            PixelFormat.RGBA_8888,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = cfg.xPx
            y = cfg.yPx
            alpha = 1.0f
            dimAmount = 0f
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                fitInsetsTypes = 0
                layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
    }

    private fun applyMediaOpacity(opacity: Float) {
        val clamped = opacity.coerceIn(0.05f, 1.0f)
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
        layoutParams.flags = buildFlags(config.touchPassthrough || shouldUseIrregularHitbox())
        try {
            windowManager.addView(container, layoutParams)
            attached = true
            rebuildTouchProxies()
        } catch (_: Exception) {
        }
    }

    fun update(newConfig: PetConfig) {
        val old = config
        config = newConfig

        val mediaKey = "${newConfig.mediaPath}|${newConfig.mediaType}|${newConfig.resolution}"
        val mediaChanged = mediaKey != currentMediaKey
        if (mediaChanged) {
            bindMedia(newConfig)
        } else if (newConfig.mediaType == MediaType.VIDEO) {
            applyVideoLoopAndVolume(newConfig, old)
        }

        layoutParams.flags = buildFlags(newConfig.touchPassthrough || shouldUseIrregularHitbox())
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
            if (mediaChanged || old.touchPassthrough != newConfig.touchPassthrough) {
                rebuildTouchProxies()
            } else {
                syncTouchProxyLayouts()
            }
        }
    }

    /**
     * Re-applies the exact saved physical coordinates after configuration or display
     * changes without clamping the pet inside screen edges.
     */
    fun reapplyPosition() {
        if (!attached) return
        layoutParams.x = config.xPx
        layoutParams.y = config.yPx
        try {
            windowManager.updateViewLayout(container, layoutParams)
        } catch (_: Exception) {
        }
        syncTouchProxyLayouts()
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
        detachTouchProxies()
        releaseMedia()
        if (attached) {
            try {
                windowManager.removeView(container)
            } catch (_: Exception) {
            }
            attached = false
        }
    }

    private fun detachTouchProxies() {
        for ((view, _) in touchProxies) {
            try {
                windowManager.removeView(view)
            } catch (_: Exception) {
            }
        }
        touchProxies.clear()
    }

    /**
     * Computes where the bitmap is drawn inside container under ImageView FIT_CENTER
     * and maps each normalized opaque band to exact screen coordinates.
     */
    private fun computeBandScreenRect(band: CutoutProcessor.NormalizedBand): IntArray {
        val cw = layoutParams.width.toFloat()
        val ch = layoutParams.height.toFloat()
        val bw = bitmapWidth.coerceAtLeast(1).toFloat()
        val bh = bitmapHeight.coerceAtLeast(1).toFloat()
        val fitScale = min(cw / bw, ch / bh)
        val drawnW = bw * fitScale
        val drawnH = bh * fitScale
        val offX = (cw - drawnW) / 2f
        val offY = (ch - drawnH) / 2f

        val left = (layoutParams.x + offX + band.left * drawnW).roundToInt()
        val top = (layoutParams.y + offY + band.top * drawnH).roundToInt()
        val width = ((band.right - band.left) * drawnW).roundToInt().coerceAtLeast(12)
        val height = ((band.bottom - band.top) * drawnH).roundToInt().coerceAtLeast(12)
        return intArrayOf(left, top, width, height)
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun rebuildTouchProxies() {
        detachTouchProxies()
        if (!attached || !shouldUseIrregularHitbox()) return
        val listener = sharedTouchListener ?: return

        for (band in hitBands) {
            val rect = computeBandScreenRect(band)
            val proxy = View(context).apply {
                setBackgroundColor(Color.TRANSPARENT)
                isClickable = true
                isFocusable = false
                setOnTouchListener(listener)
            }
            val lp = WindowManager.LayoutParams(
                rect[2],
                rect[3],
                resolveOverlayType(),
                buildFlags(notTouchable = false),
                PixelFormat.TRANSLUCENT,
            ).apply {
                gravity = Gravity.TOP or Gravity.START
                x = rect[0]
                y = rect[1]
                alpha = 1.0f
                dimAmount = 0f
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    fitInsetsTypes = 0
                    layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
                } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                }
            }
            try {
                windowManager.addView(proxy, lp)
                touchProxies.add(proxy to lp)
            } catch (_: Exception) {
            }
        }
    }

    private fun syncTouchProxyLayouts() {
        if (!attached || touchProxies.size != hitBands.size) return
        for (i in hitBands.indices) {
            val (proxy, lp) = touchProxies[i]
            val rect = computeBandScreenRect(hitBands[i])
            lp.x = rect[0]
            lp.y = rect[1]
            lp.width = rect[2]
            lp.height = rect[3]
            try {
                windowManager.updateViewLayout(proxy, lp)
            } catch (_: Exception) {
            }
        }
    }

    private fun bindMedia(cfg: PetConfig) {
        cancelLoopDelay()
        releaseMedia()
        container.removeAllViews()
        currentMediaKey = "${cfg.mediaPath}|${cfg.mediaType}|${cfg.resolution}"
        hitBands = emptyList()
        bitmapWidth = 0
        bitmapHeight = 0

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
            if (bmp != null) {
                bitmapWidth = bmp.width
                bitmapHeight = bmp.height
                hitBands = CutoutProcessor.computeIrregularHitBands(bmp)
            }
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
                        syncTouchProxyLayouts()
                    }
                    return true
                }

                override fun onScaleEnd(detector: ScaleGestureDetector) {
                    scaling = false
                    commitCurrentBounds()
                }
            },
        )

        val listener = View.OnTouchListener { _: View, event: MotionEvent ->
            if (config.touchPassthrough) return@OnTouchListener false

            scaleDetector.onTouchEvent(event)
            gestureDetector.onTouchEvent(event)

            if (!config.allowDirectTransform) {
                return@OnTouchListener true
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
                                syncTouchProxyLayouts()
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

        sharedTouchListener = listener
        container.setOnTouchListener(listener)
    }

    private fun commitCurrentBounds() {
        val wDp = (layoutParams.width / density).roundToInt().coerceIn(48, 720)
        val hDp = (layoutParams.height / density).roundToInt().coerceIn(48, 720)
        onTransformCommit(config.id, layoutParams.x, layoutParams.y, wDp, hDp)
    }
}
