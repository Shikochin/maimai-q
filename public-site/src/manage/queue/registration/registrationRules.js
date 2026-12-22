// What the registration menu offers now, as the terminal's menu decides it (RegistrationRules and
// registrationRules of ManagementQueueSheets.kt), and the menu's 撤回 sentence.
import { QUEUE_NO_EDIT_REASON } from '../sheetScope.js'
import { fixedPartner, registrationStoppedReason } from '../queueSheets.js'
import { canEnterPlaying, canMarkNoShow, noShowUnavailableReason, positionNameOf, postponed } from '../queueTab.js'

/**
 * { stoppedReason, canMoveIn, noShowReason }: [stoppedReason] empty while the machine is in use,
 * otherwise the terminal's sentence; [noShowReason] null when 未到场 is not offered (a pending
 * online registration), empty when it can be recorded, otherwise why it cannot. [index] the
 * registration's waiting position, null the playing position.
 */
export function registrationRules(scope, machine, registration, index) {
  const playing = index === null
  const stoppedReason = machine.operational ? '' : registrationStoppedReason(registration)
  const firstIndex = scope.firstWaitingIndex(machine)
  // The terminal's condition: one registration of the first waiting position, also of a pair
  // (the confirmation then says the fixed pair is released; maintainer 2026-12-21).
  const canMoveIn = !playing && index === firstIndex && machine.capacity > 1 && machine.playing.length === 1 &&
    canEnterPlaying(registration)
  // The terminal's order: stopped, then the registration's own state, then whether it is its turn.
  let noShowReason = null
  if (!registration.pendingCheckIn) {
    if (!scope.canEdit) noShowReason = QUEUE_NO_EDIT_REASON
    else if (stoppedReason) noShowReason = stoppedReason
    else {
      noShowReason = noShowUnavailableReason([registration]) ||
        (canMarkNoShow(machine, registration) ? '' : '现在还未轮到这名玩家游玩，不能记录为未到场。')
    }
  }
  return { stoppedReason, canMoveIn, noShowReason }
}

/**
 * Whether [step] ({ kind, … }), chosen earlier, still applies (RegistrationRules.allows);
 * otherwise the sheet says that the queue changed.
 */
export function registrationStepAllowed(rules, step, scope, registration) {
  const playing = registration.position === 'PLAYING'
  const pending = registration.pendingCheckIn
  const running = scope.canEdit && !rules.stoppedReason
  switch (step.kind) {
    case 'menu':
    case 'log':
      return true
    case 'remove':
      return scope.canEdit
    case 'transferChoose':
    case 'transferConfirm':
      return scope.canEdit && !playing && !pending
    case 'pencilChoice':
    case 'rename':
    case 'preference':
      return running && !pending
    case 'claim':
    case 'claimConfirm':
      return running && !pending && registration.registrationType === 'TEMPORARY'
    case 'postpone':
    case 'postponeConfirm':
      return running && !playing && !pending && !postponed(registration) && !registration.onlineRegistrationNotPlayed
    case 'withdraw':
      return running && playing
    case 'moveIntoPlaying':
      return running && rules.canMoveIn
    case 'noShow':
    case 'noShowConfirm':
      return rules.noShowReason === ''
    default:
      return false
  }
}

/**
 * The sentences of 撤回至等待顺序？ (managementWithdrawConfirmText): the terminal's, saying what
 * happens to the round, the fixed pair and the preferences (copy consistency 2026-12-21).
 */
export function withdrawConfirmText(machine, registrations, wholePosition) {
  const label = positionNameOf(machine, null)
  const registration = registrations.length === 1 ? registrations[0] : null
  const remaining = registration ? machine.playing.find((item) => item.registrationId !== registration.registrationId) : null
  if (wholePosition || !registration) {
    return `如果这些登记对应的玩家均未参加本轮游玩，可撤回${label} 中的全部登记。撤回后，这些登记将按原有顺序回到队首，系统不会记录本轮游玩。` +
      `${label} 会保持空缺，系统不会自动开始下一轮。如需调整等待顺序或更改本次游玩偏好，请在撤回后操作。`
  }
  if (!remaining) {
    return `确认后，“${registration.displayId}”的登记将回到队首，${label} 会保持空缺，系统不会自动开始下一轮。这份登记的游玩偏好不会改变。`
  }
  if (registration.fixedPair) {
    return `“${registration.displayId}”和“${remaining.displayId}”当前为固定组合。确认后，固定组合将解除，两份登记的本次游玩偏好都将改为“允许他人加入”。` +
      `“${registration.displayId}”的登记将回到队首，“${remaining.displayId}”的登记仍在${label}。`
  }
  return `确认后，“${registration.displayId}”的登记将回到队首，“${remaining.displayId}”的登记仍在${label}。两份登记的本次游玩偏好仍为“允许他人加入”。`
}

/**
 * The sentences of 补入至游玩位置？ (managementMoveIntoPlayingText): the terminal's, saying whose
 * preference changes and the fixed pair it leaves (copy consistency 2026-12-21).
 */
export function moveIntoPlayingText(machine, registration) {
  const label = positionNameOf(machine, null)
  const names = (list) => list.map((item) => `“${item.displayId}”`).join('和')
  const current = machine.playing.filter((item) => item.registrationId !== registration.registrationId)
  let text = `确认后，“${registration.displayId}”的登记将进入${label}` + (current.length ? `，与${names(current)}共同游玩。` : '。')
  const solo = [...current, registration].filter((item) => !item.fixedPair && item.preference === 'SOLO')
  if (solo.length) text += `${names(solo)}的本次游玩偏好将改为“允许他人加入”。`
  const partner = fixedPartner(registration, [...machine.playing, ...machine.waiting])
  if (partner) {
    text += `“${registration.displayId}”当前与“${partner.displayId}”组成固定组合。补入后，这组固定组合将解除。` +
      `“${partner.displayId}”的登记仍在等待顺序中，本次游玩偏好将改为“允许他人加入”。`
  }
  return text
}

/** What 撤回至等待顺序 does to one registration of the playing position (the terminal's sentences). */
export function withdrawDescription(machine, registration) {
  const label = positionNameOf(machine, null)
  if (machine.playing.length < 2) return `将这份登记撤回等待顺序，${label} 会保持空缺。`
  if (registration.fixedPair) return `只撤回这份登记；确认后会解除固定组合，另一份登记继续留在${label}。`
  return `只撤回这份登记；另一份登记会继续留在${label}，双方游玩偏好保持不变。`
}
