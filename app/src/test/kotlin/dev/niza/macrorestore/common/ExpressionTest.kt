package dev.niza.macrorestore.common

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ExpressionTest {
    private val variables: (String) -> String? = { name ->
        when (name) {
            "battery_level" -> "15"
            "power_connected" -> "false"
            "wifi_connected" -> "true"
            "app_package" -> "com.example.app"
            "name" -> "Alice"
            else -> null
        }
    }

    private fun ok(text: String) = Expression.evaluate(text, variables)

    @Test
    fun numericComparison() {
        assertTrue(ok("{battery_level} <= 20"))
        assertTrue(ok("{battery_level} < 20"))
        assertFalse(ok("{battery_level} > 20"))
        assertTrue(ok("20 >= {battery_level}"))
        assertTrue(ok("{battery_level} == 15"))
        assertTrue(ok("{battery_level} != 16"))
    }

    @Test
    fun stringComparisonIsCaseInsensitive() {
        assertTrue(ok("{app_package} == COM.EXAMPLE.APP"))
        assertFalse(ok("{app_package} != com.example.app"))
        assertTrue(ok("{name} == \"alice\""))
        assertTrue(ok("\"Alice\" != Bob"))
    }

    @Test
    fun booleansAndPrecedence() {
        assertTrue(ok("{wifi_connected} == true && !{power_connected}"))
        assertTrue(ok("{wifi_connected} && !{power_connected}"))
        // && 优先于 ||
        assertTrue(ok("false && false || true"))
        assertTrue(ok("true || false && false"))
        assertTrue(ok("(false || true) && true"))
    }

    @Test
    fun barewordsWithDotsAndColons() {
        assertTrue(ok("{app_package} == com.example.app"))
        assertTrue(ok("https://example.com == https://example.com"))
    }

    @Test
    fun unknownVariableResolvesToEmptyString() {
        assertTrue(ok("{nothing_here} == \"\""))
        assertFalse(ok("{nothing_here}"))
    }

    @Test
    fun malformedExpressionIsFalseAndCheckExplains() {
        assertFalse(ok("{battery_level} <="))
        assertFalse(ok("((1 == 1)"))
        assertFalse(ok(""))
        assertNotNull(Expression.check("{battery_level} <="))
        assertNotNull(Expression.check("((1 == 1)"))
        assertNotNull(Expression.check("1 == 1 @ 2"))
        assertNull(Expression.check("{battery_level} <= 20 && {x} == \"a\""))
    }

    @Test
    fun xorBindsBetweenAndAndOr() {
        assertTrue(ok("true ^^ false"))
        assertFalse(ok("true ^^ true"))
        // 优先级：! > 比较 > && > ^^ > ||
        assertTrue(ok("false ^^ true && true"))
        assertTrue(ok("false ^^ false || true"))
        assertFalse(ok("(false ^^ false) || false"))
        assertNotNull(Expression.check("true ^^"))
    }
}
