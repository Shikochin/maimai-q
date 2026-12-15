// The helpers of 操作日志 (ManagementLogsTab.kt): the filters of the list, an entry's time and its
// source in words.
import { clock } from '../format.js'
import { LOG_SOURCE_FILTER_DEFINITIONS, logGroupDefinitions, operationSourceLabel, operationSourceRowLabel } from '../../queue/queueSnapshot.js'

/**
 * 机台, 类别 and 来源 (docs/plans/log-categories-titles-2026-12.md 一, 1.4.0), each starting with
 * 全部, as the app's (LogFilters.kt): [value, name, the line under it in the sheet].
 */
export const LOG_SOURCES = [['ALL', '全部', null], ...LOG_SOURCE_FILTER_DEFINITIONS.map((item) => [item.value, item.label, item.description])]
export const LOG_GROUPS = [['ALL', '全部', null], ...logGroupDefinitions(true).map((item) => [item.value, item.label, item.description])]

/**
 * 机台: 全部 and the machines of the venue, by their internal id (log categories 六), so that a
 * filter keeps its machine when the venue reorders or renames them; the server filters by it.
 */
export function logMachineChoices(machines) {
  return [['ALL', '全部', null], ...(machines || []).map((machine) => [machine.stableId || machine.id, machine.name || `机台 ${machine.id}`, null])]
}

/** How many entries one reading brings, as the app's. */
export const LOG_PAGE_SIZE = 50

/** Today's entries by the time alone (as the mockup's 22:41); earlier ones with the date, as the player app's. */
export function logTime(millis, nowMillis = Date.now()) {
  if (!millis || millis <= 0) return ''
  const time = new Date(millis)
  const now = new Date(nowMillis)
  const today = time.getFullYear() === now.getFullYear() && time.getMonth() === now.getMonth() && time.getDate() === now.getDate()
  return today ? clock(millis) : `${time.getMonth() + 1}/${time.getDate()} ${clock(millis)}`
}

/** The machine of an entry in words (左侧·机台 A), or '' where it has none. */
export function logMachineWord(entry) {
  return entry.machineName || (entry.machineId ? `机台 ${entry.machineId}` : '')
}

/** The source of an entry in words: one 管理端, 系统, 网页端或移动端 for a scan join before 1.4.0. */
export function logSourceWord(value) {
  if (!String(value || '').trim()) return '未知来源'
  const known = ['ON_SITE_TERMINAL', 'QQ_BOT', 'SYSTEM_AUTOMATIC', 'MOBILE_APP', 'WEBSITE_REMOTE', 'MOBILE_DEVICE', 'MANAGEMENT_APP', 'MANAGEMENT_WEB']
  return known.includes(value) ? operationSourceLabel(value) : value
}

/** The source of an entry in a row: 网页端 and 移动端 are one 移动设备 there (1.4.1). */
export function logSourceRowWord(value) {
  return value === 'MOBILE_APP' || value === 'WEBSITE_REMOTE' ? operationSourceRowLabel(value) : logSourceWord(value)
}
