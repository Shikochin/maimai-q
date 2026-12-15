// The rules of 回溯排队状态 (contract 六) and of the logs of past days (八), a port of those parts of
// ManagementAdditionsApi.kt: the preview the terminal answers with, which entries open the
// rollback, how many operations came after one, and the days a log can be read for. Every field
// is optional: an older server or terminal leaves it out and the page shows what it has.

function isObject(value) {
  return value !== null && typeof value === 'object' && !Array.isArray(value)
}

/** A trimmed string, or null where it is missing or empty (additionString). */
function text(source, name) {
  if (!isObject(source) || source[name] === undefined || source[name] === null) return null
  const value = String(source[name]).trim()
  return value || null
}

/** A positive number, or null (additionLong). */
function long(source, name) {
  if (!isObject(source) || source[name] === undefined || source[name] === null) return null
  const value = Number(source[name])
  return Number.isFinite(value) && value > 0 ? Math.trunc(value) : null
}

function objects(source, name) {
  return Array.isArray(source[name]) ? source[name].filter(isObject) : []
}

/**
 * The result_payload of ROLLBACK_PREVIEW (an object, as parseCommandResult keeps it): what rolling
 * back to eventId would change; null where it is missing or lacks what the rollback needs.
 */
export function parseRollbackPreview(payload) {
  if (!isObject(payload)) return null
  const eventId = text(payload, 'event_id')
  const latestEventId = text(payload, 'latest_event_id')
  if (!eventId || !latestEventId) return null
  const more = Number(payload.undone_more)
  const undone = objects(payload, 'undone').map((item) => ({
    eventId: text(item, 'event_id') || '',
    timeMillis: long(item, 'time') || 0,
    title: text(item, 'title') || '',
    subject: text(item, 'subject') || '',
    source: text(item, 'source') || '',
    machineName: text(item, 'machine_name')
  }))
  // Operations taken back beyond the 50 listed.
  const undoneMore = Number.isFinite(more) ? Math.max(0, Math.trunc(more)) : 0
  return {
    eventId,
    eventTimeMillis: long(payload, 'event_time') || 0,
    eventTitle: text(payload, 'event_title') || '',
    eventSource: text(payload, 'event_source') || '',
    // Sent back with ROLLBACK_APPLY, which the terminal refuses when the queue moved on since.
    latestEventId,
    undone,
    undoneMore,
    // kind: RESTORED, TO_PLAYING, FROM_PLAYING, MOVED or STATE.
    changes: objects(payload, 'changes').map((item) => ({
      registrationId: text(item, 'registration_id') || '',
      name: text(item, 'name') || '',
      kind: text(item, 'kind') || '',
      text: text(item, 'text') || ''
    })),
    keptAfter: objects(payload, 'kept_after').map((item) => ({
      registrationId: text(item, 'registration_id') || '',
      name: text(item, 'name') || '',
      machineName: text(item, 'machine_name')
    })),
    notRestored: objects(payload, 'not_restored').map((item) => ({
      name: text(item, 'name') || '',
      reason: text(item, 'reason') || ''
    })),
    undoneCount: undone.length + undoneMore
  }
}

/** A public queue entry, as opposed to one of the terminal's own records (private_events). */
export function logEntryIsQueueEvent(entry) {
  return !entry.kind && (!entry.visibility || String(entry.visibility).toUpperCase() === 'PUBLIC')
}

/**
 * Whether [entry] opens 回溯排队状态 (the “›” of R1; 功能审查后的调整): an entry of the current queue
 * (its queue_id), public (not one of the terminal's own records: settings, profiles, system, which
 * have no queue state of their own), at or after rollback.availableSinceMillis, in whatever day's
 * list it is shown.
 */
export function logEntryRollbackable(entry, rollback, currentQueueId) {
  if (!rollback || !currentQueueId) return false
  const since = rollback.availableSinceMillis
  if (!since) return false
  if (rollback.queueId && rollback.queueId !== currentQueueId) return false
  if (!String(entry.eventId || '').trim() || entry.occurredAtMillis < since) return false
  if (entry.queueId !== currentQueueId) return false
  return logEntryIsQueueEvent(entry)
}

/**
 * The entry a rollback from [entry] goes back to: the entry itself, or for an entry another one
 * caused (an outcome under its main entry, the visual log) that main entry, on which the terminal
 * keeps the state of the operation and its outcomes (docs/plans/log-visualisation-2026-12.md, 二.8).
 */
export function rollbackPointOf(entry) {
  return entry.parentEventId && entry.parentEventId !== entry.eventId ? { ...entry, eventId: entry.parentEventId } : entry
}

/**
 * Why [entry], which cannot be rolled back to (logEntryRollbackable), cannot (M3 of the visual
 * log; managementRollbackBlockedSentence): REGISTRATION_CLOSED while registration is not open
 * (closing clears the saved states); NOT_SAVED for an entry of this opening the terminal kept no
 * state of (已开始新的队列, past the 500 it keeps, or from before an update); BEFORE_OPENING for
 * one of an earlier opening, as every opening starts a new queue id (or one the server does not say).
 */
export function rollbackBlockKind(entry, overview) {
  if (overview && overview.registrationOpen === false) return 'REGISTRATION_CLOSED'
  const currentQueueId = overview?.queueId ?? null
  return entry.queueId && currentQueueId && entry.queueId === currentQueueId ? 'NOT_SAVED' : 'BEFORE_OPENING'
}

