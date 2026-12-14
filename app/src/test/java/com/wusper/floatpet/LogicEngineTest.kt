package com.wusper.floatpet

import com.wusper.floatpet.engine.EvaluationContext
import com.wusper.floatpet.engine.LogicEvaluator
import com.wusper.floatpet.model.CompareOp
import com.wusper.floatpet.model.ConditionMatchMode
import com.wusper.floatpet.model.ConditionType
import com.wusper.floatpet.model.LogicCondition
import com.wusper.floatpet.model.LogicRule
import com.wusper.floatpet.model.MediaType
import com.wusper.floatpet.model.PetConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LogicEngineTest {

    @Test
    fun variableComparisonAndMutationWork() {
        assertEquals("6", LogicEvaluator.computeVariableMutation("4", "+", "2"))
        assertEquals("2", LogicEvaluator.computeVariableMutation("5", "-", "3"))
        assertEquals("12", LogicEvaluator.computeVariableMutation("4", "*", "3"))
        assertEquals("true", LogicEvaluator.computeVariableMutation("false", "toggle", ""))
        assertEquals("false", LogicEvaluator.computeVariableMutation("true", "toggle", ""))

        assertTrue(LogicEvaluator.compareValues("10", CompareOp.GTE, "10"))
        assertTrue(LogicEvaluator.compareValues("com.tencent.mm", CompareOp.CONTAINS, "tencent"))
        assertFalse(LogicEvaluator.compareValues("5", CompareOp.GT, "8"))
    }

    @Test
    fun petConditionsEvaluateAccurately() {
        val pet = PetConfig(
            id = "p1",
            name = "Cat",
            enabled = true,
            mediaPath = "/data/cutouts/cat_happy.png",
            mediaType = MediaType.IMAGE,
            touchPassthrough = true,
            opacity = 0.75f,
        )
        val ctx = EvaluationContext(
            variables = emptyMap(),
            pets = mapOf("p1" to pet),
        )

        assertTrue(LogicEvaluator.evaluateCondition(LogicCondition(type = ConditionType.PET_ENABLED, key = "p1", value = "true"), ctx))
        assertTrue(LogicEvaluator.evaluateCondition(LogicCondition(type = ConditionType.PET_MEDIA_TYPE, key = "p1", value = "IMAGE"), ctx))
        assertFalse(LogicEvaluator.evaluateCondition(LogicCondition(type = ConditionType.PET_MEDIA_TYPE, key = "p1", value = "VIDEO"), ctx))
        assertTrue(LogicEvaluator.evaluateCondition(LogicCondition(type = ConditionType.PET_PASSTHROUGH, key = "p1", value = "true"), ctx))
        assertTrue(LogicEvaluator.evaluateCondition(LogicCondition(type = ConditionType.PET_OPACITY, key = "p1", op = CompareOp.GTE, value = "70"), ctx))
        assertTrue(LogicEvaluator.evaluateCondition(LogicCondition(type = ConditionType.PET_MEDIA_MATCH, key = "p1", op = CompareOp.CONTAINS, value = "cat_happy"), ctx))
    }

    @Test
    fun overnightTimeRangeEvaluationWorks() {
        assertTrue(LogicEvaluator.isInTimeRange(23 * 60 + 30, "22:00-07:00"))
        assertTrue(LogicEvaluator.isInTimeRange(6 * 60 + 15, "22:00-07:00"))
        assertFalse(LogicEvaluator.isInTimeRange(12 * 60, "22:00-07:00"))
        assertTrue(LogicEvaluator.isInTimeRange(14 * 60, "09:00-18:00"))
    }

    @Test
    fun ruleConditionAllAndAnyModesWork() {
        val pet = PetConfig(id = "p1", name = "Cat", enabled = true)
        val ctx = EvaluationContext(
            variables = mapOf("clicks" to "3"),
            pets = mapOf("p1" to pet),
            batteryPercent = 45,
            isCharging = false,
            foregroundApp = "com.example.reader",
            currentMinutesOfDay = 15 * 60,
        )

        val cond1 = LogicCondition(type = ConditionType.VARIABLE_COMPARE, key = "clicks", op = CompareOp.GTE, value = "3")
        val cond2 = LogicCondition(type = ConditionType.BATTERY_LEVEL, op = CompareOp.LT, value = "20")

        val allRule = LogicRule(matchMode = ConditionMatchMode.ALL, conditions = listOf(cond1, cond2))
        val anyRule = LogicRule(matchMode = ConditionMatchMode.ANY, conditions = listOf(cond1, cond2))

        assertFalse(LogicEvaluator.evaluateRuleConditions(allRule, ctx))
        assertTrue(LogicEvaluator.evaluateRuleConditions(anyRule, ctx))
    }

    @Test
    fun templateInterpolationWorks() {
        val out = LogicEvaluator.interpolateTemplate(
            "點擊次數：{count}，模式：{mode}",
            mapOf("count" to "7", "mode" to "夜間"),
        )
        assertEquals("點擊次數：7，模式：夜間", out)
    }
}
