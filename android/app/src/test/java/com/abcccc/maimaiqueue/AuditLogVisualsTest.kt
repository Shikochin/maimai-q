package com.abcccc.maimaiqueue

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The visual log (docs/plans/log-visualisation-2026-12.md): operations, name tiles, diagrams. */
class AuditLogVisualsTest {
    private fun registration(
        key: Int,
        name: String,
        preference: PlayPreference = PlayPreference.SOLO
    ) = Registration(key = key, displayId = name, preference = preference, createdAtMillis = 100L + key)

    private val machineNames = mapOf("A" to "左侧·机台 A", "B" to "右侧·机台 B")

    private fun visuals(
        entries: List<AuditLogEntry>,
        before: Map<String, MachineQueue>,
        after: Map<String, MachineQueue>
    ) = withAuditLogVisuals(entries, before, after) { machineNames.getValue(it) }

    @Test
    fun titlesOperationsAndGroupsMatchTheServer() {
        // The same table as cloud-server (test_log_titles_and_groups_match_the_terminal).
        val fixtures = org.json.JSONArray(
            checkNotNull(javaClass.getResource("/log-title-fixtures.json")) { "fixtures missing" }.readText()
        )
        val mismatches = mutableListOf<String>()
        for (index in 0 until fixtures.length()) {
            val case = fixtures.getJSONObject(index)
            val title = case.getString("title")
            val machine = case.optString("machine_name").takeIf { !case.isNull("machine_name") }
            val kind = case.optString("kind").takeIf { !case.isNull("kind") }
            val shown = shownAuditLogTitle(title, machine)
            val operation = auditLogOperation(title)
            val group = auditLogGroup(null, title, playerProfileRecord = kind == "PLAYER_PROFILE")
            if (shown != case.getString("shown")) mismatches += "$title: shown $shown"
            if (operation != case.getString("operation")) mismatches += "$title: operation $operation"
            if (group.name != case.getString("group")) mismatches += "$title: group ${group.name}"
            // An entry that still carries an operation (an undo keeps the one it undid).
            case.optString("stored_operation").takeIf { it.isNotEmpty() }?.let { stored ->
                val storedGroup = auditLogGroup(stored, title, kind == "PLAYER_PROFILE")
                if (storedGroup.name != case.getString("group")) mismatches += "$title: group with $stored ${storedGroup.name}"
            }
        }
        assertTrue(mismatches.joinToString("\n"), mismatches.isEmpty())
    }

    @Test
    fun entriesAreWrittenInTheWordsOf140AndKeepTheirFeedback() {
        val entry = createAuditLogEntry(AuditLogCategory.MACHINE_A, "左侧·机台 A 的本轮已结束", "“北川”的本轮已结束。")
        assertEquals("结束本轮", entry.title)
        assertEquals("左侧·机台 A 的本轮已结束", entry.feedbackTitle)
        assertEquals(AuditLogOperation.END_ROUND, entry.operation)
        // Read back from the store: the words of 1.4.0, without a feedback title.
        val stored = deserializeAuditLogs(
            serializeAuditLogs(listOf(entry.copy(title = "登记将暂缓一次", operation = null)))
        ).single()
        assertEquals("暂缓一次", stored.title)
        assertNull(stored.feedbackTitle)
        assertEquals(AuditLogGroup.POSTPONE_NO_SHOW, stored.group)
    }

