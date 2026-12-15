package com.abcccc.maimaiqueue.player

// 现场终端离线 (1.4.0; contract docs/plans/remote-player-operations-contract-2026-12.md 八, mockup
// P12): the player app's own notification when the venue's terminal has been offline for 5 minutes
// while the player queues, once for each offline period (told apart by terminal_offline_since), and
// 现场终端已恢复连接 afterwards only where the offline one was shown. The website's players get the
// same sentences as a web push from the server.
//
// The 5 minutes are measured against the server's terminal_offline_since on the server's own clock:
// the account queue's answer carries server_time (1.4.0). Against an older server the phone's clock
// stands in, and a phone clock that is off moves the notice by as much.

object TerminalOfflineNotice {
    const val OFFLINE_TITLE = "现场终端离线"
    const val OFFLINE_TEXT = "现场终端已离线 5 分钟。恢复连接前，排队状态不会更新，轮到游玩时也不会收到通知。"
    const val RECOVERED_TITLE = "现场终端已恢复连接"
    const val RECOVERED_TEXT = "排队状态已恢复更新。"

    /** The recovery takes the place of the offline notification. */
    const val TAG = "terminal-connection"
    const val AFTER_MILLIS = 5 * 60_000L

    /**
     * What to show now, and the offline period last told of (null: none, or its recovery told too).
     * [notifiedSinceIfDropped] is kept instead where the system did not show [reminder] (no
     * permission to notify, notifications switched off): an offline notification nobody saw is not
     * told, so no recovery follows it, and it is shown once the system lets it. [cancelShown]: the
     * offline notification shown is out of date and nothing takes its place, so it is taken away.
     */
    data class Decision(
        val reminder: Reminder?,
        val notifiedSince: Long?,
        val notifiedSinceIfDropped: Long? = notifiedSince,
        val cancelShown: Boolean = false
    ) {
        /** What to keep once [reminder] was handed to the system; [shown] false where it was dropped. */
        fun remembered(shown: Boolean): Long? = if (reminder == null || shown) notifiedSince else notifiedSinceIfDropped
    }

    /**
     * [notifiedSince]: the period whose notification was shown; [offlineSince] and [noticeApplies]:
     * the account queue's terminal_offline_since and terminal_offline_notice (registration open,
     * within business hours); [wanted]: the player's switch of 机台和登记排队, for the recovery as
     * for the offline notification; [queueing]: a registration in the queue that is not waiting for
     * its check-in (as the server's push).
     *
     * What was told is forgotten whenever the reminders stop or another account signs in (the
     * player app's ReminderService.forgetTerminalOffline): a recovery is told only to the account,
     * and in the run of reminders, that saw the offline notification.
     */
    fun decide(
        notifiedSince: Long?,
        terminalOnline: Boolean,
        offlineSince: Long?,
        noticeApplies: Boolean,
        wanted: Boolean,
        queueing: Boolean,
        nowMillis: Long
    ): Decision {
        if (terminalOnline) {
            if (notifiedSince == null) return Decision(null, null)
            // Switched off since the offline notification: no recovery, and the notification goes.
            if (!wanted) return Decision(null, null, cancelShown = true)
            return Decision(
                Reminder(
                    key = "terminal-recovered:$notifiedSince",
                    kind = NotificationKind.VENUE,
                    tag = TAG,
                    title = RECOVERED_TITLE,
                    text = RECOVERED_TEXT,
                    registrationId = null
                ),
                null
            )
        }
        if (offlineSince == null || offlineSince == notifiedSince) return Decision(null, notifiedSince)
        if (nowMillis - offlineSince < AFTER_MILLIS || !noticeApplies || !wanted || !queueing) return Decision(null, notifiedSince)
        return Decision(
            Reminder(
                key = "terminal-offline:$offlineSince",
                kind = NotificationKind.VENUE,
                tag = TAG,
                title = OFFLINE_TITLE,
                text = OFFLINE_TEXT,
                registrationId = null
            ),
            offlineSince,
            notifiedSinceIfDropped = notifiedSince
        )
    }
}
