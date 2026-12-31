package dev.niza.macrorestore.triggers

/** 内容观察者的判定（纯函数，便于测试）：新照片、新发出的短信。 */
object ChangeDetectors {
    /**
     * 媒体库图片表变化后，最新一条算不算「刚拍的新照片」：id 要比基线大，而且 date_added 距现在不超过 [freshWindowMillis]
     * （媒体库扫描到一张旧图时 date_added 也会是扫描时刻，但基线已经推进，不会重复触发）。
     */
    fun freshImage(baselineId: Long, newestId: Long, dateAddedSeconds: Long, nowMillis: Long, freshWindowMillis: Long = 120_000): Boolean =
        newestId > baselineId && baselineId >= 0 && Math.abs(nowMillis - dateAddedSeconds * 1000) <= freshWindowMillis

    /** 短信表变化后，最新一条算不算「刚发出的短信」：type=2 是已发送（1 收件箱、3 草稿、4 待发送、5 失败），且 id 比基线大。 */
    fun newSentSms(baselineId: Long, newestId: Long, type: String?): Boolean = type == "2" && newestId > baselineId && baselineId >= 0
}
