package com.abcccc.maimaiqueue.player

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The player app's parts of 玩家操作现场队列 and 终端操作前扫码认证 (1.4.0) that the website's
 * parity fixtures do not hold: the offline notification, the confirmation page's request, the
 * on-site code's new answer, and how an operation is sent and followed.
 */
class PlayerQueueActionSupportTest {
    private val minute = 60_000L
    private val since = 1_765_700_000_000L

    // ---- 现场终端离线 (contract 八) -------------------------------------------------------------

    private fun decide(
        notifiedSince: Long? = null,
        online: Boolean = false,
        offlineSince: Long? = since,
        applies: Boolean = true,
        wanted: Boolean = true,
        queueing: Boolean = true,
        now: Long = since + 5 * minute
    ) = TerminalOfflineNotice.decide(notifiedSince, online, offlineSince, applies, wanted, queueing, now)

    @Test
    fun theOfflineNoticeComesOnceAfterFiveMinutesAndOnlyForAQueueingPlayerWhoWantsIt() {
        assertNull(decide(now = since + 5 * minute - 1).reminder)
        val shown = decide()
        assertEquals(TerminalOfflineNotice.OFFLINE_TITLE, shown.reminder?.title)
        assertEquals("现场终端已离线 5 分钟。恢复连接前，排队状态不会更新，轮到游玩时也不会收到通知。", shown.reminder?.text)
        assertEquals(TerminalOfflineNotice.TAG, shown.reminder?.tag)
        assertEquals(NotificationKind.VENUE, shown.reminder?.kind)
        assertEquals(since, shown.notifiedSince)
        // The same period is not told of twice.
        assertNull(decide(notifiedSince = since, now = since + 30 * minute).reminder)
        assertEquals(since, decide(notifiedSince = since, now = since + 30 * minute).notifiedSince)
        // A new period is.
        assertEquals(since + 60 * minute, decide(notifiedSince = since, offlineSince = since + 60 * minute, now = since + 70 * minute).notifiedSince)
        // Outside business hours or with registration closed, with the switch off, or not queueing: nothing.
        assertNull(decide(applies = false).reminder)
        assertNull(decide(wanted = false).reminder)
        assertNull(decide(queueing = false).reminder)
        // A server that does not say since when: nothing.
        assertNull(decide(offlineSince = null).reminder)
    }

    @Test
    fun theRecoveryIsToldOnlyWhereTheOfflineNoticeWasShown() {
        val recovered = decide(notifiedSince = since, online = true)
        assertEquals("现场终端已恢复连接", recovered.reminder?.title)
        assertEquals("排队状态已恢复更新。", recovered.reminder?.text)
        // Under the same tag: it takes the offline notification's place.
        assertEquals(TerminalOfflineNotice.TAG, recovered.reminder?.tag)
        assertNull(recovered.notifiedSince)
        val quiet = decide(notifiedSince = null, online = true)
        assertNull(quiet.reminder)
        assertNull(quiet.notifiedSince)
    }

    // ---- 确认在现场终端操作 (contract 十一) --------------------------------------------------------

    @Test
    fun theConfirmationRequestIsReadAsTheServerSendsIt() {
        val request = OperationConfirmationRequest.fromJson(
            JSONObject(
                """{"status": "pending", "operation": "leave_queue", "operation_label": "退出排队", "display_name": "北川",
                   "position_label": "机台 A·等待位置 3", "expires_at": 1765700120000, "can_confirm": true}"""
            )
        )
        assertTrue(request.pending)
        assertEquals(OperationConfirmationRequest.LEAVE_QUEUE, request.operation)
        assertEquals("退出排队", request.operationLabel)
        assertEquals("北川", request.displayName)
        assertEquals("机台 A·等待位置 3", request.positionLabel)
        assertEquals(1_765_700_120_000L, request.expiresAtMillis)
        assertTrue(request.canConfirm)
        assertNull(request.refusal)

        val other = OperationConfirmationRequest.fromJson(
            JSONObject("""{"status": "CONFIRMED", "operation": "TRANSFER", "can_confirm": false, "refusal": "这项操作须由这份登记的玩家本人确认。"}""")
        )
        assertFalse(other.pending)
        assertFalse(other.canConfirm)
        assertEquals(OperationConfirmationRequest.REFUSAL_TEXT, other.refusal)
        assertNull(other.expiresAtMillis)
        assertNull(OperationConfirmationRequest.fromJson(JSONObject("""{"refusal": ""}""")).refusal)
        // The contract always sends can_confirm; left out it is read as the website reads it (!== false),
        // and the confirmation itself still answers 403 for anyone but the player.
        assertTrue(OperationConfirmationRequest.fromJson(JSONObject("""{"status": "PENDING", "operation": "LEAVE_QUEUE"}""")).canConfirm)
    }

