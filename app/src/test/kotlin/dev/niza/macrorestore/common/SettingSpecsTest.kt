package dev.niza.macrorestore.common

import dev.niza.macrorestore.action.ControlFlow
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

/** 状态规格表 → 三张目录的生成必须一致：每条规格都有触发器与约束，可写的才有动作。 */
class SettingSpecsTest {
    @Test
    fun everySpecHasTriggerAndConstraint() {
        SettingSpecs.all.forEach { spec ->
            assertNotNull(Catalogs.trigger(spec.triggerTypeId), "缺触发器 ${spec.triggerTypeId}")
            assertNotNull(Catalogs.constraint(spec.constraintTypeId), "缺约束 ${spec.constraintTypeId}")
            assertNotNull(Catalogs.triggerCategories.firstOrNull { it.id == spec.category } ?: Catalogs.constraintCategories.firstOrNull { it.id == spec.category }, "分类未登记 ${spec.category}")
        }
    }

    @Test
    fun onlyWritableSpecsHaveActions() {
        SettingSpecs.all.forEach { spec ->
            val action = Catalogs.action(spec.actionTypeId)
            if (spec.writable) assertNotNull(action, "可写规格缺动作 ${spec.actionTypeId}") else assertNull(action, "只读规格不应有动作 ${spec.actionTypeId}")
        }
    }

    @Test
    fun generatedActionsArePlainActions() {
        SettingSpecs.all.filter { it.writable }.forEach { assertEquals(ControlFlow.None, Catalogs.action(it.actionTypeId)?.controlFlow) }
    }

    @Test
    fun idsAreUnique() {
        val ids = SettingSpecs.all.map { it.id }
        assertEquals(ids.size, ids.toSet().size)
    }

    @Test
    fun stateMatchSemantics() {
        val state = object : SystemState {
            override fun now() = 0L
            override fun batteryPercent() = 50
            override fun isCharging() = false
            override fun isScreenOn() = true
            override fun isWifiConnected() = true
            override fun wifiSsid() = null
            override fun isBluetoothEnabled() = false
            override fun isAirplaneMode() = false
            override fun isHeadphonesConnected() = false
            override fun foregroundPackage() = null
            override fun settingValue(id: String) = if (id == "brightness") "120" else "on"
        }
        val brightness = SettingSpecs.byId("brightness")!!
        val trigger = dev.niza.macrorestore.triggers.Trigger(typeId = brightness.triggerTypeId, config = mapOf("mode" to "above", "level" to "100"))
        assertEquals(true, dev.niza.macrorestore.triggers.TriggerCatalog.stateMatches(brightness, trigger, state))
        assertEquals(false, dev.niza.macrorestore.triggers.TriggerCatalog.stateMatches(brightness, trigger.copy(config = mapOf("mode" to "below", "level" to "100")), state))
        val wifi = SettingSpecs.byId("wifi_enabled")!!
        val anyChange = dev.niza.macrorestore.triggers.Trigger(typeId = wifi.triggerTypeId, config = mapOf("mode" to "any"))
        assertEquals(true, dev.niza.macrorestore.triggers.TriggerCatalog.stateMatches(wifi, anyChange, state))
        assertEquals(false, Catalogs.trigger(wifi.triggerTypeId)!!.edgeTriggered(anyChange), "「任意变化」不是边沿触发")
        assertEquals(true, Catalogs.trigger(wifi.triggerTypeId)!!.edgeTriggered(anyChange.copy(config = mapOf("mode" to "on"))), "「开启」是边沿触发")
    }
}
