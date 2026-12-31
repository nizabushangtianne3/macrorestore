package dev.niza.macrorestore

import dev.niza.macrorestore.action.Action
import dev.niza.macrorestore.data.MacroFileStore
import dev.niza.macrorestore.data.SharedPreferencesVariableStore
import dev.niza.macrorestore.macro.Macro
import dev.niza.macrorestore.triggers.Trigger
import android.content.Context
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class StoresTest {
    private val context = androidx.test.core.app.ApplicationProvider.getApplicationContext<Context>()

    @Test
    fun macroFileStoreRoundTrip() {
        val store = MacroFileStore(File(context.filesDir, "macros.json"))
        assertEquals("文件不存在时应返回空列表", emptyList<Macro>(), store.load())

        val macros = listOf(
            Macro(
                id = "m1",
                name = "低电量",
                triggers = listOf(Trigger(typeId = "battery_level", config = mapOf("mode" to "below", "level" to "20"))),
                actions = listOf(Action(typeId = "toast", config = mapOf("message" to "电量 {battery_level}%"))),
            ),
        )
        store.save(macros)
        assertEquals(macros, store.load())
        val leftovers = context.filesDir.listFiles { _, name -> name.endsWith(".tmp") }?.toList().orEmpty()
        assertEquals("临时文件应已改名", emptyList<File>(), leftovers)
    }

    @Test
    fun corruptedFileLoadsAsEmpty() {
        val file = File(context.filesDir, "macros.json")
        file.writeText("{ this is not json")
        assertEquals(emptyList<Macro>(), MacroFileStore(file).load())
    }

    @Test
    fun globalVariablesPersistInPreferences() {
        val store = SharedPreferencesVariableStore(context.getSharedPreferences("test_vars", Context.MODE_PRIVATE))
        assertNull(store.get("greet"))
        store.set("greet", "hi")
        store.set("other", "1")
        assertEquals("hi", store.get("greet"))
        assertEquals(setOf("greet", "other"), store.names())
        store.remove("other")
        assertNull(store.get("other"))
    }
}
