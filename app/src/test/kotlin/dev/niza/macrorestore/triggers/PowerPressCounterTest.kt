package dev.niza.macrorestore.triggers

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** 连按电源键计数与「系统日志」文字匹配。 */
class PowerPressCounterTest {
    @Test
    fun pressesInsideWindowAccumulateAndRestartAfterIt() {
        val counter = PowerPressCounter(windowMs = 1000)
        assertEquals(1, counter.onPress(0))
        assertEquals(2, counter.onPress(500))
        assertEquals(3, counter.onPress(900))
        assertEquals(1, counter.onPress(2000))
        assertEquals(2, counter.onPress(2600))
    }
}

class SystemLogMatcherTest {
    @Test
    fun modesFollowMacroDroidOptions() {
        assertTrue(SystemLogMatcher.matches("Macro 已完成", "已完成", "contains", regex = false, ignoreCase = false))
        assertFalse(SystemLogMatcher.matches("Macro 已完成", "完成", "matches", regex = false, ignoreCase = false))
        assertTrue(SystemLogMatcher.matches("ERROR in x", "error", "contains", regex = false, ignoreCase = true))
        assertFalse(SystemLogMatcher.matches("ERROR in x", "error", "contains", regex = false, ignoreCase = false))
        assertTrue(SystemLogMatcher.matches("id=42", "id=\\d+", "contains", regex = true, ignoreCase = false))
        assertFalse(SystemLogMatcher.matches("id=42", "id=[a-z]+", "contains", regex = true, ignoreCase = false))
        assertTrue(SystemLogMatcher.matches("anything", "", "contains", regex = false, ignoreCase = false))
    }
}
