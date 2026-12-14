// The helpers of 操作日志 (ManagementLogsTab.kt): the sources the list can be filtered by, an
// entry's time and its source in words.
import { clock } from '../format.js'

/** The sources, in the order of the website and the player app (logSourceDefinitions). */
export const LOG_SOURCES = [
  ['ALL', '全部来源'],
  ['ON_SITE_TERMINAL', '现场终端'],
  ['QQ_BOT', 'QQ Bot'],
  ['SYSTEM_AUTOMATIC', '系统自动'],
  ['MOBILE_APP', '移动端'],
  ['WEBSITE_REMOTE', '网页端'],
  ['MOBILE_DEVICE', '移动设备'],
  ['MANAGEMENT_APP', '管理端'],
  // management-additions-api 一: commands sent from the web management console.
  ['MANAGEMENT_WEB', '网页端管理端']
]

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

export function logSourceWord(value) {
  const found = LOG_SOURCES.find(([key]) => key === value && value !== 'ALL')
  if (found) return found[1]
  return String(value || '').trim() ? value : '未知来源'
}
