package com.abcccc.maimaiqueue.player.app.ui

import com.abcccc.maimaiqueue.player.app.data.KeptProfileEnd
import org.junit.Assert.assertEquals
import org.junit.Test

/** A7 (1.4.0): the 我的排队 card after a kept profile ended, by the server's reason (as keptEndedCard on the website). */
class KeptEndedCardTest {
    private fun card(reason: String?) = keptEndedCard(KeptProfileEnd(reason, "服务端的说明。", "30003000"))

    @Test
    fun boundElsewhereAsksForTheAccount() {
        assertEquals("这份玩家资料已绑定玩家账户" to "请使用 QQ 号和密码登录。此设备不再记住这份玩家资料。", card("BOUND"))
    }

    @Test
    fun aChangedOrRemovedProfileAsksForTheQqAgain() {
        val unusable = "此设备记住的玩家资料已不可用" to "请重新输入 QQ 号。"
        assertEquals(unusable, card("QQ_CHANGED"))
        assertEquals(unusable, card("GONE"))
    }

    @Test
    fun otherEndsOnlySayItEnded() {
        for (reason in listOf("MANAGEMENT", "FORGOTTEN", "REPLACED", "EXPIRED", "SIGNED_IN", null)) {
            assertEquals("此设备不再记住这份玩家资料" to "", card(reason))
        }
    }
}
