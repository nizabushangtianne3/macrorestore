package dev.niza.macrorestore.data

import dev.niza.macrorestore.action.Action
import dev.niza.macrorestore.constraint.Constraint
import dev.niza.macrorestore.macro.Macro
import dev.niza.macrorestore.triggers.Trigger
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class MacroJsonTest {
    private val macro = Macro(
        id = "abc",
        name = "低电量提醒",
        icon = "🔋",
        category = "电池",
        triggers = listOf(Trigger(typeId = "battery_level", config = mapOf("mode" to "below", "level" to "20"))),
        actions = listOf(
            Action(typeId = "toast", config = mapOf("message" to "电量 {battery_level}%"), label = "提醒"),
            Action(typeId = "if", config = mapOf("condition" to "{battery_level} < 10")),
            Action(typeId = "toast", config = mapOf("message" to "马上关机"), constraints = listOf(Constraint(typeId = "power_connected"))),
            Action(typeId = "end_if"),
        ),
        constraints = listOf(Constraint(typeId = "time_range", config = mapOf("start" to "08:00", "end" to "22:00"))),
        variables = listOf(dev.niza.macrorestore.macro.MacroVariable("count", "0")),
    )

    @Test
    fun roundTrip() {
        val text = MacroJson.encode(MacroFile(macros = listOf(macro), exportedAt = 42L))
        val decoded = MacroJson.decode(text)
        assertEquals(listOf(macro), decoded.macros)
        assertEquals(42L, decoded.exportedAt)
        assertEquals(MacroFile.CURRENT_VERSION, decoded.version)
    }

    @Test
    fun corruptedTextDecodesToEmpty() {
        val file = MacroJson.decodeOrEmpty("{ not json")
        assertTrue(file.macros.isEmpty())
    }

    @Test
    fun mergeOverridesByIdAndAppendsNew() {
        val updated = macro.copy(name = "新名字")
        val other = Macro(id = "zzz", name = "另一个")
        val merged = MacroJson.merge(listOf(macro, other), listOf(updated, Macro(id = "new", name = "新导入")))
        assertEquals(listOf("abc", "zzz", "new"), merged.map { it.id })
        assertEquals("新名字", merged.first().name)
    }
}
