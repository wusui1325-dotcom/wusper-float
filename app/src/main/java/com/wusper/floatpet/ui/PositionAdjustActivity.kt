package com.wusper.floatpet.ui

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.OpenWith
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.wusper.floatpet.WusperFloatApp
import com.wusper.floatpet.data.MediaStorageHelper
import com.wusper.floatpet.model.PetConfig
import com.wusper.floatpet.service.PetOverlayService
import com.wusper.floatpet.ui.components.HelpBadge
import com.wusper.floatpet.ui.components.MonoPillButton
import com.wusper.floatpet.ui.theme.WusperFloatTheme
import kotlin.math.roundToInt

/**
 * Full-screen neutral gray canvas for precise drag-to-position and pinch-to-resize
 * of a desktop pet. Uses full physical screen coordinates matching PetOverlayWindow's
 * FLAG_LAYOUT_IN_SCREEN + fitInsetsTypes = 0 + cutout mode ALWAYS so (xPx, yPx)
 * aligns 1:1 with the live desktop across status bar, fullscreen, and IME states.
 */
class PositionAdjustActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        WindowCompat.setDecorFitsSystemWindows(window, false)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            window.attributes = window.attributes.apply {
                layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            }
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            window.attributes = window.attributes.apply {
                layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
        WindowInsetsControllerCompat(window, window.decorView).apply {
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            hide(WindowInsetsCompat.Type.systemBars())
        }

        val petId = intent.getStringExtra(EXTRA_PET_ID) ?: run {
            finish()
            return
        }
        val repo = WusperFloatApp.instance.repository
        val pet = repo.getPet(petId) ?: run {
            finish()
            return
        }

        setContent {
            WusperFloatTheme(darkTheme = repo.darkTheme.value) {
                PositionAdjustScreen(
                    pet = pet,
                    onCancel = { finish() },
                    onSave = { xPx, yPx, widthDp, heightDp ->
                        repo.updatePet(pet.id) {
                            it.copy(
                                xPx = xPx,
                                yPx = yPx,
                                widthDp = widthDp,
                                heightDp = heightDp,
                            )
                        }
                        PetOverlayService.sync(this)
                        finish()
                    },
                )
            }
        }
    }

    companion object {
        private const val EXTRA_PET_ID = "pet_id"

        fun start(context: Context, petId: String) {
            context.startActivity(
                Intent(context, PositionAdjustActivity::class.java).apply {
                    putExtra(EXTRA_PET_ID, petId)
                },
            )
        }
    }
}

@Composable
private fun PositionAdjustScreen(
    pet: PetConfig,
    onCancel: () -> Unit,
    onSave: (xPx: Int, yPx: Int, widthDp: Int, heightDp: Int) -> Unit,
) {
    val density = LocalDensity.current.density
    var posX by remember { mutableFloatStateOf(pet.xPx.toFloat()) }
    var posY by remember { mutableFloatStateOf(pet.yPx.toFloat()) }
    var widthDp by remember { mutableFloatStateOf(pet.widthDp.toFloat()) }
    var heightDp by remember { mutableFloatStateOf(pet.heightDp.toFloat()) }
    var canvasSize by remember { mutableStateOf(IntSize.Zero) }

    val previewBitmap = remember(pet.mediaPath, pet.mediaType) {
        MediaStorageHelper.loadThumbnail(pet.mediaPath, pet.mediaType, maxSize = 640)?.asImageBitmap()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF7A7A7E))
            .onSizeChanged { canvasSize = it }
            .pointerInput(Unit) {
                detectTransformGestures { _, pan, zoom, _ ->
                    posX += pan.x
                    posY += pan.y
                    if (zoom != 1f) {
                        val nextW = (widthDp * zoom).coerceIn(48f, 720f)
                        val nextH = (heightDp * zoom).coerceIn(48f, 720f)
                        val dwPx = (nextW - widthDp) * density
                        val dhPx = (nextH - heightDp) * density
                        posX -= dwPx / 2f
                        posY -= dhPx / 2f
                        widthDp = nextW
                        heightDp = nextH
                    }
                    if (canvasSize.width > 0 && canvasSize.height > 0) {
                        val wPx = widthDp * density
                        val hPx = heightDp * density
                        posX = posX.coerceIn(0f, (canvasSize.width - wPx).coerceAtLeast(0f))
                        posY = posY.coerceIn(0f, (canvasSize.height - hPx).coerceAtLeast(0f))
                    }
                }
            },
    ) {
        // Subtle architectural alignment grid
        Canvas(modifier = Modifier.fillMaxSize()) {
            val step = 48.dp.toPx()
            val gridColor = Color.White.copy(alpha = 0.08f)
            var x = step
            while (x < size.width) {
                drawLine(gridColor, Offset(x, 0f), Offset(x, size.height), strokeWidth = 1f)
                x += step
            }
            var y = step
            while (y < size.height) {
                drawLine(gridColor, Offset(0f, y), Offset(size.width, y), strokeWidth = 1f)
                y += step
            }
        }

        // Pet visual preview at exact physical screen coordinates & size
        Box(
            modifier = Modifier
                .offset { IntOffset(posX.roundToInt(), posY.roundToInt()) }
                .size(width = widthDp.dp, height = heightDp.dp)
                .border(1.5.dp, Color.White.copy(alpha = 0.85f), RoundedCornerShape(10.dp))
                .alpha(pet.opacity),
            contentAlignment = Alignment.Center,
        ) {
            if (previewBitmap != null) {
                Image(
                    bitmap = previewBitmap,
                    contentDescription = pet.name,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Icon(
                    imageVector = Icons.Rounded.OpenWith,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(36.dp),
                )
            }
        }

        // Top floating coordinate & size capsule
        Row(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(top = 14.dp)
                .clip(CircleShape)
                .background(Color(0xEE0B0B0C))
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.OpenWith,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(16.dp),
            )
            Text(
                text = "X ${posX.roundToInt()}  ·  Y ${posY.roundToInt()}  ·  ${widthDp.roundToInt()}×${heightDp.roundToInt()}dp",
                color = Color.White,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
            )
            HelpBadge(
                title = "位置與大小調節",
                explanation = "畫布採用與桌面懸浮窗一致的全螢幕物理座標系，無論狀態列顯示、全螢幕遊戲或鍵盤彈出皆保持 1:1 固定位置。單指拖拽移動，雙指捏合縮放。",
            )
        }

        // Bottom monochrome action capsule
        Row(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 24.dp)
                .clip(CircleShape)
                .background(Color(0xF0FFFFFF))
                .border(1.dp, Color(0xFFE4E4E7), CircleShape)
                .padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            MonoPillButton(
                icon = Icons.Rounded.RestartAlt,
                label = "重設",
                onClick = {
                    posX = 120f
                    posY = 260f
                    widthDp = 148f
                    heightDp = 148f
                },
            )
            MonoPillButton(
                icon = Icons.Rounded.Close,
                label = "取消",
                onClick = onCancel,
            )
            Spacer(modifier = Modifier.width(2.dp))
            MonoPillButton(
                icon = Icons.Rounded.Check,
                label = "確認",
                primary = true,
                onClick = {
                    onSave(
                        posX.roundToInt(),
                        posY.roundToInt(),
                        widthDp.roundToInt().coerceIn(48, 720),
                        heightDp.roundToInt().coerceIn(48, 720),
                    )
                },
            )
        }
    }
}
