// What the position menu offers now, as the terminal's position menu decides it (PositionRules,
// positionRules and friendCandidates of ManagementQueuePositionSheet.kt).
import { QUEUE_MACHINE_STOPPED_REASON, QUEUE_NO_EDIT_REASON } from './sheetScope.js'
import { transferTargetReason } from './queueSheets.js'
import { FIXED_PAIR_WHILE_POSTPONED_REASON } from './queueTexts.js'
import { canAdvanceTo, canEnterPlaying, canMarkNoShow, nextWaitingGroup, noShowUnavailableReason, postponed } from './queueTab.js'

/** Waiting registrations of the machine that can pair with [registration]. */
export function friendCandidates(machine, registration) {
  return machine.waiting.filter((item) => item.registrationId !== registration.registrationId &&
    !item.fixedPair && !item.pendingCheckIn && !postponed(item))
}

/**
 * The rules of the position [index] (null the playing position) holding [registrations], and why
 * a grey operation is grey (an empty reason: available; null: not offered):
 * { playReason, isNext, enterReason, transferReason, pairReason, releaseReason, canAdvance,
 * canMoveIn, canWithdraw, noShowReason }. [isNext]: the position enters the playing position
 * next (the terminal's nextGroupKeys).
 */
export function positionRules(scope, machine, index, registrations) {
  const playing = index === null
  const stopped = QUEUE_MACHINE_STOPPED_REASON
  const pending = registrations.some((registration) => registration.pendingCheckIn)
  const anyPostponed = registrations.some((registration) => postponed(registration))
  const group = registrations.length > 1
  let playReason = ''
  if (!scope.canEdit) playReason = QUEUE_NO_EDIT_REASON
  else if (!machine.operational) playReason = stopped
  const next = new Set(nextWaitingGroup(machine).map((registration) => registration.registrationId))
  const ids = new Set(registrations.map((registration) => registration.registrationId))
  const isNext = !playing && registrations.length > 0 && sameSet(ids, next)
  const others = scope.otherMachines(machine)

  let transferReason = null
  if (!playing && others.length && registrations.length) {
    if (!scope.canEdit) transferReason = QUEUE_NO_EDIT_REASON
    else if (pending) transferReason = '此位置中有待签到的线上登记，完成现场签到后才能转至其他机台。'
    else if (others.length === 1) transferReason = transferTargetReason(others[0], registrations)
    else if (others.every((target) => transferTargetReason(target, registrations))) {
      transferReason = group ? '其他机台当前都不能接收这些登记。' : '其他机台当前都不能接收这份登记。'
    } else transferReason = ''
  }

  const isPair = registrations.length === 2 && registrations.every((registration) => registration.fixedPair)
  let releaseReason = null
  if (!playing && machine.capacity > 1 && isPair) {
    if (!scope.canEdit) releaseReason = QUEUE_NO_EDIT_REASON
    else if (!machine.operational) releaseReason = stopped
    else if (pending) releaseReason = '此位置中有待签到的线上登记，完成现场签到后才能解除固定组合。'
    else releaseReason = ''
  }

  let pairReason = null
  if (!playing && machine.capacity > 1 && !isPair && registrations.length >= 1 && registrations.length <= 2) {
    const pendingOne = registrations.find((registration) => registration.pendingCheckIn)
    if (!scope.canEdit) pairReason = QUEUE_NO_EDIT_REASON
    else if (!machine.operational) pairReason = '当前机台已停止使用，恢复正常使用后才能组成固定组合。'
    else if (pendingOne) pairReason = `“${pendingOne.displayId}”尚未完成现场签到，签到后才能组成固定组合。`
    else if (anyPostponed) pairReason = FIXED_PAIR_WHILE_POSTPONED_REASON
    else pairReason = ''
  }

  // 未到场 while the position plays or enters next; the terminal's order of reasons.
  let noShowReason = null
  if (registrations.length && !pending) {
    if (playReason) noShowReason = playReason
    else {
      noShowReason = noShowUnavailableReason(registrations)
      if (!noShowReason) {
        if (registrations.every((registration) => canMarkNoShow(machine, registration))) noShowReason = ''
        else if (group) noShowReason = '现在还未轮到这个位置中的玩家游玩，不能记录为未到场。'
        else noShowReason = '现在还未轮到这名玩家游玩，不能记录为未到场。'
      }
    }
  }

  return {
    playReason,
    isNext,
    enterReason: playReason || (next.size === 0 ? '当前没有可以进入游玩位置的登记。' : ''),
    transferReason,
    pairReason,
    releaseReason,
    canAdvance: canAdvanceTo(machine, index, registrations, scope.nowMillis),
    canMoveIn: !playing && index === scope.firstWaitingIndex(machine) && machine.capacity > 1 && machine.playing.length === 1 &&
      registrations.length === 1 && registrations.every((registration) => canEnterPlaying(registration)),
    canWithdraw: playing && registrations.length > 0,
    noShowReason
  }
}

/** Whether [step] ({ kind, … }), chosen earlier, still applies (PositionRules.allows). */
export function positionStepAllowed(rules, step, scope) {
  switch (step.kind) {
    case 'menu':
      return true
    case 'remove':
      return scope.canEdit
    case 'transferChoose':
    case 'transferConfirm':
      return rules.transferReason === ''
    case 'release':
      return rules.releaseReason === ''
    case 'pairConfirm':
    case 'friendMethod':
    case 'friendExisting':
    case 'friendExistingConfirm':
    case 'friendCreate':
    case 'friendProfile':
    case 'friendProfileConfirm':
    case 'friendTemporary':
    case 'friendTemporaryConfirm':
      return rules.pairReason === ''
    case 'advance':
      return rules.canAdvance && !rules.playReason
    case 'moveIntoPlaying':
      return rules.canMoveIn && !rules.playReason
    case 'withdraw':
      return rules.canWithdraw && !rules.playReason
    case 'noShow':
    case 'noShowConfirm':
      return rules.noShowReason === ''
    default:
      return false
  }
}

function sameSet(first, second) {
  if (first.size !== second.size) return false
  for (const item of first) if (!second.has(item)) return false
  return true
}
