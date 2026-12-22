package com.abcccc.maimaiqueue.player.app.ui

import com.abcccc.maimaiqueue.phone.*

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.abcccc.maimaiqueue.AbsenceStatusBackground
import com.abcccc.maimaiqueue.AbsenceStatusColor
import com.abcccc.maimaiqueue.CardBackground
import com.abcccc.maimaiqueue.Destructive
import com.abcccc.maimaiqueue.DisabledBackground
import com.abcccc.maimaiqueue.FaintMarkColor
import com.abcccc.maimaiqueue.NoShowStatusColor
import com.abcccc.maimaiqueue.OnlineRegistrationStatusBackground
import com.abcccc.maimaiqueue.OnlineRegistrationStatusColor
import com.abcccc.maimaiqueue.OperationIcon
import com.abcccc.maimaiqueue.PlayingPositionBorderColor
import com.abcccc.maimaiqueue.PositionBackground
import com.abcccc.maimaiqueue.PrimaryText
import com.abcccc.maimaiqueue.SecondaryText
import com.abcccc.maimaiqueue.Separator
import com.abcccc.maimaiqueue.SoftBlue
import com.abcccc.maimaiqueue.SystemBlue
import com.abcccc.maimaiqueue.TertiaryText
import com.abcccc.maimaiqueue.Text
import com.abcccc.maimaiqueue.WarningText
import com.abcccc.maimaiqueue.player.AccountRegistration
import com.abcccc.maimaiqueue.player.MachineGroup
import com.abcccc.maimaiqueue.player.QueueActionMode
import com.abcccc.maimaiqueue.player.QueueActions
import com.abcccc.maimaiqueue.player.QueueMachine
import com.abcccc.maimaiqueue.player.PlayerQueueAccess
import com.abcccc.maimaiqueue.player.PlayerQueueActions
import com.abcccc.maimaiqueue.player.QueuePageState
import com.abcccc.maimaiqueue.player.QueueRegistration
import com.abcccc.maimaiqueue.player.QueueSnapshot
import com.abcccc.maimaiqueue.player.RegistrationLocation
import com.abcccc.maimaiqueue.player.RegistrationPlace
import com.abcccc.maimaiqueue.player.SelfState
import com.abcccc.maimaiqueue.player.WaitEstimateCopy
import com.abcccc.maimaiqueue.player.app.data.VenueScreenData

// 排队状态 (design 2.2 and 4.1–4.2, mockup Q1–Q1-g). Every word comes from the website's queue page
// through QueueSnapshot (queueSnapshot.js) or QueueActions (queueActionAvailability.js).

private val MineAbsenceBorder = Color(0xFFF2C98F)
private val MineOnlineBorder = Color(0xFF9ED8CF)
private val MinePlayingBackground = Color(0xFFF8FBFF)
private val RedSoftBackground = Color(0x13FF3B30)

/** What the tab shows, worked out from one reading (off the main thread in the caller). */
class QueueView(
    val data: VenueScreenData,
    val nowMillis: Long,
    val signedIn: Boolean,
    val venueName: String,
    /** 新登记预计等待 of each machine, from the snapshot (new_registration_estimated_wait_minutes). */
    val newRegistrationWaits: Map<String, Int?>,
    /**
     * The registrations are those of a profile kept on this phone without an account (1.4.0):
     * shown as a sign-in's, without the operations ([signedIn] is true then too).
     */
    val profileKept: Boolean = false
) {
    val snapshot = data.snapshot
    /**
     * The venue's name as the terminal's last upload gives it, as the website's heading reads it
     * from each snapshot; the name saved when the venue was added only until one is uploaded.
     */
    val headingVenueName: String = snapshot?.fields?.venue?.name?.takeIf(String::isNotEmpty) ?: venueName
    val state: QueuePageState? = snapshot?.let { QueueSnapshot.pageState(it, nowMillis, loading = false, loadError = data.loadError) }
    val machines: List<QueueMachine> = snapshot?.machines.orEmpty()
    val locations: List<RegistrationLocation> = QueueSnapshot.registrationLocations(machines)
    val namesById: Map<String, String> = QueueSnapshot.registrationNamesById(machines)
    private val ownIds = data.accountQueue?.registrations?.map { it.registrationId }.orEmpty()
    /** The player's own registrations, for the blue outline of their name tiles in a log. */
    val ownRegistrationIds: Set<String> = ownIds.toSet()
    val resolution = QueueSnapshot.accountSelfResolution(locations, ownIds)
    val ownRegistration: AccountRegistration? = data.accountQueue?.registrations?.singleOrNull()
    val selfState: SelfState? = state?.let {
        SelfState(
            location = resolution.location,
            identity = null,
            markedSelf = null,
            terminalOnline = it.terminalOnline,
            snapshotStale = it.snapshotStale,
            ambiguous = resolution.ambiguous,
            accountSessionActive = true,
            queueId = snapshot?.fields?.queueId,
            lastEvent = null,
            partnerText = QueueSnapshot.selfPartnerText(resolution.location),
            onlineCheckIn = it.onlineCheckIn,
            profileKept = profileKept
        )
    }

    /**
     * 玩家操作现场队列 (1.4.0): what the account's queue says of these operations; null where none
     * is offered (signed out, a kept profile, not queueing, switched off, an older terminal) or the
     * snapshot has no revision to send them against. Signed out or expired, the account's queue
     * read before still says what it said, until the next reading: not taken from it then.
     */
    val playerQueueAccess: PlayerQueueAccess? =
        if (!signedIn || data.sessionExpired || profileKept || data.queueRevision == null) null
        else data.accountQueue?.queue?.playerQueueActions

    /** The terminal is online by the snapshot and by the account's queue. */
    val operationsTerminalOnline: Boolean =
        state?.terminalOnline == true && (data.accountQueue?.queue?.terminalOnline ?: true)
}

