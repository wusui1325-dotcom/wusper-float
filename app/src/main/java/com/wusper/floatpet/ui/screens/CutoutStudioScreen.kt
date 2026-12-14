package com.wusper.floatpet.ui.screens

import android.graphics.Bitmap
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.BlurOn
import androidx.compose.material.icons.rounded.Brush
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.Contrast
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.PanTool
import androidx.compose.material.icons.rounded.Redo
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Undo
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wusper.floatpet.data.FloatRepository
import com.wusper.floatpet.data.MediaStorageHelper
import com.wusper.floatpet.engine.CutoutProcessor
import com.wusper.floatpet.model.MediaRecordSource
import com.wusper.floatpet.model.MediaType
import com.wusper.floatpet.model.PetConfig
import com.wusper.floatpet.model.ResolutionPreset
import com.wusper.floatpet.service.PetOverlayService
import com.wusper.floatpet.ui.components.CheckerboardBackground
import com.wusper.floatpet.ui.components.MonoCard
import com.wusper.floatpet.ui.components.MonoIconButton
import com.wusper.floatpet.ui.components.MonoPillButton
import com.wusper.floatpet.ui.components.MonoSectionHeader
import com.wusper.floatpet.ui.components.MonoSegmentedBar
import com.wusper.floatpet.ui.components.MonoSlider
import com.wusper.floatpet.ui.components.SegmentOption
import com.wusper.floatpet.ui.theme.LocalWusperPalette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.min
import kotlin.math.roundToInt

private enum class CutoutTool { KEEP, ERASE, PAN }
private enum class BackdropMode { CHECKER, BLACK, WHITE, RUBYLITH }

