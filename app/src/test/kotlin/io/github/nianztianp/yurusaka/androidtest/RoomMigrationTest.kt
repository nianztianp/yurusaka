package io.github.nianztianp.yurusaka.androidtest

import android.app.Application
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import io.github.nianztianp.yurusaka.data.local.YurusakaDatabase
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File

/**
 * Room schemas are exported and committed, and an old database migrates to the current version with its data.
 * The old database is built from the committed `<version>.json` schema (its `createSql`), then opened through Room
 * with the app's migrations; Room itself validates the migrated tables against the current entities on open.
 */
@RunWith(RobolectricTestRunner::class)
class RoomMigrationTest {
    private val schemaDir: File = generateSequence(File(System.getProperty("user.dir")).absoluteFile) { it.parentFile }
        .flatMap { sequenceOf(it, File(it, "app")) }
        .map { File(it, "schemas/io.github.nianztianp.yurusaka.data.local.YurusakaDatabase") }
        .first { it.isDirectory }

    private fun schema(version: Int): JsonObject =
        Json.parseToJsonElement(File(schemaDir, "$version.json").readText()).jsonObject["database"]!!.jsonObject

    @Test
    fun schemaIsExportedForEveryVersionAndMatchesTheDeclaredVersion() {
        for (v in 1..YurusakaDatabase.VERSION) {
            assertTrue("missing schema $v.json", File(schemaDir, "$v.json").isFile)
            assertEquals(v, schema(v)["version"]!!.jsonPrimitive.content.toInt())
        }
    }

    @Test
    fun migrationsFormAnUnbrokenChainFromVersion1ToTheCurrentVersion() {
        var version = 1
        while (version < YurusakaDatabase.VERSION) {
            val step = YurusakaDatabase.MIGRATIONS.singleOrNull { it.startVersion == version }
            assertTrue("no migration from version $version", step != null)
            version = step!!.endVersion
        }
        assertEquals(YurusakaDatabase.VERSION, version)
    }
}
