package com.wusper.floatpet.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountTree
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Pets
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wusper.floatpet.data.FloatRepository
import com.wusper.floatpet.engine.LogicEngine
import com.wusper.floatpet.model.PetConfig
import com.wusper.floatpet.ui.components.MonoIconButton
import com.wusper.floatpet.ui.screens.CutoutStudioScreen
import com.wusper.floatpet.ui.screens.LogicScreen
import com.wusper.floatpet.ui.screens.PermissionsScreen
import com.wusper.floatpet.ui.screens.PetsScreen
import com.wusper.floatpet.ui.screens.RecordsScreen
import com.wusper.floatpet.ui.theme.LocalWusperPalette
import com.wusper.floatpet.ui.theme.WusperFloatTheme

private enum class MainTab(val label: String, val icon: ImageVector) {
    PETS("桌寵", Icons.Rounded.Pets),
    CUTOUT("摳圖", Icons.Rounded.AutoFixHigh),
    RECORDS("記錄", Icons.Rounded.PhotoLibrary),
    LOGIC("邏輯", Icons.Rounded.AccountTree),
    PERMISSIONS("權限", Icons.Rounded.Shield),
}

@Composable
fun WusperFloatRoot(
    repository: FloatRepository,
    logicEngine: LogicEngine,
) {
    val darkTheme by repository.darkTheme.collectAsState()
    val config = LocalConfiguration.current
    val isExpanded = config.screenWidthDp >= 600

    var currentTab by remember { mutableStateOf(MainTab.PETS) }
    var cutoutTargetPet by remember { mutableStateOf<PetConfig?>(null) }
    var cutoutInitialPath by remember { mutableStateOf<String?>(null) }

    WusperFloatTheme(darkTheme = darkTheme) {
        val p = LocalWusperPalette.current

        if (isExpanded) {
            // Tablet adaptive layout: sleek left NavigationRail + main workspace
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .background(p.paper)
                    .statusBarsPadding()
                    .navigationBarsPadding(),
            ) {
                Column(
                    modifier = Modifier
                        .width(88.dp)
                        .fillMaxHeight()
                        .background(p.paper)
                        .padding(vertical = 16.dp, horizontal = 10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(p.pillBg),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("W", color = p.pillInk, fontWeight = FontWeight.Black, fontSize = 18.sp)
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    MainTab.entries.forEach { tab ->
                        val active = tab == currentTab
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(if (active) p.pillBg else Color.Transparent)
                                .clickable { currentTab = tab }
                                .padding(vertical = 10.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Icon(
                                imageVector = tab.icon,
                                contentDescription = tab.label,
                                tint = if (active) p.pillInk else p.mute,
                                modifier = Modifier.size(20.dp),
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = tab.label,
                                color = if (active) p.pillInk else p.mute,
                                fontSize = 11.sp,
                                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                            )
                        }
                    }
                    Spacer(modifier = Modifier.weight(1f))
                    MonoIconButton(
                        icon = if (darkTheme) Icons.Rounded.LightMode else Icons.Rounded.DarkMode,
                        contentDescription = "切換主題",
                        onClick = { repository.setDarkTheme(!darkTheme) },
                    )
                }

                VerticalDivider(color = p.line)

                Column(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    TopBrandHeader(
                        darkTheme = darkTheme,
                        showThemeToggle = false,
                        onToggleTheme = {},
                    )
                    HorizontalDivider(color = p.line)
                    Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                        MainTabContent(
                            tab = currentTab,
                            repository = repository,
                            logicEngine = logicEngine,
                            isExpanded = true,
                            cutoutTargetPet = cutoutTargetPet,
                            cutoutInitialPath = cutoutInitialPath,
                            onOpenCutoutForPet = { pet ->
                                cutoutTargetPet = pet
                                cutoutInitialPath = null
                                currentTab = MainTab.CUTOUT
                            },
                            onOpenCutoutForPath = { path ->
                                cutoutTargetPet = null
                                cutoutInitialPath = path
                                currentTab = MainTab.CUTOUT
                            },
                            onClearCutoutTarget = { cutoutTargetPet = null },
                            onClearCutoutInitialPath = { cutoutInitialPath = null },
                            onNavigatePets = { currentTab = MainTab.PETS },
                            onNavigatePermissions = { currentTab = MainTab.PERMISSIONS },
                        )
                    }
                }
            }
        } else {
            // Phone layout: Top bar + content + floating capsule Bottom Navigation Bar
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(p.paper)
                    .statusBarsPadding(),
            ) {
                Column(modifier = Modifier.fillMaxSize()) {
                    TopBrandHeader(
                        darkTheme = darkTheme,
                        showThemeToggle = true,
                        onToggleTheme = { repository.setDarkTheme(!darkTheme) },
                    )
                    HorizontalDivider(color = p.line)
                    Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                        MainTabContent(
                            tab = currentTab,
                            repository = repository,
                            logicEngine = logicEngine,
                            isExpanded = false,
                            cutoutTargetPet = cutoutTargetPet,
                            cutoutInitialPath = cutoutInitialPath,
                            onOpenCutoutForPet = { pet ->
                                cutoutTargetPet = pet
                                cutoutInitialPath = null
                                currentTab = MainTab.CUTOUT
                            },
                            onOpenCutoutForPath = { path ->
                                cutoutTargetPet = null
                                cutoutInitialPath = path
                                currentTab = MainTab.CUTOUT
                            },
                            onClearCutoutTarget = { cutoutTargetPet = null },
                            onClearCutoutInitialPath = { cutoutInitialPath = null },
                            onNavigatePets = { currentTab = MainTab.PETS },
                            onNavigatePermissions = { currentTab = MainTab.PERMISSIONS },
                        )
                    }
                }

                // Floating monochrome capsule bottom navigation bar (5 tabs: icon + label)
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                        .padding(horizontal = 12.dp, vertical = 12.dp)
                        .fillMaxWidth()
                        .clip(CircleShape)
                        .background(p.paper)
                        .border(1.dp, p.line, CircleShape)
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    MainTab.entries.forEach { tab ->
                        val active = tab == currentTab
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .clip(CircleShape)
                                .background(if (active) p.pillBg else Color.Transparent)
                                .clickable { currentTab = tab },
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                        ) {
                            Icon(
                                imageVector = tab.icon,
                                contentDescription = tab.label,
                                tint = if (active) p.pillInk else p.mute,
                                modifier = Modifier.size(18.dp),
                            )
                            Text(
                                text = tab.label,
                                color = if (active) p.pillInk else p.mute,
                                fontSize = 10.sp,
                                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TopBrandHeader(
    darkTheme: Boolean,
    showThemeToggle: Boolean,
    onToggleTheme: () -> Unit,
) {
    val p = LocalWusperPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(28.dp)
                .clip(CircleShape)
                .background(p.pillBg),
            contentAlignment = Alignment.Center,
        ) {
            Text("W", color = p.pillInk, fontWeight = FontWeight.Black, fontSize = 14.sp)
        }
        Spacer(modifier = Modifier.width(10.dp))
        Text(
            text = "Wusper Float",
            color = p.ink,
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = (-0.3).sp,
        )
        Spacer(modifier = Modifier.weight(1f))
        if (showThemeToggle) {
            MonoIconButton(
                icon = if (darkTheme) Icons.Rounded.LightMode else Icons.Rounded.DarkMode,
                contentDescription = "切換主題",
                onClick = onToggleTheme,
                modifier = Modifier.size(34.dp),
            )
        }
    }
}

@Composable
private fun MainTabContent(
    tab: MainTab,
    repository: FloatRepository,
    logicEngine: LogicEngine,
    isExpanded: Boolean,
    cutoutTargetPet: PetConfig?,
    cutoutInitialPath: String?,
    onOpenCutoutForPet: (PetConfig) -> Unit,
    onOpenCutoutForPath: (String) -> Unit,
    onClearCutoutTarget: () -> Unit,
    onClearCutoutInitialPath: () -> Unit,
    onNavigatePets: () -> Unit,
    onNavigatePermissions: () -> Unit,
) {
    when (tab) {
        MainTab.PETS -> PetsScreen(
            repository = repository,
            isExpanded = isExpanded,
            onOpenCutoutForPet = onOpenCutoutForPet,
            onNavigatePermissions = onNavigatePermissions,
        )
        MainTab.CUTOUT -> CutoutStudioScreen(
            repository = repository,
            isExpanded = isExpanded,
            targetPet = cutoutTargetPet,
            initialImagePath = cutoutInitialPath,
            onClearTargetPet = onClearCutoutTarget,
            onClearInitialPath = onClearCutoutInitialPath,
            onSavedToPet = onNavigatePets,
        )
        MainTab.RECORDS -> RecordsScreen(
            repository = repository,
            isExpanded = isExpanded,
            onOpenCutoutForPath = onOpenCutoutForPath,
            onNavigatePets = onNavigatePets,
        )
        MainTab.LOGIC -> LogicScreen(
            repository = repository,
            logicEngine = logicEngine,
            isExpanded = isExpanded,
        )
        MainTab.PERMISSIONS -> PermissionsScreen(repository = repository)
    }
}