    @Test
    fun sourceFiltersMergeManagementAndOlderScanJoins() {
        assertTrue(auditLogSourceMatches(AuditLogSource.MANAGEMENT_WEB, AuditLogSource.MANAGEMENT_APP))
        assertTrue(auditLogSourceMatches(AuditLogSource.MOBILE_DEVICE, AuditLogSource.MOBILE_APP))
        assertTrue(auditLogSourceMatches(AuditLogSource.MOBILE_DEVICE, AuditLogSource.WEBSITE_REMOTE))
        assertTrue(!auditLogSourceMatches(AuditLogSource.QQ_BOT, AuditLogSource.ON_SITE_TERMINAL))
        assertTrue(auditLogSourceMatches(AuditLogSource.QQ_BOT, null))
        assertEquals("管理端", auditLogSourceLabel(AuditLogSource.MANAGEMENT_WEB))
        assertEquals("系统", auditLogSourceLabel(AuditLogSource.SYSTEM_AUTOMATIC))
        assertEquals("移动设备", auditLogSourceLabel(AuditLogSource.MOBILE_DEVICE))
        // 网页端 and 移动端 are one 移动设备 in the filter and a row, not in an opened entry (1.4.1).
        assertEquals(
            listOf("现场终端", "移动设备", "管理端", "系统"),
            AUDIT_LOG_SOURCE_FILTERS.map(::auditLogSourceLabel)
        )
        listOf(AuditLogSource.MOBILE_APP, AuditLogSource.WEBSITE_REMOTE, AuditLogSource.MOBILE_DEVICE).forEach {
            assertTrue(auditLogSourceMatches(it, AuditLogSource.MOBILE_DEVICE))
            assertEquals("移动设备", auditLogSourceRowLabel(it))
        }
        assertTrue(!auditLogSourceMatches(AuditLogSource.MANAGEMENT_APP, AuditLogSource.MOBILE_DEVICE))
        assertEquals("网页端", auditLogSourceLabel(AuditLogSource.WEBSITE_REMOTE))
        assertEquals("移动端", auditLogSourceLabel(AuditLogSource.MOBILE_APP))
        assertEquals("管理端", auditLogSourceRowLabel(AuditLogSource.MANAGEMENT_WEB))
        assertEquals(listOf("现场终端", "移动设备", "管理端", "系统"), LOG_SOURCE_FILTER_OPTIONS.map { it.label })
        assertTrue(logSourceMatches("WEBSITE_REMOTE", "MOBILE_DEVICE"))
        assertEquals("移动设备", logSourceRowWord("MOBILE_APP"))
        assertEquals("移动端", logSourceWord("MOBILE_APP"))
    }

    @Test
    fun lastJoinedQueueLineCountsBackFromNow() {
        val zone = java.time.ZoneId.of("Asia/Shanghai")
        val now = java.time.ZonedDateTime.of(2026, 12, 15, 21, 0, 0, 0, zone).toInstant().toEpochMilli()
        fun at(month: Int, day: Int, hour: Int, minute: Int = 0, year: Int = 2026) =
            java.time.ZonedDateTime.of(year, month, day, hour, minute, 0, 0, zone).toInstant().toEpochMilli()
        assertEquals("尚未加入排队", lastJoinedQueueLine(null, now, zone))
        assertEquals("上次加入排队：刚刚", lastJoinedQueueLine(now - 30_000L, now, zone))
        assertEquals("上次加入排队：3 分钟前", lastJoinedQueueLine(at(12, 15, 20, 57), now, zone))
        assertEquals("上次加入排队：2 小时前", lastJoinedQueueLine(at(12, 15, 18, 30), now, zone))
        assertEquals("上次加入排队：昨天", lastJoinedQueueLine(at(12, 14, 10), now, zone))
        assertEquals("上次加入排队：6 天前", lastJoinedQueueLine(at(12, 9, 10), now, zone))
        assertEquals("上次加入排队：11 月 2 日", lastJoinedQueueLine(at(11, 2, 10), now, zone))
        assertEquals("上次加入排队：2025 年 11 月 2 日", lastJoinedQueueLine(at(11, 2, 10, year = 2025), now, zone))
    }

    @Test
    fun titlesMapToTheOperationOfTheirIcon() {
        assertEquals(AuditLogOperation.END_ROUND, auditLogOperation("本轮已结束"))
        assertEquals(AuditLogOperation.END_ROUND, auditLogOperation("左侧·机台 A 的本轮已结束"))
        assertEquals(AuditLogOperation.NO_SHOW, auditLogOperation("右侧·机台 B：未到场，已移至队尾"))
        assertEquals(AuditLogOperation.POSTPONE, auditLogOperation("登记将暂缓一次"))
        assertEquals(AuditLogOperation.POSTPONE, auditLogOperation("暂时离开，已轮空 2 次"))
        assertEquals(AuditLogOperation.TRANSFER, auditLogOperation("登记已转至 右侧·机台 B"))
        assertEquals(AuditLogOperation.REMOVE_REGISTRATION, auditLogOperation("未签到登记已自动移除"))
        assertEquals(AuditLogOperation.ADVANCE_TO_POSITION, auditLogOperation("指定等待位置已进入游玩位置"))
        assertEquals(AuditLogOperation.REGISTRATION_ADDED, auditLogOperation("登记已创建"))
        assertEquals(AuditLogOperation.OTHER, auditLogOperation("左侧·机台 A 已停止使用"))
        // Every iconed operation is the name of an operation icon.
        listOf(
            AuditLogOperation.END_ROUND, AuditLogOperation.ENTER_PLAYING, AuditLogOperation.CHECK_IN,
            AuditLogOperation.POSTPONE, AuditLogOperation.TRANSFER, AuditLogOperation.CHANGE_PREFERENCE,
            AuditLogOperation.FORM_PAIR, AuditLogOperation.DISSOLVE_PAIR, AuditLogOperation.LEAVE_QUEUE,
            AuditLogOperation.REMOVE_REGISTRATION, AuditLogOperation.NO_SHOW,
            AuditLogOperation.RETURN_TO_WAITING, AuditLogOperation.MOVE_INTO_PLAYING,
            AuditLogOperation.ADVANCE_TO_POSITION
        ).forEach { operation ->
            assertTrue(operation, OperationIcon.entries.any { it.name == operation })
        }
    }

