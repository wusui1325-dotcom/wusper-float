package com.wusper.floatpet.model

import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

enum class VariableType(val label: String) {
    NUMBER("數值"),
    TEXT("文字"),
    BOOLEAN("布林");

    companion object {
        fun fromName(name: String?): VariableType =
            entries.firstOrNull { it.name == name } ?: NUMBER
    }
}

data class LogicVariable(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val type: VariableType = VariableType.NUMBER,
    val value: String = "0",
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("name", name)
        put("type", type.name)
        put("value", value)
    }

    companion object {
        fun fromJson(obj: JSONObject): LogicVariable = LogicVariable(
            id = obj.optString("id", UUID.randomUUID().toString()),
            name = obj.optString("name", "var"),
            type = VariableType.fromName(obj.optString("type")),
            value = obj.optString("value", "0"),
        )
    }
}

enum class TriggerType(val label: String) {
    PET_TAP("點擊桌寵"),
    PET_DOUBLE_TAP("雙擊桌寵"),
    PET_LONG_PRESS("長按桌寵"),
    APP_OPENED("開啟應用"),
    BATTERY_CHANGED("電量變化"),
    CHARGING_STATE("充電狀態"),
    TIME_INTERVAL("定時循環"),
    SCREEN_ON("螢幕亮起"),
    SCREEN_OFF("螢幕熄滅"),
    VARIABLE_CHANGED("變數變更");

    companion object {
        fun fromName(name: String?): TriggerType =
            entries.firstOrNull { it.name == name } ?: PET_TAP
    }
}

data class LogicTrigger(
    val type: TriggerType = TriggerType.PET_TAP,
    val targetPetId: String = "",
    val param: String = "",
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("type", type.name)
        put("targetPetId", targetPetId)
        put("param", param)
    }

    companion object {
        fun fromJson(obj: JSONObject?): LogicTrigger {
            if (obj == null) return LogicTrigger()
            return LogicTrigger(
                type = TriggerType.fromName(obj.optString("type")),
                targetPetId = obj.optString("targetPetId", ""),
                param = obj.optString("param", ""),
            )
        }
    }
}

enum class ConditionType(val label: String) {
    VARIABLE_COMPARE("變數比較"),
    PET_ENABLED("桌寵啟用判定"),
    PET_MEDIA_TYPE("桌寵類型判定"),
    PET_PASSTHROUGH("桌寵穿透判定"),
    PET_OPACITY("桌寵透明度判定"),
    PET_MEDIA_MATCH("桌寵媒體判定"),
    BATTERY_LEVEL("電量判斷"),
    IS_CHARGING("充電中"),
    TIME_RANGE("時間區間"),
    FOREGROUND_APP("前景應用");

    companion object {
        fun fromName(name: String?): ConditionType =
            entries.firstOrNull { it.name == name } ?: VARIABLE_COMPARE
    }
}

enum class CompareOp(val symbol: String) {
    EQ("=="),
    NEQ("!="),
    GT(">"),
    GTE(">="),
    LT("<"),
    LTE("<="),
    CONTAINS("包含");

    companion object {
        fun fromName(name: String?): CompareOp =
            entries.firstOrNull { it.name == name } ?: EQ
    }
}

enum class ConditionMatchMode(val label: String) {
    ALL("全部符合 (AND)"),
    ANY("任一符合 (OR)");

    companion object {
        fun fromName(name: String?): ConditionMatchMode =
            entries.firstOrNull { it.name == name } ?: ALL
    }
}

data class LogicCondition(
    val id: String = UUID.randomUUID().toString(),
    val type: ConditionType = ConditionType.VARIABLE_COMPARE,
    val key: String = "",       // variable name / petId
    val op: CompareOp = CompareOp.EQ,
    val value: String = "",     // target value / mediaPath / "08:00-22:00"
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("type", type.name)
        put("key", key)
        put("op", op.name)
        put("value", value)
    }

    companion object {
        fun fromJson(obj: JSONObject): LogicCondition = LogicCondition(
            id = obj.optString("id", UUID.randomUUID().toString()),
            type = ConditionType.fromName(obj.optString("type")),
            key = obj.optString("key", ""),
            op = CompareOp.fromName(obj.optString("op")),
            value = obj.optString("value", ""),
        )
    }
}

