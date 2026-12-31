package dev.niza.macrorestore.action

import dev.niza.macrorestore.common.FieldSpec

/** 动作在引擎里的控制流角色；None 表示普通动作，交给 ActionExecutor 执行。SetVariable 由引擎直接写变量作用域。 */
enum class ControlFlow { None, If, ElseIf, Else, EndIf, RepeatStart, RepeatEnd, Break, Continue, Stop, SetVariable, Label, Goto }

class ActionInfo(
    val typeId: String,
    val name: String,
    val category: String,
    val icon: String,
    val fields: List<FieldSpec> = emptyList(),
    val controlFlow: ControlFlow = ControlFlow.None,
    val searchTerms: List<String> = emptyList(),
)