@Composable
fun CutoutStudioScreen(
    repository: FloatRepository,
    isExpanded: Boolean,
    targetPet: PetConfig?,
    initialImagePath: String?,
    onClearTargetPet: () -> Unit,
    onClearInitialPath: () -> Unit,
    onSavedToPet: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val p = LocalWusperPalette.current

    var sourceBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var sourceImagePath by remember { mutableStateOf<String?>(null) }
    var maskData by remember { mutableStateOf<FloatArray?>(null) }
    var previewBitmap by remember { mutableStateOf<Bitmap?>(null) }

    val undoStack = remember { mutableStateListOf<FloatArray>() }
    val redoStack = remember { mutableStateListOf<FloatArray>() }

    var tool by remember { mutableStateOf(CutoutTool.ERASE) }
    var backdrop by remember { mutableStateOf(BackdropMode.CHECKER) }
    var brushSizePx by remember { mutableFloatStateOf(28f) }
    var brushHardness by remember { mutableFloatStateOf(0.7f) }
    var featherRadius by remember { mutableIntStateOf(2) }
    var edgeThreshold by remember { mutableFloatStateOf(0.5f) }
    var isProcessing by remember { mutableStateOf(false) }
    var statusBadge by remember { mutableStateOf("") }

    var zoomScale by remember { mutableFloatStateOf(1f) }
    var panOffset by remember { mutableStateOf(Offset.Zero) }
    var brushCursor by remember { mutableStateOf<Offset?>(null) }

    fun rebuildPreview(
        src: Bitmap? = sourceBitmap,
        mask: FloatArray? = maskData,
        feather: Int = featherRadius,
        threshold: Float = edgeThreshold,
        mode: BackdropMode = backdrop,
    ) {
        if (src == null || mask == null) return
        scope.launch(Dispatchers.Default) {
            val composed = CutoutProcessor.composeOutput(
                source = src,
                rawMask = mask,
                featherRadius = feather,
                edgeThreshold = threshold,
                showRedOverlay = mode == BackdropMode.RUBYLITH,
            )
            withContext(Dispatchers.Main) {
                previewBitmap = composed
            }
        }
    }

    fun loadBitmapForEditing(bmp: Bitmap, originalPath: String?) {
        sourceImagePath = originalPath
        undoStack.clear()
        redoStack.clear()
        zoomScale = 1f
        panOffset = Offset.Zero
        sourceBitmap = bmp
        val fullMask = FloatArray(bmp.width * bmp.height) { 1f }
        maskData = fullMask
        statusBadge = "${bmp.width}×${bmp.height}"
        rebuildPreview(bmp, fullMask)
    }

    // Load target pet's image if opened from PetDetail
    LaunchedEffect(targetPet?.id) {
        if (targetPet != null && targetPet.mediaType == MediaType.IMAGE && targetPet.mediaPath.isNotBlank()) {
            val bmp = withContext(Dispatchers.IO) {
                MediaStorageHelper.decodeBitmapForResolution(targetPet.mediaPath, ResolutionPreset.P1080)
            }
            if (bmp != null) loadBitmapForEditing(bmp, targetPet.mediaPath)
        }
    }

    // Load raw image path if opened from RecordsScreen
    LaunchedEffect(initialImagePath) {
        if (!initialImagePath.isNullOrBlank()) {
            val bmp = withContext(Dispatchers.IO) {
                MediaStorageHelper.decodeBitmapForResolution(initialImagePath, ResolutionPreset.P1080)
            }
            if (bmp != null) loadBitmapForEditing(bmp, initialImagePath)
            onClearInitialPath()
        }
    }

    val imagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                val imported = MediaStorageHelper.importMediaFromUri(context, uri)
                if (imported != null) {
                    repository.addMediaRecord(
                        path = imported.localPath,
                        mediaType = imported.mediaType,
                        source = MediaRecordSource.IMPORT,
                        title = "摳圖原圖",
                    )
                    val bmp = withContext(Dispatchers.IO) {
                        MediaStorageHelper.decodeBitmapForResolution(imported.localPath, ResolutionPreset.P1080)
                    }
                    if (bmp != null) loadBitmapForEditing(bmp, imported.localPath)
                }
            }
        }
    }

    val runAutoSegment: () -> Unit = {
        val src = sourceBitmap
        if (src != null && !isProcessing) {
            isProcessing = true
            scope.launch {
                maskData?.let { undoStack.add(it.copyOf()) }
                redoStack.clear()
                val res = CutoutProcessor.autoSegment(src)
                maskData = res.mask
                statusBadge = if (res.usedMlKit) "AI 主體模型完成" else "本地邊緣模型完成"
                isProcessing = false
                rebuildPreview(src, res.mask)
            }
        }
    }

    val saveAsPet: (Boolean) -> Unit = { applyToTarget ->
        val src = sourceBitmap
        val mask = maskData
        if (src != null && mask != null && !isProcessing) {
            isProcessing = true
            scope.launch {
                val finalPng = withContext(Dispatchers.Default) {
                    val origPath = sourceImagePath
                    val fullOrig = if (!origPath.isNullOrBlank()) {
                        MediaStorageHelper.decodeBitmapForResolution(origPath, ResolutionPreset.ORIGINAL)
                    } else null
                    val targetBmp = fullOrig ?: src
                    val composed = CutoutProcessor.composeOutputAtResolution(
                        original = targetBmp,
                        rawMask = mask,
                        maskWidth = src.width,
                        maskHeight = src.height,
                        featherRadius = featherRadius,
                        edgeThreshold = edgeThreshold,
                    )
                    if (fullOrig != null && fullOrig !== src && fullOrig !== composed) {
                        fullOrig.recycle()
                    }
                    val trimmed = CutoutProcessor.trimTransparentMargins(composed)
                    if (trimmed !== composed) composed.recycle()
                    trimmed
                }
                val savedPath = MediaStorageHelper.saveCutoutBitmap(context, finalPng)
                isProcessing = false
                if (savedPath != null) {
                    repository.addMediaRecord(
                        path = savedPath,
                        mediaType = MediaType.IMAGE,
                        source = MediaRecordSource.CUTOUT,
                        title = if (applyToTarget && targetPet != null) "${targetPet.name} 摳圖" else "摳圖作品",
                    )
                    val aspect = finalPng.width.toFloat() / finalPng.height.coerceAtLeast(1).toFloat()
                    if (applyToTarget && targetPet != null) {
                        repository.updatePet(targetPet.id) {
                            val baseLong = maxOf(it.widthDp, it.heightDp).coerceIn(64, 720)
                            val (fitW, fitH) = if (aspect >= 1f) {
                                baseLong to (baseLong / aspect).roundToInt().coerceIn(48, 720)
                            } else {
                                (baseLong * aspect).roundToInt().coerceIn(48, 720) to baseLong
                            }
                            it.copy(
                                mediaPath = savedPath,
                                mediaType = MediaType.IMAGE,
                                widthDp = fitW,
                                heightDp = fitH,
                            )
                        }
                        PetOverlayService.sync(context)
                        Toast.makeText(context, "已套用至 ${targetPet.name}", Toast.LENGTH_SHORT).show()
                        onClearTargetPet()
                    } else {
                        val baseLong = 160
                        val (fitW, fitH) = if (aspect >= 1f) {
                            baseLong to (baseLong / aspect).roundToInt().coerceIn(48, 720)
                        } else {
                            (baseLong * aspect).roundToInt().coerceIn(48, 720) to baseLong
                        }
                        val newPet = PetConfig(
                            name = "摳圖桌寵 ${repository.pets.value.size + 1}",
                            mediaPath = savedPath,
                            mediaType = MediaType.IMAGE,
                            widthDp = fitW,
                            heightDp = fitH,
                            enabled = false,
                        )
                        repository.upsertPet(newPet)
                        Toast.makeText(context, "已建立新透明桌寵", Toast.LENGTH_SHORT).show()
                    }
                    onSavedToPet()
                }
            }
        }
    }

    val saveToDevice: () -> Unit = {
        val src = sourceBitmap
        val mask = maskData
        if (src != null && mask != null && !isProcessing) {
            isProcessing = true
            scope.launch {
                val finalPng = withContext(Dispatchers.Default) {
                    val origPath = sourceImagePath
                    val fullOrig = if (!origPath.isNullOrBlank()) {
                        MediaStorageHelper.decodeBitmapForResolution(origPath, ResolutionPreset.ORIGINAL)
                    } else null
                    val targetBmp = fullOrig ?: src
                    val composed = CutoutProcessor.composeOutputAtResolution(
                        original = targetBmp,
                        rawMask = mask,
                        maskWidth = src.width,
                        maskHeight = src.height,
                        featherRadius = featherRadius,
                        edgeThreshold = edgeThreshold,
                    )
                    if (fullOrig != null && fullOrig !== src && fullOrig !== composed) {
                        fullOrig.recycle()
                    }
                    val trimmed = CutoutProcessor.trimTransparentMargins(composed)
                    if (trimmed !== composed) composed.recycle()
                    trimmed
                }
                val savedPath = MediaStorageHelper.saveCutoutBitmap(context, finalPng)
                if (savedPath != null) {
                    repository.addMediaRecord(
                        path = savedPath,
                        mediaType = MediaType.IMAGE,
                        source = MediaRecordSource.CUTOUT,
                        title = "已匯出摳圖",
                    )
                }
                val ok = MediaStorageHelper.saveBitmapToDeviceGallery(context, finalPng, prefix = "WusperCutout")
                isProcessing = false
                Toast.makeText(
                    context,
                    if (ok) "已儲存透明 PNG 至裝置相簿 (Pictures/WusperFloat)" else "儲存至裝置失敗",
                    Toast.LENGTH_SHORT,
                ).show()
            }
        }
    }

    val canvasSection: @Composable (Modifier) -> Unit = { mod ->
        CutoutCanvasPane(
            modifier = mod,
            sourceBitmap = sourceBitmap,
            previewBitmap = previewBitmap,
            tool = tool,
            backdrop = backdrop,
            brushSizePx = brushSizePx,
            zoomScale = zoomScale,
            panOffset = panOffset,
            brushCursor = brushCursor,
            isProcessing = isProcessing,
            statusBadge = statusBadge,
            onPickImage = {
                imagePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            },
            onPanZoom = { pan, zoom, centroid, boxSize ->
                val prevScale = zoomScale
                val nextScale = (prevScale * zoom).coerceIn(0.5f, 8f)
                val factor = nextScale / prevScale
                val center = Offset(boxSize.width / 2f, boxSize.height / 2f)
                // Keep focal centroid anchored during pinch zoom
                val focalFromCenter = centroid - center
                val nextPan = (panOffset - focalFromCenter) * factor + focalFromCenter + pan
                zoomScale = nextScale
                panOffset = if (nextScale <= 1f && zoom < 1f) {
                    Offset(
                        nextPan.x.coerceIn(-boxSize.width * 0.5f, boxSize.width * 0.5f),
                        nextPan.y.coerceIn(-boxSize.height * 0.5f, boxSize.height * 0.5f),
                    )
                } else {
                    nextPan
                }
            },
            onStepZoom = { delta ->
                val next = (zoomScale + delta).coerceIn(0.5f, 8f)
                zoomScale = next
                if (next <= 1f) panOffset = Offset.Zero
            },
            onResetZoom = {
                zoomScale = 1f
                panOffset = Offset.Zero
            },
            onStrokeStart = {
                maskData?.let {
                    if (undoStack.size >= 16) undoStack.removeAt(0)
                    undoStack.add(it.copyOf())
                    redoStack.clear()
                }
            },
            onStrokePoint = { fromImg, toImg, cursorScreen ->
                brushCursor = cursorScreen
                val src = sourceBitmap ?: return@CutoutCanvasPane
                val mask = maskData ?: return@CutoutCanvasPane
                CutoutProcessor.applyBrushStroke(
                    mask = mask,
                    width = src.width,
                    height = src.height,
                    fromX = fromImg.x,
                    fromY = fromImg.y,
                    toX = toImg.x,
                    toY = toImg.y,
                    radiusPx = brushSizePx,
                    hardness = brushHardness,
                    erase = tool == CutoutTool.ERASE,
                )
                rebuildPreview(src, mask)
            },
            onStrokeEnd = { brushCursor = null },
        )
    }

    val controlsSection: @Composable (Modifier) -> Unit = { mod ->
        Column(
            modifier = mod.verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // Top action bar: Pick + AI Auto-Cutout + Undo/Redo/Reset
            MonoCard(modifier = Modifier.fillMaxWidth()) {
                MonoSectionHeader(
                    icon = Icons.Rounded.AutoFixHigh,
                    title = "AI 摳圖與復原",
                    helpText = "內置深度學習主體分割模型，一鍵分離人物、角色或物件；任何模式下皆可雙指縮放平移畫布，或用畫筆精修邊緣。",
                )
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    MonoPillButton(
                        icon = Icons.Rounded.Image,
                        label = "選圖",
                        onClick = {
                            imagePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        },
                        modifier = Modifier.weight(1f),
                    )
                    MonoPillButton(
                        icon = Icons.Rounded.AutoFixHigh,
                        label = "AI 摳圖",
                        primary = true,
                        enabled = sourceBitmap != null && !isProcessing,
                        onClick = runAutoSegment,
                        modifier = Modifier.weight(1f),
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        MonoIconButton(
                            icon = Icons.Rounded.Undo,
                            contentDescription = "復原",
                            enabled = undoStack.isNotEmpty(),
                            onClick = {
                                val prev = undoStack.removeAt(undoStack.lastIndex)
                                maskData?.let { redoStack.add(it.copyOf()) }
                                maskData = prev
                                rebuildPreview(mask = prev)
                            },
                        )
                        MonoIconButton(
                            icon = Icons.Rounded.Redo,
                            contentDescription = "重做",
                            enabled = redoStack.isNotEmpty(),
                            onClick = {
                                val next = redoStack.removeAt(redoStack.lastIndex)
                                maskData?.let { undoStack.add(it.copyOf()) }
                                maskData = next
                                rebuildPreview(mask = next)
                            },
                        )
                        MonoIconButton(
                            icon = Icons.Rounded.RestartAlt,
                            contentDescription = "重設縮放",
                            onClick = {
                                zoomScale = 1f
                                panOffset = Offset.Zero
                            },
                        )
                    }

                    // Backdrop toggle
                    MonoIconButton(
                        icon = Icons.Rounded.Layers,
                        contentDescription = "切換背景預覽",
                        onClick = {
                            val entries = BackdropMode.entries
                            backdrop = entries[(backdrop.ordinal + 1) % entries.size]
                            rebuildPreview(mode = backdrop)
                        },
                    )
                }
            }

            // Brush & Feather parameters
            MonoCard(modifier = Modifier.fillMaxWidth()) {
                MonoSegmentedBar(
                    options = listOf(
                        SegmentOption(CutoutTool.KEEP, "保留", Icons.Rounded.Brush),
                        SegmentOption(CutoutTool.ERASE, "擦除", Icons.Rounded.CleaningServices),
                        SegmentOption(CutoutTool.PAN, "縮放", Icons.Rounded.PanTool),
                    ),
                    selected = tool,
                    onSelect = { tool = it },
                )
                Spacer(modifier = Modifier.height(12.dp))

                MonoSectionHeader(
                    icon = Icons.Rounded.Brush,
                    title = "畫筆大小 ${brushSizePx.roundToInt()}px",
                )
                MonoSlider(
                    value = brushSizePx,
                    onValueChange = { brushSizePx = it },
                    valueRange = 4f..120f,
                )

                MonoSectionHeader(
                    icon = Icons.Rounded.Tune,
                    title = "畫筆硬度 ${(brushHardness * 100).roundToInt()}%",
                    helpText = "硬度越低筆觸邊緣越柔和，適合修飾毛髮或半透明過渡區域。",
                )
                MonoSlider(
                    value = brushHardness,
                    onValueChange = { brushHardness = it },
                    valueRange = 0f..1f,
                )

                MonoSectionHeader(
                    icon = Icons.Rounded.BlurOn,
                    title = "羽化半徑 ${featherRadius}px",
                    helpText = "對透明遮罩邊緣套用高斯柔化羽化，消除鋸齒與白邊。",
                )
                MonoSlider(
                    value = featherRadius.toFloat(),
                    onValueChange = {
                        featherRadius = it.roundToInt()
                        rebuildPreview(feather = featherRadius)
                    },
                    valueRange = 0f..30f,
                )

                MonoSectionHeader(
                    icon = Icons.Rounded.Contrast,
                    title = "邊緣閾值 ${(edgeThreshold * 100).roundToInt()}%",
                    helpText = "微調主體邊緣的收縮與擴張，向左保留更多細節，向右收緊邊緣去除雜邊。",
                )
                MonoSlider(
                    value = edgeThreshold,
                    onValueChange = {
                        edgeThreshold = it
                        rebuildPreview(threshold = edgeThreshold)
                    },
                    valueRange = 0.1f..0.9f,
                )
            }

            // Export buttons
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (targetPet != null) {
                    MonoPillButton(
                        icon = Icons.Rounded.Save,
                        label = "套用至桌寵",
                        primary = true,
                        enabled = sourceBitmap != null && !isProcessing,
                        onClick = { saveAsPet(true) },
                        modifier = Modifier.weight(1f),
                    )
                }
                MonoPillButton(
                    icon = Icons.Rounded.Save,
                    label = "存為新桌寵",
                    primary = targetPet == null,
                    enabled = sourceBitmap != null && !isProcessing,
                    onClick = { saveAsPet(false) },
                    modifier = Modifier.weight(1f),
                )
            }
            MonoPillButton(
                icon = Icons.Rounded.Download,
                label = "儲存摳圖至裝置相簿",
                enabled = sourceBitmap != null && !isProcessing,
                onClick = saveToDevice,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(modifier = Modifier.height(92.dp))
        }
    }

    if (isExpanded) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            canvasSection(Modifier.weight(0.58f).fillMaxHeight())
            controlsSection(Modifier.weight(0.42f).fillMaxHeight())
        }
    } else {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            canvasSection(Modifier.fillMaxWidth().height(290.dp))
            controlsSection(Modifier.fillMaxWidth().weight(1f))
        }
    }
}

