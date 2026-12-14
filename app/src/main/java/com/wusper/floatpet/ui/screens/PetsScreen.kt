package com.wusper.floatpet.ui.screens

import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Hd
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Loop
import androidx.compose.material.icons.rounded.Opacity
import androidx.compose.material.icons.rounded.OpenWith
import androidx.compose.material.icons.rounded.PauseCircleOutline
import androidx.compose.material.icons.rounded.PermMedia
import androidx.compose.material.icons.rounded.Pets
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Sd
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.VolumeOff
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wusper.floatpet.data.FloatRepository
import com.wusper.floatpet.data.MediaStorageHelper
import com.wusper.floatpet.model.MediaRecordSource
import com.wusper.floatpet.model.MediaType
import com.wusper.floatpet.model.PetConfig
import com.wusper.floatpet.model.ResolutionPreset
import com.wusper.floatpet.service.PetOverlayService
import com.wusper.floatpet.ui.PositionAdjustActivity
import com.wusper.floatpet.ui.components.CheckerboardBackground
import com.wusper.floatpet.ui.components.MonoCard
import com.wusper.floatpet.ui.components.MonoIconButton
import com.wusper.floatpet.ui.components.MonoPillButton
import com.wusper.floatpet.ui.components.MonoSectionHeader
import com.wusper.floatpet.ui.components.MonoSegmentedBar
import com.wusper.floatpet.ui.components.MonoSlider
import com.wusper.floatpet.ui.components.MonoSwitchRow
import com.wusper.floatpet.ui.components.SegmentOption
import com.wusper.floatpet.ui.theme.LocalWusperPalette
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@Composable
fun PetsScreen(
    repository: FloatRepository,
    isExpanded: Boolean,
    onOpenCutoutForPet: (PetConfig) -> Unit,
    onNavigatePermissions: () -> Unit,
) {
    val pets by repository.pets.collectAsState()
    var selectedPetId by remember { mutableStateOf<String?>(null) }
    val selectedPet = pets.firstOrNull { it.id == selectedPetId }
        ?: if (isExpanded) pets.firstOrNull() else null

    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val createPetMediaLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                val imported = MediaStorageHelper.importMediaFromUri(context, uri)
                if (imported != null) {
                    val petName = "桌寵 ${pets.size + 1}"
                    repository.addMediaRecord(
                        path = imported.localPath,
                        mediaType = imported.mediaType,
                        source = MediaRecordSource.IMPORT,
                        title = petName,
                    )
                    val newPet = PetConfig(
                        name = petName,
                        mediaPath = imported.localPath,
                        mediaType = imported.mediaType,
                        enabled = false,
                    )
                    repository.upsertPet(newPet)
                    selectedPetId = newPet.id
                } else {
                    Toast.makeText(context, "匯入媒體失敗", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    val onAddPet = {
        createPetMediaLauncher.launch(
            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo),
        )
    }

    val onTogglePet: (PetConfig, Boolean) -> Unit = { pet, nextEnabled ->
        if (nextEnabled && !Settings.canDrawOverlays(context)) {
            Toast.makeText(context, "請先授予懸浮窗權限", Toast.LENGTH_SHORT).show()
            onNavigatePermissions()
        } else {
            repository.updatePet(pet.id) { it.copy(enabled = nextEnabled) }
            PetOverlayService.sync(context)
        }
    }

    if (isExpanded) {
        // Tablet two-pane master-detail layout
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Box(
                modifier = Modifier
                    .weight(0.42f)
                    .fillMaxHeight(),
            ) {
                PetListPane(
                    pets = pets,
                    selectedPetId = selectedPet?.id,
                    onSelect = { selectedPetId = it.id },
                    onAddPet = onAddPet,
                    onTogglePet = onTogglePet,
                    onDeletePet = { pet ->
                        repository.deletePet(pet.id)
                        PetOverlayService.sync(context)
                        if (selectedPetId == pet.id) selectedPetId = null
                    },
                )
            }
            Box(
                modifier = Modifier
                    .weight(0.58f)
                    .fillMaxHeight(),
            ) {
                if (selectedPet != null) {
                    PetDetailPane(
                        pet = selectedPet,
                        showBack = false,
                        onBack = {},
                        repository = repository,
                        onToggleEnabled = { onTogglePet(selectedPet, it) },
                        onOpenCutout = { onOpenCutoutForPet(selectedPet) },
                    )
                } else {
                    EmptyPetDetailPlaceholder(onAddPet = onAddPet)
                }
            }
        }
    } else {
        // Phone single-pane navigation
        if (selectedPet != null) {
            PetDetailPane(
                pet = selectedPet,
                showBack = true,
                onBack = { selectedPetId = null },
                repository = repository,
                onToggleEnabled = { onTogglePet(selectedPet, it) },
                onOpenCutout = { onOpenCutoutForPet(selectedPet) },
            )
        } else {
            PetListPane(
                pets = pets,
                selectedPetId = null,
                onSelect = { selectedPetId = it.id },
                onAddPet = onAddPet,
                onTogglePet = onTogglePet,
                onDeletePet = { pet ->
                    repository.deletePet(pet.id)
                    PetOverlayService.sync(context)
                },
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            )
        }
    }
}

