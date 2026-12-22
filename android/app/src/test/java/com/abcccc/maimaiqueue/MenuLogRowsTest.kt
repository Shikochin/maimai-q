package com.abcccc.maimaiqueue

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The few log rows of a registration's menu (MenuParts.kt in ui-common, menuLogRows). */
class MenuLogRowsTest {
    private fun line(title: String) =
        RegistrationLogLine(title = title, detail = "", time = "20:00", meta = "").menuLogItem()

    @Test
    fun joinStaysLastAndHiddenEntriesLeaveAGap() {
        // Newest first.
        val lines = listOf(line("签到"), line("暂缓一次"), line("加入排队"))
        val rows = menuLogRows(lines)
        assertEquals(listOf("签到", "加入排队"), rows.map { it.item.title })
        assertEquals(listOf(false, true), rows.map { it.gapAbove })
    }

    @Test
    fun withoutAnyShownKindTheNewestEntryStandsIn() {
        // The join entry dropped by the 1000-entry limit: the log must still open from the menu.
        val lines = listOf(line("更改游玩偏好"), line("暂缓一次"))
        val rows = menuLogRows(lines)
        assertEquals(listOf("更改游玩偏好"), rows.map { it.item.title })
    }

    @Test
    fun noLogNoRows() {
        assertTrue(menuLogRows(emptyList()).isEmpty())
    }
}