    @Test
    fun titlesNoLongerNameTheMachine() {
        assertEquals("本轮已结束", auditLogTitleWithoutMachine("左侧·机台 A 的本轮已结束", "左侧·机台 A"))
        assertEquals("未到场，已移至队尾", auditLogTitleWithoutMachine("右侧 · 机台 B：未到场，已移至队尾", "右侧·机台 B"))
        assertEquals("左侧·机台 A 已停止使用", auditLogTitleWithoutMachine("左侧·机台 A 已停止使用", "左侧·机台 A"))
        val before = MachineQueue(waiting = listOf(registration(1, "小林")))
        val after = MachineQueue(waiting = listOf(registration(1, "小林").copy(absenceStatus = QueueAbsenceStatus.DEFER_ONE_ROUND)))
        val entry = createQueueAuditLog(AuditLogCategory.MACHINE_A, "左侧·机台 A", before, after)!!
        assertEquals("暂缓一次", entry.title)
        assertEquals(AuditLogOperation.POSTPONE, entry.operation)
        val cancelled = createQueueAuditLog(AuditLogCategory.MACHINE_A, "左侧·机台 A", after, before)!!
        assertEquals("取消暂缓一次", cancelled.title)
        val ended = createQueueAuditLog(
            AuditLogCategory.MACHINE_A,
            "左侧·机台 A",
            MachineQueue(playing = listOf(registration(1, "小林"))),
            MachineQueue(),
            titleOverride = "左侧·机台 A 的本轮已结束"
        )!!
        assertEquals("结束本轮", ended.title)
        assertEquals(AuditLogOperation.END_ROUND, ended.operation)
    }

    @Test
    fun endingARoundDrawsTheNewPlayerAndTheOneWhoLeft() {
        val first = registration(1, "机台甲玩家")
        val next = registration(2, "公开昵称")
        val rin = registration(3, "Rin").copy(fixedPartnerKey = 4)
        val mika = registration(4, "Mika").copy(fixedPartnerKey = 3)
        val before = MachineQueue(playing = listOf(first), waiting = listOf(next, rin, mika))
        val after = MachineQueue(playing = listOf(next), waiting = listOf(rin, mika))
        val entry = createQueueAuditLog(
            AuditLogCategory.MACHINE_A, "左侧·机台 A", before, after, titleOverride = "本轮已结束"
        )!!
        val visual = visuals(listOf(entry), mapOf("A" to before), mapOf("A" to after)).single()

        assertEquals(
            listOf(
                AuditLogSubject(listOf(1), listOf("机台甲玩家"), AuditSubjectOutcome.ENDED),
                AuditLogSubject(listOf(2), listOf("公开昵称"), AuditSubjectOutcome.PLAYING)
            ),
            visual.subjects
        )
        val machine = visual.layout!!.machines.single()
        assertEquals("左侧·机台 A", machine.name)
        val playing = machine.positions[0]
        assertEquals("游玩位置 A", playing.label)
        assertTrue(playing.playing)
        assertEquals("原 A1", playing.previous)
        assertEquals("单人游玩", playing.tiles.single().state)
        assertTrue(playing.tiles.single().involved)
        // The pair moved up with everybody else: it is not concerned, so no 原 A2.
        val pair = machine.positions[1]
        assertEquals("位置 A1", pair.label)
        assertNull(pair.previous)
        assertEquals(listOf("固定组合", "固定组合"), pair.tiles.map { it.state })
        assertEquals(listOf(false, false), pair.tiles.map { it.involved })
        val departed = machine.positions.last()
        assertTrue(departed.departed)
        assertEquals("原游玩位置 A", departed.label)
        assertEquals("本轮已结束", departed.tiles.single().state)
        assertEquals(AuditLayoutTone.ENDED, departed.tiles.single().tone)
    }

