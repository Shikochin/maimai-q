// The startup restore names everyone. A rollback names only the registrations it changed.
// The server gives it as 回溯排队状态 (1.4.0); older servers gave the stored 排队状态已回溯.
const ROLLBACK_TITLES = ['回溯排队状态', '排队状态已回溯']

export function concernsRegistration(event, id) {
  return event.registrationIds.includes(id) && (
    event.type !== 'QUEUE_RESTORED' || Boolean(event.machineId) || ROLLBACK_TITLES.includes(event.title)
  )
}

// A timer reading the first page must not remove pages the player has already opened.
// Only join at a known boundary: after a gap, the new first page's cursor can fill it.
export function refreshLogPages(logs, nextCursor, firstPage) {
  if (!firstPage.nextCursor || logs.length <= firstPage.logs.length) return firstPage
  const lastId = firstPage.logs.at(-1)?.eventId
  const boundary = lastId ? logs.findIndex((event) => event.eventId === lastId) : -1
  if (boundary < 0) return firstPage
  const seen = new Set(firstPage.logs.map((event) => event.eventId))
  return {
    logs: [...firstPage.logs, ...logs.slice(boundary + 1).filter((event) => !seen.has(event.eventId))],
    nextCursor
  }
}
