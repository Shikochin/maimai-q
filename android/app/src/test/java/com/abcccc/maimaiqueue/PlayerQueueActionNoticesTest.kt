package com.abcccc.maimaiqueue

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * What players are told after another player operated the queue from a phone, and the terminal's
 * own 扫码认证 rules (plan 4.6 and 七; contract 十).
 */
class PlayerQueueActionNoticesTest {
    private val operator = "“北川”在移动端"

    private fun registration(key: Int, name: String = "玩家-$key", preference: PlayPreference = PlayPreference.SOLO) =
        Registration(key = key, displayId = name, preference = preference, isTemporary = false, createdAtMillis = 100L + key)

    private fun positions(queue: MachineQueue): (Int) -> String? = { key ->
        queue.waitingProjection().positionIndexOf(key)?.let { "A${it + 1}" }
    }

    private fun notices(before: MachineQueue, after: MachineQueue, action: QueueAction, actorKey: Int? = null) =
        queueChangeNotices(
            before,
            after,
            PlayerNoticeContext(
                machineId = "A",
                machineLabel = "左侧·机台 A",
                source = AuditLogSource.MOBILE_APP,
                action = action,
                actorKey = actorKey,
                remoteOperator = operator,
                positionBefore = positions(before),
                positionAfter = positions(after),
                clockTime = { "19:45" }
            )
        )

    private fun change(queue: MachineQueue, action: QueueAction): MachineQueue {
        val execution = QueueEngine.execute(
            state = QueueEngineState.single("A", queue),
            action = action,
            context = QueueActionContext(
                atMillis = 30 * 60_000L,
                origin = QueueActionOrigin.MOBILE_DEVICE,
                policy = QueueEnginePolicy(
                    machineStatuses = mapOf("A" to MachineStatus()),
                    machineCapacities = mapOf("A" to 2),
                    maxRegistrationsPerMachine = 20
                )
            )
        )
        return (execution as QueueActionExecution.Applied).state.queue("A")!!
    }

    @Test
    fun aRemovalNamesThePlayerWhoDidIt() {
        val before = MachineQueue(waiting = listOf(registration(1), registration(2)))
        val action = QueueAction.RemoveRegistrations("A", setOf(2))
        val notice = notices(before, change(before, action), action).single()
        assertEquals("这份登记已由“北川”在移动端移除。仍需游玩时，请重新加入排队。", notice.text)
    }

    @Test
    fun aNoShowNamesThePlayerWhoReportedIt() {
        val before = MachineQueue(
            playing = listOf(registration(1)),
            waiting = listOf(registration(2), registration(3)),
            playingStartedAtMillis = 0L
        )
        val action = QueueAction.MarkNoShow("A", setOf(1), NoShowResolution.MOVE_TO_TAIL)
        val notice = notices(before, change(before, action), action).first { it.registrationKey == 1 }
        assertEquals("轮到这份登记时，“北川”在移动端报告未到场。这份登记已移至 左侧·机台 A 的队尾。", notice.text)
    }

    @Test
    fun theOthersOfAnEndedRoundAreToldWhoEndedItButNotThePlayer() {
        val before = MachineQueue(
            playing = listOf(registration(1, preference = PlayPreference.OPEN_TO_JOIN), registration(2, preference = PlayPreference.OPEN_TO_JOIN)),
            waiting = listOf(registration(3)),
            playingStartedAtMillis = 0L
        )
        val action = QueueAction.FinishRound("A")
        val told = notices(before, change(before, action), action, actorKey = 1)
        assertFalse(told.any { it.registrationKey == 1 })
        val ended = told.single { it.registrationKey == 2 }
        assertEquals(PlayerNoticeKind.ROUND_ENDED, ended.kind)
        assertEquals("本轮已由“北川”在移动端结束，这份登记已回到队尾。", ended.text)
    }

    @Test
    fun theReturnNamesThePlayerWhoDidIt() {
        val before = MachineQueue(
            playing = listOf(registration(1)),
            waiting = listOf(registration(2)),
            playingStartedAtMillis = 0L
        )
        val action = QueueAction.ReturnPlayingToWaitingFront("A", setOf(1))
        val notice = notices(before, change(before, action), action).single { it.kind == PlayerNoticeKind.WITHDRAWN }
        assertEquals("“北川”在移动端将这份登记从游玩位置 A 撤回，当前在位置 A1。", notice.text)
    }

