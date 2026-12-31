package dev.niza.macrorestore.action

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.core.content.FileProvider
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.chinese.ChineseTextRecognizerOptions
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.MultiFormatReader
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeWriter
import dev.niza.macrorestore.common.ActionOutcome
import dev.niza.macrorestore.macro.ExecutionContext
import dev.niza.macrorestore.triggers.AccessibilityMonitor
import dev.niza.macrorestore.ui.MediatorBus
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** 视觉类动作：截图（无障碍 takeScreenshot）、录像（系统相机）、像素颜色、二维码识别/生成（ZXing）、OCR（ML Kit 中英文）。 */
class VisionActions(private val ctx: ActionContext) : ActionHandler {
    override suspend fun handle(action: Action, exec: ExecutionContext): ActionOutcome? =
        when (action.typeId) {
            "take_screenshot" -> screenshot(action, exec)
            "record_video" -> recordVideo(action, exec)
            "check_pixel_color" -> checkPixel(action, exec)
            "read_qr_code" -> readQr(action, exec)
            "generate_qr_code" -> generateQr(action, exec)
            "ocr" -> ocr(action, exec)
            else -> null
        }

    private suspend fun screenshot(action: Action, exec: ExecutionContext): ActionOutcome {
        val bitmap = capture() ?: return ActionOutcome.failure("截图失败：需要启用无障碍服务且 Android 11+（Android 11 以下普通应用不能后台截图）")
        val file = newImageFile("screenshot", "png")
        return try {
            file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
            bitmap.recycle()
            exec.setVariable(action.string("scope", "local"), action.string("variable", "screenshot_path"), file.absolutePath)
            ActionOutcome(true, file.absolutePath)
        } catch (e: Exception) {
            ActionOutcome.failure("保存截图失败：${e.message}")
        }
    }

    private suspend fun capture(): Bitmap? = AccessibilityMonitor.instance?.captureScreen()

    private fun newImageFile(prefix: String, extension: String): File {
        val directory = File(ctx.context.getExternalFilesDir(null) ?: ctx.context.filesDir, "Pictures").apply { mkdirs() }
        return File(directory, "${prefix}_${SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())}.$extension")
    }

    private suspend fun recordVideo(action: Action, exec: ExecutionContext): ActionOutcome {
        if (!ctx.has(Manifest.permission.CAMERA)) return ActionOutcome.failure("缺少相机权限")
        val file = newImageFile("video", "mp4")
        val uri = FileProvider.getUriForFile(ctx.context, "${ctx.context.packageName}.fileprovider", file)
        val intent = Intent(MediaStore.ACTION_VIDEO_CAPTURE)
            .putExtra(MediaStore.EXTRA_OUTPUT, uri)
            .putExtra(MediaStore.EXTRA_VIDEO_QUALITY, 1)
            .putExtra(MediaStore.EXTRA_DURATION_LIMIT, action.int("max_seconds", 60).coerceIn(1, 3600))
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
        if (intent.resolveActivity(ctx.context.packageManager) == null) return ActionOutcome.failure("没有相机应用")
        val code = MediatorBus.launch(ctx.context, intent)?.code ?: return ActionOutcome.failure("无法启动相机：后台启动界面需要「显示在其他应用上层」权限")
        if (code != Activity.RESULT_OK || !file.isFile || file.length() == 0L) {
            file.delete()
            return ActionOutcome.failure("录像被取消")
        }
        exec.setVariable(action.string("scope", "local"), action.string("variable", "video_path"), file.absolutePath)
        return ActionOutcome(true, file.absolutePath)
    }

    private suspend fun checkPixel(action: Action, exec: ExecutionContext): ActionOutcome {
        val bitmap = capture() ?: return ActionOutcome.failure("截图失败：需要启用无障碍服务且 Android 11+")
        val x = action.int("x", 0).coerceIn(0, bitmap.width - 1)
        val y = action.int("y", 0).coerceIn(0, bitmap.height - 1)
        val target = runCatching { Color.parseColor(exec.magic(action.string("color"))) }.getOrNull() ?: return ActionOutcome.failure("颜色格式应为 #RRGGBB")
        val tolerance = action.int("tolerance", 20).coerceIn(0, 255)
        val pixel = bitmap.getPixel(x, y)
        bitmap.recycle()
        val matches = Math.abs(Color.red(pixel) - Color.red(target)) <= tolerance &&
            Math.abs(Color.green(pixel) - Color.green(target)) <= tolerance &&
            Math.abs(Color.blue(pixel) - Color.blue(target)) <= tolerance
        exec.setVariable(action.string("scope", "local"), action.string("variable"), matches.toString())
        return ActionOutcome(true, "($x,$y) 是 #${String.format("%06X", 0xFFFFFF and pixel)}，${if (matches) "匹配" else "不匹配"}")
    }

