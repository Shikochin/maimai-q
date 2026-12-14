// What the registration menu offers now, as the terminal's menu decides it (RegistrationRules and
// registrationRules of ManagementQueueSheets.kt), and the menu's 撤回 sentence.
import { QUEUE_NO_EDIT_REASON } from '../sheetScope.js'
import { registrationStoppedReason } from '../queueSheets.js'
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
  const ownPosition = machine.waitingPositions.find((position) => position.index === index)
  const canMoveIn = !playing && index === firstIndex && machine.capacity > 1 && machine.playing.length === 1 &&
    ownPosition?.registrations.length === 1 && canEnterPlaying(registration)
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

/** What 撤回至等待顺序 does to one registration of the playing position (the terminal's sentences). */
export function withdrawDescription(machine, registration) {
  const label = positionNameOf(machine, null)
  if (machine.playing.length < 2) return `将这份登记撤回等待顺序，${label} 会保持空缺。`
  if (registration.fixedPair) return `只撤回这份登记；确认后会解除固定组合，另一份登记继续留在${label}。`
  return `只撤回这份登记；另一份登记会继续留在${label}，双方游玩偏好保持不变。`
}
