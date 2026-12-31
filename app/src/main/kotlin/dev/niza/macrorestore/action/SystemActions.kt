package dev.niza.macrorestore.action

import android.Manifest
import android.accounts.AccountManager
import android.app.ActivityManager
import android.app.WallpaperManager
import android.content.BroadcastReceiver
import android.content.ContentResolver
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.media.RingtoneManager
import android.net.Uri
import android.net.wifi.WifiManager
import android.os.Build
import android.os.Bundle
import android.provider.CallLog
import android.provider.CalendarContract
import android.provider.ContactsContract
import android.provider.MediaStore
import android.provider.Settings
import android.telecom.TelecomManager
import android.telephony.SmsManager
import android.webkit.MimeTypeMap
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import dev.niza.macrorestore.R
import dev.niza.macrorestore.common.ActionOutcome
import dev.niza.macrorestore.macro.ExecutionContext
import dev.niza.macrorestore.triggers.AccessibilityMonitor
import dev.niza.macrorestore.triggers.CallState
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.util.TimeZone

/** 电话/短信/联系人/日历/通话记录、系统界面跳转、Intent、铃声、壁纸、系统设置、账户同步、WiFi 扫描。 */
@Suppress("DEPRECATION")
class SystemActions(private val ctx: ActionContext) : ActionHandler {
    override suspend fun handle(action: Action, exec: ExecutionContext): ActionOutcome? =
        when (action.typeId) {
            "make_call" -> makeCall(action, exec)
            "answer_call" -> answerCall()
            "reject_call" -> rejectCall()
            "forward_sms" -> forwardSms(action, exec)
            "send_data_sms" -> sendDataSms(action, exec)
            "get_contacts" -> getContacts(action, exec)
            "add_calendar_event" -> addCalendarEvent(action, exec)
            "clear_call_log" -> clearCallLog()
            "open_call_log" -> openCallLog()
            "open_last_photo" -> openLastPhoto()
            "launch_home_screen" -> goHome()
            "press_back" -> pressBack()
            "open_app_notifications" -> openAppNotifications(action, exec)
            "get_installed_apps" -> getInstalledApps(action, exec)
            "kill_background_app" -> killBackgroundApp(action, exec)
            "open_app_activity" -> openAppActivity(action, exec)
            "send_intent" -> sendIntent(action, exec)
            "set_ringtone" -> setRingtone(action, exec)
            "set_wallpaper" -> setWallpaper(action, exec)
            "system_setting" -> systemSetting(action, exec)
            "sync_account" -> syncAccount(action, exec)
            "wifi_ssid_scan" -> wifiScan(action, exec)
            "samsung_routine" -> samsungRoutine(action, exec)
            else -> null
        }

    /** 三星 Routines：经其内容提供者启停「手动」例程；没装 Routines 时如实报错。 */
    private fun samsungRoutine(action: Action, exec: ExecutionContext): ActionOutcome {
        val name = exec.magic(action.string("routine")).trim()
        if (name.isEmpty()) return ActionOutcome.failure("没有填写例程名称")
        val mode = action.string("mode", "start")
        if (mode == "restart") SamsungRoutines.run(ctx.context, name, "stop")
        val error = SamsungRoutines.run(ctx.context, name, if (mode == "restart") "start" else mode)
        return if (error == null) ActionOutcome(true, "已通知 Routines：$name") else ActionOutcome.failure(error)
    }

    // ---- 电话与短信 ----

