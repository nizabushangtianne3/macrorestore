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
    /** 为真时只在「不满足→满足」的那一次命中；可按触发器配置决定（例如「任意变化」不是边沿、「开启」是）。 */
    val edgeTriggered: (Trigger) -> Boolean = { false },
    val searchTerms: List<String> = emptyList(),
    /** 这个事件是否与该触发器有关；无关的事件直接跳过，不更新边沿记忆（状态类触发器只认自己那个 setting 的事件）。 */
    val appliesTo: (TriggerContextInfo) -> Boolean = { true },
    val matcher: (Trigger, TriggerContextInfo, SystemState) -> Boolean,
    ) {
    constructor(
        typeId: String, name: String, category: String, icon: String, fields: List<FieldSpec>, eventTypes: Set<String>,
        edgeTriggered: Boolean, searchTerms: List<String>, matcher: (Trigger, TriggerContextInfo, SystemState) -> Boolean,
    ) : this(typeId, name, category, icon, fields, eventTypes, { edgeTriggered }, searchTerms, { true }, matcher)
}
