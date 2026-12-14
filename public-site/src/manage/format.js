// Times and words as the management app writes them.

function pad(value) {
  return String(value).padStart(2, '0')
}

/** HH:mm in the browser's time zone (the app uses the device's). */
export function clock(millis) {
  const date = new Date(millis)
  return `${pad(date.getHours())}:${pad(date.getMinutes())}`
}

/** HH:mm:ss. */
export function clockSeconds(millis) {
  const date = new Date(millis)
  return `${pad(date.getHours())}:${pad(date.getMinutes())}:${pad(date.getSeconds())}`
}

/** M 月 d 日 HH:mm. */
export function dateTime(millis) {
  const date = new Date(millis)
  return `${date.getMonth() + 1} 月 ${date.getDate()} 日 ${clock(millis)}`
}

function sameDay(first, second) {
  const a = new Date(first)
  const b = new Date(second)
  return a.getFullYear() === b.getFullYear() && a.getMonth() === b.getMonth() && a.getDate() === b.getDate()
}

/** HH:mm today, M 月 d 日 HH:mm on another day. */
export function clockOrDate(millis, nowMillis = Date.now()) {
  return sameDay(millis, nowMillis) ? clock(millis) : dateTime(millis)
}

/**
 * 刚刚, “5 分钟前” up to half an hour, then the clock time; M 月 d 日 HH:mm from a day on (the
 * terminal's formatRegistrationTime, managementRegistrationTime).
 */
export function registrationTime(timeMillis, nowMillis) {
  const difference = Math.max(0, nowMillis - timeMillis)
  if (difference < 60000) return '刚刚'
  if (difference <= 30 * 60000) return `${Math.floor(difference / 60000)} 分钟前`
  return difference < 24 * 60 * 60000 ? clock(timeMillis) : dateTime(timeMillis)
}

/** [text] kept on one line where it can (word joiners, no-break spaces): Chinese text only. */
export function keptTogether(text) {
  return [...String(text).replace(/ /g, ' ')].join('⁠')
}

/** The pieces of a facts line, each but the last ending in its dot (managementFactPieces). */
export function factPieces(facts) {
  const shown = facts.filter((fact) => fact && String(fact).trim())
  return shown.map((fact, index) => (index < shown.length - 1 ? `${fact}·` : fact))
}