    @Test
    fun theOnSiteCodeAsksForAndReadsTheNewAnswer() {
        val link = checkNotNull(QrLinks.parse("https://q.example.com/queue-status?on_site=29933044.4VNhi1iTzGFXnBk1&machine=A"))
        assertTrue(OnSiteCodeRequest.payload("r1", link).getBoolean("accepts_on_site_confirmed"))
        assertEquals(
            OnSiteAnswer.OnSiteConfirmed("r".repeat(24), "A"),
            OnSiteAnswer.fromJson(JSONObject("""{"kind": "ON_SITE_CONFIRMED", "registration_id": "${"r".repeat(24)}", "machine_id": "A"}"""))
        )
        assertEquals(OnSiteAnswer.OnSiteConfirmed(null, null), OnSiteAnswer.fromJson(JSONObject("""{"kind": "ON_SITE_CONFIRMED"}""")))
    }

    // ---- sending an operation (contract 六) -----------------------------------------------------

    private class Waiter : DeliveryWaiter {
        var slept = 0L
        override fun sleep(milliseconds: Long) { slept += milliseconds }
    }

    private class Transport(
        val submit: (Int) -> JSONObject,
        val read: (Int) -> JSONObject = { JSONObject().put("status", "APPLIED") }
    ) : PlayerQueueActionTransport {
        var submits = 0
        var reads = 0
        override fun submitPlayerQueueAction(body: JSONObject, fallbackMessage: String): JSONObject = submit(++submits)
        override fun readCommand(commandId: String, fallbackMessage: String): JSONObject = read(++reads)
    }

    private val body = JSONObject().put("request_id", "request-1").put("action", "FINISH_ROUND")

    @Test
    fun noShowUsesTerminalResultInsteadOfRequestedRemoval() {
        val action = PlayerQueueActions.MARK_NO_SHOW
        val title = PlayerQueueCopy.successTitle(action)
        val report = JSONObject().put("action", action).put("request_id", "r1").put("no_show_resolution", "REMOVE")
        val detail = "“甲”的登记已回到 机台 B 原来的等待顺序，未到场记录未增加。"
        val transport = Transport(
            submit = { JSONObject().put("command_id", "r1").put("status", "PENDING") },
            read = { JSONObject().put("status", "APPLIED").put("result_detail", detail) }
        )
        val result = PlayerQueueActionSender(transport, Waiter()).send(report, title)
        assertEquals("已记录未到场", result.title)
        assertEquals(detail, result.detail)
        val older = Transport(submit = { JSONObject().put("status", "APPLIED") })
        assertEquals("现场终端已完成这次操作。", PlayerQueueActionSender(older, Waiter()).send(report, title).detail)
    }

    @Test
    fun anAppliedOperationEndsGreenWithItsOwnTitle() {
        val transport = Transport(submit = { JSONObject().put("command_id", "c1").put("status", "PENDING") })
        val outcome = PlayerQueueActionSender(transport, Waiter()).send(body, "本轮已结束，下一轮已开始")
        assertEquals(QueueCommandOutcome.Kind.SUCCESS, outcome.kind)
        assertEquals("本轮已结束，下一轮已开始", outcome.title)
        assertEquals("现场终端已完成这次操作。", outcome.detail)
        assertEquals(1, transport.submits)
        assertEquals(1, transport.reads)
    }

    @Test
    fun aRefusalOfTheServerIsNotSentAgainEvenAsA503() {
        val transport = Transport(submit = {
            throw PlayerApiException("现场终端离线，暂不能操作现场队列。", code = "TERMINAL_OFFLINE", status = 503)
        })
        val outcome = PlayerQueueActionSender(transport, Waiter()).send(body, "t")
        assertEquals(1, transport.submits)
        assertEquals(QueueCommandOutcome.Kind.ERROR, outcome.kind)
        assertEquals("操作未完成", outcome.title)
        assertEquals("现场终端离线，暂不能操作现场队列。", outcome.detail)
        assertFalse(outcome.loginRequired)
    }