@Composable
fun QueueStatusTab(
    view: QueueView,
    onSignIn: () -> Unit,
    onJoin: () -> Unit,
    onVenue: () -> Unit,
    onOwnAction: (QueueActionMode) -> Unit,
    onExplain: (String, String, OperationIcon) -> Unit,
    onOpenOwn: () -> Unit,
    onRegistration: (QueueMachine, QueueRegistration) -> Unit,
    onMachine: (QueueMachine) -> Unit,
    /** Q3: a position of [QueueMachine]; null is its playing position. */
    onPosition: (QueueMachine, Int?) -> Unit = { _, _ -> },
    selectedGroupId: String?,
    onSelectGroup: (String) -> Unit,
    /** 扫码签到 of a registration waiting for check-in (Q1-b): the camera. */
    onScanCheckIn: () -> Unit = {},
    /** 绑定玩家账户 of a kept profile's card (A2, A3): A5. */
    onKeptBinding: () -> Unit = {},
    /** 登录 of A7 and of a kept profile that ended otherwise. */
    onKeptEnded: () -> Unit = {},
    /** 结束本轮 on 我的排队 while the player's registration plays (P1); null where not offered. */
    ownEndRound: OwnEndRound? = null,
    /** 结束本轮 in place of a machine's 新登记预计等待 (1.4.1); null shows the estimate. */
    machineRound: (QueueMachine) -> MachineRound? = { null },
    /**
     * While a command on the player's own registration runs (also after 在后台等待): the website's
     * progress line, under 我的排队's buttons, which wait for it; empty otherwise (OwnActions.runNotice).
     */
    ownRunNotice: String = ""
) {
    val state = view.state
    val snapshot = view.snapshot
    TabPageHeader("排队登记") {
        HeaderButton(
            "加入排队",
            enabled = state != null && state.terminalOnline && state.registrationOpen,
            icon = OperationIcon.JOIN_QUEUE.imageVector,
            // With an own registration both ways in say 已在排队; only 为他人创建线上登记 is left (U49).
            secondary = view.resolution.location != null,
            onClick = onJoin
        )
    }
    Row(Modifier.padding(top = 2.dp).clickable(onClick = onVenue), verticalAlignment = Alignment.CenterVertically) {
        Text(view.headingVenueName.ifEmpty { "当前机厅" }, color = SecondaryText, fontSize = 15.sp, lineHeight = 20.sp)
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = SecondaryText, modifier = Modifier.size(16.dp))
    }
    if (snapshot == null) {
        PageNote(if (view.data.loading) "正在连接现场终端" else "现场终端暂未接入", top = 24.dp)
        return
    }
    Text(
        "${view.machines.size} 台机台·当前共 ${QueueSnapshot.totalRegistrationCount(view.machines)} 份登记",
        color = SecondaryText,
        fontSize = com.abcccc.maimaiqueue.QueueTextSize.Caption,
        lineHeight = 18.sp,
        modifier = Modifier.padding(top = 1.dp)
    )
    TestNoticeBox()
    // As the website: by its cause, the phone's connection (连接已中断) or the terminal's uploads
    // having stopped (队列数据已过期), with the time of the queue shown.
    // Under the title in red words and a grey sentence, as the management app's 现场终端离线
    // (2026-12-22: no tinted status cards).
    if (state != null && (state.snapshotStale || view.data.loadError)) {
        Text(
            staleNoticeTitle(view.data.loadError),
            color = com.abcccc.maimaiqueue.Destructive,
            fontSize = com.abcccc.maimaiqueue.QueueTextSize.Body,
            fontWeight = FontWeight.Medium,
            lineHeight = 20.sp,
            modifier = Modifier.padding(top = 8.dp)
        )
        Text(
            staleNoticeText(
                capturedTimeText(snapshot.fields.capturedAt, state.snapshotStale, view.nowMillis),
                state.snapshotStale,
                view.data.loadError
            ),
            color = SecondaryText,
            fontSize = com.abcccc.maimaiqueue.QueueTextSize.Body,
            lineHeight = 20.sp
        )
    }
    if (state != null && (state.outsideBusinessHours || !state.registrationOpen)) {
        // As the website: the notice sits above the queue, which stays visible (outside business
        // hours the terminal may have opened registration again, or be finishing the queue). Only
        // a queue that takes no registrations and has none shows the notice alone (mockup Q1-f).
        // Maintainer 2026-11-30: “营业时间外无论终端是否重新开启登记排队，移动端都看不到队列，这是不应该的”.
        if (!state.registrationOpen && QueueSnapshot.totalRegistrationCount(view.machines) == 0) {
            ClosedQueueNotice(state)
            return
        }
        NoticeBox(
            closedQueueTitle(state),
            closedQueueText(state),
            if (state.outsideBusinessHours) NoticeTone.WARNING else NoticeTone.INFO
        )
    }
    MyQueueCard(view, onSignIn, onOwnAction, onExplain, onOpenOwn, onScanCheckIn, onKeptBinding, onKeptEnded, ownEndRound, ownRunNotice)
    val groups = snapshot.layout.groups
    val activeGroup = groups.firstOrNull { it.id == selectedGroupId } ?: groups.firstOrNull { group ->
        view.resolution.location?.machine?.groupId == group.id
    } ?: groups.firstOrNull { it.id == snapshot.layout.defaultGroupId } ?: groups.firstOrNull()
    if (groups.size > 1) GroupSwitcher(groups, activeGroup?.id, view, onSelectGroup)
    view.machines.filter { groups.size <= 1 || it.groupId == activeGroup?.id }.forEach { machine ->
        MachineCard(view, machine, onRegistration, onMachine, onPosition, machineRound(machine))
    }
    // While the connection is down the lines under the title already say so; the footer said it again.
    Text(
        if (view.data.loadError) "" else "现场数据每 10 秒自动刷新",
        color = TertiaryText,
        fontSize = com.abcccc.maimaiqueue.QueueTextSize.Label,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 16.dp)
    )
}

