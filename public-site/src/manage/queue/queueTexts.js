// The terminal's and the player app's sentences that the registration and position sheets use,
// outside ManagementQueue*.kt: SoloPassingTexts.kt, PairedMachineQueueNotices.kt, the menus'
// texts of QueueTerminalUi.kt, RemoteQueueOperations.kt and ManagementQueueActions.kt. Word for
// word; change them only together with the app.

// --- SoloPassingTexts.kt ---------------------------------------------------------------------

/** The tick box inside the 单人游玩 choice: a full sentence, not a title. */
export const SOLO_PASSING_CHOICE =
  '前方的登记允许他人加入，却因这份登记单人游玩而独自占用一个等待位置时，允许后方的登记越过这份登记与前方的登记共同游玩。'

/** The small text under SOLO_PASSING_CHOICE. */
export const SOLO_PASSING_HINT =
  '后方的登记也允许他人加入时，可以越过这份登记，与前方的登记共同游玩。' +
  '越过不会推迟这份登记及其他登记的游玩轮次，但这份登记可能因前方一轮改为两人游玩而稍晚进入游玩位置。'

const SOLO_PASSING_CANCEL = '可以在“更改游玩偏好”中取消。'

/** The tick box of a fixed pair: a full sentence, not a title. */
export const FIXED_PAIR_PASSING_CHOICE =
  '前方的登记允许他人加入，却因这组固定组合排在其后而独自占用一个等待位置时，允许后方的登记越过这组固定组合与前方的登记共同游玩。'

/** The small text under FIXED_PAIR_PASSING_CHOICE. */
export const FIXED_PAIR_PASSING_HINT =
  '后方的登记也允许他人加入时，可以越过这组固定组合，与前方的登记共同游玩。' +
  '越过不会推迟这组固定组合及其他登记的游玩轮次，但这组固定组合可能因前方一轮改为两人游玩而稍晚进入游玩位置。'

const FIXED_PAIR_PASSING_CANCEL = '可以在位置菜单或“更改游玩偏好”中取消。'

/** The title of the explanation of letting others pass. */
/** The explanation of the tick box for the two machines (PairedMachineQueueNotices.kt), word for word. */
export const PAIRED_MACHINE_ARRANGEMENT_DETAILS_TITLE = '自动在两台机台之间安排登记'
export function pairedMachineArrangementDetails(pairedMachineName, leadMinutes = 12) {
  return [
    '开启后，这份登记仍在当前机台排队。',
    `${pairedMachineName} 能够更早安排这份登记游玩时，其等待顺序中会显示预览。预览持续显示至少 ${leadMinutes} 分钟后，登记才会自动转至 ${pairedMachineName} 并进入游玩位置。`,
    '这份登记可能比当前机台的预计时间更早被安排游玩。预览显示一段时间后，系统会发送排队通知。请留意现场提示和通知，合理安排时间。',
    `自动转至 ${pairedMachineName} 后未到场时，登记会回到当前机台原来的等待顺序，未到场记录不会增加，这项选择同时取消。`,
    '游玩一轮之后，登记会保留在上次游玩的机台，这项选择保持开启。',
    [
      '以下情况，登记不会被安排到另一机台：',
      '· 暂缓一次、轮空一次、暂时离开和待签到期间。',
      '· 等待顺序被调整、登记从游玩位置撤回，或在排队期间开启这项选择之后，直到这份登记游玩一轮。',
      '· 固定组合。'
    ].join('\n'),
    '可以在“更改游玩偏好”中取消。'
  ]
}

export const PASSING_DETAILS_TITLE = '允许后方的登记越过'

