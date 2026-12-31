package dev.niza.macrorestore.action

import dev.niza.macrorestore.common.SelectableItem
import dev.niza.macrorestore.common.newGuid
import dev.niza.macrorestore.constraint.Constraint
import kotlinx.serialization.Serializable

@Serializable
data class Action(
    override val guid: String = newGuid(),
    override val enabled: Boolean = true,
    override val constraints: List<Constraint> = emptyList(),
    override val typeId: String = "",
    override val config: Map<String, String> = emptyMap(),
    /** 用户给动作写的备注，只用于编辑器里显示。 */
    val label: String = "",
) : SelectableItem
