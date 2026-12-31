package dev.niza.macrorestore.data

import android.content.SharedPreferences
import dev.niza.macrorestore.common.VariableStore
import dev.niza.macrorestore.macro.Macro
import java.io.File

/** 宏列表落成一个 JSON 文件：先写临时文件再改名，写一半断电也不会留下半个文件。 */
class MacroFileStore(private val file: File) {
    @Synchronized
    fun load(): List<Macro> = if (file.exists()) MacroJson.decodeOrEmpty(file.readText()).macros else emptyList()

    @Synchronized
    fun save(macros: List<Macro>) {
        val text = MacroJson.encode(MacroFile(exportedAt = System.currentTimeMillis(), macros = macros))
        file.parentFile?.mkdirs()
        val temp = File(file.parentFile, file.name + ".tmp")
        temp.writeText(text)
        if (!temp.renameTo(file)) {
            file.delete()
            if (!temp.renameTo(file)) {
                file.writeText(text)
                temp.delete()
            }
        }
    }
}

class SharedPreferencesVariableStore(private val prefs: SharedPreferences) : VariableStore {
    override fun get(name: String): String? = prefs.getString(name, null)

    override fun set(name: String, value: String) {
        prefs.edit().putString(name, value).apply()
    }

    override fun remove(name: String) {
        prefs.edit().remove(name).apply()
    }

    override fun names(): Set<String> = prefs.all.keys
}
