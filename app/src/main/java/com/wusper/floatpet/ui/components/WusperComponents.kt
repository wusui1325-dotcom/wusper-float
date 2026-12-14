package com.wusper.floatpet.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.QuestionMark
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wusper.floatpet.ui.theme.LocalWusperPalette

/**
 * Circular '?' button that keeps the main interface ultra-minimal while revealing
 * concise explanations on tap.
 */
@Composable
fun HelpBadge(
    title: String,
    explanation: String,
    modifier: Modifier = Modifier,
) {
    val p = LocalWusperPalette.current
    var showDialog by remember { mutableStateOf(false) }

    Box(
        modifier = modifier
            .size(20.dp)
            .clip(CircleShape)
            .border(1.dp, p.line, CircleShape)
            .background(p.wash)
            .clickable { showDialog = true },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = Icons.Rounded.QuestionMark,
            contentDescription = title,
            tint = p.mute,
            modifier = Modifier.size(12.dp),
        )
    }

    if (showDialog) {
        AlertDialog(
            onDismissRequest = { showDialog = false },
            containerColor = p.paper,
            titleContentColor = p.ink,
            textContentColor = p.mute,
            shape = RoundedCornerShape(20.dp),
            title = {
                Text(text = title, fontWeight = FontWeight.Bold, fontSize = 16.sp)
            },
            text = {
                Text(text = explanation, fontSize = 14.sp, lineHeight = 20.sp)
            },
            confirmButton = {
                MonoPillButton(
                    icon = Icons.Rounded.Check,
                    label = "了解",
                    primary = true,
                    onClick = { showDialog = false },
                )
            },
        )
    }
}

@Composable
fun MonoCard(
    modifier: Modifier = Modifier,
    highlighted: Boolean = false,
    contentPadding: PaddingValues = PaddingValues(14.dp),
    content: @Composable ColumnScope.() -> Unit,
) {
    val p = LocalWusperPalette.current
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(18.dp),
        color = if (highlighted) p.wash else p.paper,
        border = BorderStroke(if (highlighted) 1.5.dp else 1.dp, if (highlighted) p.ink else p.line),
        shadowElevation = 0.dp,
    ) {
        Column(modifier = Modifier.padding(contentPadding), content = content)
    }
}

@Composable
fun MonoPillButton(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    primary: Boolean = false,
    enabled: Boolean = true,
) {
    val p = LocalWusperPalette.current
    if (primary) {
        Button(
            onClick = onClick,
            enabled = enabled,
            modifier = modifier.height(40.dp),
            shape = CircleShape,
            colors = ButtonDefaults.buttonColors(
                containerColor = p.pillBg,
                contentColor = p.pillInk,
                disabledContainerColor = p.surface,
                disabledContentColor = p.mute,
            ),
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
            elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp, 0.dp),
        ) {
            Icon(imageVector = icon, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text(text = label, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    } else {
        OutlinedButton(
            onClick = onClick,
            enabled = enabled,
            modifier = modifier.height(40.dp),
            shape = CircleShape,
            border = BorderStroke(1.dp, if (enabled) p.line else p.surface),
            colors = ButtonDefaults.outlinedButtonColors(
                containerColor = p.paper,
                contentColor = p.ink,
                disabledContentColor = p.mute,
            ),
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
        ) {
            Icon(imageVector = icon, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text(text = label, fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
fun MonoIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    enabled: Boolean = true,
) {
    val p = LocalWusperPalette.current
    val bg = when {
        !enabled -> p.wash
        selected -> p.pillBg
        else -> p.paper
    }
    val fg = when {
        !enabled -> p.mute
        selected -> p.pillInk
        else -> p.ink
    }
    Box(
        modifier = modifier
            .size(38.dp)
            .clip(CircleShape)
            .background(bg)
            .border(1.dp, if (selected) p.pillBg else p.line, CircleShape)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(imageVector = icon, contentDescription = contentDescription, tint = fg, modifier = Modifier.size(18.dp))
    }
}

@Composable
fun MonoSectionHeader(
    icon: ImageVector,
    title: String,
    helpText: String? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    val p = LocalWusperPalette.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(imageVector = icon, contentDescription = null, tint = p.ink, modifier = Modifier.size(18.dp))
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = title,
            color = p.ink,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (helpText != null) {
            Spacer(modifier = Modifier.width(6.dp))
            HelpBadge(title = title, explanation = helpText)
        }
        Spacer(modifier = Modifier.weight(1f))
        trailing?.invoke()
    }
}

@Composable
fun MonoSwitchRow(
    icon: ImageVector,
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    helpText: String? = null,
) {
    val p = LocalWusperPalette.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (enabled) p.ink else p.mute,
            modifier = Modifier.size(18.dp),
        )
        Spacer(modifier = Modifier.width(10.dp))
        Text(
            text = title,
            color = if (enabled) p.ink else p.mute,
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
        )
        if (helpText != null) {
            Spacer(modifier = Modifier.width(6.dp))
            HelpBadge(title = title, explanation = helpText)
        }
        Spacer(modifier = Modifier.weight(1f))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            enabled = enabled,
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

data class SegmentOption<T>(
    val value: T,
    val label: String,
    val icon: ImageVector,
)

@Composable
fun <T> MonoSegmentedBar(
    options: List<SegmentOption<T>>,
    selected: T,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
) {
    val p = LocalWusperPalette.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(CircleShape)
            .background(p.wash)
            .border(1.dp, p.line, CircleShape)
            .padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        options.forEach { opt ->
            val active = opt.value == selected
            Row(
                modifier = Modifier
                    .weight(1f)
                    .height(34.dp)
                    .clip(CircleShape)
                    .background(if (active) p.pillBg else Color.Transparent)
                    .clickable { onSelect(opt.value) }
                    .padding(horizontal = 8.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = opt.icon,
                    contentDescription = null,
                    tint = if (active) p.pillInk else p.mute,
                    modifier = Modifier.size(14.dp),
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = opt.label,
                    color = if (active) p.pillInk else p.mute,
                    fontSize = 12.sp,
                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
fun MonoSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    valueRange: ClosedFloatingPointRange<Float>,
    modifier: Modifier = Modifier,
    steps: Int = 0,
) {
    val p = LocalWusperPalette.current
    Slider(
        value = value,
        onValueChange = onValueChange,
        valueRange = valueRange,
        steps = steps,
        modifier = modifier,
        colors = SliderDefaults.colors(
            thumbColor = p.ink,
            activeTrackColor = p.ink,
            inactiveTrackColor = p.surface,
        ),
    )
}

@Composable
fun CheckerboardBackground(
    modifier: Modifier = Modifier,
    cellSizeDp: Float = 10f,
) {
    Canvas(modifier = modifier) {
        val cellPx = cellSizeDp * density
        val cols = (size.width / cellPx).toInt() + 1
        val rows = (size.height / cellPx).toInt() + 1
        val light = Color(0xFFE6E6E9)
        val dark = Color(0xFFC8C8CE)
        for (r in 0 until rows) {
            for (c in 0 until cols) {
                drawRect(
                    color = if ((r + c) % 2 == 0) light else dark,
                    topLeft = Offset(c * cellPx, r * cellPx),
                    size = Size(cellPx, cellPx),
                )
            }
        }
    }
}