/** The title of the notice over an out-of-date queue (QueueStatusPanel.vue): the phone's connection first. */
fun staleNoticeTitle(loadError: Boolean): String = if (loadError) "连接已中断" else "队列数据已过期"

/** Losing the connection does not make the last snapshot stale immediately. */
fun staleNoticeText(capturedTime: String, stale: Boolean, loadError: Boolean): String = buildString {
    if (capturedTime.isNotEmpty()) {
        append("队列状态更新于")
        if (capturedTime.first().isDigit()) append(' ')
        append(capturedTime)
        append('，')
    }
    if (stale) append("暂不显示预计等待时间。")
    if (loadError) append("恢复连接后会自动刷新。")
}

/** The last update time, with the day for stale snapshots; never seconds (2026-12-22, as the terminal). */
fun capturedTimeText(capturedAt: Long?, stale: Boolean, nowMillis: Long, zone: java.time.ZoneId = java.time.ZoneId.systemDefault()): String {
    val at = QueueSnapshot.parseDate(capturedAt)?.let { java.time.Instant.ofEpochMilli(it).atZone(zone) } ?: return ""
    if (!stale) return "%02d:%02d".format(java.util.Locale.ROOT, at.hour, at.minute)
    val today = java.time.Instant.ofEpochMilli(nowMillis).atZone(zone).toLocalDate()
    val day = when (java.time.temporal.ChronoUnit.DAYS.between(at.toLocalDate(), today)) {
        0L -> "今天"
        1L -> "昨天"
        2L -> "前天"
        else -> {
            val monthDay = "${at.monthValue} 月 ${at.dayOfMonth} 日"
            if (at.year == today.year) monthDay else "${at.year} 年 $monthDay"
        }
    }
    return "$day ${"%02d:%02d".format(java.util.Locale.ROOT, at.hour, at.minute)}"
}

/** The title of the banner while an operation on other players waits for the terminal (the website's playerQueueRunBanner). */
const val PLAYER_QUEUE_RUN_TITLE = "等待现场终端处理"
private const val PLAYER_QUEUE_RUN_BANNER_ID = -1L

/**
 * While an operation on other players waits for the terminal, also after 在后台等待: a blue banner
 * in place of the others, without 关闭, as on the website; null otherwise.
 */
fun playerQueueRunBanner(running: Boolean, confirming: Boolean): ResultBanner? =
    if (!running) {
        null
    } else {
        ResultBanner(
            BannerKind.RUNNING,
            PLAYER_QUEUE_RUN_TITLE,
            if (confirming) com.abcccc.maimaiqueue.player.CommandDelivery.CONFIRMING_OPERATION_NOTICE else com.abcccc.maimaiqueue.player.PlayerQueueCopy.SUBMITTED_NOTICE,
            id = PLAYER_QUEUE_RUN_BANNER_ID
        )
    }

/** The notices in a machine's playing position (QueueMachineCard.vue): the last day's 闭店收尾, or 30 minutes before closing. */
const val CLOSING_GRACE_MACHINE_TITLE = "今日营业时间已结束"
const val CLOSING_GRACE_MACHINE_TEXT = "所有机台均无登记时，登记排队会自动关闭。如果闭店 20 分钟后仍有登记，剩余的登记会自动移除，登记排队随之关闭。"
const val CLOSING_SOON_MACHINE_TITLE = "将在 30 分钟内闭店"
const val CLOSING_SOON_MACHINE_TEXT = "请确认是否能在闭店前轮到游玩。"

/**
 * 新登记预计等待 of a machine, or "" where the website shows none: an out-of-date queue, the
 * terminal offline, a stopped or unsynced machine, 闭店收尾, or no estimate (machineNewWaitText).
 */
fun machineNewWaitText(state: QueuePageState?, machine: QueueMachine, minutes: Int?): String {
    if (state == null || state.snapshotStale || !state.terminalOnline || !machine.operational || !machine.synced) return ""
    if (state.closingGrace || minutes == null) return ""
    return WaitEstimateCopy.newRegistrationWaitText(minutes)
}

/**
 * The right side of a playing position's heading, as the website's queuePlayingStatus and the
 * terminal write it: 刚刚开始 or 已游玩 N 分钟; empty with nobody playing.
 */
fun playingStatus(machine: QueueMachine, terminalOnline: Boolean, nowMillis: Long): String {
    val status = QueueSnapshot.playingLabel(machine, terminalOnline, nowMillis).substringAfter("·", "")
    return if (status == "刚刚") "刚刚开始" else status
}

/** The website's notice (.queue-natural-notice): its title… */
private fun closedQueueTitle(state: QueuePageState): String = if (state.outsideBusinessHours) "不在营业时间" else "未使用登记排队"

