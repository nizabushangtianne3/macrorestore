package dev.niza.macrorestore

import dev.niza.macrorestore.common.Catalogs
import java.io.File
import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * 覆盖矩阵（docs/coverage.json）是「全部还原」进度的唯一账本：
 * 每个标了 done 的 MacroDroid 类，它映射到的 typeId 必须真的在目录里——不许账面虚报。
 */
class CoverageMatrixTest {
    @Test
    fun everyDoneEntryMapsToRealCatalogItems() {
        val file = File("docs/coverage.json").takeIf { it.exists() } ?: File("../docs/coverage.json")
        assertTrue(file.exists(), "找不到 docs/coverage.json（工作目录 ${File(".").absolutePath}）")
        val root = kotlinx.serialization.json.Json.parseToJsonElement(file.readText()).let { it as kotlinx.serialization.json.JsonObject }
        val entries = root["entries"]!!.let { it as kotlinx.serialization.json.JsonArray }
        var done = 0
        entries.forEach { element ->
            val entry = element as kotlinx.serialization.json.JsonObject
            if (entry["status"]!!.let { (it as kotlinx.serialization.json.JsonPrimitive).content } != "done") return@forEach
            done++
            val kind = entry["kind"]!!.let { (it as kotlinx.serialization.json.JsonPrimitive).content }
            val typeIds = entry["typeId"]!!.let { (it as kotlinx.serialization.json.JsonPrimitive).content }.split('|')
            typeIds.forEach { typeId ->
                val exists = when (kind) {
                    "trigger" -> Catalogs.trigger(typeId) != null
                    "action" -> Catalogs.action(typeId) != null
                    else -> Catalogs.constraint(typeId) != null
                }
                assertTrue(exists, "矩阵把 ${entry["class"]} 标为已还原，但目录里没有 $kind「$typeId」")
            }
        }
        assertTrue(done > 0, "矩阵里没有任何已还原条目")
    }
}
