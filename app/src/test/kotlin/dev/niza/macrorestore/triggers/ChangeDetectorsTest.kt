package dev.niza.macrorestore.triggers

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** 媒体库/短信表观察者的判定：只对「比基线新且刚发生」的行派发，启动时看到的旧行不算。 */
class ChangeDetectorsTest {
    @Test
    fun freshImageNeedsNewerIdAndRecentDateAdded() {
        val now = 1_700_000_000_000L
        assertTrue(ChangeDetectors.freshImage(baselineId = 10, newestId = 11, dateAddedSeconds = now / 1000, nowMillis = now), "媒体库新增一张图")
        assertFalse(ChangeDetectors.freshImage(baselineId = 11, newestId = 11, dateAddedSeconds = now / 1000, nowMillis = now), "同一张图再扫到一次不算")
        assertFalse(ChangeDetectors.freshImage(baselineId = 12, newestId = 11, dateAddedSeconds = now / 1000, nowMillis = now), "比基线旧的不算")
        assertFalse(ChangeDetectors.freshImage(baselineId = 10, newestId = 11, dateAddedSeconds = now / 1000 - 600, nowMillis = now), "十分钟前的旧图被扫描进库不算新照片")
        assertTrue(ChangeDetectors.freshImage(baselineId = 0, newestId = 1, dateAddedSeconds = now / 1000, nowMillis = now), "空表（基线 0）后的第一张图要触发")
        assertFalse(ChangeDetectors.freshImage(baselineId = -1, newestId = 1, dateAddedSeconds = now / 1000, nowMillis = now), "基线没初始化（-1）时不触发")
    }

    @Test
    fun sentSmsMeansTypeTwoAndNewerId() {
        assertTrue(ChangeDetectors.newSentSms(baselineId = 5, newestId = 6, type = "2"), "type=2 是已发送")
        assertFalse(ChangeDetectors.newSentSms(baselineId = 5, newestId = 6, type = "1"), "收件箱的不算")
        assertFalse(ChangeDetectors.newSentSms(baselineId = 6, newestId = 6, type = "2"), "同一条重复变化不算")
        assertFalse(ChangeDetectors.newSentSms(baselineId = 7, newestId = 6, type = "2"), "比基线旧的不算")
        assertTrue(ChangeDetectors.newSentSms(baselineId = 0, newestId = 1, type = "2"), "空表（基线 0）后的第一条要触发")
    }
}
