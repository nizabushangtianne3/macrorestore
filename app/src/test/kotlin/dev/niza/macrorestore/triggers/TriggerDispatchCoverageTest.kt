package dev.niza.macrorestore.triggers

import dev.niza.macrorestore.common.Catalogs
import java.io.File
import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * 「悬空触发器」审计：目录里每个触发器声明的 eventType，主代码里必须有人派发（`TriggerContextInfo("<eventType>", …)`）。
 * 没有派发点的触发器在界面上能选、在设备上永远不会响——账本和 matcher 测试都发现不了。
 * 动态派发（第一参数是变量，如 `TriggerContextInfo(trigger.typeId, …)`）按「该文件里出现过这个字符串字面量」算覆盖。
 */
class TriggerDispatchCoverageTest {
    private val mainDir: File = generateSequence(File(System.getProperty("user.dir"))) { it.parentFile }
        .first { File(it, "build.gradle.kts").isFile }.resolve("src/main/kotlin")
    private val call = Regex("""TriggerContextInfo\(\s*(?:"([a-z_0-9]+)"|([A-Za-z_][A-Za-z0-9_.]*))""")

    @Test
    fun everyCatalogEventTypeHasADispatchSite() {
        assertTrue(mainDir.isDirectory, "找不到主源码目录 ${mainDir.absolutePath}")
        val literalTypes = HashSet<String>()
        val dynamicFiles = ArrayList<String>()
        mainDir.walkTopDown().filter { it.isFile && it.name.endsWith(".kt") }
            .filterNot { it.name.endsWith("Catalog.kt") || it.name == "TriggerContextInfo.kt" }
            .forEach { file ->
                val text = file.readText()
                var dynamic = false
                call.findAll(text).forEach { match ->
                    match.groups[1]?.value?.let { literalTypes += it } ?: run { dynamic = true }
                }
                if (dynamic) dynamicFiles += text
            }
        val uncovered = Catalogs.triggers.flatMap { info -> info.eventTypes.map { eventType -> info.typeId to eventType } }
            .filter { (typeId, eventType) -> eventType !in literalTypes && dynamicFiles.none { "\"$eventType\"" in it } }
            .map { (typeId, eventType) -> "$typeId → $eventType" }
        assertTrue(uncovered.isEmpty(), "这些触发器的 eventType 在主代码里没有任何派发点：\n${uncovered.joinToString("\n")}")
    }
}