/** The explanation of letting others pass, for one registration or for a fixed pair. */
export function passingDetails(fixedPair) {
  const subject = fixedPair ? '这组固定组合' : '这份登记'
  return [
    `开启后，${subject}真实的等待顺序不变。`,
    `前方的登记允许他人加入，却因${subject}而独自占用一个等待位置时，` +
      `后方同样允许他人加入的登记可以越过${subject}，与前方的登记共同游玩。`,
    `越过不会使${subject}晚一轮游玩；系统在每次越过前都会核对，会使任何登记晚一轮时不会越过。` +
      `前方一轮由一人游玩改为两人游玩，${subject}进入游玩位置的时间可能稍晚。`,
    `越过${subject}的登记会在首页显示“将越过”。` +
      (fixedPair ? '可以随时在位置菜单或“更改游玩偏好”中取消。' : '可以随时在“更改游玩偏好”中取消。')
  ]
}

/**
 * The kind of a SoloPassingState as queueTab.js passingState gives it: 'enabled', 'scheduled'
 * (the positions on screen show [passer] passing it to play with [front]) or 'playing' ([passer]
 * passed it and plays with [front] in this round).
 */
function passingKind(state) {
  return state?.kind === 'playing' || state?.kind === 'scheduled' ? state.kind : 'enabled'
}

/**
 * The menu line for a SoloPassingState, as { before, highlighted, after } (the part about the
 * pass highlighted). [fixedPair] words it for the two registrations of a fixed pair.
 */
export function soloPassingStatusText(state, fixedPair = false) {
  const subject = fixedPair ? '这组固定组合' : '这份登记'
  const cancel = fixedPair ? FIXED_PAIR_PASSING_CANCEL : SOLO_PASSING_CANCEL
  const kind = passingKind(state)
  if (kind === 'scheduled') {
    return {
      before: `前方的“${state.front}”与后方的“${state.passer}”均允许他人加入，`,
      highlighted: `“${state.passer}”将越过${subject}与“${state.front}”共同游玩`,
      after: `，${subject}的游玩轮次不会推迟。${cancel}`
    }
  }
  if (kind === 'playing') {
    return {
      before: `前方的“${state.front}”与后方的“${state.passer}”均允许他人加入，`,
      highlighted: `“${state.passer}”越过${subject}，正在与“${state.front}”共同游玩`,
      after: `，${subject}的游玩轮次未推迟。${cancel}`
    }
  }
  return { before: `已允许后方的登记越过${subject}与前方的登记共同游玩。${cancel}`, highlighted: null, after: '' }
}

// --- PairedMachineQueueNotices.kt ------------------------------------------------------------

/**
 * What a confirmation says before an action changes a waiting place by hand: the registrations
 * named here will not be arranged to the other machine until they have played a round. Null when
 * no registration is affected.
 */
export function pairedMachinePlaceGivenUpNotice(displayIds, operationWord, pairedMachineName) {
  if (!displayIds.length) return null
  const names = displayIds.slice(0, 3).map((id) => `“${id}”`).join('、')
  const suffix = displayIds.length > 3 ? `等 ${displayIds.length} 份登记` : ''
  const subject = displayIds.length === 1 ? '这份登记' : '这些登记'
  return `${names}${suffix}已允许系统在当前机台和 ${pairedMachineName} 之间安排登记。` +
    `${operationWord}后，${subject}游玩一轮之前，不会被安排到另一机台。`
}

/** The label of the tick box. */
export function pairedMachineArrangementLabel(pairedMachineName) {
  return `允许系统在当前机台和 ${pairedMachineName} 之间安排登记`
}

/** The small text under the tick box. */
export const PAIRED_MACHINE_ARRANGEMENT_HINT = '开启后，这份登记将在符合条件时自动转至能够更早安排游玩的机台。'

/** Said of a registration that the system leaves at its machine until it has played. */
export const PAIRED_MACHINE_ARRANGEMENT_NOT_BEFORE_A_ROUND = '这份登记游玩一轮之前，不会被安排到另一机台。'

