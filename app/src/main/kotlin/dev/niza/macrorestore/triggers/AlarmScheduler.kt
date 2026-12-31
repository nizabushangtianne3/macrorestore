package dev.niza.macrorestore.triggers

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import dev.niza.macrorestore.macro.Macro
import dev.niza.macrorestore.common.ScheduleCalc
import java.time.ZonedDateTime

/**
 * 定时类触发器的系统闹钟：按宏列表算出每个 timer/day_time 触发器的下一次时刻，交给 AlarmManager；
 * 列表变化时整体重排（多余的取消）。周期触发器以「上一次排定的时刻」为基准累加，设备睡过几个周期也只补一次。
 */
class AlarmScheduler(private val context: Context) {
    private val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
    private val scheduledAt = HashMap<String, Long>()
    private val pendingIntents = HashMap<String, PendingIntent>()

    @Synchronized
    fun reconcile(macros: List<Macro>) {
        val now = System.currentTimeMillis()
        val wanted = LinkedHashMap<String, Pair<Long, Trigger>>()
        for (macro in macros) {
            if (!macro.enabled) continue
            for (trigger in macro.triggers) {
                if (!trigger.enabled) continue
                when (trigger.typeId) {
                    "timer" -> {
                        val period = ScheduleCalc.periodMillis(trigger.int("every", 15), trigger.string("unit", "minutes"))
                        val base = scheduledAt[trigger.guid]
                        var at = base ?: (now + period)
                        while (at <= now) at += period
                        wanted[trigger.guid] = at to trigger
                    }
                    "day_time" -> {
                        val hourMinute = ScheduleCalc.parseHm(trigger.string("time")) ?: continue
                        val days = ScheduleCalc.parseDays(trigger.string("days"))
                        wanted[trigger.guid] = ScheduleCalc.next(hourMinute, days, ZonedDateTime.now()).toInstant().toEpochMilli() to trigger
                    }
                    "day_of_month" -> {
                        val hourMinute = ScheduleCalc.parseHm(trigger.string("time")) ?: continue
                        val days = ScheduleCalc.parseDays(trigger.string("days")).filter { it in 1..31 }.toSet()
                        val at = ScheduleCalc.nextDayOfMonth(days, hourMinute, ZonedDateTime.now())?.toInstant()?.toEpochMilli() ?: continue
                        wanted[trigger.guid] = at to trigger
                    }
                    "day_of_week" -> {
                        val hourMinute = ScheduleCalc.parseHm(trigger.string("time")) ?: continue
                        val days = ScheduleCalc.parseDays(trigger.string("days"))
                        val months = trigger.string("months").split(',').mapNotNull { it.trim().toIntOrNull() }.filter { it in 1..12 }.toSet()
                        var candidate = ScheduleCalc.next(hourMinute, days, ZonedDateTime.now())
                        var guard = 0
                        while (months.isNotEmpty() && candidate.monthValue !in months && guard++ < 400) candidate = ScheduleCalc.next(hourMinute, days, candidate.plusMinutes(1))
                        wanted[trigger.guid] = candidate.toInstant().toEpochMilli() to trigger
                    }
                    "sunrise_sunset" -> {
                        val latitude = trigger.string("latitude").toDoubleOrNull() ?: 39.0
                        val longitude = trigger.string("longitude").toDoubleOrNull() ?: 116.0
                        val at = ScheduleCalc.nextSun(latitude, longitude, trigger.string("mode") == "sunrise", trigger.int("offset", 0), ZonedDateTime.now())
                            ?.toInstant()?.toEpochMilli() ?: continue
                        wanted[trigger.guid] = at to trigger
                    }
                }
            }
        }

        scheduledAt.keys.filter { it !in wanted.keys }.forEach { cancel(it) }
        wanted.forEach { (guid, pair) -> schedule(guid, pair.first, pair.second) }
    }

    private fun schedule(guid: String, at: Long, trigger: Trigger) {
        val pending = pendingIntents.getOrPut(guid) {
            PendingIntent.getBroadcast(
                context,
                guid.hashCode(),
                Intent(context, AlarmReceiver::class.java)
                    .setAction(ACTION_ALARM)
                    .setData(Uri.parse("macrorestore://alarm/$guid"))
                    .putExtra(EXTRA_TRIGGER_GUID, guid),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        }
        val canExact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarmManager.canScheduleExactAlarms()
        if (canExact) {
            alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pending)
        } else {
            alarmManager.setWindow(AlarmManager.RTC_WAKEUP, at, 10 * 60_000L, pending)
        }
        scheduledAt[guid] = at
    }

    private fun cancel(guid: String) {
        pendingIntents.remove(guid)?.let { alarmManager.cancel(it) }
        scheduledAt.remove(guid)
    }

    companion object {
        const val ACTION_ALARM = "dev.niza.macrorestore.ALARM"
        const val EXTRA_TRIGGER_GUID = "trigger_guid"
    }
}