    @Test
    fun aPlayerWhoGoesBackToTheEndIsConcernedButThoseWhoMovedUpAreNot() {
        // 确认结束本轮并开始下一轮: Mika goes to the end, the pair in A2 plays, the online
        // registration in A1 that has not checked in is skipped to the end; 月亮 only moves up.
        val mika = registration(1, "Mika")
        val yuki = registration(2, "Yuki").copy(requiresOnSiteCheckIn = true)
        val salt = registration(3, "迷路的海盐", PlayPreference.OPEN_TO_JOIN)
        val penguin = registration(4, "晚睡的企鹅", PlayPreference.OPEN_TO_JOIN)
        val moon = registration(5, "幸运的月亮", PlayPreference.OPEN_TO_JOIN)
        val before = MachineQueue(playing = listOf(mika), waiting = listOf(yuki, salt, penguin, moon))
        val after = MachineQueue(playing = listOf(salt, penguin), waiting = listOf(moon, mika, yuki))
        val entry = createQueueAuditLog(
            AuditLogCategory.MACHINE_A, "左侧·机台 A", before, after, titleOverride = "本轮已结束"
        )!!
        // The log itself still names everybody, so each one's 查看日志 keeps the entry.
        assertTrue(5 in entry.affectedRegistrationKeys)
        val visual = visuals(listOf(entry), mapOf("A" to before), mapOf("A" to after)).single()

        assertEquals(setOf("Mika", "Yuki", "迷路的海盐", "晚睡的企鹅"), visual.subjects.flatMap { it.names }.toSet())
        val tiles = visual.layout!!.machines.single().positions.flatMap { it.tiles }.associateBy { it.name }
        assertTrue(!tiles.getValue("幸运的月亮").involved)
        assertTrue(tiles.getValue("Mika").involved)
        assertNull(visual.layout!!.machines.single().positions[1].previous)
        assertEquals(setOf(5), auditShiftedOnlyKeys(mapOf("A" to before), mapOf("A" to after)))
        // The pair goes back to the end in the next round: Yuki only moves up.
        val next = MachineQueue(playing = listOf(moon), waiting = listOf(mika, yuki, salt, penguin))
        assertEquals(setOf(1, 2), auditShiftedOnlyKeys(mapOf("A" to after), mapOf("A" to next)))
        // Of two that swapped places the one passed is concerned.
        val a = registration(6, "甲")
        val b = registration(7, "乙")
        val swapBefore = mapOf("A" to MachineQueue(waiting = listOf(a, b)))
        val swapAfter = mapOf("A" to MachineQueue(waiting = listOf(b, a)))
        assertEquals(setOf(7), auditShiftedOnlyKeys(swapBefore, swapAfter))
        // A reorder by hand counts every changed place.
        val reorder = createQueueAuditLog(AuditLogCategory.MACHINE_A, "左侧·机台 A", swapBefore.getValue("A"), swapAfter.getValue("A"))!!
        assertEquals(AuditLogOperation.QUEUE_REORDERED, reorder.operation)
        assertEquals(setOf("甲", "乙"), visuals(listOf(reorder), swapBefore, swapAfter).single().subjects.flatMap { it.names }.toSet())
    }

    @Test
    fun theQueueBackAfterARestartKeepsItsSentenceAndNobodyIsNew() {
        val kai = registration(1, "Kai")
        val yuki = registration(2, "Yuki").copy(requiresOnSiteCheckIn = true)
        val restored = MachineQueue(playing = listOf(kai), waiting = listOf(yuki))
        val entry = createAuditLogEntry(
            category = AuditLogCategory.SYSTEM,
            title = "上次队列已恢复",
            detail = "已恢复 左侧·机台 A 的 2 份登记。",
            publicEventType = PublicQueueEventType.QUEUE_RESTORED,
            affectedRegistrationKeys = listOf(1, 2)
        )
        val visual = visuals(listOf(entry), mapOf("A" to MachineQueue()), mapOf("A" to restored)).single()
        assertEquals(emptyList<AuditLogSubject>(), visual.subjects)
        val tiles = visual.layout!!.machines.single().positions.flatMap { it.tiles }
        assertEquals(listOf(AuditLayoutTone.NORMAL, AuditLayoutTone.PENDING_CHECK_IN), tiles.map { it.tone })
        assertTrue(tiles.all { it.involved })
    }