    private suspend fun loadBitmap(action: Action, exec: ExecutionContext): Pair<Bitmap?, ActionOutcome?> {
        if (action.string("source", "screen") == "file") {
            val file = FileActions.resolve(ctx, exec.magic(action.string("path"))) ?: return null to ActionOutcome.failure("路径不合法")
            if (!file.isFile) return null to ActionOutcome.failure("图片文件不存在：${file.name}")
            val bitmap = try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    ImageDecoder.decodeBitmap(ImageDecoder.createSource(ctx.context.contentResolver, Uri.fromFile(file))) { decoder, _, _ -> decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE }
                } else {
                    BitmapFactory.decodeFile(file.absolutePath)
                }
            } catch (e: Exception) {
                null
            }
            return bitmap to if (bitmap == null) ActionOutcome.failure("不是可解码的图片") else null
        }
        val screen = capture() ?: return null to ActionOutcome.failure("截图失败：需要启用无障碍服务且 Android 11+")
        return screen to null
    }

    private suspend fun readQr(action: Action, exec: ExecutionContext): ActionOutcome {
        val (bitmap, error) = loadBitmap(action, exec)
        if (bitmap == null) return error ?: ActionOutcome.failure("没有图片")
        val text = withContext(Dispatchers.Default) {
            val pixels = IntArray(bitmap.width * bitmap.height)
            bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
            val source = RGBLuminanceSource(bitmap.width, bitmap.height, pixels)
            val reader = MultiFormatReader().apply {
                setHints(mapOf(DecodeHintType.POSSIBLE_FORMATS to listOf(BarcodeFormat.QR_CODE, BarcodeFormat.CODE_128, BarcodeFormat.EAN_13, BarcodeFormat.EAN_8, BarcodeFormat.DATA_MATRIX)))
            }
            try {
                reader.decode(BinaryBitmap(HybridBinarizer(source))).text
            } catch (e: Exception) {
                null
            } finally {
                bitmap.recycle()
            }
        }
        if (text == null) return ActionOutcome.failure("没有识别到二维码/条形码")
        exec.setVariable(action.string("scope", "local"), action.string("variable"), text)
        return ActionOutcome(true, text.take(80))
    }

    private suspend fun generateQr(action: Action, exec: ExecutionContext): ActionOutcome {
        val content = exec.magic(action.string("text"))
        val size = action.int("size", 512).coerceIn(64, 4096)
        val file = newImageFile("qr", "png")
        return try {
            val matrix = QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, size, size)
            val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.RGB_565)
            for (x in 0 until size) for (y in 0 until size) bitmap.setPixel(x, y, if (matrix.get(x, y)) Color.BLACK else Color.WHITE)
            file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
            bitmap.recycle()
            exec.setVariable(action.string("scope", "local"), action.string("variable", "qr_path"), file.absolutePath)
            ActionOutcome(true, file.absolutePath)
        } catch (e: Exception) {
            ActionOutcome.failure("生成失败：${e.message}")
        }
    }

    /** ML Kit 中文（含拉丁）文字识别：结果按块换行。 */
    private suspend fun ocr(action: Action, exec: ExecutionContext): ActionOutcome {
        val (bitmap, error) = loadBitmap(action, exec)
        if (bitmap == null) return error ?: ActionOutcome.failure("没有图片")
        val text = Ocr.extract(bitmap) ?: run { bitmap.recycle(); return ActionOutcome.failure("识别超时") }
        bitmap.recycle()
        val needle = exec.magic(action.string("contains")).trim()
        if (needle.isNotEmpty()) {
            val found = text.contains(needle, ignoreCase = true)
            exec.setVariable(action.string("scope", "local"), action.string("variable"), found.toString())
            return ActionOutcome(true, if (found) "图上有「$needle」" else "图上没有「$needle」")
        }
        if (text.isBlank()) return ActionOutcome(true, "图上没有识别到文字")
        exec.setVariable(action.string("scope", "local"), action.string("variable"), text)
        return ActionOutcome(true, "识别到 ${text.length} 个字符")
    }
}

/** ML Kit 中文（含拉丁）识别：成功返回按块换行的文字，超时/失败返回 null；调用方负责回收位图。 */
object Ocr {
    suspend fun extract(bitmap: Bitmap): String? {
        val deferred = CompletableDeferred<String>()
        val recognizer = TextRecognition.getClient(ChineseTextRecognizerOptions.Builder().build())
        recognizer.process(InputImage.fromBitmap(bitmap, 0))
            .addOnSuccessListener { result -> deferred.complete(result.textBlocks.joinToString("\n") { block -> block.text }) }
            .addOnFailureListener { deferred.completeExceptionally(it) }
        return try {
            withTimeoutOrNull(30_000) { deferred.await() }
        } catch (e: Exception) {
            null
        } finally {
            recognizer.close()
        }
    }
}
