// 回溯排队状态 from 操作日志 (docs/plans/management-additions-2026-12.md, 六; mockup frames R1–R6, R2′),
// the part of ManagementRollback.kt that is not drawn: an entry of the current queue the terminal
// kept the state of opens a sheet (R2); 查看回溯后的变化 asks the terminal what rolling back would
// change, without changing anything (ROLLBACK_PREVIEW, R3); the confirmation lists it (R4);
// 回溯排队状态 sends ROLLBACK_APPLY, which the terminal refuses when the queue moved on meanwhile
// (R6). The results are banners (R5, R6). The sheets are RollbackSheets.vue and RollbackConfirmSheet.vue.
import { reactive } from 'vue'
import * as api from '../api.js'
import { NOT_DONE_TITLE, SEND_FAILED, fail, failureText } from '../store.js'
import { parseRollbackPreview } from './rollback.js'

/** The key of a rollback in state.pending (isPending). */
export const ROLLBACK_KEY = 'rollback'

/** How long 正在读取回溯后的变化 waits for the terminal's answer before giving up. */
const ROLLBACK_PREVIEW_WAIT_MILLIS = 30000

const delay = (millis) => new Promise((resolve) => setTimeout(resolve, millis))

/**
 * The sheets' state: the entry opened, how many operations came after it (null where the list is
 * filtered and cannot tell), the reading, the preview. Closing it drops a reading under way.
 */
export function createRollbackFlow() {
  const flow = reactive({
    entry: null,
    after: null,
    reading: false,
    preview: null,
    /** Counts the openings and closings, so that a reading answered after a close is dropped. */
    generation: 0,
    open(entry, after) {
      flow.close()
      flow.entry = entry
      flow.after = after
    },
    close() {
      flow.generation += 1
      flow.reading = false
      flow.preview = null
      flow.entry = null
      flow.after = null
    }
  })
  return flow
}

/**
 * The grey panel of an entry that cannot be rolled back to (M3 of the visual log,
 * docs/plans/log-visualisation-2026-12.md 二.8), by rollbackBlockKind: one before this opening of
 * registration, and one after it whose state the terminal did not keep (the terminal's own refusal,
 * management-additions-api 六).
 */
export const ROLLBACK_BLOCKED_SENTENCES = {
  BEFORE_OPENING: '只能回溯到本次开启登记排队之后的操作。',
  NOT_SAVED: '现场终端没有保存这项操作时的排队状态，无法回溯。',
  // ROLLBACK_REGISTRATION_CLOSED of the terminal (the same reason it gives a rollback command).
  REGISTRATION_CLOSED: '当前未使用登记排队，无法回溯。'
}

/** What the panel of R2 says: why it cannot read (R2′), nothing to roll back, or what it would do. */
export function rollbackSentence(online, after) {
  if (!online) return '现场终端离线，暂时无法读取回溯后的变化。'
  if (after === 0) return '当前排队状态与这项操作刚完成时相同，无需回溯。'
  if (after === null || after === undefined) return '将排队状态回溯到这项操作刚完成时。'
  return `将排队状态回溯到这项操作刚完成时，此后 ${after} 项操作对队列的改动将取消。`
}

function rollbackWaiting(result) {
  return ['PENDING', 'PROCESSING', 'IN_PROGRESS'].includes(String(result.status).toUpperCase())
}

/**
 * Sends ROLLBACK_PREVIEW and follows it, once a second, for at most
 * ROLLBACK_PREVIEW_WAIT_MILLIS: the confirmation with what it would change, or a red banner.
 */
export async function readPreview(flow, queueId, entry) {
  flow.reading = true
  const generation = flow.generation
  const current = () => flow.generation === generation
  // A reading given up, or whose sheet was closed meanwhile, is withdrawn on the server: it changes
  // nothing, and its result would not be shown (功能审查后的调整).
  const withdraw = (commandId) => {
    if (commandId) api.cancelCommand(commandId).catch(() => {})
  }
  let result
  let first
  try {
    first = await api.requestRollbackPreview({ queueId, eventId: entry.eventId })
    result = first
    const giveUpAt = Date.now() + ROLLBACK_PREVIEW_WAIT_MILLIS
    while (rollbackWaiting(result) && first.commandId && Date.now() < giveUpAt) {
      // Closed meanwhile: nothing more is read, and nothing is said.
      if (!current()) {
        withdraw(first.commandId)
        return
      }
      await delay(1000)
      if (!current()) {
        withdraw(first.commandId)
        return
      }
      try {
        result = await api.fetchCommand(first.commandId)
      } catch {
        // A failed read says nothing about the command: it is with the server.
      }
    }
  } catch (error) {
    if (!current()) return
    flow.close()
    fail(failureText(error, SEND_FAILED), NOT_DONE_TITLE)
    return
  }
  if (rollbackWaiting(result)) withdraw(first?.commandId)
  if (!current()) return
  flow.reading = false
  const status = String(result.status).toUpperCase()
  const read = parseRollbackPreview(result.resultPayload)
  if (status === 'REJECTED' || status === 'FAILED') {
    flow.close()
    fail(result.detail || '现场终端没有执行这次操作。')
  } else if (rollbackWaiting(result)) {
    flow.close()
    fail('现场终端未及时响应，暂时无法读取回溯后的变化。', NOT_DONE_TITLE)
  } else if (status === 'CANCELLED') {
    // Withdrawn elsewhere (等待执行的操作, another device): nothing to show, as the app.
    flow.close()
  } else if (!read) {
    flow.close()
    fail('现场终端未返回回溯后的变化，请稍后重试。', NOT_DONE_TITLE)
  } else {
    flow.preview = read
  }
}