    private fun makeCall(action: Action, exec: ExecutionContext): ActionOutcome {
        val number = exec.magic(action.string("number")).trim()
        if (number.isBlank()) return ActionOutcome.failure("号码为空")
        val uri = Uri.parse("tel:$number")
        if (ctx.has(Manifest.permission.CALL_PHONE)) {
            return try {
                ctx.context.startActivity(Intent(Intent.ACTION_CALL, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                ActionOutcome.OK
            } catch (e: SecurityException) {
                ActionOutcome.failure("缺少「拨打电话」权限")
            }
        }
        return start(Intent(Intent.ACTION_DIAL, uri), "已打开拨号界面（直接呼叫需要「拨打电话」权限）")
    }

    private fun answerCall(): ActionOutcome {
        if (!ctx.has(Manifest.permission.ANSWER_PHONE_CALLS)) return ActionOutcome.failure("缺少「接听电话」权限")
        return try {
            ctx.context.getSystemService(TelecomManager::class.java).acceptRingingCall()
            ActionOutcome(true, if (CallState.ringing) "已接听" else "当前没有来电，无需接听")
        } catch (e: SecurityException) {
            ActionOutcome.failure("系统拒绝接听：${e.message}")
        }
    }

    private fun rejectCall(): ActionOutcome {
        if (!ctx.has(Manifest.permission.ANSWER_PHONE_CALLS)) return ActionOutcome.failure("缺少「接听电话」权限（拒接同样需要）")
        return try {
            ctx.context.getSystemService(TelecomManager::class.java).endCall()
            ActionOutcome(true, if (CallState.ringing) "已拒接" else "当前没有来电，无需拒接")
        } catch (e: SecurityException) {
            ActionOutcome.failure("系统拒绝挂断：${e.message}")
        }
    }

    private fun forwardSms(action: Action, exec: ExecutionContext): ActionOutcome {
        if (!ctx.has(Manifest.permission.SEND_SMS)) return ActionOutcome.failure("缺少发送短信权限")
        val to = exec.magic(action.string("number")).trim()
        if (to.isBlank()) return ActionOutcome.failure("转发号码为空")
        val body = exec.resolve("sms_body") ?: ""
        if (body.isBlank()) return ActionOutcome.failure("本次运行没有可转发的短信（需由「收到短信」触发）")
        val text = if (action.string("include_sender", "true") == "true") "来自 ${exec.resolve("sms_sender") ?: "未知号码"}：$body" else body
        return sendTextMessage(to, text)
    }

    private fun sendDataSms(action: Action, exec: ExecutionContext): ActionOutcome {
        if (!ctx.has(Manifest.permission.SEND_SMS)) return ActionOutcome.failure("缺少发送短信权限")
        val to = exec.magic(action.string("number")).trim()
        if (to.isBlank()) return ActionOutcome.failure("号码为空")
        val message = exec.magic(action.string("message")).toByteArray(Charsets.UTF_8)
        val port = action.int("port", 1600).coerceIn(0, 65_535).toShort()
        return try {
            smsManager().sendDataMessage(to, null, port, message, null, null)
            ActionOutcome(true, "已发送 ${message.size} 字节到端口 $port")
        } catch (e: Exception) {
            ActionOutcome.failure("发送失败：${e.message}")
        }
    }

    private fun sendTextMessage(to: String, text: String): ActionOutcome {
        val manager = smsManager()
        return try {
            manager.sendMultipartTextMessage(to, null, manager.divideMessage(text), null, null)
            ActionOutcome.OK
        } catch (e: Exception) {
            ActionOutcome.failure("发送失败：${e.message}")
        }
    }

    private fun smsManager(): SmsManager =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) ctx.context.getSystemService(SmsManager::class.java) else SmsManager.getDefault()

    private suspend fun getContacts(action: Action, exec: ExecutionContext): ActionOutcome {
        if (!ctx.has(Manifest.permission.READ_CONTACTS)) return ActionOutcome.failure("缺少读取联系人权限")
        val filter = exec.magic(action.string("filter")).trim()
        val lines = withContext(Dispatchers.IO) {
            val result = ArrayList<String>()
            val name = ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME
            val number = ContactsContract.CommonDataKinds.Phone.NUMBER
            val selection = if (filter.isEmpty()) null else "$name LIKE ?"
            val args = if (filter.isEmpty()) null else arrayOf("%$filter%")
            ctx.context.contentResolver.query(ContactsContract.CommonDataKinds.Phone.CONTENT_URI, arrayOf(name, number), selection, args, "$name ASC")?.use { cursor ->
                while (cursor.moveToNext()) {
                    val phone = cursor.getString(1)?.trim().orEmpty()
                    if (phone.isNotEmpty()) result += "${cursor.getString(0).orEmpty().trim()}<$phone>"
                }
            }
            result
        }
        exec.setVariable(action.string("scope", "local"), action.string("variable"), lines.joinToString("\n"))
        return ActionOutcome(true, "${lines.size} 位联系人")
    }

    private suspend fun addCalendarEvent(action: Action, exec: ExecutionContext): ActionOutcome {
        if (!ctx.has(Manifest.permission.WRITE_CALENDAR)) return ActionOutcome.failure("缺少写入日历权限")
        val title = exec.magic(action.string("title"))
        val description = exec.magic(action.string("description"))
        val start = System.currentTimeMillis() + action.int("start_in", 60).coerceIn(-100_000, 100_000) * 60_000L
        val allDay = action.string("all_day", "false") == "true"
        val end = if (allDay) start + 86_400_000L else start + action.int("duration", 30).coerceIn(1, 100_000) * 60_000L
        return withContext(Dispatchers.IO) {
            val calendarId = pickCalendar() ?: return@withContext ActionOutcome.failure("没有可写入的日历（需要「读取日历」权限且至少有一个账户日历）")
            val values = ContentValues().apply {
                put(CalendarContract.Events.CALENDAR_ID, calendarId)
                put(CalendarContract.Events.TITLE, title)
                put(CalendarContract.Events.DESCRIPTION, description)
                put(CalendarContract.Events.DTSTART, start)
                put(CalendarContract.Events.DTEND, end)
                put(CalendarContract.Events.ALL_DAY, if (allDay) 1 else 0)
                put(CalendarContract.Events.EVENT_TIMEZONE, if (allDay) "UTC" else TimeZone.getDefault().id)
            }
            try {
                ctx.context.contentResolver.insert(CalendarContract.Events.CONTENT_URI, values)
                ActionOutcome(true, "已添加：$title")
            } catch (e: Exception) {
                ActionOutcome.failure("添加失败：${e.message}")
            }
        }
    }

    /** 优先本地日历，其次第一个可写的；读不到返回 null。 */
    private fun pickCalendar(): Long? {
        if (!ctx.has(Manifest.permission.READ_CALENDAR)) return null
        val projection = arrayOf(
            CalendarContract.Calendars._ID,
            CalendarContract.Calendars.ACCOUNT_TYPE,
            CalendarContract.Calendars.CALENDAR_ACCESS_LEVEL,
            CalendarContract.Calendars.VISIBLE,
        )
        val cursor = ctx.context.contentResolver.query(
            CalendarContract.Calendars.CONTENT_URI,
            projection,
            "${CalendarContract.Calendars.CALENDAR_ACCESS_LEVEL} >= ? AND ${CalendarContract.Calendars.VISIBLE} = 1",
            arrayOf(CalendarContract.Calendars.CAL_ACCESS_CONTRIBUTOR.toString()),
            null,
        ) ?: return null
        var local: Long? = null
        var first: Long? = null
        cursor.use {
            while (it.moveToNext()) {
                val id = it.getLong(0)
                if (first == null) first = id
                if (local == null && it.getString(1) == CalendarContract.ACCOUNT_TYPE_LOCAL) local = id
            }
        }
        return local ?: first
    }

    private fun clearCallLog(): ActionOutcome {
        if (!ctx.has(Manifest.permission.WRITE_CALL_LOG)) return ActionOutcome.failure("缺少写入通话记录权限")
        return try {
            val deleted = ctx.context.contentResolver.delete(CallLog.Calls.CONTENT_URI, null, null)
            ActionOutcome(true, "删除了 $deleted 条记录")
        } catch (e: SecurityException) {
            ActionOutcome.failure("缺少写入通话记录权限")
        }
    }

    private fun openCallLog(): ActionOutcome =
        start(Intent(Intent.ACTION_VIEW, CallLog.Calls.CONTENT_URI), "已尝试打开通话记录")

    private fun openLastPhoto(): ActionOutcome {
        var uri: Uri? = MediaActions.lastPhoto(ctx.context)?.let { shareUri(it) }
        if (uri == null && canReadImages()) {
            uri = runCatching {
                ctx.context.contentResolver.query(
                    MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                    arrayOf(MediaStore.Images.Media._ID),
                    null,
                    null,
                    "${MediaStore.Images.Media.DATE_ADDED} DESC",
                )?.use { cursor -> if (cursor.moveToFirst()) Uri.withAppendedPath(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, cursor.getLong(0).toString()) else null }
            }.getOrNull()
        }
        val target = uri ?: return ActionOutcome.failure("没有找到照片：先用「拍照」动作，或授予相册读取权限")
        return start(Intent(Intent.ACTION_VIEW, target).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), "已尝试打开最后一张照片")
    }

