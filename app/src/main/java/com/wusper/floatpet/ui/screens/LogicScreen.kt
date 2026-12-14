package com.wusper.floatpet.ui.screens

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
import androidx.compose.material.icons.rounded.AccountTree
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.DataObject
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.FilterAlt
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Rule
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wusper.floatpet.data.FloatRepository
import com.wusper.floatpet.engine.LogicEngine
import com.wusper.floatpet.model.ActionType
import com.wusper.floatpet.model.CompareOp
import com.wusper.floatpet.model.ConditionMatchMode
import com.wusper.floatpet.model.ConditionType
import com.wusper.floatpet.model.LogicAction
import com.wusper.floatpet.model.LogicCondition
import com.wusper.floatpet.model.LogicRule
import com.wusper.floatpet.model.LogicVariable
import com.wusper.floatpet.model.MediaRecord
import com.wusper.floatpet.model.MediaType
import com.wusper.floatpet.model.PetConfig
import com.wusper.floatpet.model.TriggerType
import com.wusper.floatpet.model.VariableType
import com.wusper.floatpet.ui.components.MonoCard
import com.wusper.floatpet.ui.components.MonoIconButton
import com.wusper.floatpet.ui.components.MonoPillButton
import com.wusper.floatpet.ui.components.MonoSectionHeader
import com.wusper.floatpet.ui.components.MonoSegmentedBar
import com.wusper.floatpet.ui.components.SegmentOption
import com.wusper.floatpet.ui.theme.LocalWusperPalette
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class LogicTab { RULES, VARIABLES, LOGS }

@Composable
fun LogicScreen(
    repository: FloatRepository,
    logicEngine: LogicEngine,
    isExpanded: Boolean,
) {
    val rules by repository.rules.collectAsState()
    val variables by repository.variables.collectAsState()
    val pets by repository.pets.collectAsState()
    val records by repository.records.collectAsState()
    val logs by repository.logs.collectAsState()

    var activeTab by remember { mutableStateOf(LogicTab.RULES) }
    var selectedRuleId by remember { mutableStateOf<String?>(null) }

    val selectedRule = rules.firstOrNull { it.id == selectedRuleId }
        ?: if (isExpanded) rules.firstOrNull() else null

    val onCreateRule = {
        val rule = LogicRule(
            name = "邏輯 ${rules.size + 1}",
            actions = listOf(
                LogicAction(type = ActionType.SHOW_TOAST, value = "已觸發邏輯"),
            ),
        )
        repository.upsertRule(rule)
        selectedRuleId = rule.id
        activeTab = LogicTab.RULES
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        MonoSegmentedBar(
            options = listOf(
                SegmentOption(LogicTab.RULES, "規則 (${rules.size})", Icons.Rounded.AccountTree),
                SegmentOption(LogicTab.VARIABLES, "變數 (${variables.size})", Icons.Rounded.DataObject),
                SegmentOption(LogicTab.LOGS, "日誌", Icons.Rounded.History),
            ),
            selected = activeTab,
            onSelect = { activeTab = it },
        )
        Spacer(modifier = Modifier.height(12.dp))

        when (activeTab) {
            LogicTab.RULES -> {
                if (isExpanded) {
                    Row(
                        modifier = Modifier.fillMaxSize(),
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        Box(modifier = Modifier.weight(0.42f).fillMaxHeight()) {
                            RuleListPane(
                                rules = rules,
                                selectedRuleId = selectedRule?.id,
                                onSelect = { selectedRuleId = it.id },
                                onCreateRule = onCreateRule,
                                onToggleRule = { r, en -> repository.upsertRule(r.copy(enabled = en)) },
                                onRunRule = { logicEngine.runRuleManually(it) },
                                onDeleteRule = {
                                    repository.deleteRule(it.id)
                                    if (selectedRuleId == it.id) selectedRuleId = null
                                },
                            )
                        }
                        Box(modifier = Modifier.weight(0.58f).fillMaxHeight()) {
                            if (selectedRule != null) {
                                RuleEditorPane(
                                    rule = selectedRule,
                                    pets = pets,
                                    records = records,
                                    variables = variables,
                                    showBack = false,
                                    onBack = {},
                                    onUpdate = { repository.upsertRule(it) },
                                    onRunNow = { logicEngine.runRuleManually(selectedRule) },
                                )
                            } else {
                                EmptyLogicPlaceholder(onCreateRule = onCreateRule)
                            }
                        }
                    }
                } else {
                    if (selectedRule != null) {
                        RuleEditorPane(
                            rule = selectedRule,
                            pets = pets,
                            records = records,
                            variables = variables,
                            showBack = true,
                            onBack = { selectedRuleId = null },
                            onUpdate = { repository.upsertRule(it) },
                            onRunNow = { logicEngine.runRuleManually(selectedRule) },
                        )
                    } else {
                        RuleListPane(
                            rules = rules,
                            selectedRuleId = null,
                            onSelect = { selectedRuleId = it.id },
                            onCreateRule = onCreateRule,
                            onToggleRule = { r, en -> repository.upsertRule(r.copy(enabled = en)) },
                            onRunRule = { logicEngine.runRuleManually(it) },
                            onDeleteRule = { repository.deleteRule(it.id) },
                        )
                    }
                }
            }

            LogicTab.VARIABLES -> {
                VariablesPane(
                    variables = variables,
                    onUpsert = { repository.upsertVariable(it) },
                    onDelete = { repository.deleteVariable(it.id) },
                )
            }

            LogicTab.LOGS -> {
                LogsPane(
                    logs = logs,
                    onClear = { repository.clearLogs() },
                )
            }
        }
    }
}

