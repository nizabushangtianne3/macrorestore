package dev.niza.macrorestore.action

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import dev.niza.macrorestore.common.AndroidSystemState
import dev.niza.macrorestore.common.InMemoryVariableStore
import dev.niza.macrorestore.common.SystemState
import dev.niza.macrorestore.macro.ExecutionContext
import dev.niza.macrorestore.macro.Macro
import dev.niza.macrorestore.triggers.TriggerContextInfo
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.ZoneId

/** 文本/JSON/数组/字典/加解密这些纯逻辑动作：用 Robolectric 提供 Context，不碰系统服务。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class DataActionsTest {
    private class BareState : SystemState {
        override fun now() = 1_700_000_000_000L
        override fun zone(): ZoneId = ZoneId.of("Asia/Shanghai")
        override fun batteryPercent() = 100
        override fun isCharging() = false
        override fun isScreenOn() = true
        override fun isWifiConnected() = true
        override fun wifiSsid(): String? = null
        override fun isBluetoothEnabled() = false
        override fun isAirplaneMode() = false
        override fun isHeadphonesConnected() = false
        override fun foregroundPackage(): String? = null
    }

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val global = InMemoryVariableStore()
    private val exec = ExecutionContext(Macro(id = "m"), null, TriggerContextInfo("manual"), global, BareState(), 1_700_000_000_000L, ZoneId.of("Asia/Shanghai"))
    private val handler = DataActions(ActionContext(context, AndroidSystemState(context)))

    private suspend fun run(typeId: String, vararg config: Pair<String, String>) = handler.handle(Action(typeId = typeId, config = config.toMap()), exec)!!

    @Test
    fun textManipulationCoversEveryListedOperation() = kotlinx.coroutines.test.runTest {
        assertTrue(run("text_manipulate", "input" to "  Hello World  ", "operation" to "trim", "variable" to "t").success)
        assertEquals("Hello World", exec.local["t"])
        run("text_manipulate", "input" to "{t}", "operation" to "lowercase", "variable" to "t")
        assertEquals("hello world", exec.local["t"])
        run("text_manipulate", "input" to "{t}", "operation" to "replace", "params" to "world=>macro", "variable" to "t")
        assertEquals("hello macro", exec.local["t"])
        run("text_manipulate", "input" to "a1 b22 c333", "operation" to "extract_regex", "params" to "b(\\d+)", "variable" to "t")
        assertEquals("22", exec.local["t"])
        run("text_manipulate", "input" to "abcdefgh", "operation" to "substring", "params" to "2,3", "variable" to "t")
        assertEquals("cde", exec.local["t"])
        run("text_manipulate", "input" to "x,y,z", "operation" to "split_get", "params" to ",=>2", "variable" to "t")
        assertEquals("y", exec.local["t"])
        run("text_manipulate", "input" to "abc", "operation" to "md5", "variable" to "t")
        assertEquals("900150983cd24fb0d6963f7d28e17f72", exec.local["t"])
        run("text_manipulate", "input" to "abc", "operation" to "base64_encode", "variable" to "t")
        assertEquals("YWJj", exec.local["t"])
        run("text_manipulate", "input" to "{t}", "operation" to "base64_decode", "variable" to "t")
        assertEquals("abc", exec.local["t"])
        run("text_manipulate", "input" to "a\nb\n", "operation" to "lines", "variable" to "t")
        assertEquals("2", exec.local["t"])
        run("text_manipulate", "input" to "a b&c", "operation" to "url_encode", "variable" to "t")
        assertEquals("a+b%26c", exec.local["t"])
    }

    @Test
    fun jsonParsingAndBuilding() = kotlinx.coroutines.test.runTest {
        val json = """{"result":{"items":[{"name":"灯","on":true},{"name":"门"}],"ok":true}}"""
        assertTrue(run("json_parse", "json" to json, "path" to "result.items[0].name", "variable" to "name").success)
        assertEquals("灯", exec.local["name"])
        run("json_parse", "json" to json, "path" to "result.items[1]", "variable" to "item")
        assertEquals("""{"name":"门"}""", exec.local["item"])
        assertFalse(run("json_parse", "json" to json, "path" to "result.items[5].name", "variable" to "name").success)
        assertFalse(run("json_parse", "json" to "{not json", "path" to "a", "variable" to "name").success)
        assertTrue(run("json_build", "pairs" to "a=1\nb=two", "variable" to "built").success)
        assertEquals(JsonPrimitive("two"), JsonPaths.get(Json.parseToJsonElement(exec.local["built"]!!), "b"))
    }

    @Test
    fun arraysAndDictionariesStoredInStringVariables() = kotlinx.coroutines.test.runTest {
        run("array_manipulate", "operation" to "add", "variable" to "list", "value" to "one")
        run("array_manipulate", "operation" to "add", "variable" to "list", "value" to "two")
        run("array_manipulate", "operation" to "add", "variable" to "list", "value" to "three")
        assertEquals("one\ntwo\nthree", exec.local["list"])
        run("array_manipulate", "operation" to "remove", "variable" to "list", "value" to "two")
        assertEquals("one\nthree", exec.local["list"])
        run("array_manipulate", "operation" to "get", "variable" to "list", "value" to "2", "target" to "second")
        assertEquals("three", exec.local["second"])
        run("array_manipulate", "operation" to "join", "variable" to "list", "separator" to "+", "target" to "joined")
        assertEquals("one+three", exec.local["joined"])
        run("array_manipulate", "operation" to "size", "variable" to "list", "target" to "count")
        assertEquals("2", exec.local["count"])

        run("dictionary_manipulate", "operation" to "set", "variable" to "dict", "key" to "city", "value" to "北京")
        run("dictionary_manipulate", "operation" to "set", "variable" to "dict", "key" to "zip", "value" to "100000")
        run("dictionary_manipulate", "operation" to "get", "variable" to "dict", "key" to "city", "target" to "city")
        assertEquals("北京", exec.local["city"])
        run("dictionary_manipulate", "operation" to "keys", "variable" to "dict", "target" to "keys")
        assertEquals("city\nzip", exec.local["keys"])
        run("dictionary_manipulate", "operation" to "remove", "variable" to "dict", "key" to "zip")
        run("dictionary_manipulate", "operation" to "get", "variable" to "dict", "key" to "zip", "target" to "zip")
        assertNull(exec.local["zip"])
        assertFalse(run("dictionary_manipulate", "operation" to "get", "variable" to "dict", "key" to "zip", "target" to "zip").success)
    }

    @Test
    fun encryptionRoundTripsAndRejectsWrongPassword() = kotlinx.coroutines.test.runTest {
        assertTrue(run("encrypt_text", "operation" to "encrypt", "input" to "机密 {battery_level}", "password" to "pw", "variable" to "cipher").success)
        assertTrue(exec.local["cipher"]!!.startsWith("MR1."))
        assertTrue(run("encrypt_text", "operation" to "decrypt", "input" to "{cipher}", "password" to "pw", "variable" to "plain").success)
        assertEquals("机密 100", exec.local["plain"])
        assertFalse(run("encrypt_text", "operation" to "decrypt", "input" to "{cipher}", "password" to "wrong", "variable" to "plain").success)
        assertFalse(run("encrypt_text", "operation" to "decrypt", "input" to "plaintext", "password" to "pw", "variable" to "plain").success)
        val tampered = exec.local["cipher"]!!.dropLast(2) + "AA"
        assertFalse(run("encrypt_text", "operation" to "decrypt", "input" to tampered, "password" to "pw", "variable" to "plain").success)
    }
}
