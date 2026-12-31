package dev.niza.macrorestore.triggers

import dev.niza.macrorestore.common.FieldSpec
import dev.niza.macrorestore.common.SystemState

/**
 * 触发器类型的注册项：名字、分类、图标、字段、监听哪些事件、怎样算匹配。
 * 对应反编译结构里的触发器信息项（getItemType/getName/getIcon/分类/constructItem），加一个 matcher 把匹配逻辑也从界面里拿出来。
 */
class TriggerInfo(
    val typeId: String,
    val name: String,
    val category: String,
    val icon: String,
    val fields: List<FieldSpec> = emptyList(),
    val eventTypes: Set<String>,
    val edgeTriggered: Boolean = false,
    val searchTerms: List<String> = emptyList(),
    val matcher: (Trigger, TriggerContextInfo, SystemState) -> Boolean,
)
