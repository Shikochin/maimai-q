// 设置 › 现场终端 (ManagementSettingsTerminal.kt; docs/plans/management-additions-2026-12.md, 三 甲组;
// mockup frames C1–C3): the terminal's status with 让现场终端检查更新, the venue's and the
// terminal's names, and the terminal's 界面大小 (the levels of its 应用详情). Every change is a
// command the terminal carries out.
import { clock } from '../format.js'
import { DAYS_OF_WEEK } from '../model.js'
import { normalizedBusinessHours } from './settingsTab.js'

export const UPDATE_CHECK_KEY = 'terminal-update-check'
export const NAMES_KEY = 'terminal-names'
export const SIZE_KEY = 'terminal-size'

/** The orange of an offline terminal and of its offline time (.stat .d.o, .bars i.off). */
/** An offline terminal in red words and red bars (maintainer 2026-12-22: no dots, “这圆点是什么，不要滥用”). */
export const OFFLINE_RED = 'var(--red)'

/** The terminal's TERMINAL_SIZE_LEVELS (TerminalScale.kt): the sizes of its 应用详情. */
export const TERMINAL_SIZE_LEVELS = [1.00, 1.04, 1.07, 1.11, 1.14, 1.18, 1.21]

/**
 * The levels 界面大小 offers (managementSizeLevels): the terminal's, as many as it reports it has
 * (size_level_count, at most the seven above); all seven where it does not say.
 */
export function sizeLevels(status) {
  const reported = status?.sizeLevels
  const count = Number.isInteger(reported) && reported > 0 ? Math.min(reported, TERMINAL_SIZE_LEVELS.length) : TERMINAL_SIZE_LEVELS.length
  return Array.from({ length: count }, (_, index) => index)
}

/**
 * The longest venue name the terminal and the server take (MAX_VENUE_NAME_CHARACTERS; 功能审查后的
 * 调整: 40, no longer 30).
 */
export const NAME_LIMIT = 40

/**
 * The terminal's own limit for its name (MAX_TERMINAL_NAME_CHARACTERS): the server refuses longer
 * names, which would stop every sync (contract, 服务端实现时的调整 1).
 */
export const TERMINAL_NAME_LIMIT = 24

/** The size level as the terminal's 应用详情 names it: 100%, 104% … (managementSizeLevelLabel). */
export function sizeLevelLabel(level) {
  const scale = level == null ? undefined : TERMINAL_SIZE_LEVELS[level]
  return scale === undefined ? '' : `${Math.round(scale * 100)}%`
}

/** What the banners of these pages name: the terminal, or the venue where it has no name. */
export function terminalSubject(overview) {
  return overview.terminalStatus?.terminalName ?? overview.terminalName ?? overview.venueName
}

/** A name trimmed, or null where it is empty or longer than [limit] (managementValidName). */
export function validName(name, limit = NAME_LIMIT) {
  const trimmed = name.trim()
  return trimmed && [...trimmed].length <= limit ? trimmed : null
}

/** Today's time alone (22:46); another day's with its date (managementStatusTime); no seconds (2026-12-22). */
export function statusTime(millis, nowMillis = Date.now()) {
  const time = new Date(millis)
  const now = new Date(nowMillis)
  const today = time.getFullYear() === now.getFullYear() && time.getMonth() === now.getMonth() && time.getDate() === now.getDate()
  return today ? clock(millis) : `${time.getMonth() + 1} 月 ${time.getDate()} 日 ${clock(millis)}`
}

/** A part of the bars of 今天的连接: ONLINE, OFFLINE or LATER (ManagementConnectionSlot). */
export const CONNECTION_SLOT = { ONLINE: 'ONLINE', OFFLINE: 'OFFLINE', LATER: 'LATER' }

/**
 * The span the bars of 今天的连接 cover, [start, end]: today's business hours where they open and
 * close on the same day, else the whole day (the server counts offline time by the natural day).
 */
export function connectionWindow(hours, nowMillis) {
  const now = new Date(nowMillis)
  const midnight = new Date(now.getFullYear(), now.getMonth(), now.getDate()).getTime()
  const day = DAYS_OF_WEEK[(now.getDay() + 6) % 7]
  const normalized = normalizedBusinessHours(hours)
  const today = normalized.useWeeklySchedule ? normalized.weeklyHours[day] : normalized.defaultHours
  if (hours.enabled && today.closingMinutes > today.openingMinutes) {
    return [midnight + today.openingMinutes * 60000, midnight + today.closingMinutes * 60000]
  }
  return [midnight, new Date(now.getFullYear(), now.getMonth(), now.getDate() + 1).getTime()]
}

/**
 * [count] equal parts of [start]..[end]: offline where an offline period ({from, until}) touches
 * it, later where it has not begun.
 */
export function connectionSlots(start, end, offline, nowMillis, count = 24) {
  if (end <= start || count <= 0) return []
  const periods = offline.filter((period) => period.from != null)
  const width = (end - start) / count
  return Array.from({ length: count }, (_, index) => {
    const from = start + Math.trunc(width * index)
    const until = Math.min(start + Math.trunc(width * (index + 1)), nowMillis)
    if (from >= nowMillis) return CONNECTION_SLOT.LATER
    if (periods.some((period) => period.from < until && (period.until ?? nowMillis) > from)) return CONNECTION_SLOT.OFFLINE
    return CONNECTION_SLOT.ONLINE
  })
}

/** The three times under the bars: the start, the middle and the end (24:00 for midnight). */
export function connectionAxis(start, end) {
  const label = (millis, isEnd) => {
    const text = clock(millis)
    return isEnd && text === '00:00' ? '24:00' : text
  }
  return [label(start, false), label(start + Math.trunc((end - start) / 2), false), label(end, true)]
}
