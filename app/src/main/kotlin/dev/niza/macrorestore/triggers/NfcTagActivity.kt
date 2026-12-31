package dev.niza.macrorestore.triggers

import android.app.Activity
import android.os.Bundle
import dev.niza.macrorestore.AppGraph

/**
 * NFC 标签被扫描：标签里是一条 URI 记录 `macrorestore://tag/<名字>`，系统按清单里的 NDEF_DISCOVERED 过滤器
 * （scheme=macrorestore, host=tag）拉起本 Activity，派发 nfc_tag(tag_name) 后立刻关闭。
 * 标签由「写入 NFC 标签」动作写入，任意 NDEF 写入工具写同样的 URI 也行（MacroDroid 用的是 macrodroid://tag/，同理）。
 */
class NfcTagActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val uri = intent?.data
        val name = uri?.lastPathSegment.orEmpty()
        if (uri?.host == "tag" && name.isNotEmpty()) {
            AppGraph.graph(this).dispatch(TriggerContextInfo("nfc_tag", variables = mapOf("tag_name" to name, "tag_uri" to uri.toString())))
        }
        finish()
    }
}