/** …and its sentence. */
private fun closedQueueText(state: QueuePageState): String = when {
    !state.outsideBusinessHours -> "请按照现场顺序排队。"
    state.closingGrace -> "今日营业时间已结束，不再接收新登记。"
    state.registrationOpen -> "登记排队已在营业时间外手动开启。"
    else -> "登记排队已关闭，可在现场终端或管理端开启。"
}

/** Q1-f: the notice alone, for a queue that takes no registrations and has none. */
@Composable
private fun ClosedQueueNotice(state: QueuePageState) {
    val title = closedQueueTitle(state)
    val text = closedQueueText(state)
    RowGroup(top = 40.dp) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 40.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(title, color = PrimaryText, fontSize = 22.sp, fontWeight = FontWeight.SemiBold, lineHeight = 28.sp, textAlign = TextAlign.Center)
            Text(text, color = SecondaryText, fontSize = 14.sp, lineHeight = 21.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(top = ResultTextTop))
        }
    }
}

/** 我的排队 (design 4.1): what the website's card says, and the four round buttons. */
@Composable
private fun MyQueueCard(
    view: QueueView,
    onSignIn: () -> Unit,
    onOwnAction: (QueueActionMode) -> Unit,
    onExplain: (String, String, OperationIcon) -> Unit,
    onOpenOwn: () -> Unit,
    onScanCheckIn: () -> Unit,
    onKeptBinding: () -> Unit,
    onKeptEnded: () -> Unit,
    ownEndRound: OwnEndRound?,
    ownRunNotice: String
) {
    val keptEnded = view.data.keptEnded
    if (!view.signedIn && keptEnded != null) {
        KeptProfileEndedCard(keptEnded, onKeptEnded)
        return
    }
    if (!view.signedIn || view.data.sessionExpired) {
        CardShell(border = Separator, borderWidth = 1.dp, background = CardBackground) {
            Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 14.dp, top = 14.dp, bottom = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("我的排队", color = SecondaryText, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, lineHeight = 16.sp)
                    Text(
                        if (view.data.sessionExpired) "登录已失效，请重新登录。" else "登录后显示本人的登记。",
                        color = PrimaryText,
                        fontSize = 14.sp,
                        lineHeight = 18.sp,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }
                Box(
                    Modifier.height(40.dp).clip(RoundedCornerShape(12.dp)).background(CardBackground)
                        .border(1.dp, Color(0xFFB8D7FF), RoundedCornerShape(12.dp)).clickable(onClick = onSignIn)
                        .padding(horizontal = 18.dp),
                    contentAlignment = Alignment.Center
                ) { Text("登录", color = SystemBlue, fontSize = 15.sp, fontWeight = FontWeight.SemiBold) }
            }
        }
        return
    }
    val self = view.selfState ?: return
    val location = view.resolution.location
    val registration = location?.registration
    val title = QueueSnapshot.selfStatusTitle(self)
    val tone = QueueSnapshot.selfTone(self)
    val (border, borderWidth, background) = when {
        location == null -> Triple(Separator, 1.dp, CardBackground)
        registration?.onlineRegistrationPendingCheckIn == true -> Triple(MineOnlineBorder, 1.5.dp, CardBackground)
        location.kind == RegistrationPlace.PLAYING && self.terminalOnline -> Triple(PlayingPositionBorderColor, 1.5.dp, MinePlayingBackground)
        tone == "warning" && self.terminalOnline && location.machine.operational -> Triple(MineAbsenceBorder, 1.5.dp, CardBackground)
        else -> Triple(Separator, 1.dp, CardBackground)
    }
    val statusColor = when {
        location == null || !self.terminalOnline -> PrimaryText
        registration?.onlineRegistrationPendingCheckIn == true -> OnlineRegistrationStatusColor
        tone == "warning" || tone == "danger" -> AbsenceStatusColor
        else -> SystemBlue
    }
    val facts = when {
        location == null || !self.terminalOnline -> QueueSnapshot.selfStatusDetail(self)
        location.kind == RegistrationPlace.PLAYING -> self.partnerText
        // A stopped machine pauses the check-in's time (the line under says so): only the place, as on the website.
        registration?.onlineRegistrationPendingCheckIn == true && !location.machine.operational -> location.label
        registration?.onlineRegistrationPendingCheckIn == true -> view.ownRegistration?.let { own ->
            com.abcccc.maimaiqueue.player.Reminders.checkInDeadline(own)?.let { deadline ->
                "须在 ${com.abcccc.maimaiqueue.player.PairedQueueCopy.clockTime(deadline)} 前完成签到·${location.label}"
            }
        } ?: location.label
        else -> "${location.label}·${QueueSnapshot.preferenceLabel(location.registration)}"
    }
    CardShell(border = border, borderWidth = borderWidth, background = background) {
        Row(
            Modifier.fillMaxWidth().clickable(enabled = location != null, onClick = onOpenOwn)
                .padding(start = 16.dp, end = 12.dp, top = 12.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text("我的排队", color = SecondaryText, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, lineHeight = 16.sp)
                Text(
                    registration?.displayId ?: view.data.account?.profile?.nickname ?: view.data.keptProfile?.profile?.nickname.orEmpty(),
                    color = PrimaryText,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold,
                    lineHeight = 22.sp,
                    modifier = Modifier.padding(top = 3.dp)
                )
                Text(title, color = statusColor, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, lineHeight = 20.sp, modifier = Modifier.padding(top = 2.dp))
                if (!facts.isNullOrEmpty()) {
                    Text(facts, color = SecondaryText, fontSize = 12.sp, lineHeight = 18.sp, modifier = Modifier.padding(top = 2.dp))
                }
            }
            if (location != null) Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = FaintMarkColor, modifier = Modifier.size(22.dp))
        }
        if (registration?.onlineRegistrationPendingCheckIn == true && self.terminalOnline) {
            Text(
                emphasize(QueueSnapshot.selfStatusDetail(self).orEmpty(), QueueSnapshot.selfStatusHighlight(self)),
                color = SecondaryText,
                fontSize = 11.sp,
                lineHeight = 16.5.sp,
                modifier = Modifier.padding(horizontal = 16.dp)
            )
            // A3 (1.4.0): a kept profile binds on the terminal first, and the binding checks in;
            // nothing else can be done here without an account.
            if (view.profileKept) {
                Box(
                    Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 14.dp).fillMaxWidth().height(44.dp)
                        .clip(RoundedCornerShape(12.dp)).background(SystemBlue).clickable(onClick = onKeptBinding),
                    contentAlignment = Alignment.Center
                ) { Text(BIND_ACCOUNT, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold) }
                return@CardShell
            }
            // Q1-b (1.1.0, maintainer 2026-11-30): scanning the code on the terminal's home page
            // checks this registration in, as 已到场 on the terminal does. It is what the player
            // came for, so it is the card's main button; 退出排队, the only other operation left,
            // is a text button under it (U45). On a stopped machine the terminal refuses the
            // check-in: as on the website, the line above tells the stop reason instead.
            if (location.machine.operational) {
                Box(
                    Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp).fillMaxWidth().height(44.dp)
                        .clip(RoundedCornerShape(12.dp)).background(SystemBlue).clickable(onClick = onScanCheckIn),
                    contentAlignment = Alignment.Center
                ) { com.abcccc.maimaiqueue.ButtonIconAndText("扫码签到", OperationIcon.CHECK_IN, Color.White, 15.sp) }
            }
            val why = ownRunNotice.ifEmpty { ownActionUnavailableReason(view, QueueActionMode.LEAVE) }
            Box(
                Modifier.padding(start = 16.dp, end = 16.dp, top = if (location.machine.operational) 4.dp else 8.dp, bottom = 8.dp).fillMaxWidth().height(44.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { if (why.isEmpty()) onOwnAction(QueueActionMode.LEAVE) else onExplain("退出排队", why, OperationIcon.LEAVE_QUEUE) },
                contentAlignment = Alignment.Center
            ) {
                com.abcccc.maimaiqueue.ButtonIconAndText("退出排队", OperationIcon.LEAVE_QUEUE, if (why.isEmpty()) Destructive else TertiaryText, 15.sp)
            }
        } else if (location != null && view.profileKept) {
            // A2 (1.4.0): instead of the round buttons, what binding gives and the way to it.
            HorizontalDivider(thickness = 1.dp, color = Hairline)
            Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(KEPT_CARD_FOOT, color = SecondaryText, fontSize = 12.sp, lineHeight = 17.sp, modifier = Modifier.weight(1f))
                Box(
                    Modifier.padding(start = 8.dp).height(44.dp).clip(RoundedCornerShape(10.dp)).clickable(onClick = onKeptBinding)
                        .padding(horizontal = 12.dp),
                    contentAlignment = Alignment.Center
                ) { Text(BIND_ACCOUNT, color = SystemBlue, fontSize = 14.sp, fontWeight = FontWeight.Medium) }
            }
        } else if (location != null) {
            OwnActionCircles(view, onOwnAction, onExplain, ownEndRound, ownRunNotice)
        }
    }
}

