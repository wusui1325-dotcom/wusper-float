package com.wusper.floatpet.engine

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import com.wusper.floatpet.data.FloatRepository
import com.wusper.floatpet.model.ActionType
import com.wusper.floatpet.model.CompareOp
import com.wusper.floatpet.model.ConditionMatchMode
import com.wusper.floatpet.model.ConditionType
import com.wusper.floatpet.model.LogicAction
import com.wusper.floatpet.model.LogicCondition
import com.wusper.floatpet.model.LogicRule
import com.wusper.floatpet.model.MediaType
import com.wusper.floatpet.model.PetConfig
import com.wusper.floatpet.model.TriggerType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
import java.util.Calendar
import kotlin.math.roundToInt

data class EvaluationContext(
    val variables: Map<String, String>,
    val pets: Map<String, PetConfig>,
    val batteryPercent: Int = 100,
    val isCharging: Boolean = false,
    val foregroundApp: String = "",
    val currentMinutesOfDay: Int = 0,
)

object LogicEvaluator {

    fun compareValues(actual: String, op: CompareOp, expected: String): Boolean {
        val aNum = actual.trim().toDoubleOrNull()
        val eNum = expected.trim().toDoubleOrNull()
        return when (op) {
            CompareOp.EQ -> if (aNum != null && eNum != null) aNum == eNum else actual.equals(expected, ignoreCase = true)
            CompareOp.NEQ -> if (aNum != null && eNum != null) aNum != eNum else !actual.equals(expected, ignoreCase = true)
            CompareOp.GT -> if (aNum != null && eNum != null) aNum > eNum else actual > expected
            CompareOp.GTE -> if (aNum != null && eNum != null) aNum >= eNum else actual >= expected
            CompareOp.LT -> if (aNum != null && eNum != null) aNum < eNum else actual < expected
            CompareOp.LTE -> if (aNum != null && eNum != null) aNum <= eNum else actual <= expected
            CompareOp.CONTAINS -> actual.contains(expected, ignoreCase = true)
        }
    }

    fun isInTimeRange(minutesOfDay: Int, rangeSpec: String): Boolean {
        val parts = rangeSpec.split("-")
        if (parts.size != 2) return false
        val start = parseHmToMinutes(parts[0].trim()) ?: return false
        val end = parseHmToMinutes(parts[1].trim()) ?: return false
        return if (start <= end) {
            minutesOfDay in start..end
        } else {
            minutesOfDay >= start || minutesOfDay <= end
        }
    }

    private fun parseHmToMinutes(hm: String): Int? {
        val p = hm.split(":")
        if (p.size != 2) return null
        val h = p[0].toIntOrNull() ?: return null
        val m = p[1].toIntOrNull() ?: return null
        if (h !in 0..23 || m !in 0..59) return null
        return h * 60 + m
    }

    fun evaluateCondition(cond: LogicCondition, ctx: EvaluationContext): Boolean {
        return when (cond.type) {
            ConditionType.VARIABLE_COMPARE -> {
                val actual = ctx.variables[cond.key] ?: ""
                compareValues(actual, cond.op, cond.value)
            }
            ConditionType.PET_ENABLED -> {
                val pet = ctx.pets[cond.key] ?: return false
                val expected = cond.value.equals("true", ignoreCase = true) || cond.value == "1"
                pet.enabled == expected
            }
            ConditionType.PET_MEDIA_TYPE -> {
                val pet = ctx.pets[cond.key] ?: return false
                pet.mediaType.name.equals(cond.value, ignoreCase = true)
            }
            ConditionType.PET_PASSTHROUGH -> {
                val pet = ctx.pets[cond.key] ?: return false
                val expected = cond.value.equals("true", ignoreCase = true) || cond.value == "1"
                pet.touchPassthrough == expected
            }
            ConditionType.PET_OPACITY -> {
                val pet = ctx.pets[cond.key] ?: return false
                val pct = (pet.opacity * 100f).roundToInt().toString()
                compareValues(pct, cond.op, cond.value)
            }
            ConditionType.PET_MEDIA_MATCH -> {
                val pet = ctx.pets[cond.key] ?: return false
                compareValues(pet.mediaPath, cond.op, cond.value)
            }
            ConditionType.BATTERY_LEVEL -> {
                compareValues(ctx.batteryPercent.toString(), cond.op, cond.value)
            }
            ConditionType.IS_CHARGING -> {
                val expected = cond.value.equals("true", ignoreCase = true) || cond.value == "1"
                ctx.isCharging == expected
            }
            ConditionType.TIME_RANGE -> isInTimeRange(ctx.currentMinutesOfDay, cond.value)
            ConditionType.FOREGROUND_APP -> {
                compareValues(ctx.foregroundApp, cond.op, cond.value)
            }
        }
    }