    @Test
    fun aTransferDrawsBothMachines() {
        val kai = registration(5, "Kai")
        val before = mapOf(
            "A" to MachineQueue(playing = listOf(registration(1, "甲")), waiting = listOf(registration(2, "乙"), kai)),
            "B" to MachineQueue(playing = listOf(registration(3, "丙")))
        )
        val after = mapOf(
            "A" to MachineQueue(playing = listOf(registration(1, "甲")), waiting = listOf(registration(2, "乙"))),
            "B" to MachineQueue(playing = listOf(registration(3, "丙")), waiting = listOf(kai))
        )
        val entry = createAuditLogEntry(
            category = AuditLogCategory.MACHINE_A,
            title = "登记已转至 右侧·机台 B",
            detail = "已将“Kai”从 左侧·机台 A 转至 右侧·机台 B 的队尾。",
            affectedRegistrationKeys = listOf(5)
        )
        val visual = visuals(listOf(entry), before, after).single()

        assertEquals(AuditLogOperation.TRANSFER, visual.operation)
        assertEquals(AuditSubjectOutcome.UNCHANGED, visual.subjects.single().outcome)
        val (origin, destination) = visual.layout!!.machines
        assertEquals("A", origin.machineId)
        val ghost = origin.positions.last()
        assertEquals("原 A2", ghost.label)
        assertEquals("已转至 右侧·机台 B", ghost.tiles.single().state)
        assertEquals("B", destination.machineId)
        assertEquals("位置 B1", destination.positions[1].label)
        assertEquals("原 A2", destination.positions[1].previous)
    }

    @Test
    fun outcomesGoUnderTheirOperationAndShareItsDiagram() {
        val first = registration(1, "机台甲玩家").copy(noShowCount = 1)
        val online = registration(2, "线上玩家").copy(requiresOnSiteCheckIn = true)
        val next = registration(3, "公开昵称")
        val before = MachineQueue(playing = listOf(first), waiting = listOf(online, next))
        val after = MachineQueue(playing = listOf(next))
        val entries = createQueueAuditLogs(
            category = AuditLogCategory.MACHINE_A,
            machineLabel = "左侧·机台 A",
            before = before,
            after = after,
            titleOverride = "本轮已结束",
            classifyAvailabilityOutcomes = true
        )
        val main = entries.single { it.parentId == null }
        assertEquals("结束本轮", main.title)
        val outcomes = entries.filter { it.parentId != null }
        assertTrue(outcomes.isNotEmpty())
        assertTrue(outcomes.all { it.parentId == main.id })
        assertTrue(outcomes.none { it.title.contains("机台 A") })

        val drawn = visuals(entries, mapOf("A" to before), mapOf("A" to after))
        assertTrue(drawn.single { it.parentId == null }.layout != null)
        assertTrue(drawn.filter { it.parentId != null }.all { it.layout == null })
        val removal = drawn.first { it.operation == AuditLogOperation.REMOVE_REGISTRATION }
        assertEquals(AuditSubjectOutcome.REMOVED, removal.subjects.single().outcome)
        // The diagram of the round's end also shows the registration removed with it.
        val ghosts = drawn.single { it.parentId == null }.layout!!.machines.single().positions.filter { it.departed }
        assertEquals(setOf("本轮已结束", "已移除"), ghosts.flatMap { it.tiles }.map { it.state }.toSet())
    }

    @Test
    fun aNoShowOfARegistrationThatWentBackToTheOtherMachineIsNotLoggedHere() {
        // Review 2026-12-16: one the system brought over from the other machine goes back there
        // without a no-show; this machine's log must not write a nameless 未到场.
        val playing = registration(1, "甲")
        val next = registration(2, "乙")
        val before = MachineQueue(playing = listOf(playing), waiting = listOf(next), playingStartedAtMillis = 1_000L)
        val after = MachineQueue(playing = listOf(next), waiting = emptyList(), playingStartedAtMillis = 2_000L)
        val entries = createQueueAuditLogs(
            category = AuditLogCategory.MACHINE_A,
            machineLabel = "左侧·机台 A",
            before = before.copy(playing = emptyList()),
            after = after,
            publicEventTypeOverride = PublicQueueEventType.NO_SHOW_MOVED_TO_TAIL,
            affectedRegistrationKeysOverride = setOf(9),
            classifyAvailabilityOutcomes = true,
            semanticAction = QueueAction.MarkNoShow("A", setOf(9), NoShowResolution.MOVE_TO_TAIL)
        )
        assertTrue(entries.isNotEmpty())
        assertTrue(entries.none { it.publicEventType == PublicQueueEventType.NO_SHOW_MOVED_TO_TAIL })
        assertTrue(entries.none { it.detail.contains("未到场") })
    }

