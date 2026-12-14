package com.abcccc.maimaiqueue.phone

import org.junit.Assert.assertEquals
import org.junit.Test

class PositionSubTest {
    private val wj = "⁠"

    @Test
    fun aPlayingTimeBreaksOnlyBetweenWords() {
        assertEquals("已${wj}游${wj}玩 86 分${wj}钟", positionSubKeptTogether("已游玩 86 分钟"))
    }

    @Test
    fun soonBreaksBetweenSoonAndPlaying() {
        assertEquals("很${wj}快可${wj}以${wj}游${wj}玩", positionSubKeptTogether("很快可以游玩"))
    }

    @Test
    fun aLineAlreadyBrokenByTheManagementAppKeepsItsBreak() {
        assertEquals("可${wj}能很${wj}快\n可${wj}以${wj}游${wj}玩", positionSubKeptTogether("可能很快\n可以游玩"))
        assertEquals("约 1 小${wj}时\n20 分${wj}钟", positionSubKeptTogether("约 1 小时\n20 分钟"))
    }

    @Test
    fun aWordTooLongForTheColumnStaysBreakable() {
        assertEquals("状态待更新", positionSubKeptTogether("状态待更新"))
    }
}