    @Test
    fun advancingTellsThoseCountedAsHavingPlayed() {
        val before = MachineQueue(
            playing = listOf(registration(1, preference = PlayPreference.OPEN_TO_JOIN), registration(2, preference = PlayPreference.OPEN_TO_JOIN)),
            waiting = listOf(
                registration(3, preference = PlayPreference.OPEN_TO_JOIN), registration(4, preference = PlayPreference.OPEN_TO_JOIN),
                registration(5, preference = PlayPreference.OPEN_TO_JOIN), registration(6, preference = PlayPreference.OPEN_TO_JOIN)
            ),
            playingStartedAtMillis = 0L
        )
        val action = QueueAction.AdvanceToWaitingPosition("A", setOf(5, 6))
        val told = notices(before, change(before, action), action)
        val recorded = told.filter { it.kind == PlayerNoticeKind.ROUND_RECORDED }
        assertEquals(setOf(3, 4), recorded.mapNotNull { it.registrationKey }.toSet().intersect(setOf(3, 4)))
        assertTrue(recorded.all { it.text == "“北川”在移动端将队列推进至位置 A2，系统已补记这份登记的游玩轮次。这份登记已回到队尾。" })
    }

    @Test
    fun onlyAnAccountThatTurnedTheSettingOffAsksAndAFixedPairAsksTogether() {
        val asking = profile("00000000-0000-0000-0000-000000000901", bound = true, allowed = false)
        val notBound = profile("00000000-0000-0000-0000-000000000902", bound = false, allowed = false)
        val allowing = profile("00000000-0000-0000-0000-000000000903", bound = true, allowed = true)
        val queue = MachineQueue(
            waiting = listOf(
                registration(1).copy(playerProfileId = asking.id, fixedPartnerKey = 2),
                registration(2).copy(playerProfileId = allowing.id, fixedPartnerKey = 1),
                registration(3).copy(playerProfileId = notBound.id),
                registration(4).copy(playerProfileId = allowing.id)
            )
        )
        val profiles = listOf(asking, notBound, allowing)
        assertEquals(listOf(asking.id), profilesAskingForConfirmation(queue, listOf(2), profiles).map { it.id })
        assertTrue(profilesAskingForConfirmation(queue, listOf(3, 4), profiles).isEmpty())

        // Either of the pair may confirm, so the request names both profiles, whichever
        // registration was pressed (contract 十, 十一; the server lets only those named confirm).
        assertEquals(listOf(allowing.id, asking.id), profileIdsThatMayConfirm(queue, listOf(2), profiles))
        assertEquals(listOf(asking.id, allowing.id), profileIdsThatMayConfirm(queue, listOf(1, 2), profiles))
        // Nobody asks: no request at all.
        assertTrue(profileIdsThatMayConfirm(queue, listOf(4), profiles).isEmpty())
        assertTrue(profileIdsThatMayConfirm(queue, listOf(3), profiles).isEmpty())

        // A fixed pair moves together after a confirmation; any other group is split up.
        assertFalse(wholePositionTransferNeedsSplit(queue, listOf(1, 2), profiles))
        assertTrue(wholePositionTransferNeedsSplit(queue, listOf(1, 3), profiles))
        assertFalse(wholePositionTransferNeedsSplit(queue, listOf(3, 4), profiles))
    }