@Composable
private fun RuleListPane(
    rules: List<LogicRule>,
    selectedRuleId: String?,
    onSelect: (LogicRule) -> Unit,
    onCreateRule: () -> Unit,
    onToggleRule: (LogicRule, Boolean) -> Unit,
    onRunRule: (LogicRule) -> Unit,
    onDeleteRule: (LogicRule) -> Unit,
) {
    val p = LocalWusperPalette.current
    Column(modifier = Modifier.fillMaxSize()) {
        MonoSectionHeader(
            icon = Icons.Rounded.AccountTree,
            title = "自動化邏輯",
            helpText = "完整「觸發 → 條件 → 執行」引擎。支援桌寵狀態判定、替換桌寵、替換桌寵媒體、變數計算與前景應用觸發。",
            trailing = {
                MonoPillButton(
                    icon = Icons.Rounded.Add,
                    label = "新建邏輯",
                    primary = true,
                    onClick = onCreateRule,
                )
            },
        )
        Spacer(modifier = Modifier.height(10.dp))

        if (rules.isEmpty()) {
            EmptyLogicPlaceholder(onCreateRule = onCreateRule)
        } else {
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(bottom = 96.dp),
            ) {
                items(rules, key = { it.id }) { rule ->
                    MonoCard(
                        highlighted = rule.id == selectedRuleId,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelect(rule) },
                        contentPadding = PaddingValues(12.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = rule.name,
                                    color = p.ink,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Spacer(modifier = Modifier.height(3.dp))
                                Text(
                                    text = "${rule.trigger.type.label} · ${rule.conditions.size} 條件 · ${rule.actions.size} 動作",
                                    color = p.mute,
                                    fontSize = 12.sp,
                                )
                            }
                            MonoIconButton(
                                icon = Icons.Rounded.PlayArrow,
                                contentDescription = "測試執行",
                                onClick = { onRunRule(rule) },
                                modifier = Modifier.size(34.dp),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            MonoIconButton(
                                icon = Icons.Rounded.DeleteOutline,
                                contentDescription = "刪除",
                                onClick = { onDeleteRule(rule) },
                                modifier = Modifier.size(34.dp),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Switch(
                                checked = rule.enabled,
                                onCheckedChange = { onToggleRule(rule, it) },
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
            }
        }
    }
}

@Composable
private fun RuleEditorPane(
    rule: LogicRule,
    pets: List<PetConfig>,
    records: List<MediaRecord>,
    variables: List<LogicVariable>,
    showBack: Boolean,
    onBack: () -> Unit,
    onUpdate: (LogicRule) -> Unit,
    onRunNow: () -> Unit,
) {
    val p = LocalWusperPalette.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Header: Back + Name + Run Now
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (showBack) {
                MonoIconButton(
                    icon = Icons.Rounded.ArrowBack,
                    contentDescription = "返回",
                    onClick = onBack,
                )
            }
            OutlinedTextField(
                value = rule.name,
                onValueChange = { onUpdate(rule.copy(name = it)) },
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
            MonoPillButton(
                icon = Icons.Rounded.PlayArrow,
                label = "測試",
                primary = true,
                onClick = onRunNow,
            )
        }

        // 1. TRIGGER CARD
        MonoCard(modifier = Modifier.fillMaxWidth()) {
            MonoSectionHeader(
                icon = Icons.Rounded.Bolt,
                title = "1. 觸發器",
                helpText = "定義什麼事件發生時啟動此邏輯。例如點擊桌寵、開啟指定應用（需開啟無障礙服務）、定時或變數變更。",
            )
            Spacer(modifier = Modifier.height(10.dp))

            MonoDropdownField(
                label = "觸發事件",
                selectedText = rule.trigger.type.label,
                options = TriggerType.entries.map { it to it.label },
                onSelect = { trigType ->
                    onUpdate(rule.copy(trigger = rule.trigger.copy(type = trigType)))
                },
            )

            val needsPet = rule.trigger.type in setOf(
                TriggerType.PET_TAP,
                TriggerType.PET_DOUBLE_TAP,
                TriggerType.PET_LONG_PRESS,
            )
            if (needsPet) {
                Spacer(modifier = Modifier.height(8.dp))
                val petOptions = listOf("" to "任意桌寵") + pets.map { it.id to it.name }
                val selectedPetLabel = petOptions.firstOrNull { it.first == rule.trigger.targetPetId }?.second ?: "任意桌寵"
                MonoDropdownField(
                    label = "目標桌寵",
                    selectedText = selectedPetLabel,
                    options = petOptions,
                    onSelect = { pid ->
                        onUpdate(rule.copy(trigger = rule.trigger.copy(targetPetId = pid)))
                    },
                )
            }

            val paramHint = when (rule.trigger.type) {
                TriggerType.APP_OPENED -> "應用套件名稱關鍵字（例如 youtube，留空代表任意）"
                TriggerType.TIME_INTERVAL -> "間隔秒數（例如 30）"
                TriggerType.VARIABLE_CHANGED -> "監聽變數名稱（留空代表任意）"
                else -> null
            }
            if (paramHint != null) {
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = rule.trigger.param,
                    onValueChange = { v -> onUpdate(rule.copy(trigger = rule.trigger.copy(param = v))) },
                    placeholder = { Text(paramHint, fontSize = 12.sp, color = p.mute) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = p.ink,
                        unfocusedBorderColor = p.line,
                        focusedTextColor = p.ink,
                        unfocusedTextColor = p.ink,
                    ),
                )
            }
        }

        // 2. CONDITIONS CARD
        MonoCard(modifier = Modifier.fillMaxWidth()) {
            MonoSectionHeader(
                icon = Icons.Rounded.FilterAlt,
                title = "2. 條件 (${rule.conditions.size})",
                helpText = "留空表示觸發即直接執行；支援桌寵啟用、類型、穿透、透明度、媒體判定與變數比較。",
                trailing = {
                    MonoPillButton(
                        icon = Icons.Rounded.Add,
                        label = "新增條件",
                        onClick = {
                            val defaultPet = pets.firstOrNull()?.id ?: ""
                            onUpdate(
                                rule.copy(
                                    conditions = rule.conditions + LogicCondition(
                                        type = ConditionType.PET_ENABLED,
                                        key = defaultPet,
                                        op = CompareOp.EQ,
                                        value = "true",
                                    ),
                                ),
                            )
                        },
                    )
                },
            )

            if (rule.conditions.size >= 2) {
                Spacer(modifier = Modifier.height(10.dp))
                MonoSegmentedBar(
                    options = listOf(
                        SegmentOption(ConditionMatchMode.ALL, "全部符合 (AND)", Icons.Rounded.Rule),
                        SegmentOption(ConditionMatchMode.ANY, "任一符合 (OR)", Icons.Rounded.Tune),
                    ),
                    selected = rule.matchMode,
                    onSelect = { mode -> onUpdate(rule.copy(matchMode = mode)) },
                )
            }

            rule.conditions.forEachIndexed { idx, cond ->
                Spacer(modifier = Modifier.height(10.dp))
                HorizontalDivider(color = p.line)
                Spacer(modifier = Modifier.height(10.dp))
                ConditionRowEditor(
                    condition = cond,
                    pets = pets,
                    records = records,
                    onChange = { updated ->
                        val next = rule.conditions.toMutableList().apply { this[idx] = updated }
                        onUpdate(rule.copy(conditions = next))
                    },
                    onRemove = {
                        onUpdate(rule.copy(conditions = rule.conditions.filterNot { it.id == cond.id }))
                    },
                )
            }
        }

        // 3. ACTIONS CARD
        MonoCard(modifier = Modifier.fillMaxWidth()) {
            MonoSectionHeader(
                icon = Icons.Rounded.PlayArrow,
                title = "3. 執行動作 (${rule.actions.size})",
                helpText = "條件滿足後依序執行。支援替換桌寵、替換桌寵媒體、調整透明度與變數計算；文字支援 {變數名}。",
                trailing = {
                    MonoPillButton(
                        icon = Icons.Rounded.Add,
                        label = "新增動作",
                        onClick = {
                            val defaultPet = pets.firstOrNull()?.id ?: ""
                            onUpdate(
                                rule.copy(
                                    actions = rule.actions + LogicAction(
                                        type = ActionType.SWAP_PET,
                                        targetId = defaultPet,
                                        mode = "keep_pos",
                                        value = pets.getOrNull(1)?.id ?: defaultPet,
                                    ),
                                ),
                            )
                        },
                    )
                },
            )

            rule.actions.forEachIndexed { idx, act ->
                Spacer(modifier = Modifier.height(10.dp))
                HorizontalDivider(color = p.line)
                Spacer(modifier = Modifier.height(10.dp))
                ActionRowEditor(
                    index = idx + 1,
                    action = act,
                    pets = pets,
                    records = records,
                    variables = variables,
                    onChange = { updated ->
                        val next = rule.actions.toMutableList().apply { this[idx] = updated }
                        onUpdate(rule.copy(actions = next))
                    },
                    onRemove = {
                        onUpdate(rule.copy(actions = rule.actions.filterNot { it.id == act.id }))
                    },
                )
            }
        }

        Spacer(modifier = Modifier.height(92.dp))
    }
}

@Composable
private fun ConditionRowEditor(
    condition: LogicCondition,
    pets: List<PetConfig>,
    records: List<MediaRecord>,
    onChange: (LogicCondition) -> Unit,
    onRemove: () -> Unit,
) {
    val p = LocalWusperPalette.current
    val petOpts = pets.map { it.id to it.name }
    val petLabel = petOpts.firstOrNull { it.first == condition.key }?.second ?: "選擇桌寵"

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(modifier = Modifier.weight(1f)) {
                MonoDropdownField(
                    label = "條件類型",
                    selectedText = condition.type.label,
                    options = ConditionType.entries.map { it to it.label },
                    onSelect = { onChange(condition.copy(type = it)) },
                )
            }
            MonoIconButton(
                icon = Icons.Rounded.DeleteOutline,
                contentDescription = "移除條件",
                onClick = onRemove,
                modifier = Modifier.size(34.dp),
            )
        }

        when (condition.type) {
            ConditionType.VARIABLE_COMPARE -> {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(
                        value = condition.key,
                        onValueChange = { onChange(condition.copy(key = it)) },
                        placeholder = { Text("變數名", fontSize = 12.sp) },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp),
                    )
                    Box(modifier = Modifier.width(92.dp)) {
                        MonoDropdownField(
                            label = "運算",
                            selectedText = condition.op.symbol,
                            options = CompareOp.entries.map { it to it.symbol },
                            onSelect = { onChange(condition.copy(op = it)) },
                        )
                    }
                    OutlinedTextField(
                        value = condition.value,
                        onValueChange = { onChange(condition.copy(value = it)) },
                        placeholder = { Text("值", fontSize = 12.sp) },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp),
                    )
                }
            }
            ConditionType.PET_ENABLED -> {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(modifier = Modifier.weight(1f)) {
                        MonoDropdownField(
                            label = "桌寵",
                            selectedText = petLabel,
                            options = petOpts,
                            onSelect = { onChange(condition.copy(key = it)) },
                        )
                    }
                    Box(modifier = Modifier.weight(1f)) {
                        MonoDropdownField(
                            label = "狀態",
                            selectedText = if (condition.value == "false") "已停用" else "已啟用",
                            options = listOf("true" to "已啟用", "false" to "已停用"),
                            onSelect = { onChange(condition.copy(value = it)) },
                        )
                    }
                }
            }
            ConditionType.PET_MEDIA_TYPE -> {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(modifier = Modifier.weight(1f)) {
                        MonoDropdownField(
                            label = "桌寵",
                            selectedText = petLabel,
                            options = petOpts,
                            onSelect = { onChange(condition.copy(key = it)) },
                        )
                    }
                    Box(modifier = Modifier.weight(1f)) {
                        MonoDropdownField(
                            label = "媒體類型",
                            selectedText = if (condition.value.equals("VIDEO", true)) "影片" else "圖片",
                            options = listOf("IMAGE" to "圖片", "VIDEO" to "影片"),
                            onSelect = { onChange(condition.copy(value = it)) },
                        )
                    }
                }
            }
            ConditionType.PET_PASSTHROUGH -> {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(modifier = Modifier.weight(1f)) {
                        MonoDropdownField(
                            label = "桌寵",
                            selectedText = petLabel,
                            options = petOpts,
                            onSelect = { onChange(condition.copy(key = it)) },
                        )
                    }
                    Box(modifier = Modifier.weight(1f)) {
                        MonoDropdownField(
                            label = "觸控穿透",
                            selectedText = if (condition.value == "false") "已關閉穿透" else "已開啟穿透",
                            options = listOf("true" to "已開啟穿透", "false" to "已關閉穿透"),
                            onSelect = { onChange(condition.copy(value = it)) },
                        )
                    }
                }
            }
            ConditionType.PET_OPACITY -> {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box(modifier = Modifier.weight(1f)) {
                        MonoDropdownField(
                            label = "桌寵",
                            selectedText = petLabel,
                            options = petOpts,
                            onSelect = { onChange(condition.copy(key = it)) },
                        )
                    }
                    Box(modifier = Modifier.width(86.dp)) {
                        MonoDropdownField(
                            label = "比較",
                            selectedText = condition.op.symbol,
                            options = CompareOp.entries.map { it to it.symbol },
                            onSelect = { onChange(condition.copy(op = it)) },
                        )
                    }
                    OutlinedTextField(
                        value = condition.value,
                        onValueChange = { onChange(condition.copy(value = it)) },
                        placeholder = { Text("0-100", fontSize = 12.sp) },
                        singleLine = true,
                        modifier = Modifier.width(86.dp),
                        shape = RoundedCornerShape(12.dp),
                    )
                }
            }
            ConditionType.PET_MEDIA_MATCH -> {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(modifier = Modifier.weight(1f)) {
                        MonoDropdownField(
                            label = "桌寵",
                            selectedText = petLabel,
                            options = petOpts,
                            onSelect = { onChange(condition.copy(key = it)) },
                        )
                    }
                    Box(modifier = Modifier.width(96.dp)) {
                        MonoDropdownField(
                            label = "比對",
                            selectedText = condition.op.symbol,
                            options = listOf(CompareOp.EQ to "==", CompareOp.NEQ to "!=", CompareOp.CONTAINS to "包含"),
                            onSelect = { onChange(condition.copy(op = it)) },
                        )
                    }
                }
                val recOpts = records.map { rec ->
                    rec.path to "${rec.source.label} · ${rec.title} (${rec.mediaType.label})"
                }
                val selectedRecLabel = recOpts.firstOrNull { it.first == condition.value }?.second
                    ?: if (condition.value.isNotBlank()) condition.value.substringAfterLast('/') else "從記錄選擇媒體"
                MonoDropdownField(
                    label = "比對媒體（從記錄選擇）",
                    selectedText = selectedRecLabel,
                    options = recOpts.ifEmpty { listOf("" to "尚無歷史記錄") },
                    onSelect = { if (it.isNotBlank()) onChange(condition.copy(value = it)) },
                )
            }
            ConditionType.BATTERY_LEVEL, ConditionType.FOREGROUND_APP -> {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box(modifier = Modifier.width(104.dp)) {
                        MonoDropdownField(
                            label = "比較",
                            selectedText = condition.op.symbol,
                            options = CompareOp.entries.map { it to it.symbol },
                            onSelect = { onChange(condition.copy(op = it)) },
                        )
                    }
                    OutlinedTextField(
                        value = condition.value,
                        onValueChange = { onChange(condition.copy(value = it)) },
                        placeholder = {
                            Text(
                                if (condition.type == ConditionType.BATTERY_LEVEL) "電量 0-100" else "應用包名",
                                fontSize = 12.sp,
                                color = p.mute,
                            )
                        },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp),
                    )
                }
            }
            ConditionType.IS_CHARGING -> {
                MonoDropdownField(
                    label = "充電狀態",
                    selectedText = if (condition.value == "false") "未充電" else "充電中",
                    options = listOf("true" to "充電中", "false" to "未充電"),
                    onSelect = { onChange(condition.copy(value = it)) },
                )
            }
            ConditionType.TIME_RANGE -> {
                OutlinedTextField(
                    value = condition.value,
                    onValueChange = { onChange(condition.copy(value = it)) },
                    placeholder = { Text("格式 HH:mm-HH:mm（例如 22:00-07:00）", fontSize = 12.sp, color = p.mute) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                )
            }
        }
    }
}

