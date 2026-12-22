package com.abcccc.maimaiqueue.player.app.ui

import com.abcccc.maimaiqueue.ButtonIconAndText
import com.abcccc.maimaiqueue.phone.*
import com.abcccc.maimaiqueue.phone.SheetActions

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.abcccc.maimaiqueue.CardBackground
import com.abcccc.maimaiqueue.InputBorder
import com.abcccc.maimaiqueue.OperationIcon
import com.abcccc.maimaiqueue.PrimaryText
import com.abcccc.maimaiqueue.SecondaryText
import com.abcccc.maimaiqueue.SelectedRowBackground
import com.abcccc.maimaiqueue.SystemBlue
import com.abcccc.maimaiqueue.TertiaryText
import com.abcccc.maimaiqueue.Text
import com.abcccc.maimaiqueue.player.CommandDelivery
import com.abcccc.maimaiqueue.player.DetailBlock
import com.abcccc.maimaiqueue.player.OnlineCheckInCopy
import com.abcccc.maimaiqueue.player.OnlineCheckInRule
import com.abcccc.maimaiqueue.player.OnlineJoinAudience
import com.abcccc.maimaiqueue.player.OnlineJoinChoices
import com.abcccc.maimaiqueue.player.OnlineJoinContext
import com.abcccc.maimaiqueue.player.OnlineJoinFlow
import com.abcccc.maimaiqueue.player.OnlineJoinMachine
import com.abcccc.maimaiqueue.player.OnlineJoinRules
import com.abcccc.maimaiqueue.player.OnlineJoinState
import com.abcccc.maimaiqueue.player.OnlineJoinStep
import com.abcccc.maimaiqueue.player.PairedQueueCopy
import com.abcccc.maimaiqueue.player.PlayPreference
import com.abcccc.maimaiqueue.player.PlayerApi
import com.abcccc.maimaiqueue.player.QueueActions
import com.abcccc.maimaiqueue.player.RegistrationLocation
import com.abcccc.maimaiqueue.player.SoloPassCopy
import com.abcccc.maimaiqueue.player.ThreadSleepWaiter
import com.abcccc.maimaiqueue.player.WaitEstimateCopy
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// 线上登记 (design 四, mockup J4, J4-a, J5): the website's online join on the queue page
// (QueueStatusPanel.vue) through OnlineJoinFlow, with the player's own profile (SELF) or, as on the
// website, someone else's looked up by QQ number (OTHER). The sentences are the website's; where
// the app words one differently, the copy table (二之五) says why.