/** The small text under the tick box while it is being turned on for a registration already waiting. */
export const PAIRED_MACHINE_ARRANGEMENT_STARTS_LATER_HINT = PAIRED_MACHINE_ARRANGEMENT_HINT + PAIRED_MACHINE_ARRANGEMENT_NOT_BEFORE_A_ROUND

export const PAIRED_MACHINE_ARRANGEMENT_FIXED_PAIR_REASON = '固定组合只能在当前机台游玩。'

/**
 * What the confirmation of a transfer by hand adds for registrations whose box is on. Within the
 * pair the choice stays; a transfer to any other machine ends it.
 */
export function pairedMachineTransferNotice(displayIds, sourceMachineName, pairedMachineName, destinationIsPairedMachine, destinationMachineName) {
  if (!displayIds.length) return null
  const names = displayIds.slice(0, 3).map((id) => `“${id}”`).join('、')
  const suffix = displayIds.length > 3 ? `等 ${displayIds.length} 份登记` : ''
  const allowed = `${names}${suffix}已允许系统在 ${sourceMachineName} 和 ${pairedMachineName} 之间安排登记。`
  if (destinationIsPairedMachine) {
    return allowed + `登记留在 ${sourceMachineName} 排队时，也可能被更早安排到 ${pairedMachineName} 游玩；` +
      `转至 ${pairedMachineName} 后，只能加入其队尾。`
  }
  return allowed + `转至 ${destinationMachineName} 后，将取消系统在 ${sourceMachineName} 和 ${pairedMachineName} 之间的安排。`
}

/** Added to the no-show choices when the screen cannot tell which registrations the system arranged here. */
export const PAIRED_MACHINE_ARRIVAL_NO_SHOW_GENERAL_NOTICE =
  '自动转至当前机台后未到场的登记，能返回原机台时将恢复原来的等待顺序。' +
  '返回后，未到场记录不会增加，系统在两台机台之间的安排同时取消。其余登记按所选方式处理。'

// --- the menus of the terminal (QueueTerminalUi.kt) ----------------------------------------------

/** The headings of the two panels for unusual cases at the bottom of the menus. */
export const CORRECTION_SECTION_TITLE = '屏幕记录与现场不一致时'
export const NO_SHOW_SECTION_TITLE = '玩家不在现场时'

/** Was 补入当前游玩位置 (maintainer, 2026-11-28). */
export const MOVE_INTO_PLAYING_ACTION = '补入至游玩位置'

export const REGISTRATION_LOG_ACTION = '查看日志'

/** When 移至队尾 fits a no-show: the first time, also when it is not known whether the player comes back. */
export function noShowMoveToTailFits(players, repeated) {
  return repeated ? `${players}会回来，但需要一些时间。` : `${players}会稍晚回来，或无法确认是否回来。`
}

/** When removing fits a no-show: the first time only a player surely gone; later also one not known to come back. */
export function noShowRemoveFits(players, broad) {
  return broad ? `${players}不会回来，或无法确认是否回来。` : `已确认${players}不会回来。`
}

/** The reminder on removing other players' registrations (maintainer, 2026-12-13/14). */
export function removalReminder(group) {
  return `除非已确认${group ? '这组玩家' : '这名玩家'}不会回来，或现场有明确要求，否则不应移除他人的登记。`
}

/** The line under the 未到场 button on a removal confirmation, when the button can be used. */
export function removalNoShowExplanation(group) {
  return group
    ? '应记录这组玩家未到场，并选择如何处理这组登记。'
    : '应记录这名玩家未到场，并选择如何处理这份登记。'
}

/** How a wait of more than two hours is shown (maintainer, 2026-11-28). */
export const LONG_WAIT_TEXT = '2 小时以上'
/** WaitEstimator.LONG_WAIT_MINUTES. */
const LONG_WAIT_MINUTES = 120

/**
 * A shown wait in words: below an hour in minutes (约 45 分钟), from an hour on in hours and
 * minutes without a zero (约 1 小时 15 分钟, 约 2 小时), above two hours 2 小时以上.
 * [earliest] puts 最快 before an estimate that is the earliest time.
 */