    @Test
    fun theServersAnswersAreRead() {
        assertEquals(
            OperationConfirmationStart.NotRequired,
            parseOperationConfirmationStart(JSONObject("""{"status":"NOT_REQUIRED"}"""))
        )
        val pending = parseOperationConfirmationStart(
            JSONObject("""{"status":"PENDING","confirmation_id":"c1","link":"https://q.example.test/?operation_confirmation=t","expires_at":120000}""")
        ) as OperationConfirmationStart.Pending
        assertEquals("c1", pending.session.confirmationId)
        assertEquals(
            OperationConfirmationStart.Unavailable,
            parseOperationConfirmationStart(JSONObject("""{"status":"PENDING","confirmation_id":"c1","link":"javascript:x","expires_at":1}"""))
        )
        assertEquals(OperationConfirmationStatus.CONFIRMED, parseOperationConfirmationStatus(JSONObject("""{"status":"CONFIRMED"}""")))
        assertEquals("1 分 59 秒", operationConfirmationCountdown(expiresAtMillis = 120_000L, nowMillis = 1_000L))
        assertEquals("2 分钟", operationConfirmationCountdown(expiresAtMillis = 120_000L, nowMillis = 0L))
        assertEquals("59 秒", operationConfirmationCountdown(expiresAtMillis = 60_000L, nowMillis = 1_000L))
        assertEquals("0 秒", operationConfirmationCountdown(expiresAtMillis = 120_000L, nowMillis = 200_000L))
        assertEquals(
            "“Rin”未允许现场终端直接操作这份登记。请本人使用手机扫描二维码确认。",
            operationConfirmationIntro("“Rin”", "退出排队")
        )
        assertEquals("二维码已过期。请关闭后重新点按“退出排队”。", operationConfirmationExpiredLine("退出排队"))
    }

    @Test
    fun editingALockedProfileAsksForAConfirmationOfThatProfileAlone() {
        // 1.4.2 (maintainer 2026-12-16): 允许现场终端编辑资料 off asks for 扫码认证 instead of a lock.
        val locked = profile("00000000-0000-0000-0000-000000000911", bound = true, allowed = true)
            .copy(terminalEditingAllowed = false)
        assertTrue(locked.requiresEditingConfirmation)
        assertFalse(locked.copy(terminalEditingAllowed = true).requiresEditingConfirmation)
        // Unbound: always the terminal's to edit, whatever the copy says.
        assertFalse(locked.copy(webAccountBound = false).requiresEditingConfirmation)

        val json = OperationConfirmationRequest(
            requestId = "00000000-0000-0000-0000-000000000801",
            queueId = "00000000-0000-0000-0000-000000000001",
            machineId = null,
            registrationIds = emptyList(),
            profileIds = listOf(locked.id),
            operation = ConfirmedOperation.EDIT_PROFILE,
            displayName = "Rin",
            positionLabel = "星海游戏厅·现场终端",
            operationLabel = PROFILE_EDIT_OPERATION_LABEL
        ).toJson()
        // No machine and no registration: the server refuses a profile edit that names either.
        assertFalse(json.has("machine_id"))
        assertEquals(0, json.getJSONArray("registration_ids").length())
        assertEquals("EDIT_PROFILE", json.getString("operation"))
        assertEquals("编辑玩家资料", json.getString("operation_label"))
        assertEquals(
            "“Rin”未允许现场终端编辑这份玩家资料。请本人使用手机扫描二维码确认。",
            profileEditConfirmationIntro("Rin")
        )
    }

    @Test
    fun theLogNamesThePlayerAsALink() {
        val entry = AuditLogEntry(
            id = "e1",
            timestampMillis = 1_000L,
            category = AuditLogCategory.MACHINE_A,
            title = "登记已移除",
            detail = "“甲”的登记已移除。由“北川”操作。",
            source = AuditLogSource.MOBILE_APP,
            actorProfileId = "00000000-0000-0000-0000-000000000901",
            actorName = "北川"
        )
        var opened: String? = null
        val text = auditLogDetailWithActorLink(entry) { opened = it }
        assertEquals(entry.detail, text.text)
        val links = text.getLinkAnnotations(0, text.length)
        assertEquals(1, links.size)
        assertEquals("北川", text.text.substring(links.single().start, links.single().end))
        assertEquals(entry.detail, auditLogDetailWithActorLink(entry.copy(actorProfileId = null)) { opened = it }.text)
        assertTrue(auditLogDetailWithActorLink(entry, null).getLinkAnnotations(0, entry.detail.length).isEmpty())
    }

