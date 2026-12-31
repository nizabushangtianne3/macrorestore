package dev.niza.macrorestore.common


data class Category(val id: String, val label: String)

data class ChoiceOption(val id: String, val label: String)

/** 字段的编辑器类型。界面按它选控件，与具体触发器/动作无关。 */
sealed class FieldType {
    data object Text : FieldType()
    data object Number : FieldType()
    data object Toggle : FieldType()
    data class Choice(val options: List<ChoiceOption>) : FieldType()
    data object App : FieldType()
    /** 从宏列表里选一个宏（存宏 id）。 */
    data object Macro : FieldType()
    data object Time : FieldType()
    data object DaysOfWeek : FieldType()
}

data class FieldSpec(
    val key: String,
    val label: String,
    val type: FieldType,
    val default: String = "",
    val required: Boolean = false,
    val help: String = "",
) {
    companion object {
        val onOffToggle = FieldSpec(
            key = "state",
            label = "状态",
            type = FieldType.Choice(
                listOf(ChoiceOption("on", "开启"), ChoiceOption("off", "关闭"), ChoiceOption("toggle", "切换")),
            ),
            default = "on",
        )
    }
}

/** 列表里一行可读的摘要，以及保存前的校验。 */
object ItemSummaries {
    fun describe(item: ItemConfig, fields: List<FieldSpec>): String =
        fields.mapNotNull { field ->
            val raw = item.string(field.key)
            if (raw.isEmpty()) return@mapNotNull null
            val shown = when (val type = field.type) {
                is FieldType.Choice -> type.options.firstOrNull { it.id == raw }?.label ?: raw
                is FieldType.DaysOfWeek -> ScheduleCalc.daysLabel(raw)
                is FieldType.Toggle -> if (raw == "true") "开" else "关"
                is FieldType.App -> raw
                FieldType.Macro -> if (raw.isEmpty()) "" else "已选择"
                else -> raw
            }
            "${field.label}: $shown"
        }.joinToString(" · ")

    /** 返回第一条错误；没有错误返回 null。 */
    fun validate(item: ItemConfig, fields: List<FieldSpec>): String? {
        fields.firstOrNull { it.required && item.string(it.key).isBlank() }?.let { return "「${it.label}」不能为空" }
        fields.forEach { field ->
            val raw = item.string(field.key)
            if (raw.isBlank()) return@forEach
            when (val type = field.type) {
                is FieldType.Number -> if (raw.toIntOrNull() == null) return "「${field.label}」必须是整数"
                is FieldType.Time -> if (ScheduleCalc.parseHm(raw) == null) return "「${field.label}」格式应为 HH:mm"
                is FieldType.Choice -> if (type.options.none { it.id == raw }) return "「${field.label}」的选项无效"
                else -> Unit
            }
        }
        return null
    }
}
