package dev.niza.macrorestore.common

import dev.niza.macrorestore.constraint.Constraint
import kotlinx.serialization.Serializable
import kotlin.random.Random

/** 16 位十六进制的条目标识。 */
fun newGuid(): String = Random.nextBytes(8).joinToString("") { byte -> byte.toInt().and(0xff).toString(16).padStart(2, '0') }

/**
 * 所有可配置条目共用的配置存取方式：配置是一张字符串表，字段由目录里的 [FieldSpec] 声明，
 * 界面按字段声明渲染表单，引擎按字段键读取。这样加一种触发器/动作/约束不需要改界面代码。
 */
interface ItemConfig {
    val typeId: String
    val config: Map<String, String>

    fun string(key: String, default: String = ""): String = config[key]?.takeIf { it.isNotEmpty() } ?: default
    fun int(key: String, default: Int): Int = config[key]?.trim()?.toIntOrNull() ?: default
    fun long(key: String, default: Long): Long = config[key]?.trim()?.toLongOrNull() ?: default
    fun bool(key: String, default: Boolean = false): Boolean = when (config[key]?.trim()) {
        "true", "1" -> true
        "false", "0" -> false
        else -> default
    }
    fun stringList(key: String): List<String> = string(key).split(',').map { it.trim() }.filter { it.isNotEmpty() }
}

/** 有身份、可单独启用的条目：触发器、动作、约束都是；编辑器用这个接口统一列出、排序、开关。 */
interface IdentifiedItem : ItemConfig {
    val guid: String
    val enabled: Boolean
}

/**
 * 宏里可以挂约束的条目：触发器和动作。约束本身不挂约束。
 * 对应反编译结构里 Trigger/Action/Constraint 共同继承的 SelectableItem（GUID、启用态、条目级约束）。
 */
interface SelectableItem : IdentifiedItem {
    val constraints: List<Constraint>
}
