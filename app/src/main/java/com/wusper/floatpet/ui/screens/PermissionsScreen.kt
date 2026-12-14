package com.wusper.floatpet.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccessibilityNew
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.wusper.floatpet.data.FloatRepository
import com.wusper.floatpet.service.FloatAccessibilityService
import com.wusper.floatpet.service.PetOverlayService
import com.wusper.floatpet.ui.components.HelpBadge
import com.wusper.floatpet.ui.components.MonoCard
import com.wusper.floatpet.ui.components.MonoPillButton
import com.wusper.floatpet.ui.components.MonoSectionHeader
import com.wusper.floatpet.ui.components.MonoSwitchRow
import com.wusper.floatpet.ui.theme.LocalWusperPalette

@Composable
fun PermissionsScreen(
    repository: FloatRepository,
) {
    val context = LocalContext.current
    val darkTheme by repository.darkTheme.collectAsState()
    var refreshTick by remember { mutableIntStateOf(0) }

    val overlayGranted = remember(refreshTick) { Settings.canDrawOverlays(context) }
    val notificationGranted = remember(refreshTick) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }
    val accessibilityRunning = remember(refreshTick) { FloatAccessibilityService.isRunning }

    val notifLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) {
        refreshTick++
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        MonoSectionHeader(
            icon = Icons.Rounded.Shield,
            title = "權限與系統",
            helpText = "懸浮窗為必要權限；通知權限確保背景前景服務穩定；無障礙服務為可選增強，用於偵測開啟的應用程式以觸發邏輯規則。",
            trailing = {
                MonoPillButton(
                    icon = Icons.Rounded.Refresh,
                    label = "重新檢查",
                    onClick = { refreshTick++ },
                )
            },
        )

        PermissionItemCard(
            icon = Icons.Rounded.Layers,
            title = "懸浮窗權限",
            granted = overlayGranted,
            tag = "必要",
            helpText = "允許 Wusper Float 在其他應用程式上方顯示獨立懸浮桌寵。",
            onAction = {
                val intent = Intent(
                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:${context.packageName}"),
                )
                context.startActivity(intent)
            },
        )

        PermissionItemCard(
            icon = Icons.Rounded.Notifications,
            title = "通知權限",
            granted = notificationGranted,
            tag = "建議",
            helpText = "用於顯示極簡前景服務常駐通知，防止系統在背景回收懸浮桌寵。",
            onAction = {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                } else {
                    val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                        putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                    }
                    context.startActivity(intent)
                }
            },
        )

        PermissionItemCard(
            icon = Icons.Rounded.AccessibilityNew,
            title = "無障礙服務",
            granted = accessibilityRunning,
            tag = "可選增強",
            helpText = "可選項目。僅讀取前景應用程式套件名稱，用於邏輯工具中的「開啟應用」觸發器與「前景應用」條件，不讀取螢幕內容。",
            onAction = {
                context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
            },
        )

        MonoCard(modifier = Modifier.fillMaxWidth()) {
            MonoSwitchRow(
                icon = Icons.Rounded.DarkMode,
                title = "深色反相主題",
                checked = darkTheme,
                onCheckedChange = { repository.setDarkTheme(it) },
            )
            Spacer(modifier = Modifier.height(8.dp))
            MonoPillButton(
                icon = Icons.Rounded.PowerSettingsNew,
                label = "全部暫停懸浮桌寵",
                onClick = {
                    repository.pets.value.forEach { pet ->
                        if (pet.enabled) repository.updatePet(pet.id) { it.copy(enabled = false) }
                    }
                    PetOverlayService.sync(context)
                },
                modifier = Modifier.fillMaxWidth(),
            )
        }

        Spacer(modifier = Modifier.height(92.dp))
    }
}

@Composable
private fun PermissionItemCard(
    icon: ImageVector,
    title: String,
    granted: Boolean,
    tag: String,
    helpText: String,
    onAction: () -> Unit,
) {
    val p = LocalWusperPalette.current
    MonoCard(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(p.wash)
                    .border(1.dp, p.line, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, contentDescription = null, tint = p.ink, modifier = Modifier.size(20.dp))
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(text = title, color = p.ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                    Spacer(modifier = Modifier.width(6.dp))
                    HelpBadge(title = title, explanation = helpText)
                }
                Spacer(modifier = Modifier.height(2.dp))
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Icon(
                        imageVector = if (granted) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                        contentDescription = null,
                        tint = if (granted) p.ink else p.mute,
                        modifier = Modifier.size(13.dp),
                    )
                    Text(
                        text = "$tag · ${if (granted) "已啟用" else "未授予"}",
                        color = p.mute,
                        fontSize = 12.sp,
                    )
                }
            }
            MonoPillButton(
                icon = Icons.Rounded.OpenInNew,
                label = if (granted) "設定" else "前往授權",
                primary = !granted,
                onClick = onAction,
            )
        }
    }
}