    @Test
    fun aRemovalOnTheTerminalNamesItsOperatorWithALinkToTheirProfile() {
        // Maintainer 2026-12-15: 现场其他玩家 is chosen in the player library, and the log links the
        // name to that profile as a remote player operation does.
        val kai = registration(1, "Kai").copy(playerProfileId = "00000000-0000-0000-0000-000000000101")
        val guest = registration(2, "临时玩家")
        val beiChuan = PlayerProfile(
            id = "00000000-0000-0000-0000-000000000901",
            nickname = "北川",
            gender = PlayerGender.UNDISCLOSED,
            defaultPreference = ProfilePlayPreference.SOLO
        )
        val other = removalOperatorFor(beiChuan, listOf(kai, guest))
        assertEquals(RemovalOperator.OtherPlayer(beiChuan.id, "北川"), other)
        assertEquals("由“北川”操作。" to AuditLogActor(beiChuan.id, "北川"), removalOperatorNote(other, listOf(kai, guest)))
        // Kai's own profile picked in the library is Kai's registration, not another player.
        val ownProfile = beiChuan.copy(id = kai.playerProfileId!!, nickname = "Kai 的资料")
        assertEquals(RemovalOperator.OwnRegistration(1), removalOperatorFor(ownProfile, listOf(kai, guest)))
        assertEquals(
            "由“Kai”操作。" to AuditLogActor(kai.playerProfileId!!, "Kai"),
            removalOperatorNote(RemovalOperator.OwnRegistration(1), listOf(kai, guest))
        )
        // A temporary registration has no profile to open.
        assertEquals("由“临时玩家”操作。" to null, removalOperatorNote(RemovalOperator.OwnRegistration(2), listOf(kai, guest)))
        // Two registrations are listed by nickname (maintainer, 2026-12-22), one is 玩家本人.
        val choices = removalOperatorChoices(listOf(kai, guest), single = "单", other = null)
        assertEquals(listOf("Kai", "临时玩家", "现场其他玩家"), choices.map { it.title })
        assertEquals(listOf("由这名玩家本人操作。", "由这名玩家本人操作。"), choices.take(2).map { it.description })
        assertEquals(RemovalOperator.OwnRegistration(2), removalOperatorOfChoice(choices[1].key, listOf(kai, guest)))
        assertEquals(choices[1].key, removalOperatorChoiceKey(RemovalOperator.OwnRegistration(2)))
        assertEquals(listOf("玩家本人", "现场其他玩家"), removalOperatorChoices(listOf(kai), single = "单", other = null).map { it.title })

        val entry = AuditLogEntry(
            id = "e2",
            timestampMillis = 1_000L,
            category = AuditLogCategory.MACHINE_A,
            title = "登记已移除",
            detail = "“甲”的登记已移除。",
            source = AuditLogSource.ON_SITE_TERMINAL
        )
        val noted = listOf(entry).withOperatorNote("由“北川”操作。", null, AuditLogActor(beiChuan.id, "北川")).single()
        assertEquals("“甲”的登记已移除。由“北川”操作。", noted.detail)
        assertEquals(beiChuan.id, noted.actorProfileId)
        assertEquals("北川", noted.actorName)
        // 由“X”本人操作。 links the name too.
        val own = listOf(entry).withOperatorNote("由“Kai”本人操作。", null, kai.auditActor()).single()
        val text = auditLogDetailWithActorLink(own) {}
        val link = text.getLinkAnnotations(0, text.length).single()
        assertEquals("Kai", text.text.substring(link.start, link.end))
        // An outcome keeps no operator.
        val outcome = listOf(entry.copy(parentId = "e1")).withOperatorNote("由“北川”操作。", null, AuditLogActor(beiChuan.id, "北川")).single()
        assertEquals(null, outcome.actorProfileId)
    }

    private fun profile(id: String, bound: Boolean, allowed: Boolean) = PlayerProfile(
        id = id,
        nickname = "资料-$id".takeLast(6),
        gender = PlayerGender.UNDISCLOSED,
        defaultPreference = ProfilePlayPreference.OPEN_TO_JOIN,
        qqNumber = "12345678",
        webAccountBound = bound,
        terminalOperationAllowed = allowed,
        createdAtMillis = 500L,
        updatedAtMillis = 500L
    )
}