/**
 * A7 (1.4.0): the profile this phone kept was bound to an account elsewhere, or can no longer be
 * used (its QQ changed, it was removed, the management app forgot it …); the server says which.
 */
@Composable
private fun KeptProfileEndedCard(ended: com.abcccc.maimaiqueue.player.app.data.KeptProfileEnd, onSignIn: () -> Unit) {
    CardShell(border = Separator, borderWidth = 1.dp, background = CardBackground) {
        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 14.dp, top = 14.dp, bottom = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("我的排队", color = SecondaryText, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, lineHeight = 16.sp)
                val (title, text) = keptEndedCard(ended)
                Text(title, color = PrimaryText, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, lineHeight = 20.sp, modifier = Modifier.padding(top = 4.dp))
                if (text.isNotEmpty()) {
                    Text(text, color = SecondaryText, fontSize = 12.sp, lineHeight = 17.sp, modifier = Modifier.padding(top = 2.dp))
                }
            }
            Box(
                Modifier.padding(start = 12.dp).height(40.dp).clip(RoundedCornerShape(12.dp)).background(CardBackground)
                    .border(1.dp, Color(0xFFB8D7FF), RoundedCornerShape(12.dp)).clickable(onClick = onSignIn)
                    .padding(horizontal = 18.dp),
                contentAlignment = Alignment.Center
            ) { Text("登录", color = SystemBlue, fontSize = 15.sp, fontWeight = FontWeight.SemiBold) }
        }
    }
}

/** The kept profile's sentences (plan 第八章). */
const val BIND_ACCOUNT = "绑定玩家账户"
const val KEPT_CARD_FOOT = "绑定玩家账户后，可以在这里更改游玩偏好、转至其他机台、延后游玩或退出排队。"
const val KEPT_BOUND_TITLE = "这份玩家资料已绑定玩家账户"
const val KEPT_BOUND_TEXT = "请使用 QQ 号和密码登录。此设备不再记住这份玩家资料。"
// The other ends, as on the website (keptEndedCard in keptProfile.js): the profile changed its QQ
// or is gone, or it was forgotten (by the management app, another keeping, the time limit).
const val KEPT_ENDED_TITLE = "此设备不再记住这份玩家资料"
const val KEPT_UNUSABLE_TITLE = "此设备记住的玩家资料已不可用"
const val KEPT_UNUSABLE_TEXT = "请重新输入 QQ 号。"

