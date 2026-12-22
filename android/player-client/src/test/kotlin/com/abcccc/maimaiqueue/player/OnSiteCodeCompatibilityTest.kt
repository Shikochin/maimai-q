package com.abcccc.maimaiqueue.player

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The on-site code against a server before 1.4.0, which refuses accepts_on_site_confirmed as a
 * field it does not know (400 “请求包含不支持的字段。”, no code): sent once more without it.
 */
class OnSiteCodeCompatibilityTest {
    private val noWait = object : DeliveryWaiter {
        override fun sleep(milliseconds: Long) = Unit
    }
    private val link = QrLinks.parse("https://q.example.com/queue-status?on_site=29933044.4VNhi1iTzGFXnBk1&machine=A")!!
    private val unknownField = PlayerApiException("请求包含不支持的字段。", status = 400)

    /** A server before 1.4.0: refuses the field, answers [answer] without it; every payload sent is kept. */
    private class OldServer(val answer: () -> JSONObject) {
        val sent = mutableListOf<JSONObject>()
        fun send(payload: JSONObject): JSONObject {
            sent += JSONObject(payload.toString())
            if (payload.has(OnSiteCodeRequest.ACCEPTS_ON_SITE_CONFIRMED)) {
                throw PlayerApiException("请求包含不支持的字段。", status = 400)
            }
            return answer()
        }
    }

    @Test
    fun anOlderServerIsAskedOnceMoreWithoutTheField() {
        val server = OldServer { JSONObject().put("kind", "CHECK_IN").put("command", JSONObject().put("command_id", "cmd-1")) }
        val payload = OnSiteCodeRequest.payload("req-1", link)
        val answer = OnSiteCodeRequest.sendToAnyServer(payload, server::send)
        assertEquals(OnSiteAnswer.CheckIn("cmd-1"), OnSiteAnswer.fromJson(answer))
        assertEquals(2, server.sent.size)
        assertTrue(server.sent[0].getBoolean("accepts_on_site_confirmed"))
        assertFalse(server.sent[1].has("accepts_on_site_confirmed"))
        // The rest of the request is the same, its request_id included (nothing was done the first time).
        assertEquals("req-1", server.sent[1].getString("request_id"))
        assertEquals("29933044.4VNhi1iTzGFXnBk1", server.sent[1].getString("code"))
        assertEquals("A", server.sent[1].getString("machine_id"))
    }

    @Test
    fun aServerFrom140IsAskedOnce() {
        var sends = 0
        val answer = OnSiteCodeRequest.sendToAnyServer(OnSiteCodeRequest.payload("req-1", link)) { payload ->
            sends += 1
            assertTrue(payload.getBoolean("accepts_on_site_confirmed"))
            JSONObject().put("kind", "ON_SITE_CONFIRMED").put("registration_id", "r1").put("machine_id", "A")
        }
        assertEquals(1, sends)
        assertEquals(OnSiteAnswer.OnSiteConfirmed("r1", "A"), OnSiteAnswer.fromJson(answer))
    }

    @Test
    fun onlyA400WithoutACodeIsSentAgainAndOnlyOnce() {
        // Refused again without the field: the second refusal is the one shown.
        var sends = 0
        val again = PlayerApiException("request_id 无效。", status = 400)
        val given = runCatching {
            OnSiteCodeRequest.sendToAnyServer(OnSiteCodeRequest.payload("req-1", link)) { payload ->
                sends += 1
                throw if (payload.has("accepts_on_site_confirmed")) unknownField else again
            }
        }
        assertEquals(2, sends)
        assertEquals(again, given.exceptionOrNull())

        // A refusal with a code, or of another status, is the server's answer to the code itself;
        // so is a 400 without a code that is not the refusal of an unknown field (review 2026-12-16).
        for (refusal in listOf(
            PlayerApiException("code 无效。", status = 400),
            PlayerApiException("这张二维码已经更换，请扫描现场终端上正在显示的二维码。", code = "CODE_STALE", status = 400),
            PlayerApiException("请先登录玩家账户。", code = "ACCOUNT_LOGIN_REQUIRED", status = 401),
            PlayerApiException("请求过于频繁，请稍后再试。", code = "RATE_LIMITED", status = 429),
            PlayerApiException("服务端暂时无法处理请求。", status = 500)
        )) {
            sends = 0
            val payload = OnSiteCodeRequest.payload("req-1", link)
            assertEquals(refusal, runCatching { OnSiteCodeRequest.sendToAnyServer(payload) { sends += 1; throw refusal } }.exceptionOrNull())
            assertEquals(1, sends)
            assertTrue(payload.has("accepts_on_site_confirmed"))
        }
    }

    @Test
    fun theFieldStaysOutOfTheRetriesWhileTheRegistrationSyncs() {
        // As the app sends it: the retries of REGISTRATION_SYNCING around the one for an older server.
        val syncing = PlayerApiException("刚提交的线上登记还没有同步到服务端，请稍后重新扫码签到。", code = "REGISTRATION_SYNCING", status = 409)
        var syncAnswers = 2
        val server = OldServer {
            if (syncAnswers-- > 0) throw syncing
            JSONObject().put("kind", "CHECK_IN").put("command", JSONObject().put("command_id", "cmd-1"))
        }
        val payload = OnSiteCodeRequest.payload("req-1", link)
        val answer = OnSiteCodeRequest.sendWhileSyncing(noWait) {
            OnSiteCodeRequest.sendToAnyServer(payload, server::send)
        }
        assertEquals("CHECK_IN", answer.getString("kind"))
        // Once with the field, then three times without it: the refusal for the field came only once.
        assertEquals(listOf(true, false, false, false), server.sent.map { it.has("accepts_on_site_confirmed") })
    }
}
