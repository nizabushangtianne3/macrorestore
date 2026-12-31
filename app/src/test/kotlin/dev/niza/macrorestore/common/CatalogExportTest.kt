package dev.niza.macrorestore.common

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.io.File
import kotlin.test.Test

/**
 * 把三张目录导出成 `app/build/catalog/catalog.json`：typeId、名称、分类、字段（含默认值/选项）。
 * 用途是设备侧扫测（`tools/device-sweep.ps1 -Phase3` 按默认配置把目录里每个动作在模拟器上跑一遍），
 * 以及任何需要「目录全集」的外部脚本——不用再从源码里正则抓 typeId。
 */
class CatalogExportTest {
    private fun fields(fields: List<FieldSpec>): JsonArray = JsonArray(fields.map { field ->
        buildJsonObject {
            put("key", field.key)
            put("label", field.label)
            put("type", when (val type = field.type) {
                is FieldType.Choice -> "choice"
                FieldType.Text -> "text"
                FieldType.Number -> "number"
                FieldType.Toggle -> "toggle"
                FieldType.App -> "app"
                FieldType.Macro -> "macro"
                FieldType.Time -> "time"
                FieldType.DaysOfWeek -> "days_of_week"
            })
            put("default", field.default)
            put("required", field.required)
            (field.type as? FieldType.Choice)?.let { choice ->
                put("options", JsonArray(choice.options.map { option -> JsonArray(listOf(JsonPrimitive(option.id), JsonPrimitive(option.label))) }))
            }
        }
    })

    @Test
    fun exportCatalogJson() {
        val moduleDir = generateSequence(File(System.getProperty("user.dir"))) { it.parentFile }
            .firstOrNull { File(it, "build.gradle.kts").isFile } ?: File("app")
        val out = File(moduleDir, "build/catalog/catalog.json")
        out.parentFile.mkdirs()
        val root = buildJsonObject {
            put("actions", JsonArray(Catalogs.actions.map { info ->
                buildJsonObject {
                    put("typeId", info.typeId)
                    put("name", info.name)
                    put("category", info.category)
                    put("controlFlow", info.controlFlow.name)
                    put("fields", fields(info.fields))
                }
            }))
            put("triggers", JsonArray(Catalogs.triggers.map { info ->
                buildJsonObject {
                    put("typeId", info.typeId)
                    put("name", info.name)
                    put("category", info.category)
                    put("eventTypes", JsonArray(info.eventTypes.map { JsonPrimitive(it) }))
                    put("fields", fields(info.fields))
                }
            }))
            put("constraints", JsonArray(Catalogs.constraints.map { info ->
                buildJsonObject {
                    put("typeId", info.typeId)
                    put("name", info.name)
                    put("category", info.category)
                    put("fields", fields(info.fields))
                }
            }))
        }
        val text = JsonObject(root).toString()
        out.writeText(text)
        println("catalog exported: ${out.absolutePath} actions=${Catalogs.actions.size} triggers=${Catalogs.triggers.size} constraints=${Catalogs.constraints.size}")
    }
}
