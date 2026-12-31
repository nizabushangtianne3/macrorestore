package dev.niza.macrorestore.triggers

/**
 * 一次触发携带的上下文：是哪种事件、由哪个触发器实例匹配（定时类触发器靠它区分）、属于哪个宏、事件自带的数据
 * （短信的发件人/正文、来电号码、通知的应用/标题/正文、前后台包名……）。动作和约束通过它读到这些数据。
 *
 * 对应反编译结构里到处传递的 TriggerContextInfo（按事件种类带不同 payload，并有嵌套上下文）。
 */
data class TriggerContextInfo(
    val eventType: String,
    val triggerGuid: String? = null,
    val macroId: String? = null,
    val variables: Map<String, String> = emptyMap(),
    val timestamp: Long = 0L,
    val nested: TriggerContextInfo? = null,
) {
    operator fun get(key: String): String? = variables[key] ?: nested?.get(key)

    fun withTimestamp(now: Long): TriggerContextInfo = if (timestamp == 0L) copy(timestamp = now) else this
}