/** A7's title and text for [ended]. */
fun keptEndedCard(ended: com.abcccc.maimaiqueue.player.app.data.KeptProfileEnd): Pair<String, String> = when {
    ended.bound -> KEPT_BOUND_TITLE to KEPT_BOUND_TEXT
    ended.reason == "QQ_CHANGED" || ended.reason == "GONE" -> KEPT_UNUSABLE_TITLE to KEPT_UNUSABLE_TEXT
    else -> KEPT_ENDED_TITLE to ""
}

/** Why [mode] cannot be used on the player's registration now, or "" when it can (the round buttons, the notification's button). */
fun ownActionUnavailableReason(view: QueueView, mode: QueueActionMode): String {
    val state = view.state ?: return ""
    val context = view.data.accountQueue?.queue
    val terminalOnline = state.terminalOnline && (context?.terminalOnline ?: true)
    return if (view.resolution.ambiguous) {
        "此玩家账户关联了多份登记，请在现场终端核对本人的登记。"
    } else {
        QueueActions.unavailableReason(
            terminalOnline,
            context?.remoteActions ?: false,
            view.ownRegistration,
            mode,
            view.snapshot?.fields?.capabilities?.queueOperations
        )
    }
}

/**
 * 结束本轮 among the round buttons of 我的排队 (P1): [reason] non-empty greys it and says why;
 * [onGate], under 在现场扫码后可以操作, opens its dialog with 扫码 in place of the reason (1.4.1).
 */
class OwnEndRound(val reason: String, val onGate: (() -> Unit)? = null, val onClick: () -> Unit)

/** The four round buttons of 我的排队 (design 2.3), as the registration menu's. */
@Composable
private fun OwnActionCircles(
    view: QueueView,
    onOwnAction: (QueueActionMode) -> Unit,
    onExplain: (String, String, OperationIcon) -> Unit,
    ownEndRound: OwnEndRound?,
    runNotice: String
) {
    val registration = view.ownRegistration
    val location = view.resolution.location ?: return
    view.state ?: return
    val context = view.data.accountQueue?.queue
    fun reason(mode: QueueActionMode) = ownActionUnavailableReason(view, mode)
    // 更改游玩偏好 only where there is something to change: two players, or a paired machine (the website's ownOperations).
    val preferenceOffered = registration == null || preferenceEntryOffered(registration, context?.machines)
    val playing = location.kind == RegistrationPlace.PLAYING
    val pending = location.registration.onlineRegistrationPendingCheckIn
    val otherMachines = context?.machines.orEmpty().filter { it.id != registration?.machineId }
    // The same rule gives the ongoing notification its second button (design 4.4).
    val third = QueueActions.postponeEntry(
        location.registration.deferredOnce,
        location.registration.skipsOneTurn,
        location.registration.temporarilyAway
    ).let { (mode, label) -> Triple(mode, label, OperationIcon.POSTPONE) }
    // A null mode is 结束本轮 (P1): between 更改游玩偏好 and 退出排队 while the registration plays.
    val actions = buildList<Triple<QueueActionMode?, String, OperationIcon>> {
        if (!pending && preferenceOffered) add(Triple(QueueActionMode.PREFERENCE, "更改游玩偏好", OperationIcon.CHANGE_PREFERENCE))
        if (!pending && !playing) add(Triple(QueueActionMode.TRANSFER, QueueActions.transferEntryLabel(otherMachines), OperationIcon.TRANSFER))
        if (!pending && !playing) add(third)
        if (playing && ownEndRound != null) add(Triple(null, "结束本轮", OperationIcon.END_ROUND))
        add(Triple(QueueActionMode.LEAVE, "退出排队", OperationIcon.LEAVE_QUEUE))
    }
    val ctx = LocalContext.current
    HorizontalDivider(thickness = 1.dp, color = Hairline)
    // Each button a quarter of the card wide; fewer than four stay centred at that width (mockup Q1-c).
    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth().padding(start = 6.dp, end = 6.dp, top = 12.dp, bottom = 12.dp)) {
        val buttonWidth = maxWidth / 4
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
            actions.forEach { (mode, label, icon) ->
                // While a command on the registration runs, every button waits for it (the website disables them).
                val why = if (runNotice.isNotEmpty()) {
                    runNotice
                } else if (mode == null) {
                    ownEndRound?.reason.orEmpty()
                } else {
                    reason(mode).ifEmpty {
                        if (mode == QueueActionMode.TRANSFER) QueueActions.transferEntryUnavailableReason(registration, otherMachines) else ""
                    }
                }
                CardCircle(
                    label = label,
                    icon = icon,
                    enabled = why.isEmpty(),
                    red = mode == QueueActionMode.LEAVE,
                    modifier = Modifier.width(buttonWidth)
                ) {
                    val gate = ownEndRound?.onGate
                    when {
                        runNotice.isEmpty() && why.isNotEmpty() && mode == null && gate != null -> gate()
                        why.isNotEmpty() -> onExplain(label, why, icon)
                        mode == null -> ownEndRound?.onClick?.invoke()
                        else -> onOwnAction(mode)
                    }
                }
            }
        }
    }
    // The website's progress line under the buttons while the command runs.
    if (runNotice.isNotEmpty()) {
        Text(
            runNotice,
            color = SecondaryText,
            fontSize = 12.sp,
            lineHeight = 17.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 12.dp)
        )
    }
}

