package dev.niza.macrorestore.common

class ExpressionException(message: String) : IllegalArgumentException(message)

/** 表达式里的值：比较时两边都能当数字就按数字比，否则按字符串比（字符串相等不分大小写）。 */
sealed class Value {
    data class Bool(val value: Boolean) : Value()
    data class Num(val value: Double) : Value()
    data class Str(val value: String) : Value()

    fun truthy(): Boolean = when (this) {
        is Bool -> value
        is Num -> value != 0.0
        is Str -> value.equals("true", ignoreCase = true)
    }

    companion object {
        fun of(text: String): Value {
            val trimmed = text.trim()
            trimmed.toDoubleOrNull()?.let { return Num(it) }
            return when (trimmed.lowercase()) {
                "true" -> Bool(true)
                "false" -> Bool(false)
                else -> Str(trimmed)
            }
        }
    }
}

/**
 * 小型布尔表达式：`&&`、`||`、`^^`（异或）、`!`、括号、六个比较运算；操作数是数字、true/false、"带引号的字符串"、{变量} 或不带空格的词。
 * 例：`{battery_level} <= 20 && {wifi_connected} == true`
 * 解析失败按 false 处理（编辑器用 [check] 提前提示），不让一条坏表达式把宏搞崩。
 */
object Expression {
    private val comparisonOperators = setOf("==", "!=", "<=", ">=", "<", ">")
    private val operators = listOf("&&", "||", "^^", "==", "!=", ">=", "<=", ">", "<", "!", "(", ")")
    private val wordChars = "_-.:/@+"

    fun evaluate(text: String, resolver: (String) -> String?): Boolean =
        runCatching { Parser(tokenize(text)).parse().eval(resolver).truthy() }.getOrElse { false }

    /** 只查语法：能解析返回 null，否则返回错误说明。变量在语法检查里一律当空串。 */
    fun check(text: String): String? =
        runCatching { Parser(tokenize(text)).parse(); null }.getOrElse { it.message ?: "表达式无法解析" }

    fun tokenize(text: String): List<String> {
        val tokens = mutableListOf<String>()
        var index = 0
        while (index < text.length) {
            val char = text[index]
            when {
                char.isWhitespace() -> index++
                char == '{' -> {
                    val end = text.indexOf('}', index + 1)
                    if (end < 0) throw ExpressionException("缺少右花括号")
                    tokens += text.substring(index, end + 1)
                    index = end + 1
                }
                char == '"' -> {
                    val end = text.indexOf('"', index + 1)
                    if (end < 0) throw ExpressionException("缺少结束引号")
                    tokens += "\"${text.substring(index + 1, end)}\""
                    index = end + 1
                }
                operators.any { text.startsWith(it, index) } -> {
                    val operator = operators.first { text.startsWith(it, index) }
                    tokens += operator
                    index += operator.length
                }
                char.isLetterOrDigit() || char in wordChars -> {
                    var end = index
                    while (end < text.length && (text[end].isLetterOrDigit() || text[end] in wordChars)) end++
                    tokens += text.substring(index, end)
                    index = end
                }
                else -> throw ExpressionException("无法识别的字符 '$char'")
            }
        }
        return tokens
    }

    private class Parser(private val tokens: List<String>) {
        private var position = 0

        private fun peek(): String? = tokens.getOrNull(position)

        private fun take(): String? = tokens.getOrNull(position++)

        fun parse(): Node {
            val node = or()
            if (position != tokens.size) throw ExpressionException("多余的内容：${tokens[position]}")
            return node
        }

        private fun or(): Node {
            var left = xor()
            while (peek() == "||") {
                take()
                left = Binary("||", left, xor())
            }
            return left
        }

        private fun xor(): Node {
            var left = and()
            while (peek() == "^^") {
                take()
                left = Binary("^^", left, and())
            }
            return left
        }

        private fun and(): Node {
            var left = comparison()
            while (peek() == "&&") {
                take()
                left = Binary("&&", left, comparison())
            }
            return left
        }

        private fun comparison(): Node {
            val left = unary()
            val operator = peek()
            if (operator in comparisonOperators) {
                take()
                return Comparison(operator!!, left, unary())
            }
            return left
        }

        private fun unary(): Node {
            if (peek() == "!") {
                take()
                return Not(unary())
            }
            return primary()
        }

        private fun primary(): Node {
            val token = take() ?: throw ExpressionException("表达式意外结束")
            return when {
                token == "(" -> {
                    val inner = or()
                    if (take() != ")") throw ExpressionException("缺少右括号")
                    inner
                }
                token.startsWith("{") -> Variable(token.substring(1, token.length - 1))
                token.startsWith("\"") -> Literal(Value.Str(token.substring(1, token.length - 1)))
                else -> Literal(Value.of(token))
            }
        }
    }

    private sealed class Node {
        abstract fun eval(resolver: (String) -> String?): Value
    }

    private class Literal(private val value: Value) : Node() {
        override fun eval(resolver: (String) -> String?): Value = value
    }

    private class Variable(private val name: String) : Node() {
        override fun eval(resolver: (String) -> String?): Value =
            resolver(name)?.let { Value.of(it) } ?: Value.Str("")
    }

    private class Not(private val inner: Node) : Node() {
        override fun eval(resolver: (String) -> String?): Value = Value.Bool(!inner.eval(resolver).truthy())
    }

    private class Binary(private val operator: String, private val left: Node, private val right: Node) : Node() {
        override fun eval(resolver: (String) -> String?): Value {
            val first = left.eval(resolver).truthy()
            return when (operator) {
                "&&" -> Value.Bool(first && right.eval(resolver).truthy())
                "^^" -> Value.Bool(first != right.eval(resolver).truthy())
                else -> Value.Bool(first || right.eval(resolver).truthy())
            }
        }
    }

    private class Comparison(private val operator: String, private val left: Node, private val right: Node) : Node() {
        override fun eval(resolver: (String) -> String?): Value {
            val first = left.eval(resolver)
            val second = right.eval(resolver)
            val firstNumber = first.asNumber()
            val secondNumber = second.asNumber()
            if (firstNumber != null && secondNumber != null) {
                return Value.Bool(
                    when (operator) {
                        "==" -> firstNumber == secondNumber
                        "!=" -> firstNumber != secondNumber
                        "<" -> firstNumber < secondNumber
                        "<=" -> firstNumber <= secondNumber
                        ">" -> firstNumber > secondNumber
                        else -> firstNumber >= secondNumber
                    },
                )
            }
            val firstText = first.asText()
            val secondText = second.asText()
            return Value.Bool(
                when (operator) {
                    "==" -> firstText.equals(secondText, ignoreCase = true)
                    "!=" -> !firstText.equals(secondText, ignoreCase = true)
                    "<" -> firstText < secondText
                    "<=" -> firstText <= secondText
                    ">" -> firstText > secondText
                    else -> firstText >= secondText
                },
            )
        }

        private fun Value.asNumber(): Double? = when (this) {
            is Value.Num -> value
            is Value.Str -> value.trim().toDoubleOrNull()
            is Value.Bool -> null
        }

        private fun Value.asText(): String = when (this) {
            is Value.Str -> value
            is Value.Num -> if (value == value.toLong().toDouble()) value.toLong().toString() else value.toString()
            is Value.Bool -> value.toString()
        }
    }
}
