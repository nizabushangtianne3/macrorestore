package dev.niza.macrorestore.triggers

import android.app.AlarmManager
import android.content.Context
import dev.niza.macrorestore.macro.Macro
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.Duration

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class AlarmSchedulerTest {
    private val context = androidx.test.core.app.ApplicationProvider.getApplicationContext<Context>()
    private val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
    private val scheduler = AlarmScheduler(context)

    @Test
    fun schedulesOneAlarmPerEnabledTimerTriggerAndCancelsWhenRemoved() {
        val timer = Trigger(typeId = "timer", config = mapOf("every" to "5", "unit" to "minutes"))
        val disabled = Trigger(typeId = "day_time", config = mapOf("time" to "08:00"), enabled = false)
        val macro = Macro(id = "m", triggers = listOf(timer, disabled))

        scheduler.reconcile(listOf(macro))
        val alarms = shadowOf(alarmManager).scheduledAlarms
        assertEquals(1, alarms.size)
        val next = alarms.single().triggerAtTime - System.currentTimeMillis()
        assertTrue("周期触发器应排在约 5 分钟后，实际 ${Duration.ofMillis(next)}", next in 4 * 60_000L..5 * 60_000L + 1_000L)

        scheduler.reconcile(emptyList())
        assertEquals(0, shadowOf(alarmManager).scheduledAlarms.size)
    }

    @Test
    fun dayTimeTriggerIsScheduledInFutureEvenOnSelectedDays() {
        val trigger = Trigger(typeId = "day_time", config = mapOf("time" to "23:59", "days" to "1,2,3,4,5,6,7"))
        scheduler.reconcile(listOf(Macro(id = "m", triggers = listOf(trigger))))
        val alarm = shadowOf(alarmManager).scheduledAlarms.single()
        assertTrue(alarm.triggerAtTime > System.currentTimeMillis())
    }

    @Test
    fun dayOfMonthTriggerAcceptsDaysAboveSeven() {
        // 回归：此前用周几的 parseDays（只留 1..7）解析「每月几号」，8 号以后的日期全被过滤，闹钟永远排不上
        val trigger = Trigger(typeId = "day_of_month", config = mapOf("days" to "31", "time" to "23:59"))
        scheduler.reconcile(listOf(Macro(id = "m", triggers = listOf(trigger))))
        val alarm = shadowOf(alarmManager).scheduledAlarms.single()
        val at = java.time.Instant.ofEpochMilli(alarm.triggerAtTime).atZone(java.time.ZoneId.systemDefault())
        assertTrue(alarm.triggerAtTime > System.currentTimeMillis())
        assertTrue("应排在 31 号，实际 ${at.toLocalDate()}", at.dayOfMonth == 31)
        assertTrue("应在 23:59，实际 ${at.toLocalTime()}", at.hour == 23 && at.minute == 59)
    }
}
