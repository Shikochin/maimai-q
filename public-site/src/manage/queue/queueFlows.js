// The helpers of the steps the sheets of 排队登记 share (the top-level management* functions of
// ManagementQueueFlows.kt, the prefix dropped). The chain of commands and the tick boxes of that
// file (sendManagementChain, runManagementChain, managementPassingStep, managementTerminalStep,
// managementQueueActionSuccess, managementRegistrationShows, managementShownTick, sendAllowsPassing)
// live in store.js; they are re-exported here under the names of this file. No import of
// queueTab.js here, so that queueTab.js can import from this module.
import { clock, dateTime } from '../format.js'
import {
  PREFERENCE_CHANGED,
  QUEUE_WAITING_REASON,
  findRegistration,
  passingStep,
  queueActionSuccess,
  registrationShows,
  sendAllowsPassing,
  sendChain,
  shownTick,
  terminalStep
} from '../store.js'
import { fixedPartner } from './queueSheets.js'

export {
  findRegistration,
  passingStep,
  queueActionSuccess,
  registrationShows,
  sendAllowsPassing,
  sendChain,
  shownTick,
  terminalStep
}

/** MANAGEMENT_PREFERENCE_CHANGED: 更改游玩偏好 with several changes, titled as the player app titles it. */
export { PREFERENCE_CHANGED }
/** MANAGEMENT_QUEUE_WAITING_REASON: said in place of the small text of a box while the terminal has not answered. */
export { QUEUE_WAITING_REASON }

/** The ways of settling a no-show, as the terminal sends them. */
export const NO_SHOW_DEFER = 'DEFER_ONE_ROUND'
export const NO_SHOW_DEFER_GROUP = 'DEFER_GROUP_ONE_ROUND'
export const NO_SHOW_MOVE_TO_TAIL = 'MOVE_TO_TAIL'
export const NO_SHOW_REMOVE = 'REMOVE'

/**
 * ♂ in blue, ♀ in pink; null for 不愿透露. Returned as the Kotlin Pair: [symbol, colour]
 * (the colours of .m-gender.is-male / .is-female).
 */
export function genderMark(gender) {
  if (gender === 'MALE') return ['♂', '#1479d1']
  if (gender === 'FEMALE') return ['♀', '#d6457a']
  return null
}

/**
 * Whether 暂缓一次 was used by [registrations] or their fixed partners among [all] and they have
 * not played since: the engine refuses another (DEFER_ONE_ROUND_ALREADY_USED over fixedGroupKeys).
 */
export function deferOneRoundUsed(registrations, all) {
  return registrations.some((registration) => registration.deferOneRoundUsed || fixedPartner(registration, all)?.deferOneRoundUsed === true)
}

/** HH:mm today, otherwise with the date (M 月 d 日 HH:mm). */
export function logClock(millis, nowMillis = Date.now()) {
  const time = new Date(millis)
  const now = new Date(nowMillis)
  const today = time.getFullYear() === now.getFullYear() && time.getMonth() === now.getMonth() && time.getDate() === now.getDate()
  return today ? clock(millis) : dateTime(millis)
}

/** The title of a chain's green banner: a single command's own sentence; for several, the caller names the whole. */
export function chainSuccess(steps) {
  return steps.length === 1 ? steps[0].success : '操作已完成。'
}

/** What a fixed pair keeps of its postponement when it is released (player app). */
export function fixedPairRetention(registration) {
  if (registration.deferredOnce) return '两份登记的暂缓一次不会因解除固定组合而取消。'
  if (registration.skipsOneTurn) return '两份登记的轮空一次不会因解除固定组合而取消。'
  if (registration.temporarilyAway) {
    return `两份登记当前的暂时离开状态和已轮空 ${registration.temporaryAwaySkippedTurns} 次不会因解除组合而清除。`
  }
  return ''
}
