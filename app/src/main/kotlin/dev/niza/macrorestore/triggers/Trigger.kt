package dev.niza.macrorestore.triggers

import dev.niza.macrorestore.common.IdentifiedItem
import dev.niza.macrorestore.common.SelectableItem
import dev.niza.macrorestore.common.newGuid
import dev.niza.macrorestore.constraint.Constraint
import kotlinx.serialization.Serializable

@Serializable
data class Trigger(
    override val guid: String = newGuid(),
    override val enabled: Boolean = true,
    override val constraints: List<Constraint> = emptyList(),
    override val typeId: String = "",
    override val config: Map<String, String> = emptyMap(),
) : SelectableItem