/** One online join. It lives in AppState, so that 在后台等待 keeps it going. */
class OnlineJoinController(
    val audience: OnlineJoinAudience,
    private val scope: CoroutineScope,
    api: PlayerApi,
    /** The queue page as it is now, read again for every step. */
    private val contextOf: () -> OnlineJoinContext?,
    private val locationsOf: () -> List<RegistrationLocation>,
    /** Whether this controller is still the one AppState shows. */
    private val current: (OnlineJoinController) -> Boolean,
    /** A result that arrives after 在后台等待. */
    private val onBackgroundResult: (ResultBanner) -> Unit,
    private val onSuccess: (OnlineJoinController) -> Unit
) : JoinReminderQuestion {
    private val flow = OnlineJoinFlow(api, ThreadSleepWaiter, audience)
    var state by mutableStateOf(flow.state)
        private set
    var qq by mutableStateOf("")
    var choices by mutableStateOf(OnlineJoinChoices(machineId = "", preference = null))
    var busy by mutableStateOf(false)
        private set
    /** J5: the machine asked about, and whether confirming the warning goes on to submit (or to choosing it). */
    var closingWarning by mutableStateOf<Pair<String, Boolean>?>(null)
    var explanation by mutableStateOf<Explanation?>(null)
    val explained = mutableSetOf<String>()
    var inBackground by mutableStateOf(false)
    override var reminderTick by mutableStateOf<Boolean?>(null)
    override var reminderError by mutableStateOf("")

    fun context(): OnlineJoinContext? = contextOf()

    fun options(): List<OnlineJoinMachine> = context()?.let { OnlineJoinRules.machineOptions(state.lookup, it) }.orEmpty()

    fun machine(): OnlineJoinMachine? = options().firstOrNull { it.id == choices.machineId }

    fun existingText(): String = OnlineJoinRules.existingRegistrationText(state.lookup?.existingRegistration, locationsOf())

    /** Chooses the first machine that takes a new registration, and for SELF looks the own profile up at once. */
    fun start(ownQq: String?) {
        val context = context() ?: return
        choices = choices.copy(machineId = OnlineJoinRules.firstAvailableMachineId(OnlineJoinRules.machineOptions(null, context), context))
        if (audience == OnlineJoinAudience.SELF && ownQq != null) {
            qq = ownQq
            lookUp()
        }
    }

    /** 查询玩家资料, and the reading of the own profile. */
    fun lookUp() {
        val context = context() ?: return
        if (busy) return
        busy = true
        scope.launch {
            state = withContext(Dispatchers.IO) { flow.lookUp(qq, context) }
            busy = false
            if (state.step == OnlineJoinStep.CONFIRM) {
                // As the website: the machine chosen so far stays when it takes the registration.
                val options = OnlineJoinRules.machineOptions(state.lookup, context)
                val chosen = options.firstOrNull { it.id == choices.machineId && it.available }
                    ?: options.firstOrNull { it.id == OnlineJoinRules.firstAvailableMachineId(options, context) }
                if (chosen != null) applyMachine(chosen)
            }
        }
    }

    fun selectMachine(machine: OnlineJoinMachine) {
        if (!machine.available || busy) return
        val context = context() ?: return
        if (state.step == OnlineJoinStep.CONFIRM && machine.id != choices.machineId &&
            OnlineJoinRules.needsClosingWarning(machine, choices, context, System.currentTimeMillis())
        ) {
            closingWarning = machine.id to false
            return
        }
        applyMachine(machine)
    }

    private fun applyMachine(machine: OnlineJoinMachine) {
        choices = choices.copy(machineId = machine.id, preference = OnlineJoinRules.initialPreference(machine, state.lookup?.profile))
        flow.answersChanged()
        state = flow.state
    }

    fun selectPreference(preference: String) {
        choices = choices.copy(preference = preference, allowsPassingAnswer = if (preference == "SOLO") choices.allowsPassingAnswer else null)
        flow.answersChanged()
        state = flow.state
    }

    fun setPassing(on: Boolean) {
        choices = choices.copy(allowsPassingAnswer = on)
        flow.answersChanged()
        state = flow.state
    }

    fun setPaired(on: Boolean) {
        choices = choices.copy(queuesAtBoth = on)
        flow.answersChanged()
        state = flow.state
    }

    /** 完成并加入排队; 可能无法在闭店前游玩 is asked first for a machine that runs past closing (J5). */
    fun submit() {
        val context = context() ?: return
        if (busy) return
        val machine = machine()
        if (machine != null && OnlineJoinRules.needsClosingWarning(machine, choices, context, System.currentTimeMillis())) {
            closingWarning = machine.id to true
            return
        }
        busy = true
        scope.launch {
            state = withContext(Dispatchers.IO) { flow.submit(choices, context) }
            busy = false
            follow()
        }
    }

    /** Continue the selection or submission interrupted by the closing warning. */
    fun confirmClosing() {
        val (machineId, submitting) = closingWarning ?: return
        closingWarning = null
        choices = choices.copy(closingAcknowledgedMachineIds = choices.closingAcknowledgedMachineIds + machineId)
        if (submitting) submit() else options().firstOrNull { it.id == machineId && it.available }?.let(::applyMachine)
    }

    /** 重新提交 when the result is unknown. */
    fun resend() {
        if (busy) return
        busy = true
        scope.launch {
            state = withContext(Dispatchers.IO) { flow.resend() }
            busy = false
            follow()
        }
    }

    /** Reads the terminal's answer every 1.5 seconds while it is pending (as the website). */
    private suspend fun follow() {
        while (state.step == OnlineJoinStep.PENDING && current(this)) {
            delay(OnlineJoinFlow.COMMAND_POLL_INTERVAL_MS)
            if (!current(this)) return
            state = withContext(Dispatchers.IO) { flow.pollCommand() }
        }
        if (!current(this)) return
        if (state.step == OnlineJoinStep.SUCCESS) onSuccess(this)
        if (inBackground && state.step != OnlineJoinStep.PENDING) {
            onBackgroundResult(
                when (state.step) {
                    OnlineJoinStep.SUCCESS -> ResultBanner(BannerKind.SUCCESS, "已加入排队", state.resultDetail)
                    OnlineJoinStep.REJECTED -> ResultBanner(BannerKind.FAILURE, "这次线上登记没有执行", state.resultDetail)
                    OnlineJoinStep.UNKNOWN -> ResultBanner(BannerKind.FAILURE, "暂时无法确认登记是否已经提交", "重新提交不会创建重复的登记。")
                    else -> ResultBanner(BannerKind.FAILURE, "这次线上登记没有执行", state.error)
                }
            )
        }
    }
}

