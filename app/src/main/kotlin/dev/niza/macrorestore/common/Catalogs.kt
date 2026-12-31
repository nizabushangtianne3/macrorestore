package dev.niza.macrorestore.common
import dev.niza.macrorestore.action.ActionCatalog
import dev.niza.macrorestore.action.ActionInfo
import dev.niza.macrorestore.constraint.ConstraintCatalog
import dev.niza.macrorestore.constraint.ConstraintInfo
import dev.niza.macrorestore.triggers.TriggerCatalog
import dev.niza.macrorestore.triggers.TriggerInfo

/**
 * 三张目录（触发器/动作/约束）的唯一入口。界面从这里拿分类与字段声明渲染选择器和表单，
 * 引擎从这里按 typeId 查匹配/求值逻辑。加一种条目只改对应的 *Catalog 文件。
 */
object Catalogs {
    val triggerCategories = listOf(
        Category("user_input", "用户输入"),
        Category("time", "时间"),
        Category("device", "设备"),
        Category("battery", "电池与电源"),
        Category("connectivity", "连接"),
        Category("call_sms", "通话与短信"),
        Category("notification", "通知"),
        Category("app", "应用"),
        Category("media", "媒体"),
        Category("sensor", "传感器"),
        Category("variables", "变量"),
    )

    val actionCategories = listOf(
        Category("control_flow", "流程控制"),
        Category("device", "设备"),
        Category("connectivity", "连接"),
        Category("media", "媒体"),
        Category("notification", "通知"),
        Category("app", "应用"),
        Category("call_sms", "通话与短信"),
        Category("variables", "变量"),
    )

    val constraintCategories = listOf(
        Category("time", "时间"),
        Category("device", "设备"),
        Category("connectivity", "连接"),
        Category("app", "应用"),
        Category("variables", "变量"),
        Category("media", "媒体"),
        Category("sensor", "传感器"),
        Category("battery", "电池与电源"),
        Category("notification", "通知"),
        Category("call_sms", "通话与短信"),
    )

    val triggers: List<TriggerInfo> = TriggerCatalog.all()
    val actions: List<ActionInfo> = ActionCatalog.all()
    val constraints: List<ConstraintInfo> = ConstraintCatalog.all()

    private val triggerById = triggers.associateBy { it.typeId }
    private val actionById = actions.associateBy { it.typeId }
    private val constraintById = constraints.associateBy { it.typeId }

    fun trigger(typeId: String): TriggerInfo? = triggerById[typeId]
    fun action(typeId: String): ActionInfo? = actionById[typeId]
    fun constraint(typeId: String): ConstraintInfo? = constraintById[typeId]

    fun triggerName(typeId: String): String = triggerById[typeId]?.name ?: typeId
    fun actionName(typeId: String): String = actionById[typeId]?.name ?: typeId
    fun constraintName(typeId: String): String = constraintById[typeId]?.name ?: typeId

    fun categoryLabel(categories: List<Category>, id: String): String =
        categories.firstOrNull { it.id == id }?.label ?: id

    /** 按分类分组、组内保持目录顺序；[query] 匹配名字、搜索词或分类名（不分大小写）。 */
    fun <T> group(categories: List<Category>, items: List<T>, categoryOf: (T) -> String, searchable: (T) -> String, query: String): List<Pair<Category, List<T>>> =
        categories.mapNotNull { category ->
            val members = items.filter { categoryOf(it) == category.id }
                .filter { query.isBlank() || searchable(it).contains(query.trim(), ignoreCase = true) }
            if (members.isEmpty()) null else category to members
        }

    /** 某个分类里没被任何条目用到时，这个分类就不显示。 */
    fun usedCategories(categories: List<Category>, usedIds: Set<String>): List<Category> = categories.filter { it.id in usedIds }
}