    @Test
    fun everyOperationIsLoggedAsItselfNotAsWhatItsChangeLooksLike() {
        // Maintainer 2026-12-15: 补入至游玩位置 was logged as 更改游玩偏好, 撤回至等待顺序 as 进入游玩位置.
        val playing = registration(1, "甲")
        val waiting = registration(2, "乙", PlayPreference.OPEN_TO_JOIN)
        fun title(action: QueueAction, before: MachineQueue, after: MachineQueue) = createQueueAuditLogs(
            category = AuditLogCategory.MACHINE_A,
            machineLabel = "左侧·机台 A",
            before = before,
            after = after,
            classifyAvailabilityOutcomes = true,
            semanticAction = action
        ).single { it.parentId == null }.let { it.title to it.operation }

        val oneWaiting = MachineQueue(playing = listOf(playing), waiting = listOf(waiting), playingStartedAtMillis = 1_000L)
        assertEquals(
            "补入至游玩位置" to AuditLogOperation.MOVE_INTO_PLAYING,
            title(
                QueueAction.MoveWaitingRegistrationIntoCurrentRound("A", 2),
                oneWaiting,
                oneWaiting.copy(
                    playing = listOf(playing.copy(preference = PlayPreference.OPEN_TO_JOIN), waiting),
                    waiting = emptyList()
                )
            )
        )
        assertEquals(
            "撤回至等待顺序" to AuditLogOperation.RETURN_TO_WAITING,
            title(
                QueueAction.ReturnPlayingToWaitingFront("A", setOf(1)),
                oneWaiting,
                oneWaiting.copy(playing = emptyList(), waiting = listOf(playing, waiting), playingStartedAtMillis = null)
            )
        )
        assertEquals(
            "仅结束本轮" to AuditLogOperation.END_ROUND,
            title(
                QueueAction.EndRoundOnly("A"),
                oneWaiting,
                oneWaiting.copy(playing = emptyList(), waiting = listOf(waiting, playing), playingStartedAtMillis = null)
            )
        )
        assertEquals(
            "推进至指定等待位置" to AuditLogOperation.ADVANCE_TO_POSITION,
            title(
                QueueAction.AdvanceToWaitingPosition("A", setOf(2)),
                oneWaiting,
                oneWaiting.copy(playing = listOf(waiting), waiting = listOf(playing))
            )
        )
        // 解除固定组合 on the terminal is a preference change of one of the pair (review 2026-12-16).
        val pairFirst = registration(3, "丙", PlayPreference.OPEN_TO_JOIN).copy(fixedPartnerKey = 4)
        val pairSecond = registration(4, "丁", PlayPreference.OPEN_TO_JOIN).copy(fixedPartnerKey = 3)
        val pairWaiting = MachineQueue(playing = listOf(playing), waiting = listOf(pairFirst, pairSecond), playingStartedAtMillis = 1_000L)
        assertEquals(
            "解除固定组合" to AuditLogOperation.DISSOLVE_PAIR,
            title(
                QueueAction.ChangePreference("A", 3, PlayPreference.OPEN_TO_JOIN),
                pairWaiting,
                pairWaiting.copy(waiting = listOf(pairFirst.copy(fixedPartnerKey = null), pairSecond.copy(fixedPartnerKey = null)))
            )
        )
        assertEquals("解除固定组合", shownAuditLogTitle("固定组合已解除"))
        // A preference change of a registration without a partner stays 更改游玩偏好.
        assertEquals(
            "更改游玩偏好" to AuditLogOperation.CHANGE_PREFERENCE,
            title(
                QueueAction.ChangePreference("A", 2, PlayPreference.SOLO),
                oneWaiting,
                oneWaiting.copy(waiting = listOf(waiting.copy(preference = PlayPreference.SOLO)))
            )
        )
        // Without an operation, the change still names itself.
        assertEquals(
            "进入游玩位置",
            createQueueAuditLogs(
                category = AuditLogCategory.MACHINE_A,
                machineLabel = "左侧·机台 A",
                before = MachineQueue(waiting = listOf(waiting)),
                after = MachineQueue(playing = listOf(waiting))
            ).single().title
        )
    }

    @Test
    fun aNoShowMovedToTheTailIsRed() {
        val north = registration(7, "北川")
        val sample = registration(8, "示例玩家", PlayPreference.OPEN_TO_JOIN)
        val before = MachineQueue(playing = listOf(registration(6, "第二位玩家")), waiting = listOf(north, sample))
        val moved = north.copy(noShowCount = 1)
        val after = before.copy(waiting = listOf(sample, moved))
        val entry = createQueueAuditLogs(
            category = AuditLogCategory.MACHINE_B,
            machineLabel = "右侧·机台 B",
            before = before,
            after = after,
            publicEventTypeOverride = PublicQueueEventType.NO_SHOW_MOVED_TO_TAIL,
            affectedRegistrationKeysOverride = listOf(7)
        ).first()
        assertEquals("记录未到场并移至队尾", entry.title)
        val visual = visuals(listOf(entry), mapOf("B" to before), mapOf("B" to after)).single()
        assertEquals(AuditSubjectOutcome.NO_SHOW, visual.subjects.single().outcome)
        val tile = visual.layout!!.machines.single().positions.last()
        assertEquals("位置 B2", tile.label)
        assertEquals("原 B1", tile.previous)
        assertEquals("未到场 1 次", tile.tiles.single().state)
        assertEquals(AuditLayoutTone.NO_SHOW, tile.tiles.single().tone)
    }