@Composable
private fun CutoutCanvasPane(
    modifier: Modifier,
    sourceBitmap: Bitmap?,
    previewBitmap: Bitmap?,
    tool: CutoutTool,
    backdrop: BackdropMode,
    brushSizePx: Float,
    zoomScale: Float,
    panOffset: Offset,
    brushCursor: Offset?,
    isProcessing: Boolean,
    statusBadge: String,
    onPickImage: () -> Unit,
    onPanZoom: (pan: Offset, zoom: Float, centroid: Offset, boxSize: IntSize) -> Unit,
    onStepZoom: (Float) -> Unit,
    onResetZoom: () -> Unit,
    onStrokeStart: () -> Unit,
    onStrokePoint: (Offset, Offset, Offset) -> Unit,
    onStrokeEnd: () -> Unit,
) {
    val p = LocalWusperPalette.current
    var boxSize by remember { mutableStateOf(IntSize.Zero) }

    // Keep live state references so pointerInput is NEVER cancelled mid-gesture!
    val currentTool by rememberUpdatedState(tool)
    val currentZoom by rememberUpdatedState(zoomScale)
    val currentPan by rememberUpdatedState(panOffset)
    val currentOnPanZoom by rememberUpdatedState(onPanZoom)
    val currentOnStrokeStart by rememberUpdatedState(onStrokeStart)
    val currentOnStrokePoint by rememberUpdatedState(onStrokePoint)
    val currentOnStrokeEnd by rememberUpdatedState(onStrokeEnd)

    fun screenToImage(screenPt: Offset, bmp: Bitmap): Offset? {
        if (boxSize.width <= 0 || boxSize.height <= 0) return null
        val cx = boxSize.width / 2f
        val cy = boxSize.height / 2f
        val unscaledX = (screenPt.x - cx - currentPan.x) / currentZoom + cx
        val unscaledY = (screenPt.y - cy - currentPan.y) / currentZoom + cy

        val fitScale = min(boxSize.width.toFloat() / bmp.width, boxSize.height.toFloat() / bmp.height)
        val drawnW = bmp.width * fitScale
        val drawnH = bmp.height * fitScale
        val left = (boxSize.width - drawnW) / 2f
        val top = (boxSize.height - drawnH) / 2f

        val ix = (unscaledX - left) / fitScale
        val iy = (unscaledY - top) / fitScale
        return Offset(ix.coerceIn(0f, bmp.width - 1f), iy.coerceIn(0f, bmp.height - 1f))
    }

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(20.dp))
            .border(1.dp, p.line, RoundedCornerShape(20.dp))
            .onSizeChanged { boxSize = it },
        contentAlignment = Alignment.Center,
    ) {
        when (backdrop) {
            BackdropMode.CHECKER -> CheckerboardBackground(modifier = Modifier.fillMaxSize(), cellSizeDp = 10f)
            BackdropMode.BLACK -> Box(modifier = Modifier.fillMaxSize().background(Color(0xFF0B0B0C)))
            BackdropMode.WHITE -> Box(modifier = Modifier.fillMaxSize().background(Color.White))
            BackdropMode.RUBYLITH -> Box(modifier = Modifier.fillMaxSize().background(Color(0xFF1C1C1E)))
        }

        val displayBmp = previewBitmap ?: sourceBitmap
        if (displayBmp != null && sourceBitmap != null) {
            val imgBitmap = remember(displayBmp) { displayBmp.asImageBitmap() }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(sourceBitmap) {
                        awaitEachGesture {
                            val firstDown = awaitFirstDown(requireUnconsumed = false)
                            var isTransformGesture = currentTool == CutoutTool.PAN
                            var strokeStarted = false
                            var prevImg: Offset? = null

                            if (!isTransformGesture) {
                                val startImg = screenToImage(firstDown.position, sourceBitmap)
                                if (startImg != null) {
                                    currentOnStrokeStart()
                                    currentOnStrokePoint(startImg, startImg, firstDown.position)
                                    prevImg = startImg
                                    strokeStarted = true
                                }
                            }

                            while (true) {
                                val event = awaitPointerEvent()
                                val pressed = event.changes.filter { it.pressed }
                                if (pressed.isEmpty()) {
                                    if (strokeStarted) currentOnStrokeEnd()
                                    break
                                }

                                // 2+ fingers always trigger smooth pinch-zoom & pan regardless of selected tool
                                if (pressed.size >= 2 || isTransformGesture) {
                                    if (strokeStarted) {
                                        currentOnStrokeEnd()
                                        strokeStarted = false
                                    }
                                    isTransformGesture = true
                                    val zoomChange = event.calculateZoom()
                                    val panChange = event.calculatePan()
                                    val centroid = event.calculateCentroid(useCurrent = true)
                                    if (zoomChange != 1f || panChange != Offset.Zero) {
                                        currentOnPanZoom(panChange, zoomChange, centroid, boxSize)
                                    }
                                    event.changes.forEach { it.consume() }
                                } else {
                                    val change = pressed.first()
                                    val curImg = screenToImage(change.position, sourceBitmap)
                                    val last = prevImg
                                    if (curImg != null && last != null) {
                                        currentOnStrokePoint(last, curImg, change.position)
                                        prevImg = curImg
                                    }
                                    change.consume()
                                }
                            }
                        }
                    },
            ) {
                Image(
                    bitmap = imgBitmap,
                    contentDescription = "摳圖畫布",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer(
                            scaleX = zoomScale,
                            scaleY = zoomScale,
                            translationX = panOffset.x,
                            translationY = panOffset.y,
                        ),
                )

                // Live brush ring indicator
                val cursor = brushCursor
                if (cursor != null && tool != CutoutTool.PAN && boxSize.width > 0) {
                    val fitScale = min(boxSize.width.toFloat() / sourceBitmap.width, boxSize.height.toFloat() / sourceBitmap.height)
                    val radiusOnScreen = brushSizePx * fitScale * zoomScale
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        drawCircle(
                            color = Color.White,
                            radius = radiusOnScreen,
                            center = cursor,
                            style = Stroke(width = 2.5f),
                        )
                        drawCircle(
                            color = Color.Black,
                            radius = (radiusOnScreen - 2f).coerceAtLeast(1f),
                            center = cursor,
                            style = Stroke(width = 1.2f),
                        )
                    }
                }
            }
        } else {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(Icons.Rounded.AutoFixHigh, contentDescription = null, tint = p.ink, modifier = Modifier.size(32.dp))
                MonoPillButton(
                    icon = Icons.Rounded.Image,
                    label = "選擇圖片開始摳圖",
                    primary = true,
                    onClick = onPickImage,
                )
            }
        }

        // Status badge (top-start)
        if (statusBadge.isNotBlank()) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(10.dp)
                    .clip(CircleShape)
                    .background(Color(0xDD0B0B0C))
                    .padding(horizontal = 10.dp, vertical = 4.dp),
            ) {
                Text(text = statusBadge, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Medium)
            }
        }

        // Quick zoom control capsule (top-end)
        if (sourceBitmap != null) {
            Row(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(10.dp)
                    .clip(CircleShape)
                    .background(Color(0xDD0B0B0C))
                    .padding(horizontal = 6.dp, vertical = 3.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Remove,
                    contentDescription = "縮小",
                    tint = Color.White,
                    modifier = Modifier
                        .size(20.dp)
                        .clip(CircleShape)
                        .clickable { onStepZoom(-0.5f) }
                        .padding(2.dp),
                )
                Text(
                    text = "${(zoomScale * 100).roundToInt()}%",
                    color = Color.White,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier
                        .clip(CircleShape)
                        .clickable { onResetZoom() }
                        .padding(horizontal = 4.dp),
                )
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = "放大",
                    tint = Color.White,
                    modifier = Modifier
                        .size(20.dp)
                        .clip(CircleShape)
                        .clickable { onStepZoom(0.5f) }
                        .padding(2.dp),
                )
            }
        }

        if (isProcessing) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0x660B0B0C)),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator(color = Color.White, strokeWidth = 2.5.dp)
            }
        }
    }
}
