// The rules of 等待执行的操作 (ManagementAdditionsApi.kt, 二): which operation can be taken back,
// the state line of each and the refusal of 撤销 in the server's words.
import { ManageApiError } from '../api.js'

/** Only an operation the terminal has not taken yet, sent by a management client, can be taken back. */
export function commandCancellable(command) {
  return command.cancellable && command.state === 'WAITING'
}

/** The status line of a command and its tone (waiting, done, notDone, cancelled), in the contract's words. */
export function commandStatus(command) {
  switch (command.state) {
    case 'WAITING': return ['等待现场终端取走', 'waiting']
    case 'CLAIMED': return ['现场终端正在处理', 'waiting']
    case 'APPLIED': return ['现场终端已执行', 'done']
    case 'REJECTED': return [command.resultDetail ? `现场终端未执行：${command.resultDetail}` : '现场终端未执行', 'notDone']
    case 'TIMED_OUT': return ['现场终端未在时限内执行', 'notDone']
    case 'CANCELLED': return ['已撤销', 'cancelled']
    default: return [command.resultDetail || '', 'cancelled']
  }
}

/** 刚刚, N 分钟前, or the time for an hour and more (managementTimeAgo). */
export function timeAgo(timeMillis, nowMillis) {
  const minutes = Math.floor(Math.max(0, nowMillis - timeMillis) / 60000)
  if (minutes < 1) return '刚刚'
  if (minutes < 60) return `${minutes} 分钟前`
  const time = new Date(timeMillis)
  return `${String(time.getHours()).padStart(2, '0')}:${String(time.getMinutes()).padStart(2, '0')}`
}

/**
 * The refusal of 撤销 in the server's words; a finished command that the server returns without a
 * sentence is told by its state (现场终端已执行。) (managementCancelRefusal).
 */
export function cancelRefusal(error, parseCommand) {
  if (!(error instanceof ManageApiError) || error.code !== 'COMMAND_FINISHED') return error
  const answer = error.data
  if (!answer || (typeof answer.error === 'string' && answer.error.trim())) return error
  const command = parseCommand(answer.command || answer)
  const status = commandStatus(command)[0]
  if (!status) return error
  return new ManageApiError(error.status, status.endsWith('。') ? status : `${status}。`, error.code, error.data)
}