/** A round button of the card: a 48 circle with a 22 icon and its name (design 4.1). */
@Composable
private fun CardCircle(label: String, icon: OperationIcon, enabled: Boolean, red: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val contentColor = when {
        !enabled -> TertiaryText
        red -> Destructive
        else -> SystemBlue
    }
    val circleColor = when {
        !enabled -> DisabledBackground
        red -> RedSoftBackground
        else -> SoftBlue
    }
    // Without a name under the circle (maintainer, 2026-11-29: “我的登记的四个操作按钮……下方可以去掉
    // 文字”): the icons are the chosen ones of each operation; a long press says the name, and the
    // screen reader reads it (design 1.6).
    val context = LocalContext.current
    Box(
        modifier.height(48.dp).clip(RoundedCornerShape(12.dp))
            .combinedClickable(
                onClickLabel = label,
                onClick = onClick,
                onLongClick = { android.widget.Toast.makeText(context, label, android.widget.Toast.LENGTH_SHORT).show() }
            ),
        contentAlignment = Alignment.Center
    ) {
        Box(Modifier.size(48.dp).clip(CircleShape).background(circleColor), contentAlignment = Alignment.Center) {
            Icon(icon.imageVector, contentDescription = label, tint = if (enabled) contentColor else FaintMarkColor, modifier = Modifier.size(22.dp))
        }
    }
}

@Composable
private fun CardShell(border: Color, borderWidth: androidx.compose.ui.unit.Dp, background: Color, content: @Composable () -> Unit) {
    Column(
        Modifier.padding(top = 12.dp).fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(background)
            .border(borderWidth, border, RoundedCornerShape(16.dp))
    ) { content() }
}

/** The machine groups (design 4.2), as the terminal's group bar: white for the selected one. */
@Composable
private fun GroupSwitcher(groups: List<MachineGroup>, selectedId: String?, view: QueueView, onSelect: (String) -> Unit) {
    Row(Modifier.padding(top = 12.dp).fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(DisabledBackground).padding(3.dp)) {
        groups.forEach { group ->
            val selected = group.id == selectedId
            val machines = view.machines.filter { it.groupId == group.id }
            Column(
                Modifier.weight(1f).clip(RoundedCornerShape(11.dp)).background(if (selected) CardBackground else Color.Transparent)
                    .clickable { onSelect(group.id) }.padding(vertical = 6.dp, horizontal = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(group.name, color = PrimaryText, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, lineHeight = 20.sp)
                Text(
                    "${machines.size} 台机台·${QueueSnapshot.totalRegistrationCount(machines)} 份登记",
                    color = SecondaryText,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    lineHeight = 14.sp
                )
            }
        }
    }
}

/**
 * The one container of a machine's notices (stopped, 闭店收尾, closing soon), as the terminal's
 * playing position draws them all alike (2026-12-22).
 */
@Composable
private fun MachineNotice(title: String, text: String) {
    Column(
        Modifier.padding(top = 8.dp).fillMaxWidth().clip(RoundedCornerShape(12.dp))
            .background(com.abcccc.maimaiqueue.WarningBackground).padding(horizontal = 11.dp, vertical = 9.dp)
    ) {
        Text(title, color = WarningText, fontSize = com.abcccc.maimaiqueue.QueueTextSize.Caption, fontWeight = FontWeight.SemiBold, lineHeight = 17.sp)
        Text(text, color = WarningText, fontSize = com.abcccc.maimaiqueue.QueueTextSize.Caption, lineHeight = 17.sp)
    }
}

/** A machine (design 4.2): its name and counts, 新登记预计等待, and one row per position. */
@Composable
private fun MachineCard(
    view: QueueView,
    machine: QueueMachine,
    onRegistration: (QueueMachine, QueueRegistration) -> Unit,
    onMachine: (QueueMachine) -> Unit,
    onPosition: (QueueMachine, Int?) -> Unit = { _, _ -> },
    round: MachineRound? = null
) {
    val state = view.state
    val online = state?.terminalOnline == true
    Column(Modifier.padding(top = 12.dp).fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(CardBackground).padding(12.dp)) {
        MachineHeading(view, machine, online, round) { onMachine(machine) }
        if (!machine.operational) {
            // The website's two sentences (QueueMachineCard.vue), copy consistency 2026-12-21.
            MachineNotice("机台已停止使用", "玩家仍可退出排队或将登记转至其他机台。未签到的线上登记暂不能转至其他机台。")
        } else if (state != null) {
            // The website's notices on each machine before closing (QueueMachineCard.vue).
            val closing = when {
                state.closingGrace -> CLOSING_GRACE_MACHINE_TITLE to CLOSING_GRACE_MACHINE_TEXT
                QueueSnapshot.closingSoon(state.businessHours, state.terminalOnline) -> CLOSING_SOON_MACHINE_TITLE to CLOSING_SOON_MACHINE_TEXT
                else -> null
            }
            closing?.let { (title, text) -> MachineNotice(title, text) }
        }
        PositionRow(
            label = "游玩位置 ${machine.id}",
            sub = playingStatus(machine, online, view.nowMillis).ifEmpty { null },
            playing = true,
            overtime = QueueSnapshot.playingOvertime(machine, online, view.nowMillis),
            onClick = { onPosition(machine, null) }
        ) {
            if (machine.playing.isEmpty()) {
                Text("暂无登记", color = TertiaryText, fontSize = 12.sp, modifier = Modifier.padding(8.dp))
            } else {
                val alone = machine.playing.size == 1
                machine.playing.forEach { registration ->
                    RegistrationBlock(view, machine, registration, preview = false, alone = alone, modifier = Modifier.weight(1f, fill = alone)) {
                        onRegistration(machine, registration)
                    }
                }
            }
        }
        machine.waitingPositions.forEachIndexed { index, position ->
            PositionRow(
                label = QueueSnapshot.positionLabel(machine, position, index),
                sub = null,
                playing = false,
                overtime = false,
                onClick = { onPosition(machine, index) }
            ) {
                val alone = position.registrations.size + position.pairedPreviews.orEmpty().size == 1
                position.registrations.forEach { registration ->
                    RegistrationBlock(view, machine, registration, preview = false, alone = alone, modifier = Modifier.weight(1f, fill = alone)) {
                        onRegistration(machine, registration)
                    }
                }
                position.pairedPreviews.orEmpty().forEach { preview ->
                    RegistrationBlock(view, machine, preview, preview = true, alone = alone, modifier = Modifier.weight(1f, fill = alone)) {
                        onRegistration(machine, preview)
                    }
                }
            }
        }
    }
}

/**
 * A machine card's heading: name (with “›” when it opens 机台详情), counts and 新登记预计等待, or
 * in its place [round], 结束本轮 while the player queues here and someone plays (1.4.1, as the
 * management app's heading).
 */
@Composable
private fun MachineHeading(view: QueueView, machine: QueueMachine, online: Boolean, round: MachineRound? = null, onClick: (() -> Unit)?) {
    Row(
        Modifier.fillMaxWidth().then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier).padding(horizontal = 4.dp),
        verticalAlignment = if (round != null) Alignment.CenterVertically else Alignment.Top
    ) {
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(com.abcccc.maimaiqueue.phone.machineHeadingText(machine.name), color = PrimaryText, fontSize = 20.sp, fontWeight = FontWeight.SemiBold, lineHeight = 26.sp)
                if (onClick != null) Text("›", color = TertiaryText, fontSize = 20.sp, modifier = Modifier.padding(start = 3.dp))
            }
            Text(QueueSnapshot.machineSummary(machine), color = SecondaryText, fontSize = 12.sp, lineHeight = 18.sp, modifier = Modifier.padding(top = 1.dp))
        }
        if (round != null) {
            MachineRoundButtonView(round.enabled, round.onClick)
            return@Row
        }
        // As the website: nothing where no wait can be told, also during 闭店收尾, when no new
        // registration is taken.
        val wait = machineNewWaitText(view.state, machine, view.newRegistrationWaits[machine.id])
        if (wait.isNotEmpty()) {
            Column(horizontalAlignment = Alignment.End) {
                Text(WaitEstimateCopy.NEW_REGISTRATION_WAIT_LABEL, color = SecondaryText, fontSize = 12.sp, lineHeight = 16.sp)
                Text(
                    wait,
                    color = PrimaryText,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    lineHeight = 20.sp
                )
            }
        }
    }
}

