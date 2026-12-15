package com.abcccc.maimaiqueue.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 现场终端离线 (contract 八) across readings: what the reminders keep as told after the system
 * showed or dropped a notification, and the recovery only to a player who saw the offline one
 * and still wants the notice.
 */
class TerminalOfflineNoticeStateTest {
    private val minute = 60_000L
    private val since = 1_765_700_000_000L

    /** One reading of the reminders, as ReminderService makes it; the system shows a notification where [shows]. */
    private class Reminding(var shows: Boolean = true) {
        var notifiedSince: Long? = null
        val posted = mutableListOf<String>()
        var cancelled = 0

        fun reading(online: Boolean, offlineSince: Long?, now: Long, wanted: Boolean = true, queueing: Boolean = true) {
            val decision = TerminalOfflineNotice.decide(notifiedSince, online, offlineSince, true, wanted, queueing, now)
            if (decision.cancelShown) cancelled += 1
            val shown = decision.reminder?.let { reminder -> shows.also { if (it) posted += reminder.title } } ?: false
            notifiedSince = decision.remembered(shown)
        }

        /** The reminders stopped, or another account signed in (ReminderService.forgetTerminalOffline). */
        fun forget() {
            notifiedSince = null
        }
    }

    @Test
    fun anOfflineNotificationTheSystemDroppedIsNotFollowedByARecovery() {
        val run = Reminding(shows = false)
        run.reading(online = false, offlineSince = since, now = since + 6 * minute)
        assertTrue(run.posted.isEmpty())
        assertNull(run.notifiedSince)
        run.reading(online = true, offlineSince = null, now = since + 20 * minute)
        assertTrue(run.posted.isEmpty())
        assertNull(run.notifiedSince)
    }

    @Test
    fun aDroppedOfflineNotificationIsShownOnceTheSystemLetsIt() {
        val run = Reminding(shows = false)
        run.reading(online = false, offlineSince = since, now = since + 6 * minute)
        run.shows = true
        run.reading(online = false, offlineSince = since, now = since + 7 * minute)
        assertEquals(listOf(TerminalOfflineNotice.OFFLINE_TITLE), run.posted)
        assertEquals(since, run.notifiedSince)
        // Not twice for the same period.
        run.reading(online = false, offlineSince = since, now = since + 8 * minute)
        assertEquals(1, run.posted.size)
        run.reading(online = true, offlineSince = null, now = since + 9 * minute)
        assertEquals(listOf(TerminalOfflineNotice.OFFLINE_TITLE, TerminalOfflineNotice.RECOVERED_TITLE), run.posted)
        assertNull(run.notifiedSince)
    }

    @Test
    fun aDroppedNotificationOfALaterPeriodKeepsTheOneShownBefore() {
        val decision = TerminalOfflineNotice.decide(since, false, since + 60 * minute, true, true, true, since + 70 * minute)
        assertEquals(since + 60 * minute, decision.remembered(shown = true))
        assertEquals(since, decision.remembered(shown = false))
        // Nothing to show: kept as it was, whatever the system does.
        val quiet = TerminalOfflineNotice.decide(since, false, since, true, true, true, since + 70 * minute)
        assertNull(quiet.reminder)
        assertEquals(since, quiet.remembered(shown = false))
    }

    @Test
    fun theRecoveryIsToldOnlyWhileTheNoticeIsWanted() {
        val run = Reminding()
        run.reading(online = false, offlineSince = since, now = since + 6 * minute)
        assertEquals(since, run.notifiedSince)
        // Switched off meanwhile: no recovery, the offline notification taken away, nothing kept.
        run.reading(online = true, offlineSince = null, now = since + 9 * minute, wanted = false)
        assertEquals(listOf(TerminalOfflineNotice.OFFLINE_TITLE), run.posted)
        assertEquals(1, run.cancelled)
        assertNull(run.notifiedSince)
        val decision = TerminalOfflineNotice.decide(since, true, null, false, false, true, since + 9 * minute)
        assertNull(decision.reminder)
        assertTrue(decision.cancelShown)
        // Wanted: the recovery takes the offline notification's place, nothing to cancel.
        val wanted = TerminalOfflineNotice.decide(since, true, null, false, true, false, since + 9 * minute)
        assertEquals(TerminalOfflineNotice.RECOVERED_TITLE, wanted.reminder?.title)
        assertFalse(wanted.cancelShown)
        // A recovery the system dropped is not told again.
        assertNull(wanted.remembered(shown = false))
    }

    @Test
    fun nothingIsToldOfAPeriodForgottenWhenTheRemindersStopped() {
        val run = Reminding()
        run.reading(online = false, offlineSince = since, now = since + 6 * minute)
        // 退出登录, the switch, the queue left, 登录已失效, another account: forgotten.
        run.forget()
        // Days later, the terminal online: no recovery.
        run.reading(online = true, offlineSince = null, now = since + 3 * 24 * 60 * minute)
        assertEquals(listOf(TerminalOfflineNotice.OFFLINE_TITLE), run.posted)
        assertEquals(0, run.cancelled)
    }
}
