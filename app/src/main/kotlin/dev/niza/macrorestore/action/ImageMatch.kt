package dev.niza.macrorestore.action

import android.graphics.Bitmap

/** 朴素模板匹配：两边都缩到 ≤240px 宽，滑窗算平均绝对差，小于阈值即命中；返回中心点在原图上的坐标。 */
object ImageMatch {
    fun find(screen: Bitmap, template: Bitmap, threshold: Int): Pair<Int, Int>? {
        val scale = 240.0 / screen.width.coerceAtLeast(1)
        val smallScreen = Bitmap.createScaledBitmap(screen, (screen.width * scale).toInt().coerceAtLeast(1), (screen.height * scale).toInt().coerceAtLeast(1), true)
        val smallTemplate = Bitmap.createScaledBitmap(template, (template.width * scale).toInt().coerceAtLeast(1), (template.height * scale).toInt().coerceAtLeast(1), true)
        val sw = smallScreen.width
        val sh = smallScreen.height
        val tw = smallTemplate.width
        val th = smallTemplate.height
        if (tw > sw || th > sh || tw < 2 || th < 2) return null
        val screenPixels = IntArray(sw * sh).also { smallScreen.getPixels(it, 0, sw, 0, 0, sw, sh) }
        val templatePixels = IntArray(tw * th).also { smallTemplate.getPixels(it, 0, tw, 0, 0, tw, th) }
        var best: Triple<Int, Int, Int>? = null
        val step = 2
        var y = 0
        while (y + th <= sh) {
            var x = 0
            while (x + tw <= sw) {
                var diff = 0L
                var count = 0L
                var ty = 0
                while (ty < th) {
                    var tx = 0
                    while (tx < tw) {
                        val a = screenPixels[(y + ty) * sw + (x + tx)]
                        val b = templatePixels[ty * tw + tx]
                        diff += Math.abs(((a shr 16) and 0xFF) - ((b shr 16) and 0xFF)).toLong() +
                            Math.abs(((a shr 8) and 0xFF) - ((b shr 8) and 0xFF)).toLong() +
                            Math.abs((a and 0xFF) - (b and 0xFF)).toLong()
                        count += 3
                        tx += step
                    }
                    ty += step
                }
                val score = (diff / count.coerceAtLeast(1)).toInt()
                if (score < threshold && (best == null || score < best!!.third)) best = Triple(x, y, score)
                x += step
            }
            y += step
        }
        smallScreen.recycle()
        smallTemplate.recycle()
        val hit = best ?: return null
        val cx = ((hit.first + tw / 2) / scale).toInt()
        val cy = ((hit.second + th / 2) / scale).toInt()
        return cx to cy
    }
}