enum class ActionType(val label: String) {
    SET_VARIABLE("設定變數"),
    TOGGLE_PET("切換桌寵開關"),
    SWAP_PET("替換桌寵"),
    REPLACE_PET_MEDIA("替換桌寵媒體"),
    SET_PET_OPACITY("調整透明度"),
    MOVE_PET("移動桌寵"),
    RESIZE_PET("縮放桌寵"),
    SET_PASSTHROUGH("切換觸控穿透"),
    PLAY_PAUSE_VIDEO("控制影片播放"),
    DELAY("延遲等待"),
    SHOW_TOAST("顯示提示");

    companion object {
        fun fromName(name: String?): ActionType =
            entries.firstOrNull { it.name == name } ?: SET_VARIABLE
    }
}

data class LogicAction(
    val id: String = UUID.randomUUID().toString(),
    val type: ActionType = ActionType.SET_VARIABLE,
    val targetId: String = "",  // petId or variable name
    val mode: String = "",      // "=", "+", "-", "*", "toggle", "on", "off", "keep_pos", "IMAGE"/"VIDEO"
    val value: String = "",     // numeric/string value, replacement petId, or mediaPath
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("type", type.name)
        put("targetId", targetId)
        put("mode", mode)
        put("value", value)
    }

    companion object {
        fun fromJson(obj: JSONObject): LogicAction = LogicAction(
            id = obj.optString("id", UUID.randomUUID().toString()),
            type = ActionType.fromName(obj.optString("type")),
            targetId = obj.optString("targetId", ""),
            mode = obj.optString("mode", ""),
            value = obj.optString("value", ""),
        )
    }
}

data class LogicRule(
    val id: String = UUID.randomUUID().toString(),
    val name: String = "新邏輯",
    val enabled: Boolean = true,
    val trigger: LogicTrigger = LogicTrigger(),
    val matchMode: ConditionMatchMode = ConditionMatchMode.ALL,
    val conditions: List<LogicCondition> = emptyList(),
    val actions: List<LogicAction> = emptyList(),
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("name", name)
        put("enabled", enabled)
        put("trigger", trigger.toJson())
        put("matchMode", matchMode.name)
        put("conditions", JSONArray().apply { conditions.forEach { put(it.toJson()) } })
        put("actions", JSONArray().apply { actions.forEach { put(it.toJson()) } })
    }

    companion object {
        fun fromJson(obj: JSONObject): LogicRule {
            val conds = mutableListOf<LogicCondition>()
            obj.optJSONArray("conditions")?.let { arr ->
                for (i in 0 until arr.length()) {
                    arr.optJSONObject(i)?.let { conds.add(LogicCondition.fromJson(it)) }
                }
            }
            val acts = mutableListOf<LogicAction>()
            obj.optJSONArray("actions")?.let { arr ->
                for (i in 0 until arr.length()) {
                    arr.optJSONObject(i)?.let { acts.add(LogicAction.fromJson(it)) }
                }
            }
            return LogicRule(
                id = obj.optString("id", UUID.randomUUID().toString()),
                name = obj.optString("name", "新邏輯"),
                enabled = obj.optBoolean("enabled", true),
                trigger = LogicTrigger.fromJson(obj.optJSONObject("trigger")),
                matchMode = ConditionMatchMode.fromName(obj.optString("matchMode")),
                conditions = conds,
                actions = acts,
            )
        }
    }
}

data class LogicLogEntry(
    val timestamp: Long = System.currentTimeMillis(),
    val ruleName: String,
    val summary: String,
)