/** What the pages of the online join ask of AppState. */
class OnlineJoinCallbacks(
    val onBack: () -> Unit,
    val onOther: () -> Unit,
    val onRetry: () -> Unit,
    val onBackground: () -> Unit,
    /** 查看排队状态 and the other ways back to 排队状态. */
    val onLeave: () -> Unit
)

/** The website's notice about the check-in, before the registration is created and after. */
@Composable
private fun CheckInNotice(
    rule: OnlineCheckInRule,
    created: Boolean,
    self: Boolean,
    top: Dp = 12.dp,
    end: String = "",
    // The player's own profile is only kept on this phone (1.4.0): the check-in binds first.
    kept: Boolean = false,
    centred: Boolean = false
) {
    val turn = OnlineCheckInCopy.turnNotice(rule)
    ColouredNote(
        OnlineCheckInCopy.noticeTitle(rule),
        // The website's sentences in the website's order: the limit, the turn, then how (copy consistency 2026-12-21).
        (if (created) "" else "创建后，这份登记会显示为“线上登记·待签到”。") +
            OnlineCheckInCopy.limitText(restarted = false, tellsHowToCheckIn = false, rule = rule) +
            OnlineCheckInCopy.how(rule, signedIn = self, profileKept = self && kept) +
            "已签到的线上登记在游玩一轮之前不能延后；第一次轮到时未到场，只能移除登记，不能暂缓一次或移至队尾。" + end,
        com.abcccc.maimaiqueue.OnlineRegistrationStatusColor,
        top = top,
        emphasized = turn,
        centred = centred
    )
}

private fun QueueView?.checkInRule(): OnlineCheckInRule =
    this?.snapshot?.fields?.onlineCheckIn ?: OnlineCheckInRule.BEFORE_1_1_0

