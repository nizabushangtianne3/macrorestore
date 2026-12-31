package dev.niza.macrorestore.action

import bsh.EvalError
import bsh.Interpreter
import dev.niza.macrorestore.macro.ExecutionContext

/**
 * 「运行 Java 代码」动作的解释器：BeanShell 2.0（MacroDroid 内嵌的同样是 bsh）。它是纯 JVM 字节码的解释器，
 * 不需要在设备上编译代码。脚本里通过 `macro` 对象调引擎能力，`appContext` 是应用 Context；最后一个表达式的值是返回值。
 */
object BeanShellScript {
    class Host(val api: Any, val appContext: Any?)

    /** 跑脚本；返回脚本最后一个表达式的值（没有则为 null）。脚本错误以 [EvalError] 原样抛出。 */
    @Throws(EvalError::class)
    fun eval(script: String, host: Host): Any? {
        val interpreter = Interpreter()
        interpreter.set("macro", host.api)
        interpreter.set("appContext", host.appContext)
        return interpreter.eval(script)
    }

    /** 把脚本返回值写回变量时用的字符串形式：整数化的浮点不带小数尾巴。 */
    fun describe(result: Any?): String = when (result) {
        null -> ""
        is String -> result
        is Float -> if (result == result.toLong().toFloat()) result.toLong().toString() else result.toString()
        is Double -> if (result == Math.rint(result)) Math.rint(result).toLong().toString() else result.toString()
        else -> result.toString()
    }
}

/** 脚本里的 `macro` 对象：变量读写、MagicText、表达式求值、写宏日志。 */
class ScriptApi(private val exec: ExecutionContext, private val sink: (String) -> Unit) {
    fun setVariable(name: String, value: Any?) = exec.setVariable("local", name, BeanShellScript.describe(value))

    fun setGlobalVariable(name: String, value: Any?) = exec.setVariable("global", name, BeanShellScript.describe(value))

    fun getVariable(name: String): String? = exec.resolve(name)

    fun magic(text: String): String = exec.magic(text)

    fun evaluate(expression: String): Boolean = exec.evaluate(expression)

    fun log(message: Any?) = sink(BeanShellScript.describe(message))

    val now: String get() = exec.now().toString()
}