@Composable
private fun PetListPane(
    pets: List<PetConfig>,
    selectedPetId: String?,
    onSelect: (PetConfig) -> Unit,
    onAddPet: () -> Unit,
    onTogglePet: (PetConfig, Boolean) -> Unit,
    onDeletePet: (PetConfig) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxSize()) {
        MonoSectionHeader(
            icon = Icons.Rounded.Pets,
            title = "桌寵列表 (${pets.size})",
            helpText = "可新增並獨立管理多個圖片或影片桌寵，各自擁有獨立的開關、位置、大小、解析度與觸控設定。",
            trailing = {
                MonoPillButton(
                    icon = Icons.Rounded.Add,
                    label = "新增",
                    primary = true,
                    onClick = onAddPet,
                )
            },
        )
        Spacer(modifier = Modifier.height(12.dp))

        if (pets.isEmpty()) {
            EmptyPetDetailPlaceholder(onAddPet = onAddPet)
        } else {
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(bottom = 96.dp),
            ) {
                items(pets, key = { it.id }) { pet ->
                    PetListItemCard(
                        pet = pet,
                        selected = pet.id == selectedPetId,
                        onClick = { onSelect(pet) },
                        onToggle = { onTogglePet(pet, it) },
                        onDelete = { onDeletePet(pet) },
                    )
                }
            }
        }
    }
}