    fun evaluateRuleConditions(rule: LogicRule, ctx: EvaluationContext): Boolean {
        if (rule.conditions.isEmpty()) return true
        return when (rule.matchMode) {
            ConditionMatchMode.ALL -> rule.conditions.all { evaluateCondition(it, ctx) }
            ConditionMatchMode.ANY -> rule.conditions.any { evaluateCondition(it, ctx) }
        }
    }

    fun computeVariableMutation(currentValue: String, mode: String, operand: String): String {
        val curNum = currentValue.trim().toDoubleOrNull() ?: 0.0
        val opNum = operand.trim().toDoubleOrNull() ?: 0.0
        return when (mode.lowercase()) {
            "+" -> formatNumber(curNum + opNum)
            "-" -> formatNumber(curNum - opNum)
            "*" -> formatNumber(curNum * opNum)
            "toggle" -> {
                val b = currentValue.equals("true", ignoreCase = true) || currentValue == "1"
                (!b).toString()
            }
            else -> operand
        }
    }

    private fun formatNumber(v: Double): String {
        return if (v == v.toLong().toDouble()) v.toLong().toString() else v.toString()
    }

    fun interpolateTemplate(template: String, variables: Map<String, String>): String {
        var out = template
        for ((k, v) in variables) {
            out = out.replace("{$k}", v)
        }
        return out
    }
}

