package dev.niza.macrorestore.data

import dev.niza.macrorestore.macro.Macro
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/** 磁盘上的文件格式：带版本号，导入时按 id 合并（同 id 覆盖，不同 id 追加）。 */
@Serializable
data class MacroFile(
    val version: Int = MacroFile.CURRENT_VERSION,
    val exportedAt: Long = 0L,
    val macros: List<Macro> = emptyList(),
) {
    companion object {
        const val CURRENT_VERSION = 1
    }
}

object MacroJson {
    val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        prettyPrint = true
    }

    fun encode(file: MacroFile): String = json.encodeToString(file)

    fun decode(text: String): MacroFile = json.decodeFromString(text)

    fun decodeOrEmpty(text: String): MacroFile = runCatching { decode(text) }.getOrElse { MacroFile() }

    fun merge(existing: List<Macro>, incoming: List<Macro>): List<Macro> {
        val byId = LinkedHashMap<String, Macro>()
        existing.forEach { byId[it.id] = it }
        incoming.forEach { byId[it.id] = it }
        return byId.values.toList()
    }
}