/**
 * How many operations of the same queue came after the entry at [index] of [logs] (newest first):
 * the public entries above it (managementOperationsAfter). Null where the list cannot tell
 * ([complete] false: filtered by source, or a day other than today), and where the list shows none
 * after it but the terminal's newest entry ([latestEventId]) is another one: the list may be
 * behind, so the count would say 0 wrongly.
 */
export function operationsAfter(logs, index, complete, latestEventId) {
  if (!complete || index < 0 || index >= logs.length) return null
  const entry = logs[index]
  // One operation can write several entries with one time (machine A and the paired machine B, a
  // round end and the 暂缓一次 it completed); the terminal rolls back to after all of them.
  const count = logs.slice(0, index).filter((above) => logEntryIsQueueEvent(above) &&
    above.occurredAtMillis !== entry.occurredAtMillis &&
    (above.queueId == null || entry.queueId == null || above.queueId === entry.queueId)).length
  const latestIsSameOperation = latestEventId === entry.eventId ||
    logs.some((other) => other.eventId === latestEventId && other.occurredAtMillis === entry.occurredAtMillis)
  return count === 0 && !latestIsSameOperation ? null : count
}

// --- the log list -------------------------------------------------------------------------------

/** The entries of [logs] once each, by the server's cursor (a day's log can hold an event twice). */
export function distinctLogs(logs) {
  const seen = new Set()
  return logs.filter((entry) => !seen.has(entry.cursor) && seen.add(entry.cursor))
}

/** [current] with the entries of [more] it does not hold yet (by cursor), for 查看更早的操作日志. */
export function appendedLogs(current, more) {
  const known = new Set(current.map((entry) => entry.cursor))
  return [...current, ...more.filter((entry) => !known.has(entry.cursor) && known.add(entry.cursor))]
}

/**
 * The list after reading its newest page again ([page]) while it may hold older pages too
 * (managementRefreshedLogs): the page, then what the list held below it, with the list's cursor
 * for more. Where the page does not reach what the list held (more new entries than a page),
 * only the page, so nothing is skipped.
 */
export function refreshedLogs(current, currentNext, page) {
  const fresh = distinctLogs(page.logs)
  if (!fresh.length || page.nextCursor == null) return { logs: fresh, nextCursor: page.nextCursor }
  const cursors = new Set(fresh.map((entry) => entry.cursor))
  if (!current.some((entry) => cursors.has(entry.cursor))) return { logs: fresh, nextCursor: page.nextCursor }
  // Below the page by the list's own order (the server's: by when each entry happened, since
  // 1.4.0), not by cursor: an entry that reached the server late has a higher cursor than the
  // entries around it, and a cursor test dropped it from the list on every refresh.
  let lastHeld = -1
  current.forEach((entry, index) => { if (cursors.has(entry.cursor)) lastHeld = index })
  const older = current.slice(lastHeld + 1).filter((entry) => !cursors.has(entry.cursor))
  return older.length ? { logs: [...fresh, ...older], nextCursor: currentNext } : { logs: fresh, nextCursor: page.nextCursor }
}

// --- 往日的操作日志 (八) ---------------------------------------------------------------------------

/** The venue's time zone, in which the server counts days. */
export const VENUE_ZONE = 'Asia/Shanghai'

const DAY_PATTERN = /^(\d{4})-(\d{2})-(\d{2})$/

/** A YYYY-MM-DD day as {year, month, day}, or null where it is no real date. */
function parseDay(value) {
  const match = DAY_PATTERN.exec(String(value ?? '').trim())
  if (!match) return null
  const [year, month, day] = [Number(match[1]), Number(match[2]), Number(match[3])]
  const date = new Date(Date.UTC(year, month - 1, day))
  if (date.getUTCFullYear() !== year || date.getUTCMonth() !== month - 1 || date.getUTCDate() !== day) return null
  return { year, month, day }
}

function dayText({ year, month, day }) {
  return `${String(year).padStart(4, '0')}-${String(month).padStart(2, '0')}-${String(day).padStart(2, '0')}`
}

/** Today in the venue's time zone, YYYY-MM-DD. */
export function venueToday(nowMillis = Date.now()) {
  const parts = new Intl.DateTimeFormat('en-CA', { timeZone: VENUE_ZONE, year: 'numeric', month: '2-digit', day: '2-digit' })
    .formatToParts(new Date(nowMillis))
  const part = (type) => parts.find((item) => item.type === type)?.value
  return `${part('year')}-${part('month')}-${part('day')}`
}

function previousDay(value) {
  const day = parseDay(value)
  if (!day) return null
  const date = new Date(Date.UTC(day.year, day.month - 1, day.day - 1))
  return dayText({ year: date.getUTCFullYear(), month: date.getUTCMonth() + 1, day: date.getUTCDate() })
}

/** 今天, 昨天, 12 月 10 日, or with the year when it is another year's (JoinFlowScreens' wording). */
export function logDateLabel(date, today = venueToday()) {
  const day = parseDay(date)
  if (!day) return date
  const text = dayText(day)
  const current = parseDay(today)
  if (text === today) return '今天'
  if (text === previousDay(today)) return '昨天'
  if (current && day.year === current.year) return `${day.month} 月 ${day.day} 日`
  return `${day.year} 年 ${day.month} 月 ${day.day} 日`
}

/** The past days a log can be read for: [logDates] without today, newest first. */
export function pastLogDates(logDates, today = venueToday()) {
  const days = (logDates || []).map(parseDay).filter(Boolean).map(dayText).filter((day) => day < today)
  return [...new Set(days)].sort().reverse()
}
