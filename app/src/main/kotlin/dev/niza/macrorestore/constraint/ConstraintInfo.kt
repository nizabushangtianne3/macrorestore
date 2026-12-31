package dev.niza.macrorestore.constraint

import dev.niza.macrorestore.common.FieldSpec
import dev.niza.macrorestore.macro.ExecutionContext

class ConstraintInfo(
    val typeId: String,
    val name: String,
    val category: String,
    val icon: String,
    val fields: List<FieldSpec> = emptyList(),
    val searchTerms: List<String> = emptyList(),
    val evaluate: (Constraint, ExecutionContext) -> Boolean,
)