@Composable
fun OnlineJoinScreen(join: OnlineJoinController, view: QueueView?, callbacks: OnlineJoinCallbacks) {
    val state = join.state
    val self = join.audience == OnlineJoinAudience.SELF
    when (state.step) {
        OnlineJoinStep.SELF_LOADING -> WaitingLayout("正在读取玩家资料", onBackground = null)
        OnlineJoinStep.SELF_ERROR -> ResultPage(
            mark = ResultMark.WARNING,
            top = 150.dp,
            title = "暂时无法确认本人资料",
            text = state.error,
            primary = "重新读取本人资料" to callbacks.onRetry,
            secondary = "为他人线上加入排队" to callbacks.onOther,
            secondaryIcon = OperationIcon.JOIN_QUEUE
        )
        OnlineJoinStep.LOOKUP -> LookupPage(join, callbacks)
        OnlineJoinStep.CONFIRM -> ConfirmOnlinePage(join, view, callbacks)
        OnlineJoinStep.EXISTING -> {
            val existing = state.lookup?.existingRegistration
            val pending = existing?.optBoolean("online_registration_pending_check_in") == true
            val text = "当前在${join.existingText()}。" +
                if (pending) {
                    val rule = view.checkInRule()
                    OnlineCheckInCopy.existingText(rule) +
                        OnlineCheckInCopy.turnNotice(rule, existing.optInt("temporary_away_skipped_turns"))
                } else {
                    ""
                }
            ResultPage(
                mark = null,
                top = 180.dp,
                title = "已在排队",
                text = "这名玩家已经有一份有效登记，不能重复加入。",
                note = text + if (pending && state.lookup?.profile?.setupComplete == false) "这份玩家资料尚未补全。到场后须先在现场终端补全资料，才能签到。" else "",
                primary = (if (self) "查看我的排队" else "查看这份登记") to callbacks.onLeave,
                // U34 (maintainer 2026-11-29): a player already in the queue can still register a friend.
                secondary = if (self) "为他人线上加入排队" to callbacks.onOther else null,
                secondaryIcon = OperationIcon.JOIN_QUEUE
            )
        }
        OnlineJoinStep.PENDING -> WaitingLayout(
            if (state.confirming) CommandDelivery.CONFIRMING_RESULT_TITLE else "正在等待现场终端确认",
            if (state.confirming) CONFIRMING_REGISTRATION_DETAIL_APP else null,
            note = if (state.lookup?.profile?.setupComplete == false) "现场终端确认创建后，到场时须先补全玩家资料，才能签到。" else null,
            onBackground = callbacks.onBackground
        )
        OnlineJoinStep.UNKNOWN -> ResultPage(
            mark = ResultMark.WARNING,
            top = 150.dp,
            title = "暂时无法确认登记是否已经提交",
            text = "重新提交不会创建重复的登记。",
            primary = "重新提交" to { join.resend() },
            secondary = "返回排队状态" to callbacks.onLeave
        )
        OnlineJoinStep.REJECTED -> ResultPage(
            mark = ResultMark.FAILED,
            top = 150.dp,
            title = "这次线上登记没有执行",
            text = state.resultDetail,
            primary = (if (self) "重新读取本人资料" else "重新查询") to callbacks.onRetry,
            secondary = "返回排队状态" to callbacks.onLeave
        )
        OnlineJoinStep.SUCCESS -> ResultPage(
            mark = ResultMark.DONE,
            top = 96.dp,
            title = "已加入排队",
            text = state.resultDetail,
            primary = "查看排队状态" to callbacks.onLeave
        ) {
            CheckInNotice(
                view.checkInRule(),
                created = true,
                self = self,
                top = 18.dp,
                kept = view?.profileKept == true,
                centred = true,
                end = if (state.lookup?.profile?.setupComplete == false) "到场后须先在现场终端补全玩家资料，才能签到。" else ""
            )
            val tick = join.reminderTick
            if (tick != null) {
                RowGroup(top = 16.dp) {
                    TickRow(tick, "排队期间在这台手机上提醒", "通知栏常驻显示位置和预计时间，并按“排队通知”中的选择提醒。", named = true) {
                        join.reminderTick = !tick
                        join.reminderError = ""
                    }
                }
                if (join.reminderError.isNotEmpty()) FieldHelp(join.reminderError, error = true)
            }
        }
    }
    join.explanation?.let { explanation -> ExplanationSheet(explanation) { join.explanation = null } }
    join.closingWarning?.let { (machineId, submitting) ->
        val context = join.context()
        val machine = join.options().firstOrNull { it.id == machineId }
        if (context != null && machine != null) {
            AppSheet(onDismiss = { join.closingWarning = null }) {
                SheetTitle(WaitEstimateCopy.CLOSING_WARNING_TITLE)
                SheetText(OnlineJoinRules.closingWarningText(machine, join.options(), context, System.currentTimeMillis(), submitting = submitting))
                SheetActions(
                    confirmText = if (submitting) WaitEstimateCopy.CLOSING_WARNING_CONFIRM else "选择 ${machine.name}",
                    icon = OperationIcon.JOIN_QUEUE.takeIf { submitting },
                    onConfirm = join::confirmClosing,
                    onCancel = { join.closingWarning = null }
                )
            }
        }
    }
}