export function formatWaitAmount(minutes, earliest = false) {
  if (minutes > LONG_WAIT_MINUTES) return LONG_WAIT_TEXT
  let amount
  if (minutes >= 60) {
    const hours = Math.floor(minutes / 60)
    const rest = minutes % 60
    amount = rest === 0 ? `${hours} 小时` : `${hours} 小时 ${rest} 分钟`
  } else {
    amount = `${minutes} 分钟`
  }
  return earliest ? `最快约 ${amount}` : `约 ${amount}`
}

/**
 * The wait of a waiting position. [uncertain] marks an estimate that a move between the two
 * machines of a pair may make wrong; it is then the earliest time and says so.
 */
export function formatPositionWaitEstimate(minutes, uncertain = false) {
  if (minutes === null || minutes === undefined) return '暂时无法估算'
  if (minutes <= 0) return uncertain ? '可能很快可以游玩' : '预计很快可以游玩'
  return `${formatWaitAmount(minutes, uncertain)}后游玩`
}

// --- RemoteQueueOperations.kt, ManagementQueueActions.kt ---------------------------------------

/** Why 暂缓一次 is grey (2026-11-25); the same sentence on the terminal, website and Bot. */
export const DEFER_ONE_ROUND_USED_REASON = '这份登记已暂缓过一次，游玩一轮之后才能再次暂缓。'

/** Why a checked-in online registration that has not played cannot be postponed. */
export const ONLINE_REGISTRATION_POSTPONE_REASON = '已签到的线上登记在游玩一轮之前不能延后。'

/** Told by the management app, which names no single registration. */
export const FIXED_PAIR_WHILE_POSTPONED_REASON = '将暂缓一次、将轮空一次或暂时离开的登记不能组成固定组合，请先取消暂缓一次、轮空一次或暂时离开。'

/** Why a no-show of a checked-in online registration that has not played yet offers one outcome. */
export const ONLINE_REGISTRATION_NO_SHOW_REMOVAL_ONLY = '线上登记第一次轮到时未到场，只能移除登记。'

/** Under the two outcomes that are not offered in that case. */
export const ONLINE_REGISTRATION_NO_SHOW_CHOICE_UNAVAILABLE = '线上登记第一次轮到时不提供。'

/** Under the counts of a registration that missed its turn (NO_SHOW_CLEARS_NOTE). */
export const NO_SHOW_CLEARS_NOTE = '正常完成一次游玩后，未到场记录会自动清除。'

/** What a temporary registration cannot do, in its menu's card (TEMPORARY_REGISTRATION_LIMITS). */
export const TEMPORARY_REGISTRATION_LIMITS =
  '这份登记没有关联玩家资料。玩家只能在现场终端上操作这份登记，不会收到排队通知，系统也不会在两台机台之间安排这份登记。'

/** The time an online registration has for its check-in, and its turn before it (OnlineCheckInCopy). */
export const ONLINE_CHECK_IN_LIMIT = '请在创建线上登记后的 45 分钟内完成现场签到，超过时限仍未签到的登记会自动移除。'
export const ONLINE_CHECK_IN_TURN = '即使未满 45 分钟，首次轮到时仍未签到，登记也会轮空一次并移至队尾；再次轮到时仍未签到，登记会自动移除。'
export const ONLINE_CHECK_IN_TURN_AFTER_SKIP = '这份登记已轮空一次。即使未满 45 分钟，再次轮到进入游玩位置时仍未签到，登记会自动移除。'

/** Under a wait that the moves between the two machines of a pair may change (UNCERTAIN_WAIT_NOTE). */
export const UNCERTAIN_WAIT_NOTE = '受系统在两台机台之间安排登记的影响，等待时间可能不准确，请以现场实际情况为准。'