@Composable
private fun ActionRowEditor(
    index: Int,
    action: LogicAction,
    pets: List<PetConfig>,
    records: List<MediaRecord>,
    variables: List<LogicVariable>,
    onChange: (LogicAction) -> Unit,
    onRemove: () -> Unit,
) {
    val p = LocalWusperPalette.current
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(24.dp)
                    .clip(CircleShape)
                    .background(p.pillBg),
                contentAlignment = Alignment.Center,
            ) {
                Text(text = "$index", color = p.pillInk, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            }
            Box(modifier = Modifier.weight(1f)) {
                MonoDropdownField(
                    label = "動作類型",
                    selectedText = action.type.label,
                    options = ActionType.entries.map { it to it.label },
                    onSelect = { onChange(action.copy(type = it)) },
                )
            }
            MonoIconButton(
                icon = Icons.Rounded.DeleteOutline,
                contentDescription = "移除動作",
                onClick = onRemove,
                modifier = Modifier.size(34.dp),
            )
        }

        val petOpts = pets.map { it.id to it.name }
        val selectedPetName = petOpts.firstOrNull { it.first == action.targetId }?.second ?: "選擇桌寵"

        when (action.type) {
            ActionType.SET_VARIABLE -> {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(
                        value = action.targetId,
                        onValueChange = { onChange(action.copy(targetId = it)) },
                        placeholder = { Text("變數名", fontSize = 12.sp) },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp),
                    )
                    Box(modifier = Modifier.width(88.dp)) {
                        MonoDropdownField(
                            label = "模式",
                            selectedText = action.mode.ifBlank { "=" },
                            options = listOf("=" to "=", "+" to "+", "-" to "-", "*" to "*", "toggle" to "反轉"),
                            onSelect = { onChange(action.copy(mode = it)) },
                        )
                    }
                    OutlinedTextField(
                        value = action.value,
                        onValueChange = { onChange(action.copy(value = it)) },
                        placeholder = { Text("值", fontSize = 12.sp) },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp),
                    )
                }
            }
            ActionType.TOGGLE_PET, ActionType.SET_PASSTHROUGH -> {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(modifier = Modifier.weight(1f)) {
                        MonoDropdownField(
                            label = "桌寵",
                            selectedText = selectedPetName,
                            options = petOpts,
                            onSelect = { onChange(action.copy(targetId = it)) },
                        )
                    }
                    Box(modifier = Modifier.weight(1f)) {
                        MonoDropdownField(
                            label = "操作",
                            selectedText = when (action.mode) {
                                "on" -> "開啟"
                                "off" -> "關閉"
                                else -> "反轉切換"
                            },
                            options = listOf("toggle" to "反轉切換", "on" to "開啟", "off" to "關閉"),
                            onSelect = { onChange(action.copy(mode = it)) },
                        )
                    }
                }
            }
            ActionType.SWAP_PET -> {
                val replaceName = petOpts.firstOrNull { it.first == action.value }?.second ?: "選擇替換後桌寵"
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(modifier = Modifier.weight(1f)) {
                        MonoDropdownField(
                            label = "原桌寵（關閉）",
                            selectedText = selectedPetName,
                            options = petOpts,
                            onSelect = { onChange(action.copy(targetId = it)) },
                        )
                    }
                    Box(modifier = Modifier.weight(1f)) {
                        MonoDropdownField(
                            label = "替換為（啟用）",
                            selectedText = replaceName,
                            options = petOpts,
                            onSelect = { onChange(action.copy(value = it)) },
                        )
                    }
                }
                MonoDropdownField(
                    label = "位置處理",
                    selectedText = if (action.mode == "keep_own") "保留各自原本位置與大小" else "繼承原桌寵位置與大小",
                    options = listOf(
                        "keep_pos" to "繼承原桌寵位置與大小",
                        "keep_own" to "保留各自原本位置與大小",
                    ),
                    onSelect = { onChange(action.copy(mode = it)) },
                )
            }
            ActionType.REPLACE_PET_MEDIA -> {
                val recOpts = records.map { rec ->
                    rec to "${rec.source.label} · ${rec.title} (${rec.mediaType.label})"
                }
                val selectedRecLabel = records.firstOrNull { it.path == action.value }?.let {
                    "${it.source.label} · ${it.title} (${it.mediaType.label})"
                } ?: if (action.value.isNotBlank()) action.value.substringAfterLast('/') else "從記錄選擇媒體/摳圖"

                MonoDropdownField(
                    label = "目標桌寵",
                    selectedText = selectedPetName,
                    options = petOpts,
                    onSelect = { onChange(action.copy(targetId = it)) },
                )
                MonoDropdownField(
                    label = "替換為媒體（從歷史記錄選擇）",
                    selectedText = selectedRecLabel,
                    options = if (recOpts.isNotEmpty()) {
                        recOpts
                    } else {
                        listOf(
                            MediaRecord(title = "尚無記錄", path = "", mediaType = MediaType.IMAGE) to "尚無歷史記錄",
                        )
                    },
                    onSelect = { rec ->
                        if (rec.path.isNotBlank()) {
                            onChange(action.copy(value = rec.path, mode = rec.mediaType.name))
                        }
                    },
                )
            }
            ActionType.SET_PET_OPACITY -> {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(modifier = Modifier.weight(1f)) {
                        MonoDropdownField(
                            label = "桌寵",
                            selectedText = selectedPetName,
                            options = petOpts,
                            onSelect = { onChange(action.copy(targetId = it)) },
                        )
                    }
                    OutlinedTextField(
                        value = action.value,
                        onValueChange = { onChange(action.copy(value = it)) },
                        placeholder = { Text("透明度 10-100", fontSize = 12.sp) },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp),
                    )
                }
            }
            ActionType.MOVE_PET, ActionType.RESIZE_PET -> {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(modifier = Modifier.weight(1f)) {
                        MonoDropdownField(
                            label = "桌寵",
                            selectedText = selectedPetName,
                            options = petOpts,
                            onSelect = { onChange(action.copy(targetId = it)) },
                        )
                    }
                    OutlinedTextField(
                        value = action.value,
                        onValueChange = { onChange(action.copy(value = it)) },
                        placeholder = {
                            Text(
                                if (action.type == ActionType.MOVE_PET) "X,Y（例 120,240）" else "寬,高 dp（例 180,180）",
                                fontSize = 12.sp,
                            )
                        },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp),
                    )
                }
            }
            ActionType.PLAY_PAUSE_VIDEO -> {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(modifier = Modifier.weight(1f)) {
                        MonoDropdownField(
                            label = "桌寵",
                            selectedText = selectedPetName,
                            options = petOpts,
                            onSelect = { onChange(action.copy(targetId = it)) },
                        )
                    }
                    Box(modifier = Modifier.weight(1f)) {
                        MonoDropdownField(
                            label = "控制",
                            selectedText = when (action.mode) {
                                "play" -> "播放"
                                "pause" -> "暫停"
                                "restart" -> "從頭重播"
                                else -> "切換播放/暫停"
                            },
                            options = listOf("toggle" to "切換播放/暫停", "play" to "播放", "pause" to "暫停", "restart" to "從頭重播"),
                            onSelect = { onChange(action.copy(mode = it)) },
                        )
                    }
                }
            }
            ActionType.DELAY -> {
                OutlinedTextField(
                    value = action.value,
                    onValueChange = { onChange(action.copy(value = it)) },
                    placeholder = { Text("毫秒數（例如 1000）", fontSize = 12.sp) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                )
            }
            ActionType.SHOW_TOAST -> {
                OutlinedTextField(
                    value = action.value,
                    onValueChange = { onChange(action.copy(value = it)) },
                    placeholder = { Text("提示訊息，可用 {變數名}", fontSize = 12.sp) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                )
            }
        }
    }
}

