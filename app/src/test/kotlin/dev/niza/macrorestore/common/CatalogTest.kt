package dev.niza.macrorestore.common
import dev.niza.macrorestore.action.ControlFlow
import dev.niza.macrorestore.triggers.TriggerCatalog

import dev.niza.macrorestore.action.Action
import dev.niza.macrorestore.constraint.Constraint
import dev.niza.macrorestore.triggers.Trigger
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** 目录是界面与引擎的共同契约：id 唯一、分类存在、默认值能通过校验、控制流角色齐全。 */
class CatalogTest {
    @Test
    fun typeIdsAreUniqueAndCategoriesExist() {
        val categories = Catalogs.triggerCategories.let { it.map { c -> c.id } }
        fun check(ids: List<String>, used: List<String>, known: List<String>) {
            assertEquals(ids.size, ids.toSet().size, "typeId 重复：$ids")
            used.forEach { assertTrue(it in known, "未登记的分类：$it") }
        }
        check(Catalogs.triggers.map { it.typeId }, Catalogs.triggers.map { it.category }, Catalogs.triggerCategories.map { it.id })
        check(Catalogs.actions.map { it.typeId }, Catalogs.actions.map { it.category }, Catalogs.actionCategories.map { it.id })
        check(Catalogs.constraints.map { it.typeId }, Catalogs.constraints.map { it.category }, Catalogs.constraintCategories.map { it.id })
        assertEquals(1, categories.count { it == "user_input" })
    }

    @Test
    fun everyTriggerListensToAtLeastOneEvent() {
        Catalogs.triggers.forEach { info ->
            assertTrue(info.eventTypes.isNotEmpty(), "${info.typeId} 没有监听任何事件")
            assertTrue(info.icon.isNotBlank() && info.name.isNotBlank())
        }
    }

    @Test
    fun fieldKeysAreUniquePerItem() {
        (Catalogs.triggers.map { it.typeId to it.fields } + Catalogs.actions.map { it.typeId to it.fields } + Catalogs.constraints.map { it.typeId to it.fields })
            .forEach { (id, fields) ->
                assertEquals(fields.size, fields.map { it.key }.toSet().size, "$id 的字段键重复")
            }
    }

    @Test
    fun defaultConfigurationPassesValidation() {
        // 默认配置下，只有「必填且没有默认值」的字段（条件表达式、要选的应用）才允许校验失败；其余字段都必须自带合法默认值。
        fun defaults(fields: List<FieldSpec>) = fields.associate { it.key to it.default }
        fun <T : ItemConfig> check(typeId: String, item: T, fields: List<FieldSpec>) {
            val mustFill = fields.firstOrNull { it.required && it.default.isEmpty() }
            val error = ItemSummaries.validate(item, fields)
            if (mustFill == null) assertNull(error, typeId) else assertEquals("「${mustFill.label}」不能为空", error, typeId)
        }
        Catalogs.triggers.forEach { check(it.typeId, Trigger(typeId = it.typeId, config = defaults(it.fields)), it.fields) }
        Catalogs.actions.forEach { check(it.typeId, Action(typeId = it.typeId, config = defaults(it.fields)), it.fields) }
        Catalogs.constraints.forEach { check(it.typeId, Constraint(typeId = it.typeId, config = defaults(it.fields)), it.fields) }
    }

    @Test
    fun controlFlowRolesAreConsistent() {
        val roles = Catalogs.actions.filter { it.controlFlow != ControlFlow.None }.associate { it.typeId to it.controlFlow }
        assertEquals(
            mapOf(
                "if" to ControlFlow.If, "else" to ControlFlow.Else, "end_if" to ControlFlow.EndIf,
                "repeat_start" to ControlFlow.RepeatStart, "repeat_end" to ControlFlow.RepeatEnd,
                "stop_macro" to ControlFlow.Stop, "set_variable" to ControlFlow.SetVariable,
                "break_loop" to ControlFlow.Break, "continue_loop" to ControlFlow.Continue,
                "else_if" to ControlFlow.ElseIf,
                "label" to ControlFlow.Label, "goto_label" to ControlFlow.Goto,
            ),
            roles,
        )
    }

    @Test
    fun requiredEventsFollowsEnabledTriggers() {
        val triggers = listOf(Trigger(typeId = "screen_on"), Trigger(typeId = "sms_received"), Trigger(typeId = "nope"))
        assertEquals(setOf("screen_on", "sms_received"), TriggerCatalog.requiredEvents(triggers))
    }

    @Test
    fun groupingKeepsCategoryOrderAndFiltersBySearch() {
        val groups = Catalogs.group(
            Catalogs.triggerCategories, Catalogs.triggers, { it.category },
            { "${it.name} ${it.searchTerms.joinToString(" ")} ${Catalogs.categoryLabel(Catalogs.triggerCategories, it.category)}" },
            "sms",
        )
        assertEquals(listOf("call_sms"), groups.map { it.first.id })
        assertEquals(listOf("sms_received", "data_sms_received"), groups.single().second.map { it.typeId })
    }
}
