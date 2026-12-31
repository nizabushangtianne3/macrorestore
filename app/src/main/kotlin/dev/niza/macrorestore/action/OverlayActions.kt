package dev.niza.macrorestore.action

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.AnimatedImageDrawable
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import dev.niza.macrorestore.common.ActionOutcome
import dev.niza.macrorestore.macro.ExecutionContext
import dev.niza.macrorestore.overlay.OverlayManager
import dev.niza.macrorestore.overlay.CameraCircleView
import dev.niza.macrorestore.triggers.TriggerContextInfo
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File

/**
 * 悬浮层动作：场景（按钮组）、悬浮文字、气泡、对话框叠层、遮罩、拦截触摸、悬浮按钮、边缘光、动画叠层、捕获下一次点击坐标。
 * 全部需要「显示在其他应用上层」；没有权限时如实报错。
 */
@SuppressLint("ClickableViewAccessibility")
class OverlayActions(private val ctx: ActionContext) : ActionHandler {
    private val mainHandler = Handler(Looper.getMainLooper())
    private val pendingDialogs = HashMap<String, CompletableDeferred<String?>>()

    override suspend fun handle(action: Action, exec: ExecutionContext): ActionOutcome? =
        when (action.typeId) {
            "overlay_scene" -> scene(action, exec)
            "overlay_floating_text" -> floatingText(action, exec)
            "overlay_bubble" -> bubble(action, exec)
            "overlay_dialog" -> dialog(action, exec)
            "overlay_clear_dialog" -> clearDialog()
            "overlay_dim" -> dim(action, exec)
            "overlay_block_touches" -> blockTouches(action)
            "overlay_floating_button" -> floatingButton(action, exec)
            "overlay_edge_lighting" -> edgeLighting(action, exec)
            "camera_circle" -> cameraCircle(action, exec)
            "overlay_animation" -> animation(action, exec)
            "capture_next_click_xy" -> captureClick(action, exec)
            else -> null
        }

    private fun overlayAllowed(): ActionOutcome? =
        if (ctx.canDrawOverlays()) null else ActionOutcome.failure("需要授予「显示在其他应用上层」权限")

    private fun on(action: Action) = action.string("state", "on") != "off"

    private fun gravityOf(position: String): Int =
        when (position) {
            "top" -> Gravity.TOP or Gravity.CENTER_HORIZONTAL
            "bottom" -> Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
            "top_left" -> Gravity.TOP or Gravity.START
            "top_right" -> Gravity.TOP or Gravity.END
            "bottom_left" -> Gravity.BOTTOM or Gravity.START
            "bottom_right" -> Gravity.BOTTOM or Gravity.END
            else -> Gravity.CENTER
        }

    private fun pill(context: Context, text: String, backgroundColor: Int, textColor: Int, sizeSp: Float): TextView =
        TextView(context).apply {
            this.text = text
            textSize = sizeSp
            setTextColor(textColor)
            setPadding(32, 20, 32, 20)
            background = GradientDrawable().apply {
                cornerRadius = 40f
                setColor(backgroundColor)
            }
        }

    private suspend fun scene(action: Action, exec: ExecutionContext): ActionOutcome {
        overlayAllowed()?.let { return it }
        val tag = "scene:${action.string("name", "default")}"
        if (!on(action)) {
            return ActionOutcome(true, if (OverlayManager.dismiss(ctx.context, tag)) "场景已关闭" else "场景本来就没显示")
        }
        val buttons = exec.magic(action.string("buttons")).lines().mapNotNull { line ->
            val separator = line.indexOf('=')
            if (separator <= 0) null else line.substring(0, separator).trim() to line.substring(separator + 1).trim()
        }
        if (buttons.isEmpty()) return ActionOutcome.failure("没有按钮（每行 标签=宏 ID）")
        val layout = LinearLayout(ctx.context).apply {
            orientation = if (action.string("orientation", "vertical") == "horizontal") LinearLayout.HORIZONTAL else LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#E6394AAB"))
            setPadding(24, 24, 24, 24)
        }
        buttons.forEach { (label, macroId) ->
            layout.addView(Button(ctx.context).apply {
                text = label
                textSize = if (action.string("size", "medium") == "large") 20f else 15f
                setOnClickListener { ctx.engine.launchMacro(macroId, "scene") }
            })
        }
        OverlayManager.show(ctx.context, tag, layout, OverlayManager.edge(gravityOf(action.string("position", "bottom_right")), 32, 200))
        ctx.engine.dispatchEvent(TriggerContextInfo("overlay_shown", variables = mapOf("kind" to "scene", "shown" to "true")) )
        return ActionOutcome(true, "场景已显示（${buttons.size} 个按钮）")
    }

