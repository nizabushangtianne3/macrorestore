package dev.niza.macrorestore.action

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

/** BeanShell 在 JVM 上解释执行：表达式、变量、经 `macro` 对象回调引擎、语法错误。 */
class BeanShellScriptTest {
    class FakeApi {
        val written = ArrayList<Pair<String, String?>>()
        fun setVariable(name: String, value: Any?) {
            written += name to value?.toString()
        }
    }

    private fun eval(script: String, api: FakeApi = FakeApi()): Pair<Any?, FakeApi> = BeanShellScript.eval(script, BeanShellScript.Host(api, null)) to api

    @Test
    fun lastExpressionIsTheResult() {
        assertEquals(2, eval("1 + 1").first)
        assertEquals(6, eval("int x = 2; x * 3;").first)
        assertEquals("ab7", eval("String s = \"ab\"; s + 7;").first)
    }

    @Test
    fun macroObjectCallsBackIntoTheHost() {
        val (result, api) = eval("macro.setVariable(\"a\", 7); macro.setVariable(\"b\", \"text\"); \"done\";")
        assertEquals("done", result)
        assertEquals(listOf<Pair<String, String?>>("a" to "7", "b" to "text"), api.written.toList())
    }

    @Test
    fun describeHidesIntegralFloatTail() {
        assertEquals("2", BeanShellScript.describe(2.0))
        assertEquals("2.5", BeanShellScript.describe(2.5f))
        assertEquals("", BeanShellScript.describe(null))
        assertEquals("true", BeanShellScript.describe(true))
    }

    @Test
    fun syntaxErrorIsAnEvalError() {
        val error = try {
            BeanShellScript.eval("this is not java", BeanShellScript.Host(FakeApi(), null))
            null
        } catch (e: bsh.EvalError) {
            e
        }
        assertNotNull(error)
        assertEquals(true, error.message.orEmpty().isNotBlank())
    }

    @Test
    fun emptyScriptReturnsNull() {
        assertNull(eval("").first)
    }
}
