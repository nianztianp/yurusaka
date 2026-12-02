package io.github.nianztianp.yurusaka.androidtest

import android.app.Application
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import io.github.nianztianp.yurusaka.data.local.YurusakaDatabase
import io.github.nianztianp.yurusaka.data.netlog.RequestLogEntity
import io.github.nianztianp.yurusaka.data.netlog.RequestLogRepository
import io.github.nianztianp.yurusaka.ui.settings.RequestLogUiState
import io.github.nianztianp.yurusaka.ui.settings.RequestLogViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** The ViewModel masks again at display time and keeps at most 500 rows: checked against a real (in-memory) Room table. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class RequestLogViewModelTest {
    private lateinit var db: YurusakaDatabase
    private lateinit var vm: RequestLogViewModel

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        val app = ApplicationProvider.getApplicationContext<Application>()
        db = Room.inMemoryDatabaseBuilder(app, YurusakaDatabase::class.java).allowMainThreadQueries().build()
        vm = RequestLogViewModel(RequestLogRepository(db.requestLogDao(), CoroutineScope(SupervisorJob() + Dispatchers.IO)))
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
        db.close()
    }

    private fun row(host: String, params: String = "", error: String? = null, at: Long = 1_000) = RequestLogEntity(
        timestampMs = at, method = "GET", host = host, endpoint = "/x", params = params, body = null, fieldMask = null,
        statusCode = 200, responseBytes = 10, durationMs = 5, error = error,
    )

    private fun awaitState(condition: (RequestLogUiState) -> Boolean): RequestLogUiState =
        runBlocking { withTimeout(10_000) { vm.state.first(condition) } }

    @Test
    fun secretsStoredByAnOlderBuildNeverReachTheScreenState() {
        val jwt = "eyJhbGciOiJIUzI1NiJ9.eyJyb2xlIjoiYW5vbiJ9.c2lnbmF0dXJl"
        runBlocking {
            db.requestLogDao().insert(row("a.supabase.co", params = "apikey=$jwt&select=*", error = "IOException: Bearer $jwt", at = 1))
            db.requestLogDao().insert(row("b.example", params = "x-rapidapi-key=RAWRAPIDKEY", at = 2))
        }
        val state = awaitState { it.entries.size == 2 }
        val text = state.entries.toString()
        assertFalse(text, text.contains(jwt))
        assertFalse(text, text.contains("RAWRAPIDKEY"))
        assertTrue(text, text.contains("apikey=***"))
        assertEquals(listOf("b.example", "a.supabase.co"), state.hosts) // newest first
    }

    @Test
    fun hostFilterAndClear() {
        runBlocking {
            db.requestLogDao().insert(row("a.example", at = 1))
            db.requestLogDao().insert(row("b.example", at = 2))
        }
        awaitState { it.total == 2 }
        vm.setHostFilter("a.example")
        val filtered = awaitState { it.entries.size == 1 }
        assertEquals("a.example", filtered.entries.single().host)
        assertEquals(2, filtered.total)
        vm.clear()
        val cleared = awaitState { it.total == 0 }
        assertNull(cleared.hostFilter) // the filter on a vanished host is dropped
    }

    @Test
    fun theLogKeepsOnlyTheNewest500Rows() = runBlocking {
        repeat(520) { db.requestLogDao().insertAndTrim(row("h", at = it.toLong())) }
        assertEquals(500, db.requestLogDao().count())
        assertEquals(519L, db.requestLogDao().observeLatest(1).first().single().timestampMs)
        assertEquals(20L, db.requestLogDao().observeLatest(1000).first().last().timestampMs)
    }
}