    @Test
    fun aFixedPairIsOneTileAndNewRegistrationsAreGreenOrCyan() {
        val rin = registration(3, "Rin")
        val mika = registration(4, "Mika")
        val pairedAfter = MachineQueue(waiting = listOf(rin.copy(fixedPartnerKey = 4), mika.copy(fixedPartnerKey = 3)))
        val pair = createAuditLogEntry(
            category = AuditLogCategory.MACHINE_A,
            title = "固定组合已建立",
            detail = "“Rin”已与“Mika”组成固定组合。",
            affectedRegistrationKeys = listOf(3, 4)
        )
        val drawnPair = visuals(listOf(pair), mapOf("A" to MachineQueue(waiting = listOf(rin, mika))), mapOf("A" to pairedAfter)).single()
        assertEquals(listOf(AuditLogSubject(listOf(3, 4), listOf("Rin", "Mika"), AuditSubjectOutcome.UNCHANGED)), drawnPair.subjects)

        val kai = registration(5, "Kai")
        val online = registration(6, "线上玩家").copy(requiresOnSiteCheckIn = true)
        val added = createQueueAuditLog(AuditLogCategory.MACHINE_A, "左侧·机台 A", MachineQueue(), MachineQueue(waiting = listOf(kai, online)))!!
        val drawnAdded = visuals(listOf(added), mapOf("A" to MachineQueue()), mapOf("A" to MachineQueue(waiting = listOf(kai, online)))).single()
        assertEquals(
            listOf(AuditSubjectOutcome.NEW, AuditSubjectOutcome.PENDING_CHECK_IN),
            drawnAdded.subjects.map { it.outcome }
        )
        val tiles = drawnAdded.layout!!.machines.single().positions.flatMap { it.tiles }
        assertEquals(AuditLayoutTone.NEW, tiles.first { it.name == "Kai" }.tone)
        assertEquals("线上登记·待签到", tiles.first { it.name == "线上玩家" }.state)
        // No registration in the playing position: the position is drawn empty.
        assertTrue(drawnAdded.layout!!.machines.single().positions.first().tiles.isEmpty())
    }

    @Test
    fun entriesWithoutRegistrationsGetNoDiagram() {
        val entry = createAuditLogEntry(AuditLogCategory.SYSTEM, "登记排队已重新开启", "已开启登记排队。")
        val drawn = visuals(listOf(entry), emptyMap(), emptyMap()).single()
        assertEquals(emptyList<AuditLogSubject>(), drawn.subjects)
        assertNull(drawn.layout)
    }

    @Test
    fun theVisualLogIsKeptAndUploadedWithPublicIds() {
        val kai = registration(5, "Kai")
        val entry = createQueueAuditLog(AuditLogCategory.MACHINE_A, "左侧·机台 A", MachineQueue(), MachineQueue(waiting = listOf(kai)))!!
            .copy(queueId = "11111111-1111-1111-1111-111111111111")
        val drawn = visuals(listOf(entry), mapOf("A" to MachineQueue()), mapOf("A" to MachineQueue(waiting = listOf(kai)))).single()
        val kept = deserializeAuditLogs(serializeAuditLogs(listOf(drawn))).single()
        assertEquals(drawn.operation, kept.operation)
        assertEquals(drawn.subjects, kept.subjects)
        assertEquals(drawn.layout, kept.layout)

        val uploaded = buildPublicQueueEvent(
            "11111111-1111-1111-1111-111111111111", drawn, QueuePublicDisplaySettings(), CURRENT_SCHEMA_VERSION, includeLayout = true
        )
        val publicId = publicRegistrationId("11111111-1111-1111-1111-111111111111", 5)
        assertEquals("REGISTRATION_ADDED", uploaded.getString("operation"))
        assertEquals(publicId, uploaded.getJSONArray("subjects").getJSONObject(0).getJSONArray("registration_ids").getString(0))
        val tile = uploaded.getJSONObject("layout").getJSONArray("machines").getJSONObject(0)
            .getJSONArray("positions").getJSONObject(1).getJSONArray("tiles").getJSONObject(0)
        assertEquals(publicId, tile.getString("registration_id"))
        assertEquals("NEW", tile.getString("tone"))
        // Without includeLayout the diagram stays at home.
        assertTrue(!buildPublicQueueEvent("11111111-1111-1111-1111-111111111111", drawn, QueuePublicDisplaySettings(), CURRENT_SCHEMA_VERSION).has("layout"))
    }