/** J4-a 为他人线上加入排队: the QQ number and the machine, then 查询玩家资料. */
@Composable
private fun LookupPage(join: OnlineJoinController, callbacks: OnlineJoinCallbacks) {
    val context = join.context()
    FullPage(
        title = "加入排队",
        icon = OperationIcon.JOIN_QUEUE,
        subtitle = "使用已在现场终端创建的玩家资料",
        onBack = callbacks.onBack,
        bottom = { BarButton(if (join.busy) "正在查询" else "查询玩家资料", onClick = join::lookUp, enabled = !join.busy) }
    ) {
        NoticeBox(
            "为他人线上加入排队",
            OnlineCheckInCopy.forOther(context?.state?.onlineCheckIn ?: OnlineCheckInRule.BEFORE_1_1_0),
            NoticeTone.ABSENCE,
            top = 16.dp
        )
        SectionLabel("QQ 号")
        InputField(
            value = join.qq,
            onValueChange = { typed -> join.qq = typed.filter(Char::isDigit).take(12) },
            placeholder = "输入玩家资料绑定的 QQ 号",
            error = join.state.error.isNotEmpty(),
            keyboardType = KeyboardType.Number,
            autoFocus = true
        )
        FieldHelp(join.state.error.ifEmpty { "没有找到资料时，请先在现场终端依次点按右上角的 ⋮ 和“玩家资料库”，创建玩家资料并填写 QQ 号。" }, error = join.state.error.isNotEmpty())
        if (context != null) MachineChoices(join, context, "机台")
    }
}

