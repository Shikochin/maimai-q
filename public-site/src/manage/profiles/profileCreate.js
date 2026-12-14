// 创建玩家资料 (plan docs/plans/management-additions-2026-12.md, 三 甲组; opened from the button of
// mockup C4), a port of ManagementProfileCreate.kt: the terminal's 创建玩家资料 on one page, with its
// fields, defaults, rules and sentences. The terminal creates the profile (CREATE_PLAYER_PROFILE)
// and refuses a QQ number another holds.
import { allRegistrations } from '../model.js'

/** The key the page's operation spins under while the terminal is waited for. */
export const CREATE_PROFILE_KEY = 'create-profile'

/** A nickname a profile or a registration of the current queue already uses (the terminal's rule). */
export function nicknameTaken(nickname, overview) {
  const name = String(nickname ?? '').trim().toLowerCase()
  if (!name || !overview) return false
  const names = [...overview.profiles.map((profile) => profile.nickname), ...allRegistrations(overview).map((registration) => registration.displayId)]
  return names.some((other) => String(other ?? '').trim().toLowerCase() === name)
}
