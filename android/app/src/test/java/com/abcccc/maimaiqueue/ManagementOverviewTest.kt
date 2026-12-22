package com.abcccc.maimaiqueue

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ManagementOverviewTest {
    @Test
    fun aVenueWithoutANameIsShownAsUnnamed() {
        // The server sends "name": null until the venue name is filled in.
        assertEquals("未命名机厅", parseOverview("""{"venue": {"name": null}}""").venueName)
        assertEquals("未命名机厅", parseOverview("""{"venue": {}}""").venueName)
        assertEquals("未命名机厅", parseOverview("""{"venue": {"name": "  "}}""").venueName)
    }

    @Test
    fun aNamedVenueKeepsItsName() {
        assertEquals("滨海店", parseOverview("""{"venue": {"name": "滨海店"}}""").venueName)
    }

    @Test
    fun aTestSyncIsToldWithWhatItMeansForTheVenuesTerminal() {
        assertNull(parseOverview("""{"venue": {}}""").testSession)
        assertNull(parseOverview("""{"venue": {}, "test_session": null}""").testSession)
        val other = parseOverview("""{"venue": {}, "test_session": {"started_at": 1, "this_terminal": false}}""").testSession
        assertEquals("测试同步中。这里显示正式数据，移动设备正在显示测试数据。", other?.notice)
        val own = parseOverview("""{"venue": {}, "test_session": {"started_at": 1, "this_terminal": true}}""").testSession
        assertEquals(true, own?.notice?.endsWith("现场终端正在测试，测试结束后才能处理这里的操作。"))
    }

    @Test
    fun theTestDataCanBeLookedAtOnceItsTerminalHasUploaded() {
        // 查看测试数据 (1.4.0): an older server names no test, and nothing can be looked at.
        val old = parseOverview("""{"venue": {}, "test_session": {"started_at": 1, "this_terminal": false}}""").testSession
        assertEquals(false, old?.canView)
        val waiting = parseOverview(
            """{"venue": {}, "test_session": {"started_at": 1, "this_terminal": false, "session_id": "t1", "ready": false, "viewing": false}}"""
        ).testSession
        assertEquals(false, waiting?.canView)
        assertEquals(true, waiting?.notice?.endsWith("正在测试的终端上传队列后，可以在这里查看测试数据。"))
        val ready = parseOverview(
            """{"venue": {}, "test_session": {"started_at": 1, "this_terminal": false, "session_id": "t1", "ready": true, "viewing": false}}"""
        ).testSession
        assertEquals("t1", ready?.sessionId)
        assertEquals(true, ready?.canView)
        assertEquals("测试同步中。这里显示正式数据，移动设备正在显示测试数据。", ready?.notice)
        val viewing = parseOverview(
            """{"venue": {}, "test_session": {"started_at": 1, "this_terminal": false, "session_id": "t1", "ready": true, "viewing": true}}"""
        ).testSession
        assertEquals(false, viewing?.canView)
    }

    @Test
    fun aRequestOfAnEndedTestSaysTheAppWentBackToTheVenuesData() {
        val ended = ManagementApiException(409, "测试同步已经结束，这次操作没有执行。", MANAGEMENT_TEST_SESSION_ENDED)
        assertEquals(true, ended.isTestEnded())
        assertEquals("测试同步已经结束，这次操作没有执行，已返回正式数据。", managementFailureText(ended, "未能完成。"))
        val other = ManagementApiException(409, "新的登记顺序必须保留所有登记，且不能更改游玩位置中的登记。", "QUEUE_CHANGED")
        assertEquals(false, other.isTestEnded())
        assertEquals("新的登记顺序必须保留所有登记，且不能更改游玩位置中的登记。", managementFailureText(other, "未能完成。"))
    }
}
