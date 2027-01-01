package dev.niza.macrorestore.macro

import dev.niza.macrorestore.action.Action
import dev.niza.macrorestore.common.newGuid
import dev.niza.macrorestore.constraint.Constraint
import dev.niza.macrorestore.triggers.Trigger
import kotlinx.serialization.Serializable

/** 宏的局部变量：每次运行从初值开始，运行结束即丢弃。 */
@Serializable
data class MacroVariable(val name: String, val initialValue: String = "")

/**
 * 一个宏 = 一组触发器（任一命中即执行）+ 一组宏级约束 + 一条动作序列（动作可自带约束、可含 If/Repeat 控制流）。
 * 这是 MacroDroid 类自动化应用的核心模型，字段一一对应反编译结构里 macro/Macro 的触发器列表、约束列表、动作列表、局部变量表。
 */
@Serializable
data class Macro(
    val id: String = newGuid(),
    val name: String = "",
    val icon: String = "⚡",
    val category: String = "",
    val enabled: Boolean = true,
    val triggers: List<Trigger> = emptyList(),
    val actions: List<Action> = emptyList(),
    val constraints: List<Constraint> = emptyList(),
    /** 宏级约束的组合方式：and = 全部满足；or = 任一满足（原版 Macro.isConstraintOrCondition）。 */
    val constraintLogic: String = "and",
    val variables: List<MacroVariable> = emptyList(),
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L,
) {
    fun findTrigger(guid: String?): Trigger? = triggers.firstOrNull { it.guid == guid }
    fun findAction(guid: String?): Action? = actions.firstOrNull { it.guid == guid }
    fun findConstraint(guid: String?): Constraint? = constraints.firstOrNull { it.guid == guid }
}