    @Test
    fun rowsGoUnderTheirOperationAndDaysAreNamed() {
        val zone = java.time.ZoneId.of("Asia/Shanghai")
        // 2026-12-13 (a Sunday) 22:42 in Shanghai.
        val now = java.time.ZonedDateTime.of(2026, 12, 13, 22, 42, 0, 0, zone).toInstant().toEpochMilli()
        fun at(day: Int, hour: Int, minute: Int, year: Int = 2026) =
            java.time.ZonedDateTime.of(year, 12, day, hour, minute, 0, 0, zone).toInstant().toEpochMilli()
        assertEquals("今天", auditLogDayLabel(at(13, 0, 0), now, zone))
        assertEquals("昨天", auditLogDayLabel(at(12, 23, 59), now, zone))
        assertEquals("12 月 11 日 周五", auditLogDayLabel(at(11, 21, 12), now, zone))
        assertEquals("2025 年 12 月 31 日 周三", auditLogDayLabel(at(31, 23, 59, year = 2025), now, zone))
        assertEquals("22:07", auditLogClockText(at(13, 22, 7), zone))
        assertEquals("今天 22:42", auditLogEntryTimeText(now, now, zone))
        assertEquals("12 月 11 日 21:12", auditLogEntryTimeText(at(11, 21, 12), now, zone))

        fun entry(id: String, parent: String? = null) = createAuditLogEntry(AuditLogCategory.MACHINE_A, "本轮已结束", "")
            .copy(id = id, parentId = parent)
        val rows = nestAuditLogEntries(listOf(entry("c", parent = "m"), entry("m"), entry("x", parent = "gone"), entry("self", parent = "self")))
        assertEquals(listOf("m", "x", "self"), rows.map { it.entry.id })
        assertEquals(listOf("c"), rows.first().outcomes.map { it.id })
    }

    @Test
    fun anOutcomeShowsItsOperationsDiagramAndOnlyOldEntriesSayTheyKeptNone() {
        val layout = AuditLogLayout(listOf(AuditLayoutMachine("A", "左侧·机台 A", listOf(AuditLayoutPosition("游玩位置 A", emptyList(), playing = true)))))
        val main = createAuditLogEntry(AuditLogCategory.MACHINE_A, "本轮已结束", "").copy(id = "m", layout = layout)
        val outcome = createAuditLogEntry(AuditLogCategory.MACHINE_A, "未到场记录已清除", "").copy(id = "c", parentId = "m")
        assertEquals(layout, auditLogDetailLayout(outcome, listOf(outcome, main)))
        assertNull(auditLogDetailLayout(outcome, listOf(outcome)))
        val drawn = layout.diagramMachines().single()
        assertEquals("左侧·机台 A", drawn.name)
        assertTrue(drawn.positions.single().playing)
        // Before 1.4.0 an entry had no operation; one with registrations kept no positions.
        val old = main.copy(operation = null, layout = null, affectedRegistrationKeys = listOf(3))
        assertTrue(auditLogKeptNoPositions(old))
        assertTrue(!auditLogKeptNoPositions(main.copy(affectedRegistrationKeys = listOf(3))))
        assertTrue(!auditLogKeptNoPositions(old.copy(affectedRegistrationKeys = emptyList())))
        // An entry of the whole venue says nothing either way (已开始新的队列 names what it did not load).
        assertTrue(!auditLogKeptNoPositions(old.copy(category = AuditLogCategory.SYSTEM)))
        assertEquals(OperationIcon.END_ROUND, auditLogIcon(main))
        // Every way of joining shows the plus of 加入排队 (maintainer 2026-12-16).
        assertEquals(OperationIcon.JOIN_QUEUE, auditLogIcon(createAuditLogEntry(AuditLogCategory.MACHINE_A, "登记已创建", "")))
        assertEquals(OperationIcon.JOIN_QUEUE, auditLogIcon(createAuditLogEntry(AuditLogCategory.MACHINE_A, "线上登记已创建", "")))
        assertEquals(OperationIcon.JOIN_QUEUE, auditLogIcon(createAuditLogEntry(AuditLogCategory.MACHINE_A, "批量登记已创建", "")))
        // An entry written before 1.4.0 kept no operation: its title gives the icon (2026-12-22).
        assertEquals(OperationIcon.END_ROUND, auditLogIcon(old))
        assertEquals(OperationIcon.JOIN_QUEUE, auditLogIcon(old.copy(title = "加入排队")))
        assertEquals(OperationIcon.TRANSFER, auditLogIcon(old.copy(title = "转至 右侧·机台 B")))
        assertNull(auditLogIcon(old.copy(title = "恢复上次队列")))
    }
}
