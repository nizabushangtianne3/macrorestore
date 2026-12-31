package dev.niza.macrorestore.triggers

/** 连按电源键的计数：每次亮屏算一次按压，间隔超过窗口就从头数。纯逻辑，便于测试。 */
class PowerPressCounter(private val windowMs: Long = 1000L) {
    private var windowStart = -1L
    private var count = 0

    /** 记一次按压，返回当前窗口内的累计次数。 */
    @Synchronized
    fun onPress(now: Long): Int {
        if (now - windowStart > windowMs) {
            windowStart = now
            count = 1
        } else {
            count++
        }
        return count
    }
}