class LogicEngine(
    private val context: Context,
    private val repository: FloatRepository,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val mainHandler = Handler(Looper.getMainLooper())

    var onVideoControl: ((petId: String, command: String) -> Unit)? = null
    var onSyncOverlays: (() -> Unit)? = null

    fun onTrigger(
        type: TriggerType,
        petId: String = "",
        param: String = "",
        depth: Int = 0,
    ) {
        if (depth > 4) return
        val rules = repository.rules.value.filter { it.enabled && it.trigger.type == type }
        if (rules.isEmpty()) return

        for (rule in rules) {
            val trig = rule.trigger
            val petMatches = trig.targetPetId.isBlank() || trig.targetPetId == petId
            val paramMatches = when (type) {
                TriggerType.APP_OPENED -> trig.param.isBlank() || param.contains(trig.param, ignoreCase = true)
                TriggerType.VARIABLE_CHANGED -> trig.param.isBlank() || trig.param == param
                else -> true
            }
            if (petMatches && paramMatches) {
                scope.launch {
                    executeRuleIfMatched(rule, depth)
                }
            }
        }
    }

    fun runRuleManually(rule: LogicRule) {
        scope.launch {
            executeActions(rule, depth = 0)
        }
    }

    private suspend fun executeRuleIfMatched(rule: LogicRule, depth: Int) {
        val ctx = buildEvaluationContext()
        if (!LogicEvaluator.evaluateRuleConditions(rule, ctx)) return
        executeActions(rule, depth)
    }

    private suspend fun executeActions(rule: LogicRule, depth: Int) {
        repository.appendLog(rule.name, "觸發執行 (${rule.actions.size} 個動作)")
        for (action in rule.actions) {
            executeSingleAction(action, depth)
        }
    }

    private suspend fun executeSingleAction(action: LogicAction, depth: Int) {
        when (action.type) {
            ActionType.SET_VARIABLE -> {
                val varName = action.targetId.trim()
                if (varName.isBlank()) return
                val current = repository.variables.value.firstOrNull { it.name == varName }?.value ?: "0"
                val interpolated = LogicEvaluator.interpolateTemplate(action.value, varMap())
                val nextVal = LogicEvaluator.computeVariableMutation(current, action.mode, interpolated)
                repository.setVariableValueByName(varName, nextVal)
                onTrigger(TriggerType.VARIABLE_CHANGED, param = varName, depth = depth + 1)
            }
            ActionType.TOGGLE_PET -> {
                val pet = repository.getPet(action.targetId) ?: return
                val nextEnabled = when (action.mode.lowercase()) {
                    "on" -> true
                    "off" -> false
                    else -> !pet.enabled
                }
                repository.updatePet(pet.id) { it.copy(enabled = nextEnabled) }
                onSyncOverlays?.invoke()
            }
            ActionType.SWAP_PET -> {
                val fromPet = repository.getPet(action.targetId) ?: return
                val toPet = repository.getPet(action.value) ?: return
                if (fromPet.id == toPet.id) return
                val keepBounds = !action.mode.equals("independent", ignoreCase = true)
                repository.updatePet(fromPet.id) { it.copy(enabled = false) }
                repository.updatePet(toPet.id) {
                    if (keepBounds) {
                        it.copy(
                            enabled = true,
                            xPx = fromPet.xPx,
                            yPx = fromPet.yPx,
                            widthDp = fromPet.widthDp,
                            heightDp = fromPet.heightDp,
                        )
                    } else {
                        it.copy(enabled = true)
                    }
                }
                onSyncOverlays?.invoke()
            }
            ActionType.REPLACE_PET_MEDIA -> {
                val pet = repository.getPet(action.targetId) ?: return
                val path = action.value.trim()
                if (path.isBlank() || !File(path).exists()) return
                val rec = repository.records.value.firstOrNull { it.path == path }
                val inferredType = rec?.mediaType
                    ?: if (action.mode.equals("VIDEO", ignoreCase = true) ||
                        path.lowercase().endsWith(".mp4") ||
                        path.lowercase().endsWith(".webm") ||
                        path.lowercase().endsWith(".mkv")
                    ) MediaType.VIDEO else MediaType.IMAGE
                repository.updatePet(pet.id) {
                    it.copy(mediaPath = path, mediaType = inferredType)
                }
                onSyncOverlays?.invoke()
            }
            ActionType.SET_PET_OPACITY -> {
                val pet = repository.getPet(action.targetId) ?: return
                val raw = LogicEvaluator.interpolateTemplate(action.value, varMap()).toFloatOrNull() ?: return
                val normalized = if (raw > 1f) (raw / 100f) else raw
                repository.updatePet(pet.id) { it.copy(opacity = normalized.coerceIn(0.05f, 1.0f)) }
                onSyncOverlays?.invoke()
            }
            ActionType.MOVE_PET -> {
                val pet = repository.getPet(action.targetId) ?: return
                val parts = action.value.split(",")
                if (parts.size < 2) return
                val dx = parts[0].trim().toIntOrNull() ?: return
                val dy = parts[1].trim().toIntOrNull() ?: return
                val isRelative = action.mode.equals("relative", ignoreCase = true)
                repository.updatePet(pet.id) {
                    if (isRelative) it.copy(xPx = it.xPx + dx, yPx = it.yPx + dy)
                    else it.copy(xPx = dx, yPx = dy)
                }
                onSyncOverlays?.invoke()
            }
            ActionType.RESIZE_PET -> {
                val pet = repository.getPet(action.targetId) ?: return
                val parts = action.value.split(",")
                val w = parts.getOrNull(0)?.trim()?.toIntOrNull() ?: return
                val h = parts.getOrNull(1)?.trim()?.toIntOrNull() ?: w
                repository.updatePet(pet.id) {
                    it.copy(widthDp = w.coerceIn(48, 720), heightDp = h.coerceIn(48, 720))
                }
                onSyncOverlays?.invoke()
            }
            ActionType.SET_PASSTHROUGH -> {
                val pet = repository.getPet(action.targetId) ?: return
                val nextVal = when (action.mode.lowercase()) {
                    "on" -> true
                    "off" -> false
                    else -> !pet.touchPassthrough
                }
                repository.updatePet(pet.id) { it.copy(touchPassthrough = nextVal) }
                onSyncOverlays?.invoke()
            }
            ActionType.PLAY_PAUSE_VIDEO -> {
                val cmd = action.mode.ifBlank { "toggle" }
                onVideoControl?.invoke(action.targetId, cmd)
            }
            ActionType.DELAY -> {
                val ms = action.value.trim().toLongOrNull()?.coerceIn(50L, 60000L) ?: 500L
                delay(ms)
            }
            ActionType.SHOW_TOAST -> {
                val msg = LogicEvaluator.interpolateTemplate(action.value, varMap())
                if (msg.isNotBlank()) {
                    mainHandler.post {
                        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                    }
                }
            }
        }
    }

    private fun varMap(): Map<String, String> =
        repository.variables.value.associate { it.name to it.value }

    private fun buildEvaluationContext(): EvaluationContext {
        val batteryIntent = try {
            context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        } catch (_: Exception) {
            null
        }
        val level = batteryIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = batteryIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val pct = if (level >= 0 && scale > 0) (level * 100) / scale else 100
        val status = batteryIntent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val charging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL

        val cal = Calendar.getInstance()
        val minutes = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)

        return EvaluationContext(
            variables = varMap(),
            pets = repository.pets.value.associateBy { it.id },
            batteryPercent = pct,
            isCharging = charging,
            foregroundApp = repository.foregroundPackage.value,
            currentMinutesOfDay = minutes,
        )
    }
}