    private suspend fun floatingText(action: Action, exec: ExecutionContext): ActionOutcome {
        overlayAllowed()?.let { return it }
        val tag = "text:${action.string("tag", "default")}"
        if (!on(action)) return ActionOutcome(true, if (OverlayManager.dismiss(ctx.context, tag)) "悬浮文字已移除" else "没有该悬浮文字")
        val text = exec.magic(action.string("text"))
        val seconds = action.int("duration", 10).coerceIn(0, 86_400)
        val color = runCatching { Color.parseColor(exec.magic(action.string("color", "#CC222233"))) }.getOrDefault(Color.parseColor("#CC222233"))
        val view = pill(ctx.context, text, color, Color.WHITE, action.string("size", "medium").let { if (it == "large") 20f else if (it == "small") 12f else 15f })
        val macroId = action.string("macro_id").takeIf { it.isNotBlank() }
        view.setOnClickListener { macroId?.let { ctx.engine.launchMacro(it, "floating_text") } }
        view.setOnLongClickListener {
            macroId?.let { ctx.engine.launchMacro(it, "floating_text_long_click") }
            true
        }
        OverlayManager.show(ctx.context, tag, view, OverlayManager.edge(gravityOf(action.string("position", "top")), 0, 120))
        ctx.engine.dispatchEvent(TriggerContextInfo("overlay_shown", variables = mapOf("kind" to "floating_text", "shown" to "true")))
        if (seconds > 0) mainHandler.postDelayed({ OverlayManager.dismiss(ctx.context, tag) }, seconds * 1000L)
        return ActionOutcome(true, if (seconds > 0) "显示 $seconds 秒" else "显示直到被清除")
    }

    private suspend fun bubble(action: Action, exec: ExecutionContext): ActionOutcome {
        overlayAllowed()?.let { return it }
        val tag = "bubble:${action.string("tag", "default")}"
        if (!on(action)) return ActionOutcome(true, if (OverlayManager.dismiss(ctx.context, tag)) "气泡已移除" else "没有该气泡")
        val text = exec.magic(action.string("text"))
        val view = pill(ctx.context, text, Color.parseColor("#E6317AE6"), Color.WHITE, 14f).apply {
            setOnClickListener {
                OverlayManager.dismiss(ctx.context, tag)
                action.string("macro_id").takeIf { it.isNotBlank() }?.let { ctx.engine.launchMacro(it, "bubble") }
            }
        }
        OverlayManager.show(ctx.context, tag, view, OverlayManager.edge(gravityOf(action.string("position", "top_right")), 48, 300))
        val seconds = action.int("duration", 15).coerceIn(0, 86_400)
        if (seconds > 0) mainHandler.postDelayed({ OverlayManager.dismiss(ctx.context, tag) }, seconds * 1000L)
        return ActionOutcome(true, "气泡已显示，点击关闭")
    }

