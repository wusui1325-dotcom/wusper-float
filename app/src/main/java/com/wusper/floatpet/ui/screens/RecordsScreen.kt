package com.wusper.floatpet.ui.screens

import android.widget.Toast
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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.PermMedia
import androidx.compose.material.icons.rounded.Pets
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.wusper.floatpet.data.FloatRepository
import com.wusper.floatpet.data.MediaStorageHelper
import com.wusper.floatpet.model.MediaRecord
import com.wusper.floatpet.model.MediaRecordSource
import com.wusper.floatpet.model.MediaType
import com.wusper.floatpet.model.PetConfig
import com.wusper.floatpet.service.PetOverlayService
import com.wusper.floatpet.ui.components.CheckerboardBackground
import com.wusper.floatpet.ui.components.MonoCard
import com.wusper.floatpet.ui.components.MonoIconButton
import com.wusper.floatpet.ui.components.MonoPillButton
import com.wusper.floatpet.ui.components.MonoSectionHeader
import com.wusper.floatpet.ui.components.MonoSegmentedBar
import com.wusper.floatpet.ui.components.SegmentOption
import com.wusper.floatpet.ui.theme.LocalWusperPalette
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class RecordFilter { ALL, IMPORT, CUTOUT }

@Composable
fun RecordsScreen(
    repository: FloatRepository,
    isExpanded: Boolean,
    onOpenCutoutForPath: (String) -> Unit,
    onNavigatePets: () -> Unit,
) {
    val records by repository.records.collectAsState()
    val pets by repository.pets.collectAsState()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val p = LocalWusperPalette.current

    var filter by remember { mutableStateOf(RecordFilter.ALL) }
    var selectedRecord by remember { mutableStateOf<MediaRecord?>(null) }

    val filtered = remember(records, filter) {
        when (filter) {
            RecordFilter.ALL -> records
            RecordFilter.IMPORT -> records.filter { it.source == MediaRecordSource.IMPORT }
            RecordFilter.CUTOUT -> records.filter { it.source == MediaRecordSource.CUTOUT }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        MonoSectionHeader(
            icon = Icons.Rounded.PhotoLibrary,
            title = "媒體與摳圖記錄 (${records.size}/${FloatRepository.MAX_RECORDS})",
            helpText = "自動記錄每一張匯入的媒體與每一次完成的摳圖。上限 100 張，超出時自動刪除最舊的記錄與未使用檔案。",
            trailing = {
                if (records.isNotEmpty()) {
                    MonoPillButton(
                        icon = Icons.Rounded.DeleteOutline,
                        label = "清空",
                        onClick = { repository.clearRecords() },
                    )
                }
            },
        )
        Spacer(modifier = Modifier.height(10.dp))

        MonoSegmentedBar(
            options = listOf(
                SegmentOption(RecordFilter.ALL, "全部 (${records.size})", Icons.Rounded.PhotoLibrary),
                SegmentOption(RecordFilter.IMPORT, "媒體", Icons.Rounded.PermMedia),
                SegmentOption(RecordFilter.CUTOUT, "摳圖", Icons.Rounded.AutoFixHigh),
            ),
            selected = filter,
            onSelect = { filter = it },
        )
        Spacer(modifier = Modifier.height(12.dp))

        if (filtered.isEmpty()) {
            MonoCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 36.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(54.dp)
                            .clip(CircleShape)
                            .background(p.wash)
                            .border(1.dp, p.line, CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Rounded.PhotoLibrary, contentDescription = null, tint = p.ink, modifier = Modifier.size(24.dp))
                    }
                    Text(text = "尚無媒體或摳圖記錄", color = p.ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        } else {
            val columns = if (isExpanded) 4 else 2
            LazyVerticalGrid(
                columns = GridCells.Fixed(columns),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(bottom = 96.dp),
            ) {
                items(filtered, key = { it.id }) { rec ->
                    RecordGridCard(
                        record = rec,
                        onClick = { selectedRecord = rec },
                        onSaveToDevice = {
                            scope.launch {
                                val ok = MediaStorageHelper.saveLocalMediaToDevice(
                                    context = context,
                                    localPath = rec.path,
                                    mediaType = rec.mediaType,
                                    prefix = if (rec.source == MediaRecordSource.CUTOUT) "WusperCutout" else "WusperMedia",
                                )
                                Toast.makeText(
                                    context,
                                    if (ok) "已儲存至裝置相簿 (WusperFloat)" else "儲存至裝置失敗",
                                    Toast.LENGTH_SHORT,
                                ).show()
                            }
                        },
                    )
                }
            }
        }
    }

    val activeRec = selectedRecord
    if (activeRec != null) {
        RecordDetailDialog(
            record = activeRec,
            pets = pets,
            onDismiss = { selectedRecord = null },
            onSaveToDevice = {
                scope.launch {
                    val ok = MediaStorageHelper.saveLocalMediaToDevice(
                        context = context,
                        localPath = activeRec.path,
                        mediaType = activeRec.mediaType,
                        prefix = if (activeRec.source == MediaRecordSource.CUTOUT) "WusperCutout" else "WusperMedia",
                    )
                    Toast.makeText(
                        context,
                        if (ok) "已儲存至裝置相簿 (WusperFloat)" else "儲存至裝置失敗",
                        Toast.LENGTH_SHORT,
                    ).show()
                }
            },
            onCreatePet = {
                val newPet = PetConfig(
                    name = activeRec.title.ifBlank { "桌寵 ${pets.size + 1}" },
                    mediaPath = activeRec.path,
                    mediaType = activeRec.mediaType,
                    enabled = false,
                )
                repository.upsertPet(newPet)
                Toast.makeText(context, "已建立新桌寵", Toast.LENGTH_SHORT).show()
                selectedRecord = null
                onNavigatePets()
            },
            onApplyToPet = { pet ->
                repository.updatePet(pet.id) {
                    it.copy(mediaPath = activeRec.path, mediaType = activeRec.mediaType)
                }
                PetOverlayService.sync(context)
                Toast.makeText(context, "已套用至 ${pet.name}", Toast.LENGTH_SHORT).show()
                selectedRecord = null
                onNavigatePets()
            },
            onSendToCutout = {
                selectedRecord = null
                onOpenCutoutForPath(activeRec.path)
            },
            onDelete = {
                repository.deleteMediaRecord(activeRec.id)
                selectedRecord = null
            },
        )
    }
}

@Composable
private fun RecordGridCard(
    record: MediaRecord,
    onClick: () -> Unit,
    onSaveToDevice: () -> Unit,
) {
    val p = LocalWusperPalette.current
    val thumb = remember(record.path, record.mediaType) {
        MediaStorageHelper.loadThumbnail(record.path, record.mediaType, maxSize = 260)?.asImageBitmap()
    }
    val timeLabel = remember(record.createdAt) {
        SimpleDateFormat("MM/dd HH:mm", Locale.getDefault()).format(Date(record.createdAt))
    }

    MonoCard(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        contentPadding = PaddingValues(8.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(RoundedCornerShape(12.dp))
                .border(1.dp, p.line, RoundedCornerShape(12.dp)),
            contentAlignment = Alignment.Center,
        ) {
            CheckerboardBackground(modifier = Modifier.fillMaxSize(), cellSizeDp = 7f)
            if (thumb != null) {
                Image(
                    bitmap = thumb,
                    contentDescription = record.title,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize().padding(6.dp),
                )
            } else {
                Icon(
                    imageVector = if (record.mediaType == MediaType.VIDEO) Icons.Rounded.Videocam else Icons.Rounded.Image,
                    contentDescription = null,
                    tint = p.mute,
                    modifier = Modifier.size(28.dp),
                )
            }

            // Source + type badge (top-start)
            Row(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(6.dp)
                    .clip(CircleShape)
                    .background(Color(0xDD0B0B0C))
                    .padding(horizontal = 7.dp, vertical = 3.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Icon(
                    imageVector = if (record.source == MediaRecordSource.CUTOUT) Icons.Rounded.AutoFixHigh else if (record.mediaType == MediaType.VIDEO) Icons.Rounded.Videocam else Icons.Rounded.Image,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(11.dp),
                )
                Text(
                    text = record.source.label,
                    color = Color.White,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Medium,
                )
            }

            // Quick save button (bottom-end)
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(6.dp)
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(Color(0xDD0B0B0C))
                    .clickable(onClick = onSaveToDevice),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Download,
                    contentDescription = "儲存至裝置",
                    tint = Color.White,
                    modifier = Modifier.size(15.dp),
                )
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = record.title,
            color = p.ink,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = "${record.mediaType.label} · $timeLabel",
            color = p.mute,
            fontSize = 10.sp,
            maxLines = 1,
        )
    }
}

@Composable
private fun RecordDetailDialog(
    record: MediaRecord,
    pets: List<PetConfig>,
    onDismiss: () -> Unit,
    onSaveToDevice: () -> Unit,
    onCreatePet: () -> Unit,
    onApplyToPet: (PetConfig) -> Unit,
    onSendToCutout: () -> Unit,
    onDelete: () -> Unit,
) {
    val p = LocalWusperPalette.current
    val preview = remember(record.path, record.mediaType) {
        MediaStorageHelper.loadThumbnail(record.path, record.mediaType, maxSize = 640)?.asImageBitmap()
    }
    var showPetPicker by remember { mutableStateOf(false) }

    Dialog(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(22.dp))
                .background(p.paper)
                .border(1.dp, p.line, RoundedCornerShape(22.dp))
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = if (record.source == MediaRecordSource.CUTOUT) Icons.Rounded.AutoFixHigh else Icons.Rounded.PermMedia,
                    contentDescription = null,
                    tint = p.ink,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "${record.source.label} · ${record.title}",
                    color = p.ink,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                MonoIconButton(
                    icon = Icons.Rounded.Close,
                    contentDescription = "關閉",
                    onClick = onDismiss,
                    modifier = Modifier.size(32.dp),
                )
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(210.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .border(1.dp, p.line, RoundedCornerShape(14.dp)),
                contentAlignment = Alignment.Center,
            ) {
                CheckerboardBackground(modifier = Modifier.fillMaxSize(), cellSizeDp = 9f)
                if (preview != null) {
                    Image(
                        bitmap = preview,
                        contentDescription = record.title,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize().padding(10.dp),
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                MonoPillButton(
                    icon = Icons.Rounded.Download,
                    label = "存至裝置",
                    primary = true,
                    onClick = onSaveToDevice,
                    modifier = Modifier.weight(1f),
                )
                MonoPillButton(
                    icon = Icons.Rounded.Add,
                    label = "建為桌寵",
                    onClick = onCreatePet,
                    modifier = Modifier.weight(1f),
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (pets.isNotEmpty()) {
                    Box(modifier = Modifier.weight(1f)) {
                        MonoPillButton(
                            icon = Icons.Rounded.Pets,
                            label = "套用桌寵",
                            onClick = { showPetPicker = true },
                            modifier = Modifier.fillMaxWidth(),
                        )
                        DropdownMenu(
                            expanded = showPetPicker,
                            onDismissRequest = { showPetPicker = false },
                            containerColor = p.paper,
                        ) {
                            pets.forEach { pet ->
                                DropdownMenuItem(
                                    text = { Text(pet.name, color = p.ink, fontSize = 13.sp) },
                                    onClick = {
                                        showPetPicker = false
                                        onApplyToPet(pet)
                                    },
                                )
                            }
                        }
                    }
                }
                if (record.mediaType == MediaType.IMAGE) {
                    MonoPillButton(
                        icon = Icons.Rounded.AutoFixHigh,
                        label = "摳圖精修",
                        onClick = onSendToCutout,
                        modifier = Modifier.weight(1f),
                    )
                }
                MonoIconButton(
                    icon = Icons.Rounded.DeleteOutline,
                    contentDescription = "刪除記錄",
                    onClick = onDelete,
                )
            }
        }
    }
}
