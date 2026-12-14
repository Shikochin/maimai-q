// The helpers of the sheets of 排队登记 (the top-level management* functions of
// ManagementQueueSheets.kt, the prefix dropped). Pure functions on the objects of parseOverview;
// no import of queueTab.js here, so that queueTab.js can import from this module.
import { ONLINE_REGISTRATION_CHECK_IN_MINUTES } from '../model.js'
import { registrationTime as formatRegistrationTime } from '../format.js'
import { QUEUE_MACHINE_STOPPED_REASON, QUEUE_SHEET_CHANGED } from './sheetScope.js'

/** MANAGEMENT_QUEUE_SHEET_CHANGED and MANAGEMENT_QUEUE_MACHINE_STOPPED_REASON (kept in sheetScope.js). */
export { QUEUE_MACHINE_STOPPED_REASON, QUEUE_SHEET_CHANGED }

/** A registration's name: at most 18 characters, as on the terminal and the player app. */
export const REGISTRATION_NAME_LIMIT = 18

/**
 * The stopped-machine sentence of the registration menu: an online registration that has not
 * checked in cannot move to another machine either (the terminal's registration menu, handoff 8.70).
 */
export function registrationStoppedReason(registration) {
  return registration.pendingCheckIn ? '当前机台已停止使用，恢复正常使用前只能移除登记。' : QUEUE_MACHINE_STOPPED_REASON
}

/**
 * What 认领 does with the play preference, decided as the terminal decides it
 * (ManagementClaimPreference): { kind: 'keep' } sends no preference (the registration keeps its
 * own, a fixed pair stays); { kind: 'solo' } a machine for one, 单人游玩 as the terminal sends it;
 * { kind: 'ask', profilePreference } the profile's default differs and is asked first
 * (ClaimPreferenceMismatchDialog).
 */
export function claimPreference(capacity, registration, profileDefaultPreference) {
  if (capacity === 1) return { kind: 'solo' }
  if (profileDefaultPreference !== 'SOLO' && profileDefaultPreference !== 'OPEN_TO_JOIN') return { kind: 'keep' }
  if (profileDefaultPreference !== registration.preference) return { kind: 'ask', profilePreference: profileDefaultPreference }
  return { kind: 'keep' }
}

/** The other registration of [registration]'s fixed pair among [registrations], or null. */
export function fixedPartner(registration, registrations) {
  const pairId = registration.fixedPair ? registration.fixedPairId : null
  if (!pairId) return null
  return registrations.find((item) => item.registrationId !== registration.registrationId && item.fixedPair && item.fixedPairId === pairId) || null
}

/** What stays with the other registration once a fixed pair is dissolved (remainingPartnerAbsenceNotice). */
export function remainingPartnerNotice(partner) {
  if (partner.deferredOnce) return '另一份登记仍将暂缓一次，并会在下一次轮到后自动解除。'
  if (partner.skipsOneTurn) return '另一份登记仍将轮空一次，并会在下一次轮到时移至队尾。'
  if (partner.temporarilyAway) return `另一份登记仍保持暂时离开和已轮空 ${partner.temporaryAwaySkippedTurns} 次，返回后需要手动取消。`
  return ''
}

/** 转至 右侧·机台 B when there is one other machine, otherwise 转至其他机台. */
export function transferLabel(others) {
  return others.length === 1 ? `转至 ${others[0].name}` : '转至其他机台'
}

/** Why [target] cannot take [registrations], or an empty string (the player app's sentences). */
export function transferTargetReason(target, registrations) {
  if (!target.operational) return `${target.name} 已停止使用，暂不能转入。`
  if (target.capacity === 1 && registrations.some((registration) => registration.fixedPair)) {
    return `${target.name} 仅能容纳一人游玩，请先解除固定组合再转入。`
  }
  if (target.registrationCount + registrations.length > 20 && registrations.length > 1) {
    return `${target.name} 的登记将超过 20 份，无法接收这些登记。`
  }
  if (target.registrationCount + registrations.length > 20) return `${target.name} 的登记将超过 20 份，无法接收这份登记。`
  return ''
}

/** 刚刚, “5 分钟前” up to half an hour, then the clock time (the terminal's formatRegistrationTime). */
export function registrationTime(timeMillis, nowMillis) {
  return formatRegistrationTime(timeMillis, nowMillis)
}

/**
 * 2 分钟前游玩过 or 尚未游玩, as the terminal's registration menu says it after the time it was
 * created; null in the playing position (尚未游玩 would contradict the screen) and while the
 * overview does not say when registrations last played ([known]).
 */
export function lastPlayedFact(known, lastPlayedAtMillis, playing, nowMillis) {
  if (!known || playing) return null
  if (lastPlayedAtMillis === null || lastPlayedAtMillis === undefined) return '尚未游玩'
  return `${registrationTime(lastPlayedAtMillis, nowMillis)}游玩过`
}

/** The same for [registration] (the private overload); nothing from a server that does not forward last_played_at. */
export function lastPlayedFactOf(registration, playing, nowMillis) {
  return lastPlayedFact(registration.lastPlayedKnown, registration.lastPlayedAtMillis, playing, nowMillis)
}

/**
 * Whole minutes, rounded up, until a pending online registration must have checked in: the
 * terminal's 45 minutes from the start of its check-in time (as the player app's
 * Reminders.checkInDeadline). Null when nothing is left or the time is unknown.
 */
export function checkInMinutesLeft(registration, nowMillis) {
  if (!registration.pendingCheckIn) return null
  const startedAt = registration.onlineCheckInStartedAtMillis ?? registration.createdAtMillis
  if (startedAt === null || startedAt === undefined) return null
  const left = startedAt + ONLINE_REGISTRATION_CHECK_IN_MINUTES * 60000 - nowMillis
  return left <= 0 ? null : Math.floor((left + 59999) / 60000)
}