/**
 * J3 已加入排队: the machine of the player's registration with only the position it is in
 * (mockup J3); nothing until the terminal's next sync shows the registration.
 */
@Composable
fun JoinedPositionCard(view: QueueView) {
    val location = view.resolution.location ?: return
    val machine = location.machine
    val online = view.state?.terminalOnline == true
    Column(Modifier.padding(top = 20.dp).fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(CardBackground).padding(12.dp)) {
        MachineHeading(view, machine, online, onClick = null)
        val playing = location.kind == com.abcccc.maimaiqueue.player.RegistrationPlace.PLAYING
        val index = machine.waitingPositions.indexOfFirst { position ->
            position.registrations.any { it.registrationId == location.registration.registrationId }
        }
        PositionRow(
            label = if (playing || index < 0) location.label else QueueSnapshot.positionLabel(machine, machine.waitingPositions[index], index),
            sub = null,
            playing = playing,
            overtime = false
        ) {
            val alone = location.registrations.size == 1
            location.registrations.forEach { registration ->
                RegistrationBlock(view, machine, registration, preview = false, alone = alone, modifier = Modifier.weight(1f, fill = alone)) { }
            }
        }
    }
}

/** A registration's block (design 4.2): nickname 17 and its small line 12, coloured by its state. */
@Composable
internal fun RegistrationBlock(
    view: QueueView,
    machine: QueueMachine,
    registration: QueueRegistration,
    preview: Boolean,
    /** The only block of its position: it takes the whole row (U55). */
    alone: Boolean,
    modifier: Modifier,
    onClick: () -> Unit
) {
    val own = !preview && view.resolution.location?.registration?.registrationId?.let { it == registration.registrationId } == true
    val tone = QueueSnapshot.registrationTone(registration)
    val smallLine = if (preview) {
        QueueSnapshot.pairedPreviewTileState(registration)
    } else {
        QueueSnapshot.registrationLabel(registration, machine, view.machines, view.namesById)
    }
    val announced = !preview && QueueSnapshot.registrationIsAnnounced(registration, machine)
    val background = when {
        preview -> DisabledBackground
        own -> CardBackground
        tone == "online" -> OnlineRegistrationStatusBackground
        tone == "absence" -> AbsenceStatusBackground
        else -> Color.White.copy(alpha = .88f)
    }
    val smallColor = when {
        tone == "online" && !preview -> OnlineRegistrationStatusColor
        tone == "absence" && !preview -> AbsenceStatusColor
        tone == "warning" && !preview -> NoShowStatusColor
        announced -> SystemBlue
        else -> SecondaryText
    }
    RegistrationTile(registration.displayId, smallLine, background, smallColor, own, preview, alone, modifier, onClick = onClick)
}