    @Test
    fun anExpiredSignInAsksToSignInAgain() {
        val transport = Transport(submit = { throw PlayerApiException("请先登录。", code = "ACCOUNT_LOGIN_REQUIRED", status = 401) })
        val outcome = PlayerQueueActionSender(transport, Waiter()).send(body, "t")
        assertEquals(QueueCommandOutcome.Kind.ERROR, outcome.kind)
        assertTrue(outcome.loginRequired)
        assertEquals("登录状态已失效，请重新登录。", outcome.detail)
    }

    @Test
    fun aRequestWithoutAnAnswerIsSentAgainUnchangedThenFollowed() {
        val sentBodies = mutableListOf<String>()
        val confirming = mutableListOf<Boolean>()
        val transport = object : PlayerQueueActionTransport {
            var submits = 0
            override fun submitPlayerQueueAction(body: JSONObject, fallbackMessage: String): JSONObject {
                sentBodies += body.toString()
                submits += 1
                if (submits == 1) throw ConnectionLostException()
                return JSONObject().put("command_id", "c1").put("status", "REJECTED").put("result_detail", "队列已经更新，请刷新后重试。")
            }
            override fun readCommand(commandId: String, fallbackMessage: String): JSONObject = error("not read")
        }
        val outcome = PlayerQueueActionSender(transport, Waiter()).send(body, "t") { confirming += it }
        assertEquals(2, sentBodies.size)
        assertEquals(sentBodies[0], sentBodies[1])
        assertEquals(listOf(true, false), confirming)
        assertEquals(QueueCommandOutcome.Kind.ERROR, outcome.kind)
        assertEquals("队列已经更新，请刷新后重试。", outcome.detail)
    }

    @Test
    fun aTerminalThatDoesNotAnswerLeavesTheOperationWaiting() {
        val transport = Transport(
            submit = { JSONObject().put("command_id", "c1").put("status", "PENDING") },
            read = { JSONObject().put("status", "PENDING") }
        )
        val outcome = PlayerQueueActionSender(transport, Waiter()).send(body, "t")
        assertEquals(QueueCommandOutcome.Kind.PENDING, outcome.kind)
        assertEquals("等待现场终端处理", outcome.title)
        assertEquals(QueueCommandRunner.POLL_ATTEMPTS, transport.reads)
    }

    @Test
    fun aConnectionLostWhileFollowingLeavesTheResultUnknown() {
        val transport = Transport(
            submit = { JSONObject().put("command_id", "c1").put("status", "PENDING") },
            read = { throw ConnectionLostException() }
        )
        val outcome = PlayerQueueActionSender(transport, Waiter()).send(body, "t")
        assertEquals(QueueCommandOutcome.Kind.UNKNOWN, outcome.kind)
        assertEquals(CommandDelivery.UNKNOWN_OPERATION_TITLE, outcome.title)
    }

    @Test
    fun aCommandNoLongerReadableWhileFollowingLeavesTheResultUnknownAtOnce() {
        // 404: the command is not this session's any more (signed out meanwhile, say).
        val transport = Transport(
            submit = { JSONObject().put("command_id", "c1").put("status", "PENDING") },
            read = { throw PlayerApiException("没有找到这条命令。", status = 404) }
        )
        val waiter = Waiter()
        val outcome = PlayerQueueActionSender(transport, waiter).send(body, "t")
        assertEquals(1, transport.reads)
        assertEquals(QueueCommandRunner.POLL_INTERVAL_MS, waiter.slept)
        assertEquals(QueueCommandOutcome.Kind.UNKNOWN, outcome.kind)
        assertEquals(CommandDelivery.UNKNOWN_OPERATION_TITLE, outcome.title)
        assertEquals(QueueCommandRunner.UNKNOWN_OPERATION_DETAIL, outcome.detail)
        assertFalse(outcome.loginRequired)
    }

    @Test
    fun anotherFailedReadingWhileFollowingIsReadAgain() {
        val transport = Transport(
            submit = { JSONObject().put("command_id", "c1").put("status", "PENDING") },
            read = { attempt ->
                if (attempt == 1) throw PlayerApiException("暂时无法读取现场处理结果。", code = "RATE_LIMITED", status = 429)
                JSONObject().put("status", "APPLIED")
            }
        )
        val outcome = PlayerQueueActionSender(transport, Waiter()).send(body, "t")
        assertEquals(2, transport.reads)
        assertEquals(QueueCommandOutcome.Kind.SUCCESS, outcome.kind)
    }
}
