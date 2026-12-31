package dev.niza.macrorestore.constraint

import dev.niza.macrorestore.common.IdentifiedItem
import dev.niza.macrorestore.common.newGuid
import kotlinx.serialization.Serializable

@Serializable
data class Constraint(
    override val typeId: String = "",
    override val config: Map<String, String> = emptyMap(),
    override val guid: String = newGuid(),
    override val enabled: Boolean = true,
) : IdentifiedItem
