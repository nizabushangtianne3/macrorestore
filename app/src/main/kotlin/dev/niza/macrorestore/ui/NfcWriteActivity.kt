package dev.niza.macrorestore.ui

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.nfc.NdefMessage
import android.nfc.NdefRecord
import android.nfc.NfcAdapter
import android.nfc.Tag
import android.nfc.tech.Ndef
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.widget.TextView
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.atomic.AtomicReference

/** 「写入 NFC 标签」动作与宿主 Activity 之间的总线：30 秒内等用户把标签贴到手机背面。 */
object NfcWriteBus {
    private val pending = AtomicReference<CompletableDeferred<String?>?>(null)

    /** 返回写进去的 URI；null 表示超时、取消或写入失败。 */
    suspend fun write(context: Context, uri: String, timeoutMs: Long = 30_000): String? = withContext(Dispatchers.Main) {
        pending.getAndSet(null)?.complete(null)
        val mine = CompletableDeferred<String?>()
        pending.set(mine)
        val intent = Intent(context, NfcWriteActivity::class.java)
            .putExtra(NfcWriteActivity.EXTRA_URI, uri)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION)
        try {
            context.startActivity(intent)
        } catch (e: Exception) {
            pending.set(null)
            return@withContext null
        }
        val result = withTimeoutOrNull(timeoutMs) { mine.await() }
        if (result == null && !mine.isCompleted) {
            pending.set(null)
            NfcWriteActivity.instance?.finish()
        }
        result
    }

    fun complete(result: String?) {
        pending.getAndSet(null)?.complete(result)
    }
}

/**
 * 透明宿主：打开 NFC 读卡模式等标签出现，把一条 URI 记录 `macrorestore://tag/<名字>` 写进去就关。
 * 扫描这条标签时系统会按清单过滤器拉起 NfcTagActivity，触发「NFC 标签」触发器。
 */
class NfcWriteActivity : Activity() {
    private val handler = Handler(Looper.getMainLooper())
    private var done = false
    private val timeout = Runnable { finish() }
    private val callback = NfcAdapter.ReaderCallback { tag -> onTag(tag) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        instance = this
        setContentView(TextView(this).apply {
            text = "请把 NFC 标签贴到手机背面…"
            textSize = 18f
            setPadding(48, 96, 48, 96)
        })
        val adapter = NfcAdapter.getDefaultAdapter(this)
        if (adapter == null || intent.getStringExtra(EXTRA_URI) == null) {
            finish()
            return
        }
        runCatching {
            adapter.enableReaderMode(this, callback, NfcAdapter.FLAG_READER_NFC_A or NfcAdapter.FLAG_READER_NFC_B or NfcAdapter.FLAG_READER_NFC_F or NfcAdapter.FLAG_READER_NFC_V, null)
        }.onFailure { finish() }
        handler.postDelayed(timeout, 30_000)
    }

    private fun onTag(tag: Tag) {
        if (done) return
        done = true
        val uri = intent.getStringExtra(EXTRA_URI).orEmpty()
        val written = runCatching {
            val ndef = Ndef.get(tag) ?: error("标签不支持 NDEF")
            ndef.connect()
            try {
                val message = NdefMessage(arrayOf(NdefRecord.createUri(uri)))
                if (ndef.maxSize < message.toByteArray().size) error("标签容量不够")
                ndef.writeNdefMessage(message)
            } finally {
                ndef.close()
            }
            uri
        }
        NfcWriteBus.complete(written.getOrNull())
        runOnUiThread { finish() }
    }

    override fun onDestroy() {
        handler.removeCallbacks(timeout)
        runCatching { NfcAdapter.getDefaultAdapter(this)?.disableReaderMode(this) }
        if (!done) NfcWriteBus.complete(null)
        if (instance === this) instance = null
        super.onDestroy()
    }

    companion object {
        const val EXTRA_URI = "nfc_uri"

        @Volatile
        var instance: NfcWriteActivity? = null
            private set
    }
}