    private suspend fun dialog(action: Action, exec: ExecutionContext): ActionOutcome {
        overlayAllowed()?.let { return it }
        val tag = "dialog:${action.string("tag", "default")}"
        val title = exec.magic(action.string("title", "MacroRestore"))
        val body = exec.magic(action.string("text"))
        val buttons = exec.magic(action.string("buttons")).lines().map { it.trim() }.filter { it.isNotEmpty() }.ifEmpty { listOf("确定=ok") }
        val deferred = CompletableDeferred<String?>()
        val layout = LinearLayout(ctx.context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 40, 48, 32)
            background = GradientDrawable().apply {
                cornerRadius = 28f
                setColor(Color.parseColor("#F5FFFFFF"))
            }
        }
        layout.addView(TextView(ctx.context).apply {
            this.text = title
            textSize = 19f
            setTextColor(Color.BLACK)
        })
        if (body.isNotBlank()) layout.addView(TextView(ctx.context).apply {
            this.text = body
            textSize = 15f
            setTextColor(Color.DKGRAY)
            setPadding(0, 16, 0, 16)
        })
        buttons.forEach { raw ->
            val separator = raw.indexOf('=')
            val label = if (separator > 0) raw.substring(0, separator) else raw
            val value = if (separator > 0) raw.substring(separator + 1) else label
            layout.addView(Button(ctx.context).apply {
                text = label
                setOnClickListener {
                    OverlayManager.dismiss(ctx.context, tag)
                    pendingDialogs.remove(tag)?.complete(value)
                    action.string("macro_id").takeIf { it.isNotBlank() }?.let { ctx.engine.launchMacro(it, "overlay_dialog") }
                }
            })
        }
        pendingDialogs[tag] = deferred
        OverlayManager.show(ctx.context, tag, layout, OverlayManager.card(0.4f))
        val seconds = action.int("timeout", 60).coerceIn(0, 3_600)
        val chosen = if (seconds > 0) withTimeoutOrNull(seconds * 1000L) { deferred.await() } else deferred.await()
        if (chosen == null) OverlayManager.dismiss(ctx.context, tag)
        pendingDialogs.remove(tag)
        exec.setVariable(action.string("scope", "local"), action.string("variable", "dialog_result"), chosen.orEmpty())
        return ActionOutcome(true, if (chosen == null) "叠层对话框超时/被取消" else "选择了「$chosen」")
    }

    private fun clearDialog(): ActionOutcome {
        val count = OverlayManager.dismissByPrefix(ctx.context, "dialog:")
        pendingDialogs.keys.toList().forEach { pendingDialogs.remove(it)?.complete(null) }
        return ActionOutcome(true, "关闭了 $count 个叠层对话框")
    }

    private fun dim(action: Action, exec: ExecutionContext): ActionOutcome {
        overlayAllowed()?.let { return it }
        val tag = "dim"
        if (!on(action)) return ActionOutcome(true, if (OverlayManager.dismiss(ctx.context, tag)) "遮罩已移除" else "没有遮罩")
        val percent = action.int("level", 50).coerceIn(5, 95)
        val view = View(ctx.context).apply { setBackgroundColor(Color.argb(percent * 255 / 100, 0, 0, 0)) }
        OverlayManager.show(ctx.context, tag, view, OverlayManager.fullScreen(touchable = false))
        return ActionOutcome(true, "遮罩 $percent%（触摸穿透）")
    }

    private fun blockTouches(action: Action): ActionOutcome {
        overlayAllowed()?.let { return it }
        val tag = "block"
        if (!on(action)) return ActionOutcome(true, if (OverlayManager.dismiss(ctx.context, tag)) "触摸拦截已解除" else "没有拦截")
        val view = View(ctx.context).apply {
            setBackgroundColor(Color.TRANSPARENT)
            setOnTouchListener { _, _ -> true }
        }
        OverlayManager.show(ctx.context, tag, view, OverlayManager.fullScreen(touchable = true))
        return ActionOutcome(true, "已拦截触摸（用「关闭」解除）")
    }

    private fun floatingButton(action: Action, exec: ExecutionContext): ActionOutcome {
        overlayAllowed()?.let { return it }
        val tag = "fab"
        if (!on(action)) return ActionOutcome(true, if (OverlayManager.dismiss(ctx.context, tag)) "悬浮按钮已移除" else "没有悬浮按钮")
        val macroId = exec.magic(action.string("macro_id")).trim()
        val view = TextView(ctx.context).apply {
            text = action.string("label", "⚡")
            textSize = 28f
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(Color.parseColor("#E63F51B5")) }
            setOnClickListener { if (macroId.isNotEmpty()) ctx.engine.launchMacro(macroId, "floating_button") }
        }
        OverlayManager.show(ctx.context, tag, view, OverlayManager.edge(gravityOf(action.string("position", "bottom_right")), 48, 320).apply { width = 200; height = 200 })
        return ActionOutcome(true, if (macroId.isEmpty()) "悬浮按钮已显示（未绑定宏）" else "悬浮按钮已显示，点击运行宏")
    }

    private fun edgeLighting(action: Action, exec: ExecutionContext): ActionOutcome {
        overlayAllowed()?.let { return it }
        val tag = "edge"
        if (!on(action)) return ActionOutcome(true, if (OverlayManager.dismiss(ctx.context, tag)) "边缘光已关闭" else "没有边缘光")
        val color = runCatching { Color.parseColor(exec.magic(action.string("color", "#3F51B5"))) }.getOrDefault(Color.parseColor("#3F51B5"))
        val width = action.int("width", 12).coerceIn(2, 60)
        val layout = android.widget.FrameLayout(ctx.context).apply { setPadding(width, width, width, width) }
        layout.addView(View(ctx.context).apply { background = GradientDrawable().apply { cornerRadius = 48f; setColor(color) } })
        layout.addView(View(ctx.context).apply {
            background = GradientDrawable().apply { cornerRadius = 40f; setColor(Color.TRANSPARENT) }
        }, android.widget.FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT).apply { setMargins(width * 2, width * 2, width * 2, width * 2) })
        OverlayManager.show(ctx.context, tag, layout, OverlayManager.fullScreen(touchable = false))
        return ActionOutcome(true, "边缘光已显示")
    }

    private val cameraCircleTag = "camera_circle"

    /**
     * 相机圈（MacroDroid 的「相机通知圈」）：围绕挖孔摄像头的一圈环形叠层，可带由全局变量（0–100）驱动的进度弧。
     * 自动模式用 DisplayCutout 定位；位置不在挖孔上的机型用 x/y 偏移。需要「显示在其他应用上层」。
     */
    private fun cameraCircle(action: Action, exec: ExecutionContext): ActionOutcome {
        overlayAllowed()?.let { return it }
        if (action.string("state", "show") == "clear") {
            return ActionOutcome(true, if (OverlayManager.dismiss(ctx.context, cameraCircleTag)) "相机圈已清除" else "没有相机圈")
        }
        val colors = exec.magic(action.string("colors", "#FF3D00,#FFD600")).split(',').mapNotNull { runCatching { Color.parseColor(it.trim()) }.getOrNull() }.toIntArray()
        if (colors.isEmpty()) return ActionOutcome.failure("颜色格式不对（如 #FF0000,#00FFFF）")
        val density = ctx.context.resources.displayMetrics.density
        fun dp(key: String, default: Int) = (action.int(key, default).coerceIn(0, 2_000) * density).toInt()
        val spec = CameraCircleView.Spec(
            colors = colors,
            alpha = action.int("alpha", 90).coerceIn(0, 100) * 255 / 100,
            thicknessPx = dp("thickness", 6).toFloat(),
            featherPx = dp("feather", 0).toFloat(),
            outline = action.string("outline", "false") == "true",
            widthPx = dp("width", 120),
            heightPx = dp("height", 120),
            offsetX = (action.int("x", 0).coerceIn(-2_000, 2_000) * density).toInt(),
            offsetY = (action.int("y", 0).coerceIn(-2_000, 2_000) * density).toInt(),
            autoCutout = action.string("position", "auto") == "auto",
        )
        val variable = action.string("progress_variable").trim()
        val progress = variable.takeIf { it.isNotEmpty() }?.let { name -> { exec.global.get(name)?.toDoubleOrNull()?.div(100.0) } }
        OverlayManager.show(ctx.context, cameraCircleTag, CameraCircleView(ctx.context, spec, progress), OverlayManager.fullScreen(touchable = false))
        val seconds = action.int("timeout", 0).coerceIn(0, 86_400)
        if (seconds > 0) mainHandler.postDelayed({ OverlayManager.dismiss(ctx.context, cameraCircleTag) }, seconds * 1000L)
        return ActionOutcome(true, "相机圈已显示" + if (seconds > 0) "，$seconds 秒后自动清除" else "")
    }

    private suspend fun animation(action: Action, exec: ExecutionContext): ActionOutcome {
        overlayAllowed()?.let { return it }
        val tag = "animation"
        if (!on(action)) return ActionOutcome(true, if (OverlayManager.dismiss(ctx.context, tag)) "动画叠层已移除" else "没有动画叠层")
        val file = FileActions.resolve(ctx, exec.magic(action.string("path"))) ?: return ActionOutcome.failure("路径不合法")
        if (!file.isFile) return ActionOutcome.failure("文件不存在：${file.name}")
        val drawable = try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                ImageDecoder.decodeDrawable(ImageDecoder.createSource(ctx.context.contentResolver, Uri.fromFile(file))).also { (it as? AnimatedImageDrawable)?.start() }
            } else {
                android.graphics.drawable.BitmapDrawable(ctx.context.resources, android.graphics.BitmapFactory.decodeFile(file.absolutePath))
            }
        } catch (e: Exception) {
            return ActionOutcome.failure("不是可解码的图片/GIF：${e.message}")
        }
        val view = ImageView(ctx.context).apply { setImageDrawable(drawable) }
        val animationMacro = action.string("macro_id").takeIf { it.isNotBlank() }
        view.setOnClickListener { animationMacro?.let { ctx.engine.launchMacro(it, "animation_overlay") } }
        OverlayManager.show(ctx.context, tag, view, OverlayManager.card(0f).apply { width = ViewGroup.LayoutParams.WRAP_CONTENT; height = ViewGroup.LayoutParams.WRAP_CONTENT })
        val seconds = action.int("duration", 5).coerceIn(1, 3_600)
        mainHandler.postDelayed({ OverlayManager.dismiss(ctx.context, tag) }, seconds * 1000L)
        return ActionOutcome(true, "显示 $seconds 秒")
    }

    private suspend fun captureClick(action: Action, exec: ExecutionContext): ActionOutcome {
        overlayAllowed()?.let { return it }
        val deferred = ComplepletablePair()
        val view = View(ctx.context).apply {
            setBackgroundColor(Color.argb(40, 0, 0, 0))
            setOnTouchListener { v, event ->
                if (event.actionMasked == MotionEvent.ACTION_DOWN) {
                    deferred.first.complete(event.x.toInt()); deferred.second.complete(event.y.toInt())
                    v.performClick()
                }
                true
            }
        }
        OverlayManager.show(ctx.context, "capture", view, OverlayManager.fullScreen(touchable = true))
        val seconds = action.int("timeout", 60).coerceIn(1, 600)
        val x = withTimeoutOrNull(seconds * 1000L) { deferred.first.await() }
        OverlayManager.dismiss(ctx.context, "capture")
        if (x == null) return ActionOutcome.failure("等待点击超时")
        val y = deferred.second.await()
        exec.setVariable(action.string("scope", "local"), action.string("x_variable", "click_x"), x.toString())
        exec.setVariable(action.string("scope", "local"), action.string("y_variable", "click_y"), y.toString())
        return ActionOutcome(true, "点击坐标 ($x, $y)")
    }

    private class ComplepletablePair {
        val first = CompletableDeferred<Int>()
        val second = CompletableDeferred<Int>()
    }
}
