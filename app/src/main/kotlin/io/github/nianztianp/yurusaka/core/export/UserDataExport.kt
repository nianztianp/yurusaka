package io.github.nianztianp.yurusaka.core.export

import io.github.nianztianp.yurusaka.core.sync.SyncRow
import io.github.nianztianp.yurusaka.core.sync.SyncTables
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

class ImportException(message: String, cause: Throwable? = null) : Exception(message, cause)

/**
 * The one-file JSON export / import of all user data (design §7.8). The file holds the same row shape as the
 * local tables, grouped by table, so import is just a last-write-wins merge:
 *
 * ```
 * { "app": "yurusaka", "version": 1, "exportedAt": 1760000000000,
 *   "tables": { "labeled_places": [ {…row…} ], "favorites": [ … ], … } }
 * ```
 */
object UserDataExport {
    const val APP = "yurusaka"
    const val VERSION = 1

    private val json = Json { prettyPrint = true; ignoreUnknownKeys = true }

    /** Tombstones are left out unless [includeDeleted]: an old backup can't resurrect a newer delete anyway. */
    fun encode(tables: Map<String, List<SyncRow>>, exportedAtMs: Long, includeDeleted: Boolean = false): String {
        val doc = buildJsonObject {
            put("app", APP)
            put("version", VERSION)
            put("exportedAt", exportedAtMs)
            put(
                "tables",
                buildJsonObject {
                    for (table in SyncTables.ALL) {
                        val rows = tables[table].orEmpty().filter { includeDeleted || !it.deleted }
                        put(table, JsonArray(rows.map { it.data }))
                    }
                },
            )
        }
        return json.encodeToString(JsonObject.serializer(), doc)
    }

    /** Parses an export file; throws [ImportException] with a reason for anything that isn't one. */
    fun decode(text: String): Map<String, List<SyncRow>> {
        val root = try {
            json.parseToJsonElement(text) as? JsonObject
        } catch (e: Exception) {
            throw ImportException("JSON として読み込めません", e)
        } ?: throw ImportException("JSON のオブジェクトではありません")

        if ((root["app"] as? JsonPrimitive)?.content != APP) throw ImportException("このアプリのバックアップではありません")
        val version = root["version"]?.jsonPrimitive?.intOrNull ?: throw ImportException("バージョンがありません")
        if (version > VERSION) throw ImportException("新しい形式のバックアップです (version $version)")
        val tables = root["tables"] as? JsonObject ?: throw ImportException("tables がありません")

        return SyncTables.ALL.associateWith { table ->
            val array = tables[table] as? JsonArray ?: JsonArray(emptyList())
            array.mapNotNull { (it as? JsonObject)?.let(SyncRow::fromJson) }
        }
    }
}
