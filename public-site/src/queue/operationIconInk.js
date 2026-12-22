// The empty room left and right of each operation icon's drawing, on its 24 grid. A title takes both
// off, so that every title has its icon at the same place and at the same distance. The same numbers
// as OperationIcon.inkStart and inkEnd of the Android clients.
const INK = {
  'join-queue': [4, 4], log: [4, 4], 'form-pair': [3.2, 3.2], 'leave-queue': [3, 4], 'change-preference': [2.5, 2.5],
  postpone: [2.5, 2.5], 'end-round': [2.4, 2.8], scan: [2, 2], 'check-in': [1.8, .8], 'remove-registration': [1.8, 1], 'profile-library': [1.8, 1.4],
  'no-show': [1.8, 1], 'return-to-waiting': [1.5, 2.1], 'move-into-playing': [1.5, 2.1], 'dissolve-pair': [1.3, 1.3],
  transfer: [.5, .5], 'enter-playing': [6.5, 2.3], 'advance-to-position': [4.5, 4.5]
}

/** The shares of the icon's size that a title's rule takes off; an icon elsewhere ignores them. */
export function inkStyle(name) {
  const [start, end] = INK[name] || [0, 0]
  return { '--ink-start': (start / 24).toFixed(3), '--ink-end': (end / 24).toFixed(3) }
}
