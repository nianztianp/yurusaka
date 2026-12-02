package io.github.nianztianp.yurusaka.core.tabs

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Test

class TabsModelTest {
    private fun tab(id: String) = TabState.blank(id, 0)
    private fun model(vararg ids: String, active: String = ids.first()) = TabsModel(ids.map(::tab), active)
    private val fresh = { tab("fresh") }

    @Test fun addInsertsAfterActiveAndActivates() {
        val m = model("a", "b", "c", active = "a").add(tab("n"))
        assertEquals(listOf("a", "n", "b", "c"), m.tabs.map { it.id })
        assertEquals("n", m.activeId)
    }

    @Test fun addWithoutActivationKeepsActive() {
        val m = model("a", "b").add(tab("n"), activate = false)
        assertEquals("a", m.activeId)
        assertEquals(3, m.tabs.size)
    }

    @Test fun addingExistingIdOnlySelects() {
        val m = model("a", "b").add(tab("b"))
        assertEquals(2, m.tabs.size)
        assertEquals("b", m.activeId)
    }

    @Test fun selectIgnoresUnknownIds() {
        val m = model("a", "b")
        assertSame(m, m.select("zzz"))
        assertEquals("b", m.select("b").activeId)
    }

    @Test fun closingActiveActivatesRightNeighbour() {
        assertEquals("c", model("a", "b", "c", active = "b").close("b", fresh).activeId)
    }

    @Test fun closingLastActiveActivatesLeftNeighbour() {
        assertEquals("b", model("a", "b", "c", active = "c").close("c", fresh).activeId)
    }

    @Test fun closingInactiveKeepsActive() {
        val m = model("a", "b", "c", active = "c").close("a", fresh)
        assertEquals("c", m.activeId)
        assertEquals(listOf("b", "c"), m.tabs.map { it.id })
    }

    @Test fun closingTheOnlyTabLeavesAFreshOne() {
        val m = model("a").close("a", fresh)
        assertEquals(listOf("fresh"), m.tabs.map { it.id })
        assertEquals("fresh", m.activeId)
    }

    @Test fun closingUnknownIsNoop() {
        val m = model("a", "b")
        assertSame(m, m.close("zzz", fresh))
    }

    @Test fun updateChangesOnlyThatTabAndKeepsItsId() {
        val m = model("a", "b").update("b") { it.copy(id = "hacked", search = it.search.copy(query = "カフェ")) }
        assertEquals("カフェ", m["b"]!!.search.query)
        assertEquals("", m["a"]!!.search.query)
        assertNull(m["hacked"])
    }

    @Test fun moveReorders() {
        val m = model("a", "b", "c").move("a", 2)
        assertEquals(listOf("b", "c", "a"), m.tabs.map { it.id })
        assertEquals(listOf("c", "a", "b"), model("a", "b", "c").move("c", -5).tabs.map { it.id })
    }

    @Test fun invariantsAreEnforced() {
        assertThrows(IllegalArgumentException::class.java) { TabsModel(emptyList(), "a") }
        assertThrows(IllegalArgumentException::class.java) { TabsModel(listOf(tab("a")), "zzz") }
    }

    @Test fun restoreFallsBackToFirstTabAndDropsDuplicates() {
        val m = TabsModel.restore(listOf(tab("a"), tab("b"), tab("a")), "gone")!!
        assertEquals(listOf("a", "b"), m.tabs.map { it.id })
        assertEquals("a", m.activeId)
        assertNull(TabsModel.restore(emptyList(), null))
        assertEquals("b", TabsModel.restore(listOf(tab("a"), tab("b")), "b")!!.activeId)
    }
}