@Composable
private fun VariablesPane(
    variables: List<LogicVariable>,
    onUpsert: (LogicVariable) -> Unit,
    onDelete: (LogicVariable) -> Unit,
) {
    val p = LocalWusperPalette.current
    var newName by remember { mutableStateOf("") }
    var newVal by remember { mutableStateOf("0") }
    var newType by remember { mutableStateOf(VariableType.NUMBER) }

    Column(modifier = Modifier.fillMaxSize()) {
        MonoCard(modifier = Modifier.fillMaxWidth()) {
            MonoSectionHeader(
                icon = Icons.Rounded.DataObject,
                title = "新增變數",
                helpText = "變數可供多條邏輯共用讀寫，用於計數、模式旗標或跨條件聯動。",
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = newName,
                    onValueChange = { newName = it },
                    placeholder = { Text("名稱（例 clicks）", fontSize = 12.sp) },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp),
                )
                OutlinedTextField(
                    value = newVal,
                    onValueChange = { newVal = it },
                    placeholder = { Text("初始值", fontSize = 12.sp) },
                    singleLine = true,
                    modifier = Modifier.weight(0.75f),
                    shape = RoundedCornerShape(12.dp),
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(modifier = Modifier.weight(1f)) {
                    MonoDropdownField(
                        label = "型別",
                        selectedText = newType.label,
                        options = VariableType.entries.map { it to it.label },
                        onSelect = { newType = it },
                    )
                }
                MonoPillButton(
                    icon = Icons.Rounded.Add,
                    label = "建立變數",
                    primary = true,
                    enabled = newName.trim().isNotBlank(),
                    onClick = {
                        onUpsert(LogicVariable(name = newName.trim(), type = newType, value = newVal.trim()))
                        newName = ""
                        newVal = "0"
                    },
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        LazyColumn(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(bottom = 96.dp),
        ) {
            items(variables, key = { it.id }) { v ->
                MonoCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Rounded.DataObject, contentDescription = null, tint = p.ink, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(text = v.name, color = p.ink, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                            Text(text = "${v.type.label} · 當前值：${v.value}", color = p.mute, fontSize = 12.sp)
                        }
                        MonoIconButton(
                            icon = Icons.Rounded.DeleteOutline,
                            contentDescription = "刪除變數",
                            onClick = { onDelete(v) },
                            modifier = Modifier.size(34.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LogsPane(
    logs: List<com.wusper.floatpet.model.LogicLogEntry>,
    onClear: () -> Unit,
) {
    val p = LocalWusperPalette.current
    val fmt = remember { SimpleDateFormat("HH:mm:ss", Locale.getDefault()) }

    Column(modifier = Modifier.fillMaxSize()) {
        MonoSectionHeader(
            icon = Icons.Rounded.History,
            title = "執行日誌 (${logs.size})",
            trailing = {
                if (logs.isNotEmpty()) {
                    MonoPillButton(
                        icon = Icons.Rounded.DeleteOutline,
                        label = "清空",
                        onClick = onClear,
                    )
                }
            },
        )
        Spacer(modifier = Modifier.height(10.dp))
        LazyColumn(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(bottom = 96.dp),
        ) {
            items(logs) { entry ->
                MonoCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = fmt.format(Date(entry.timestamp)),
                            color = p.mute,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(text = entry.ruleName, color = p.ink, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                            Text(text = entry.summary, color = p.mute, fontSize = 12.sp)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun <T> MonoDropdownField(
    label: String,
    selectedText: String,
    options: List<Pair<T, String>>,
    onSelect: (T) -> Unit,
) {
    val p = LocalWusperPalette.current
    var expanded by remember { mutableStateOf(false) }

    Box(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(p.wash)
                .border(1.dp, p.line, RoundedCornerShape(12.dp))
                .clickable { expanded = true }
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(text = label, color = p.mute, fontSize = 10.sp)
                Text(
                    text = selectedText,
                    color = p.ink,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            containerColor = p.paper,
        ) {
            options.forEach { (value, text) ->
                DropdownMenuItem(
                    text = { Text(text = text, color = p.ink, fontSize = 13.sp) },
                    onClick = {
                        expanded = false
                        onSelect(value)
                    },
                )
            }
        }
    }
}

@Composable
private fun EmptyLogicPlaceholder(onCreateRule: () -> Unit) {
    val p = LocalWusperPalette.current
    MonoCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(Icons.Rounded.AccountTree, contentDescription = null, tint = p.ink, modifier = Modifier.size(30.dp))
            Text(text = "尚無邏輯規則", color = p.ink, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
            MonoPillButton(
                icon = Icons.Rounded.Add,
                label = "新建第一條邏輯",
                primary = true,
                onClick = onCreateRule,
            )
        }
    }
}