    private fun canReadImages(): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) ctx.has(Manifest.permission.READ_MEDIA_IMAGES) else ctx.has(Manifest.permission.READ_EXTERNAL_STORAGE)

    private fun shareUri(file: File): Uri = FileProvider.getUriForFile(ctx.context, "${ctx.context.packageName}.fileprovider", file)

    // ---- 系统界面 ----

    private fun goHome(): ActionOutcome {
        val service = AccessibilityMonitor.instance
        if (service != null && service.goHome()) return ActionOutcome.OK
        return start(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), "已尝试回到桌面")
    }

    private fun pressBack(): ActionOutcome {
        val service = AccessibilityMonitor.instance ?: return missingAccessibility()
        return if (service.pressBack()) ActionOutcome.OK else ActionOutcome.failure("系统拒绝了返回操作")
    }

    private fun missingAccessibility() = ActionOutcome.failure("需要启用无障碍服务「${ctx.context.getString(R.string.accessibility_label)}」")

    private fun openAppNotifications(action: Action, exec: ExecutionContext): ActionOutcome {
        val packageName = exec.magic(action.string("app")).trim()
        if (packageName.isBlank()) return ActionOutcome.failure("未选择应用")
        val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
        } else {
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName"))
        }
        return start(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), "已尝试打开应用通知设置")
    }

    private suspend fun getInstalledApps(action: Action, exec: ExecutionContext): ActionOutcome {
        val lines = withContext(Dispatchers.IO) {
            val pm = ctx.context.packageManager
            val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            val resolved = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.queryIntentActivities(launcher, android.content.pm.PackageManager.ResolveInfoFlags.of(0L))
            } else {
                pm.queryIntentActivities(launcher, 0)
            }
            resolved.map { "${it.loadLabel(pm)}|${it.activityInfo.packageName}" }.distinct().sorted()
        }
        exec.setVariable(action.string("scope", "local"), action.string("variable"), lines.joinToString("\n"))
        return ActionOutcome(true, "${lines.size} 个应用")
    }

    private fun killBackgroundApp(action: Action, exec: ExecutionContext): ActionOutcome {
        val packageName = exec.magic(action.string("app")).trim()
        if (!ctx.has(Manifest.permission.KILL_BACKGROUND_PROCESSES)) return ActionOutcome.failure("缺少「结束后台进程」权限")
        val manager = ctx.context.getSystemService(ActivityManager::class.java) ?: return ActionOutcome.failure("设备不支持")
        return try {
            manager.killBackgroundProcesses(packageName)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                ActionOutcome(true, "已请求结束；Android 14+ 系统只允许应用结束自己的进程，对第三方应用基本无效")
            } else {
                ActionOutcome(true, "已请求结束后台进程（前台应用不受影响）")
            }
        } catch (e: SecurityException) {
            ActionOutcome.failure("系统拒绝：${e.message}")
        }
    }

    private fun openAppActivity(action: Action, exec: ExecutionContext): ActionOutcome {
        val packageName = exec.magic(action.string("app")).trim()
        // 用户/选择器可能给 ".homepage.MainActivity" 这种简写；Intent.setClassName 不会展开前导点（模拟器实测），这里展开
        var activity = exec.magic(action.string("activity")).trim()
        if (activity.startsWith(".")) activity = packageName + activity
        if (packageName.isBlank() || activity.isBlank()) return ActionOutcome.failure("应用或 Activity 类名为空")
        val intent = Intent().setClassName(packageName, activity).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return try {
            ctx.context.startActivity(intent)
            ActionOutcome.OK
        } catch (e: Exception) {
            ActionOutcome.failure("无法打开 $activity：${e.message}")
        }
    }

    private fun sendIntent(action: Action, exec: ExecutionContext): ActionOutcome {
        val intent = Intent(exec.magic(action.string("action")))
        val data = action.string("data").trim()
        val mime = action.string("mime").trim()
        when {
            data.isNotEmpty() && mime.isNotEmpty() -> intent.setDataAndType(Uri.parse(exec.magic(data)), mime)
            data.isNotEmpty() -> intent.data = Uri.parse(exec.magic(data))
            mime.isNotEmpty() -> intent.type = mime
        }
        action.string("package").trim().takeIf { it.isNotEmpty() }?.let { intent.setPackage(exec.magic(it)) }
        val key = action.string("extra_key", "message")
        if (key.isNotBlank()) intent.putExtra(key, exec.magic(action.string("extra_value")))
        return if (action.string("mode", "activity") == "broadcast") {
            intent.addFlags(Intent.FLAG_INCLUDE_STOPPED_PACKAGES)
            ctx.context.sendBroadcast(intent)
            ActionOutcome.OK
        } else {
            start(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }

    // ---- 铃声 / 壙纸 / 系统设置 / 同步 ----

    private suspend fun setRingtone(action: Action, exec: ExecutionContext): ActionOutcome {
        if (!Settings.System.canWrite(ctx.context)) return ActionOutcome.failure("缺少「修改系统设置」权限")
        val file = FileActions.resolve(ctx, exec.magic(action.string("path"))) ?: return ActionOutcome.failure("路径不合法")
        if (!file.isFile) return ActionOutcome.failure("音频文件不存在：${file.name}")
        val (kind, label) = when (action.string("type", "ring")) {
            "notification" -> RingtoneManager.TYPE_NOTIFICATION to "通知音"
            "alarm" -> RingtoneManager.TYPE_ALARM to "闹钟音"
            else -> RingtoneManager.TYPE_RINGTONE to "铃声"
        }
        val uri = withContext(Dispatchers.IO) { publishToMediaStore(file) } ?: return ActionOutcome.failure("无法把音频登记到媒体库")
        RingtoneManager.setActualDefaultRingtoneUri(ctx.context, kind, uri)
        return ActionOutcome(true, "已设置$label：${file.name}")
    }

    /** 系统铃声播放器只能读媒体库里的文件：Android 10+ 走 MediaStore 插入，旧版本直接登记路径。 */
    private fun publishToMediaStore(file: File): Uri? {
        val resolver = ctx.context.contentResolver
        val audio = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        val mime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(file.extension.lowercase()) ?: "audio/mpeg"
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val pending = ContentValues().apply {
                    put(MediaStore.Audio.Media.DISPLAY_NAME, file.name)
                    put(MediaStore.Audio.Media.MIME_TYPE, mime)
                    put(MediaStore.Audio.Media.RELATIVE_PATH, "Music/MacroRestore")
                    put(MediaStore.Audio.Media.IS_PENDING, 1)
                }
                val uri = resolver.insert(audio, pending) ?: return null
                resolver.openOutputStream(uri)?.use { out -> file.inputStream().use { it.copyTo(out) } }
                resolver.update(uri, ContentValues().apply { put(MediaStore.Audio.Media.IS_PENDING, 0) }, null, null)
                uri
            } else {
                resolver.insert(
                    audio,
                    ContentValues().apply {
                        put(MediaStore.Audio.Media.DATA, file.absolutePath)
                        put(MediaStore.Audio.Media.DISPLAY_NAME, file.name)
                        put(MediaStore.Audio.Media.MIME_TYPE, mime)
                    },
                )
            }
        } catch (e: Exception) {
            null
        }
    }

    private suspend fun setWallpaper(action: Action, exec: ExecutionContext): ActionOutcome {
        val manager = WallpaperManager.getInstance(ctx.context)
        return withContext(Dispatchers.IO) {
            try {
                if (action.string("mode", "color") == "file") {
                    val file = FileActions.resolve(ctx, exec.magic(action.string("path"))) ?: return@withContext ActionOutcome.failure("路径不合法")
                    if (!file.isFile) return@withContext ActionOutcome.failure("图片文件不存在：${file.name}")
                    val bitmap = decodeSampled(file, manager.desiredMinimumWidth, manager.desiredMinimumHeight)
                        ?: return@withContext ActionOutcome.failure("不是可解码的图片")
                    manager.setBitmap(bitmap)
                    bitmap.recycle()
                } else {
                    val color = runCatching { Color.parseColor(exec.magic(action.string("color", "#3F51B5")).trim()) }.getOrNull()
                        ?: return@withContext ActionOutcome.failure("颜色格式应为 #RRGGBB")
                    val bitmap = Bitmap.createBitmap(16, 16, Bitmap.Config.ARGB_8888).apply { eraseColor(color) }
                    manager.setBitmap(bitmap)
                    bitmap.recycle()
                }
                ActionOutcome.OK
            } catch (e: Exception) {
                ActionOutcome.failure("设置壁纸失败：${e.message}")
            }
        }
    }

    private fun decodeSampled(file: File, minWidth: Int, minHeight: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        while (bounds.outWidth / (sample * 2) >= minWidth.coerceAtLeast(1) && bounds.outHeight / (sample * 2) >= minHeight.coerceAtLeast(1)) sample *= 2
        return BitmapFactory.decodeFile(file.absolutePath, BitmapFactory.Options().apply { inSampleSize = sample })
    }

    private fun systemSetting(action: Action, exec: ExecutionContext): ActionOutcome {
        val key = exec.magic(action.string("key")).trim()
        val value = exec.magic(action.string("value"))
        if (key.isBlank()) return ActionOutcome.failure("键为空")
        val resolver = ctx.context.contentResolver
        val written = when (action.string("namespace", "system")) {
            "secure" -> Settings.Secure.putString(resolver, key, value)
            "global" -> Settings.Global.putString(resolver, key, value)
            else -> Settings.System.putString(resolver, key, value)
        }
        return if (written) {
            ActionOutcome(true, "已写入 $key = $value")
        } else {
            ActionOutcome.failure("写入失败：System 需要「修改系统设置」，Secure/Global 需要 WRITE_SECURE_SETTINGS（通常要 ADB 授予）")
        }
    }

    private fun syncAccount(action: Action, exec: ExecutionContext): ActionOutcome {
        if (!ctx.has(Manifest.permission.GET_ACCOUNTS)) return ActionOutcome.failure("缺少「访问账户」权限")
        val accountType = exec.magic(action.string("account")).trim()
        val authorityText = exec.magic(action.string("authorities")).trim()
        val authorities = if (authorityText.isBlank()) {
            allSyncAuthorities().toList()
        } else {
            authorityText.split(',').map { it.trim() }.filter { it.isNotEmpty() }
        }
        if (authorities.isEmpty()) return ActionOutcome.failure("请填写授权项（authority），例如 com.android.contacts")
        val accounts = AccountManager.get(ctx.context).accounts.filter { accountType.isEmpty() || it.type == accountType }
        if (accounts.isEmpty()) return ActionOutcome(true, "没有类型为「$accountType」的账户")
        val extras = Bundle().apply { putBoolean(ContentResolver.SYNC_EXTRAS_MANUAL, true) }
        var requested = 0
        for (account in accounts) {
            for (authority in authorities) {
                ContentResolver.requestSync(account, authority, extras)
                requested++
            }
        }
        return ActionOutcome(true, "已请求 $requested 项同步")
    }

    /** SyncAdapterType.getAllAuthorities 是隐藏 API：拿不到就返回空，让用户手填 authority。 */
    private fun allSyncAuthorities(): Array<String> = runCatching {
        Class.forName("android.content.SyncAdapterType").getMethod("getAllAuthorities").invoke(null) as Array<String>
    }.getOrDefault(emptyArray())

    private suspend fun wifiScan(action: Action, exec: ExecutionContext): ActionOutcome {
        if (!ctx.has(Manifest.permission.ACCESS_FINE_LOCATION)) return ActionOutcome.failure("扫描 WiFi 需要「位置」权限")
        val wifi = ctx.context.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
        val results = CompletableDeferred<List<String>>()
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                if (intent.action == WifiManager.SCAN_RESULTS_AVAILABLE_ACTION) results.complete(ssids(wifi))
            }
        }
        ContextCompat.registerReceiver(ctx.context, receiver, IntentFilter(WifiManager.SCAN_RESULTS_AVAILABLE_ACTION), ContextCompat.RECEIVER_EXPORTED)
        val started = wifi.startScan()
        val found = withTimeoutOrNull(10_000) { results.await() }
        runCatching { ctx.context.unregisterReceiver(receiver) }
        val list = found ?: ssids(wifi)
        if (list.isEmpty()) {
            return ActionOutcome.failure(if (!started) "系统拒绝了扫描请求（Android 10+ 限制频繁扫描）" else "没有扫描到结果（位置服务未打开或系统限流）")
        }
        exec.setVariable(action.string("scope", "local"), action.string("variable"), list.joinToString("\n"))
        return ActionOutcome(true, "${list.size} 个 SSID")
    }

    private fun ssids(wifi: WifiManager): List<String> =
        runCatching { wifi.scanResults }.getOrDefault(emptyList())
            .map { it.SSID }
            .filter { it.isNotBlank() && it != "<unknown ssid>" }
            .distinct()

    /** Android 10+ 后台应用不能随意启动界面；有悬浮窗权限或应用自己在前台时才真正放行，否则照常发起并说明。 */
    private fun start(intent: Intent, fallback: String = "已尝试打开；后台打开界面需要授予「显示在其他应用上层」权限"): ActionOutcome {
        // 动作从服务/广播上下文发起，不带 NEW_TASK 一律 AndroidRuntimeException（模拟器逐动作扫测抓到：通话记录、最后一张照片）
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (!ctx.canStartActivityFromBackground()) {
            runCatching { ctx.context.startActivity(intent) }
            return ActionOutcome(true, fallback)
        }
        return try {
            ctx.context.startActivity(intent)
            ActionOutcome.OK
        } catch (e: Exception) {
            ActionOutcome.failure("打开失败：${e.message}")
        }
    }
}