@Composable
private fun PetListItemCard(
    pet: PetConfig,
    selected: Boolean,
    onClick: () -> Unit,
    onToggle: (Boolean) -> Unit,
    onDelete: () -> Unit,
) {
    val p = LocalWusperPalette.current
    val thumb = remember(pet.mediaPath, pet.mediaType) {
        MediaStorageHelper.loadThumbnail(pet.mediaPath, pet.mediaType, maxSize = 180)?.asImageBitmap()
    }

    MonoCard(
        highlighted = selected,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        contentPadding = PaddingValues(12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(54.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .border(1.dp, p.line, RoundedCornerShape(12.dp)),
                contentAlignment = Alignment.Center,
            ) {
                CheckerboardBackground(modifier = Modifier.fillMaxSize(), cellSizeDp = 6f)
                if (thumb != null) {
                    Image(
                        bitmap = thumb,
                        contentDescription = pet.name,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxSize()
                            .alpha(pet.opacity),
                    )
                } else {
                    Icon(
                        imageVector = if (pet.mediaType == MediaType.VIDEO) Icons.Rounded.Videocam else Icons.Rounded.Image,
                        contentDescription = null,
                        tint = p.mute,
                    )
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = pet.name,
                    color = p.ink,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(modifier = Modifier.height(4.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = if (pet.mediaType == MediaType.VIDEO) Icons.Rounded.Videocam else Icons.Rounded.Image,
                        contentDescription = null,
                        tint = p.mute,
                        modifier = Modifier.size(13.dp),
                    )
                    Text(
                        text = "${pet.mediaType.label} · ${pet.resolution.label} · ${(pet.opacity * 100).roundToInt()}%",
                        color = p.mute,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            MonoIconButton(
                icon = Icons.Rounded.DeleteOutline,
                contentDescription = "刪除",
                onClick = onDelete,
                modifier = Modifier.size(34.dp),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Switch(
                checked = pet.enabled,
                onCheckedChange = onToggle,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = p.pillInk,
                    checkedTrackColor = p.pillBg,
                    uncheckedThumbColor = p.mute,
                    uncheckedTrackColor = p.surface,
                    uncheckedBorderColor = p.line,
                ),
            )
        }
    }
}

@Composable
private fun PetDetailPane(
    pet: PetConfig,
    showBack: Boolean,
    onBack: () -> Unit,
    repository: FloatRepository,
    onToggleEnabled: (Boolean) -> Unit,
    onOpenCutout: () -> Unit,
) {
    val p = LocalWusperPalette.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val replaceMediaLauncher = rememberLauncherForActivityResult(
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
                        title = pet.name,
                    )
                    repository.updatePet(pet.id) {
                        it.copy(mediaPath = imported.localPath, mediaType = imported.mediaType)
                    }
                    PetOverlayService.sync(context)
                }
            }
        }
    }

    val previewBitmap = remember(pet.mediaPath, pet.mediaType) {
        MediaStorageHelper.loadThumbnail(pet.mediaPath, pet.mediaType, maxSize = 420)?.asImageBitmap()
    }

    val updateAndSync: ((PetConfig) -> PetConfig) -> Unit = { transform ->
        repository.updatePet(pet.id, transform)
        PetOverlayService.sync(context)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = if (showBack) 16.dp else 0.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Header row
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (showBack) {
                MonoIconButton(
                    icon = Icons.Rounded.ArrowBack,
                    contentDescription = "返回",
                    onClick = onBack,
                )
            }
            OutlinedTextField(
                value = pet.name,
                onValueChange = { v -> repository.updatePet(pet.id) { it.copy(name = v) } },
                singleLine = true,
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = p.ink,
                    unfocusedBorderColor = p.line,
                    focusedTextColor = p.ink,
                    unfocusedTextColor = p.ink,
                ),
            )
            Switch(
                checked = pet.enabled,
                onCheckedChange = onToggleEnabled,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = p.pillInk,
                    checkedTrackColor = p.pillBg,
                    uncheckedThumbColor = p.mute,
                    uncheckedTrackColor = p.surface,
                    uncheckedBorderColor = p.line,
                ),
            )
        }

        // Live Opacity & Media Preview Card
        MonoCard(modifier = Modifier.fillMaxWidth()) {
            MonoSectionHeader(
                icon = Icons.Rounded.Opacity,
                title = "即時預覽與透明度 ${(pet.opacity * 100).roundToInt()}%",
                helpText = "拖動滑桿可即時預覽透明效果，已啟用的桌面桌寵也會同步套用。",
            )
            Spacer(modifier = Modifier.height(10.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(156.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .border(1.dp, p.line, RoundedCornerShape(14.dp)),
                contentAlignment = Alignment.Center,
            ) {
                CheckerboardBackground(modifier = Modifier.fillMaxSize(), cellSizeDp = 9f)
                if (previewBitmap != null) {
                    Image(
                        bitmap = previewBitmap,
                        contentDescription = pet.name,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(12.dp)
                            .alpha(pet.opacity),
                    )
                } else {
                    Icon(Icons.Rounded.PermMedia, contentDescription = null, tint = p.mute, modifier = Modifier.size(36.dp))
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
            MonoSlider(
                value = pet.opacity,
                onValueChange = { alpha -> updateAndSync { it.copy(opacity = alpha) } },
                valueRange = 0.05f..1.0f,
            )
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                MonoPillButton(
                    icon = Icons.Rounded.PermMedia,
                    label = "更換媒體",
                    onClick = {
                        replaceMediaLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo),
                        )
                    },
                    modifier = Modifier.weight(1f),
                )
                if (pet.mediaType == MediaType.IMAGE && pet.mediaPath.isNotBlank()) {
                    MonoPillButton(
                        icon = Icons.Rounded.AutoFixHigh,
                        label = "摳圖精修",
                        onClick = onOpenCutout,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            if (pet.mediaPath.isNotBlank()) {
                Spacer(modifier = Modifier.height(8.dp))
                MonoPillButton(
                    icon = Icons.Rounded.Download,
                    label = "儲存媒體至裝置",
                    onClick = {
                        scope.launch {
                            val ok = MediaStorageHelper.saveLocalMediaToDevice(
                                context = context,
                                localPath = pet.mediaPath,
                                mediaType = pet.mediaType,
                                prefix = "WusperPet",
                            )
                            Toast.makeText(
                                context,
                                if (ok) "已儲存至裝置相簿 (WusperFloat)" else "儲存至裝置失敗",
                                Toast.LENGTH_SHORT,
                            ).show()
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }

        // Resolution & Position Card
        MonoCard(modifier = Modifier.fillMaxWidth()) {
            MonoSectionHeader(
                icon = Icons.Rounded.AspectRatio,
                title = "解析度",
                helpText = "選擇載入解析度：原生保留最高畫質，1080p 與 720p 可降低記憶體與電量消耗。",
            )
            Spacer(modifier = Modifier.height(10.dp))
            MonoSegmentedBar(
                options = listOf(
                    SegmentOption(ResolutionPreset.ORIGINAL, "原生", Icons.Rounded.HighQuality),
                    SegmentOption(ResolutionPreset.P1080, "1080p", Icons.Rounded.Hd),
                    SegmentOption(ResolutionPreset.P720, "720p", Icons.Rounded.Sd),
                ),
                selected = pet.resolution,
                onSelect = { preset -> updateAndSync { it.copy(resolution = preset) } },
            )

            Spacer(modifier = Modifier.height(14.dp))
            HorizontalDivider(color = p.line)
            Spacer(modifier = Modifier.height(14.dp))

            MonoSectionHeader(
                icon = Icons.Rounded.OpenWith,
                title = "位置與大小",
                helpText = "進入全螢幕灰底畫布，單指拖拽調節位置、雙指捏合縮放尺寸。",
                trailing = {
                    Text(
                        text = "${pet.widthDp}×${pet.heightDp}dp",
                        color = p.mute,
                        fontSize = 12.sp,
                    )
                },
            )
            Spacer(modifier = Modifier.height(10.dp))
            MonoPillButton(
                icon = Icons.Rounded.OpenWith,
                label = "進入全螢幕位置與大小調節",
                primary = true,
                onClick = { PositionAdjustActivity.start(context, pet.id) },
                modifier = Modifier.fillMaxWidth(),
            )
        }

        // Video Playback Card (only for videos)
        if (pet.mediaType == MediaType.VIDEO) {
            MonoCard(modifier = Modifier.fillMaxWidth()) {
                MonoSwitchRow(
                    icon = Icons.Rounded.Loop,
                    title = "影片循環播放",
                    checked = pet.videoLoop,
                    onCheckedChange = { loop -> updateAndSync { it.copy(videoLoop = loop) } },
                    helpText = "關閉後影片僅播放一次；可透過邏輯工具再次觸發重播。",
                )
                if (pet.videoLoop) {
                    Spacer(modifier = Modifier.height(8.dp))
                    val hasGap = pet.loopGapMs > 0
                    MonoSectionHeader(
                        icon = Icons.Rounded.Timer,
                        title = if (hasGap) "循環間隔 ${(pet.loopGapMs / 1000f)}s" else "循環模式",
                        helpText = "「無縫」將連續不間斷循環；「明顯間隔」會在每次播畢後暫停停頓指定秒數再重播。",
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    MonoSegmentedBar(
                        options = listOf(
                            SegmentOption(false, "無縫循環", Icons.Rounded.Loop),
                            SegmentOption(true, "明顯間隔", Icons.Rounded.PauseCircleOutline),
                        ),
                        selected = hasGap,
                        onSelect = { gap ->
                            updateAndSync { it.copy(loopGapMs = if (gap) 1500 else 0) }
                        },
                    )
                    if (hasGap) {
                        Spacer(modifier = Modifier.height(6.dp))
                        MonoSlider(
                            value = pet.loopGapMs.toFloat(),
                            onValueChange = { ms -> updateAndSync { it.copy(loopGapMs = (ms / 100f).roundToInt() * 100) } },
                            valueRange = 500f..5000f,
                        )
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
                MonoSwitchRow(
                    icon = Icons.Rounded.VolumeOff,
                    title = "影片靜音",
                    checked = pet.videoMuted,
                    onCheckedChange = { muted -> updateAndSync { it.copy(videoMuted = muted) } },
                )
            }
        }

        // Touch & Interaction Card
        MonoCard(modifier = Modifier.fillMaxWidth()) {
            MonoSwitchRow(
                icon = Icons.Rounded.TouchApp,
                title = "觸控穿透",
                checked = pet.touchPassthrough,
                onCheckedChange = { pass -> updateAndSync { it.copy(touchPassthrough = pass) } },
                helpText = "開啟後所有點擊都會穿透桌寵直接操作底層應用。若 Android 12+ 系統因防遮擋策略使一般懸浮窗變淡，請於「權限」頁開啟無障礙服務，系統將自動升級為免變淡的無障礙懸浮層。",
            )
            HorizontalDivider(color = p.line, modifier = Modifier.padding(vertical = 4.dp))
            MonoSwitchRow(
                icon = Icons.Rounded.OpenWith,
                title = "直接拖拽調節位置與大小",
                checked = pet.allowDirectTransform,
                enabled = !pet.touchPassthrough,
                onCheckedChange = { allow -> updateAndSync { it.copy(allowDirectTransform = allow) } },
                helpText = "僅在「觸控穿透」關閉時生效。開啟後可直接在桌面上單指拖動、雙指縮放桌寵。",
            )
            HorizontalDivider(color = p.line, modifier = Modifier.padding(vertical = 4.dp))
            MonoSwitchRow(
                icon = Icons.Rounded.PowerSettingsNew,
                title = "獨立啟用開關",
                checked = pet.enabled,
                onCheckedChange = onToggleEnabled,
            )
        }

        Spacer(modifier = Modifier.height(92.dp))
    }
}

@Composable
private fun EmptyPetDetailPlaceholder(onAddPet: () -> Unit) {
    val p = LocalWusperPalette.current
    MonoCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 36.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(CircleShape)
                    .background(p.wash)
                    .border(1.dp, p.line, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Rounded.Pets, contentDescription = null, tint = p.ink, modifier = Modifier.size(26.dp))
            }
            Text(text = "尚無桌寵", color = p.ink, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
            MonoPillButton(
                icon = Icons.Rounded.Add,
                label = "選擇圖片或影片",
                primary = true,
                onClick = onAddPet,
            )
        }
    }
}