/** J4 确认加入排队 (own profile, or the one looked up). */
@Composable
private fun ConfirmOnlinePage(join: OnlineJoinController, view: QueueView?, callbacks: OnlineJoinCallbacks) {
    val state = join.state
    val lookup = state.lookup ?: return
    val profile = lookup.profile
    val context = join.context() ?: return
    val machine = join.machine()
    val options = join.options()
    val choices = join.choices
    val self = join.audience == OnlineJoinAudience.SELF
    FullPage(
        title = "加入排队",
        icon = OperationIcon.JOIN_QUEUE,
        subtitle = OnlineJoinRules.confirmSubtitle(machine),
        onBack = callbacks.onBack,
        bottom = {
            BarReason(OnlineJoinRules.blockedReason(machine, profile, choices))
            BarButton(
                if (join.busy) "正在提交" else "完成并加入排队",
                onClick = join::submit,
                icon = OperationIcon.JOIN_QUEUE.imageVector.takeIf { !join.busy },
                enabled = !join.busy && OnlineJoinRules.canSubmit(machine, profile, choices)
            )
            // J4: the text button under the bar; for someone else, back to the lookup (website: 返回查询).
            Box(Modifier.fillMaxWidth().height(40.dp).clickable(onClick = if (self) callbacks.onOther else callbacks.onBack), contentAlignment = Alignment.Center) {
                ButtonIconAndText(if (self) "为他人线上加入排队" else "返回查询", OperationIcon.JOIN_QUEUE.takeIf { self }, SystemBlue, 15.sp)
            }
        }
    ) {
        ProfileSummaryCard(
            profile.profileId ?: profile.qqNumber,
            profile.nickname,
            profile.gender,
            profile.publicPlayerId,
            profile.qqNumber,
            view.ownAvatarUrl(profile.profileId, profile.publicPlayerId)
        )
        MachineChoices(join, context, "机台")
        val operations = context.queueOperations
        val passingAvailable = OnlineJoinRules.passingAvailable(machine, profile, operations)
        val passingTick: @Composable (Boolean) -> Unit = { nested ->
            val ticked = OnlineJoinRules.passingTicked(machine, profile, choices, operations)
            TickRow(ticked, SoloPassCopy.SOLO_TICK_BOX_LABEL, SoloPassCopy.SOLO_TICK_BOX_NOTE, nested = nested, onHelp = {
                join.explanation = Explanation(SoloPassCopy.DETAILS_TITLE, SoloPassCopy.detailsBlocks().map { DetailBlock(it) }, 0)
            }) {
                join.setPassing(!ticked)
                if (!ticked && !profile.passingExplanationShown && join.explained.add("passing")) {
                    join.explanation = Explanation(SoloPassCopy.DETAILS_TITLE, SoloPassCopy.detailsBlocks().map { DetailBlock(it) }, 5)
                }
            }
        }
        if (OnlineJoinRules.needsPreference(machine, profile)) {
            SectionLabel("本次游玩偏好")
            RowGroup {
                RadioRow(choices.preference == "SOLO", PlayPreference.SOLO.label, QueueActions.preferenceDescription(PlayPreference.SOLO)) {
                    join.selectPreference("SOLO")
                }
                if (passingAvailable && choices.preference == "SOLO") passingTick(true)
                RowDivider(0.dp)
                RadioRow(
                    choices.preference == "OPEN_TO_JOIN",
                    PlayPreference.OPEN_TO_JOIN.label,
                    QueueActions.preferenceDescription(PlayPreference.OPEN_TO_JOIN),
                    badge = QueueActions.PREFERENCE_RECOMMENDED_BADGE
                ) { join.selectPreference("OPEN_TO_JOIN") }
            }
        } else if (OnlineJoinRules.soloByDefault(machine, profile) && passingAvailable) {
            SectionLabel("本次游玩偏好")
            RowGroup {
                Text(
                    "本次将使用“单人游玩”。",
                    color = PrimaryText,
                    fontSize = 15.sp,
                    lineHeight = 20.sp,
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp)
                )
                passingTick(false)
            }
        }
        val paired = OnlineJoinRules.pairedMachine(machine, options)
        if (paired != null) {
            RowGroup {
                TickRow(
                    choices.queuesAtBoth,
                    PairedQueueCopy.tickBoxLabel(paired.name),
                    PairedQueueCopy.TICK_BOX_NOTE,
                    onHelp = { join.explanation = Explanation(PairedQueueCopy.DETAILS_TITLE, PairedQueueCopy.detailsBlocks(paired.name), 0) }
                ) {
                    val turnedOn = !choices.queuesAtBoth
                    join.setPaired(turnedOn)
                    if (turnedOn && !profile.pairedQueueExplanationShown && join.explained.add("paired")) {
                        join.explanation = Explanation(PairedQueueCopy.DETAILS_TITLE, PairedQueueCopy.detailsBlocks(paired.name), 5)
                    }
                }
            }
        }
        if (OnlineJoinRules.singlePlayerMachine(machine) && machine != null) {
            NoticeBox("本次将使用“单人游玩”", "${machine.name} 仅能容纳一人游玩。玩家资料中的默认游玩偏好不会改变。", NoticeTone.INFO)
        }
        // As on the website: last, as words under their own heading, not on a green card (2026-12-22).
        SectionLabel("签到")
        CheckInNotice(context.state.onlineCheckIn, created = false, self = self, top = 8.dp, kept = view?.profileKept == true)
        if (!profile.setupComplete) {
            PageNote("这份玩家资料尚未补全排队通知设置和 QQ 显示范围。线上登记可以先创建；到场后须先在现场终端补全资料，才能签到。")
        }
        if (!self) {
            NoticeBox(
                "请确认已取得这名玩家的同意",
                "线上登记只代表排队意向，不代表这名玩家已到场。请把机台和签到规则告知这名玩家，并由其本人到现场完成签到。",
                NoticeTone.ABSENCE
            )
        }
        if (state.error.isNotEmpty()) FieldHelp(state.error, error = true)
    }
}

