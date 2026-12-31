package dev.niza.macrorestore.action

import android.content.Intent
import android.webkit.MimeTypeMap
import androidx.core.content.FileProvider
import dev.niza.macrorestore.common.ActionOutcome
import dev.niza.macrorestore.macro.ExecutionContext
import java.io.File

/**
 * 文件类动作。相对路径落在应用外部文件目录（没有则内部 files）且不许越出；绝对路径照用，能否读写由系统权限决定。
 * 对外分享/打开一律走 FileProvider 的 content:// URI。
 */
class FileActions(private val ctx: ActionContext) : ActionHandler {
    override suspend fun handle(action: Action, exec: ExecutionContext): ActionOutcome? =
        when (action.typeId) {
            "read_file" -> readFile(action, exec)
            "write_file" -> writeFile(action, exec)
            "file_operation" -> fileOperation(action, exec)
            "open_file" -> openFile(action, exec)
            "share_text" -> shareText(action, exec)
            else -> null
        }

    private fun readFile(action: Action, exec: ExecutionContext): ActionOutcome {
        val file = resolve(ctx, exec.magic(action.string("path"))) ?: return ActionOutcome.failure("路径不合法")
        if (!file.isFile) return ActionOutcome.failure("文件不存在：${file.name}")
        if (file.length() > MAX_READ_BYTES) return ActionOutcome.failure("文件过大（超过 10 MB）")
        return try {
            val text = file.readText()
            exec.setVariable(action.string("scope", "local"), action.string("variable"), text)
            ActionOutcome(true, "读取了 ${file.length()} 字节")
        } catch (e: Exception) {
            ActionOutcome.failure("读取失败：${e.message}")
        }
    }

    private fun writeFile(action: Action, exec: ExecutionContext): ActionOutcome {
        val file = resolve(ctx, exec.magic(action.string("path"))) ?: return ActionOutcome.failure("路径不合法")
        val text = exec.magic(action.string("text"))
        return try {
            file.parentFile?.mkdirs()
            if (action.string("mode", "overwrite") == "append") file.appendText(text) else file.writeText(text)
            ActionOutcome(true, file.absolutePath)
        } catch (e: Exception) {
            ActionOutcome.failure("写入失败：${e.message}")
        }
    }

    private fun fileOperation(action: Action, exec: ExecutionContext): ActionOutcome {
        val source = resolve(ctx, exec.magic(action.string("source"))) ?: return ActionOutcome.failure("源路径不合法")
        if (!source.exists()) return ActionOutcome.failure("源不存在：${source.name}")
        val target = action.string("target").trim().takeIf { it.isNotEmpty() }?.let { resolve(ctx, exec.magic(it)) }
        return try {
            when (action.string("operation", "copy")) {
                "delete" -> if (source.deleteRecursively()) ActionOutcome(true, "已删除 ${source.name}") else ActionOutcome.failure("删除失败（可能被占用）")
                "move" -> {
                    val destination = destinationFor(source, target) ?: return ActionOutcome.failure("目标路径不合法")
                    destination.parentFile?.mkdirs()
                    val moved = source.renameTo(destination) ||
                        (source.copyRecursively(destination, overwrite = true) && source.deleteRecursively())
                    if (moved) ActionOutcome(true, destination.absolutePath) else ActionOutcome.failure("移动失败（跨存储或被占用）")
                }
                else -> {
                    val destination = destinationFor(source, target) ?: return ActionOutcome.failure("目标路径不合法")
                    destination.parentFile?.mkdirs()
                    if (source.isDirectory) source.copyRecursively(destination, overwrite = true) else source.copyTo(destination, overwrite = true)
                    ActionOutcome(true, destination.absolutePath)
                }
            }
        } catch (e: Exception) {
            ActionOutcome.failure("文件操作失败：${e.message}")
        }
    }

    /** 目标是已存在的目录时，放进该目录并保留源文件名。 */
    private fun destinationFor(source: File, target: File?): File? {
        val destination = target ?: return null
        return if (destination.isDirectory) File(destination, source.name) else destination
    }

    private fun openFile(action: Action, exec: ExecutionContext): ActionOutcome {
        val file = resolve(ctx, exec.magic(action.string("path"))) ?: return ActionOutcome.failure("路径不合法")
        if (!file.exists()) return ActionOutcome.failure("文件不存在：${file.name}")
        val mime = action.string("mime").trim().ifBlank { mimeOf(file) }
        val intent = Intent(Intent.ACTION_VIEW)
            .setDataAndType(shareUri(file), mime)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        if (intent.resolveActivity(ctx.context.packageManager) == null) return ActionOutcome.failure("没有应用能打开 ${file.name}（$mime）")
        return start(intent)
    }

    private fun shareText(action: Action, exec: ExecutionContext): ActionOutcome {
        val text = exec.magic(action.string("text"))
        val send = Intent(Intent.ACTION_SEND)
            .setType("text/plain")
            .putExtra(Intent.EXTRA_TEXT, text)
        action.string("subject").takeIf { it.isNotBlank() }?.let { send.putExtra(Intent.EXTRA_SUBJECT, exec.magic(it)) }
        val chooser = Intent.createChooser(send, exec.magic(action.string("title", "分享"))).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return start(chooser)
    }

    private fun start(intent: Intent): ActionOutcome {
        if (!ctx.canStartActivityFromBackground()) {
            runCatching { ctx.context.startActivity(intent) }
            return ActionOutcome(true, "已尝试打开；后台打开界面需要授予「显示在其他应用上层」权限")
        }
        return try {
            ctx.context.startActivity(intent)
            ActionOutcome.OK
        } catch (e: Exception) {
            ActionOutcome.failure("打开失败：${e.message}")
        }
    }

    private fun shareUri(file: File): android.net.Uri =
        FileProvider.getUriForFile(ctx.context, "${ctx.context.packageName}.fileprovider", file)

    companion object {
        private const val MAX_READ_BYTES = 10L * 1024 * 1024

        /** 相对路径落在应用外部文件目录（没有则内部 files）并规范化；越出目录或无法解析返回 null。绝对路径原样规范化。 */
        fun resolve(ctx: ActionContext, raw: String): File? {
            val text = raw.trim()
            if (text.isEmpty()) return null
            if (File(text).isAbsolute) return runCatching { File(text).canonicalFile }.getOrNull()
            val base = (ctx.context.getExternalFilesDir(null) ?: ctx.context.filesDir).canonicalFile
            val candidate = runCatching { File(base, text).canonicalFile }.getOrNull() ?: return null
            val inside = candidate.path == base.path || candidate.path.startsWith(base.path + File.separator)
            return if (inside) candidate else null
        }

        fun mimeOf(file: File): String {
            val extension = file.extension.lowercase()
            if (extension.isEmpty()) return "*/*"
            return MimeTypeMap.getSingleton().getMimeTypeFromExtension(extension) ?: "*/*"
        }
    }
}