/** The machines as rows with a round mark (J4, J4-a), grouped when the venue has groups. */
@Composable
private fun MachineChoices(join: OnlineJoinController, context: OnlineJoinContext, label: String) {
    val groups = OnlineJoinRules.machineGroups(join.state.lookup, context)
    SectionLabel(label)
    groups.forEach { group ->
        if (groups.size > 1) {
            Text(group.name, color = SecondaryText, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 10.dp))
        }
        RowGroup {
            group.machines.forEachIndexed { index, machine ->
                if (index > 0) RowDivider(0.dp)
                val row = OnlineJoinRules.machineRow(machine, context)
                // The wait follows the tick box for the two machines, as the website's summary.
                val wait = if (machine.id == join.choices.machineId && join.state.step == OnlineJoinStep.CONFIRM) {
                    OnlineJoinRules.waitSummary(machine, join.options(), join.choices) ?: row.wait
                } else {
                    row.wait
                }
                MachineRadioRow(machine.id == join.choices.machineId, machine.name, row.description, row.badge, wait, machine.available) {
                    join.selectMachine(machine)
                }
            }
        }
    }
}

/**
 * A machine row with a round mark, as the terminal's radio list (2026-12-22): name and its line,
 * then 新登记预计等待 on the right, or why it cannot be chosen in grey words (no tag).
 */
@Composable
internal fun MachineRadioRow(
    selected: Boolean,
    name: String,
    description: String,
    badge: String,
    wait: String,
    enabled: Boolean,
    onClick: () -> Unit
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    Row(
        Modifier.fillMaxWidth().background(if (selected) SelectedRowBackground else Color.Transparent)
            .clickable { if (enabled) onClick() else com.abcccc.maimaiqueue.showDisabledActionReason(context, name, description.ifEmpty { badge }.ifEmpty { null }) }
            .heightIn(min = com.abcccc.maimaiqueue.MinTouchTarget)
            .padding(horizontal = com.abcccc.maimaiqueue.QueueSpacing.L, vertical = com.abcccc.maimaiqueue.QueueSpacing.M),
        verticalAlignment = if (description.isEmpty()) Alignment.CenterVertically else Alignment.Top
    ) {
        com.abcccc.maimaiqueue.DialogRadio(selected, enabled, Modifier.padding(top = if (description.isEmpty()) 0.dp else 1.dp))
        Spacer(Modifier.width(com.abcccc.maimaiqueue.QueueSpacing.L))
        Column(Modifier.weight(1f)) {
            Text(name, color = if (enabled) PrimaryText else TertiaryText, fontSize = com.abcccc.maimaiqueue.QueueTextSize.Control, fontWeight = FontWeight.Medium, lineHeight = 21.sp)
            if (description.isNotEmpty()) {
                Text(description, color = if (enabled) SecondaryText else TertiaryText, fontSize = com.abcccc.maimaiqueue.QueueTextSize.Caption, lineHeight = 17.sp, modifier = Modifier.padding(top = 2.dp))
            }
        }
        when {
            badge.isNotEmpty() -> Text(
                badge,
                color = TertiaryText,
                fontSize = com.abcccc.maimaiqueue.QueueTextSize.Caption,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.padding(start = 8.dp).align(Alignment.CenterVertically)
            )
            wait.isNotEmpty() -> Column(horizontalAlignment = Alignment.End, modifier = Modifier.padding(start = 10.dp).align(Alignment.CenterVertically)) {
                Text(WaitEstimateCopy.NEW_REGISTRATION_WAIT_LABEL, color = TertiaryText, fontSize = com.abcccc.maimaiqueue.QueueTextSize.Caption, lineHeight = 16.sp)
                Text(wait, color = PrimaryText, fontSize = com.abcccc.maimaiqueue.QueueTextSize.Control, fontWeight = FontWeight.SemiBold, lineHeight = 20.sp)
            }
        }
    }
}
