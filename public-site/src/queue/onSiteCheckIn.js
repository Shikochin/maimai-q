// The scan page and account binding follow the same private CHECK_IN command.
// The player app does so in OnSiteCheckInFollower.
import { UNKNOWN_OPERATION_TITLE } from './commandDelivery.js'

const POLL_INTERVAL = 1500
const POLL_ATTEMPTS = 40

function unknown(detail = '请刷新查看登记的最新状态。') {
  return { kind: 'UNKNOWN', title: UNKNOWN_OPERATION_TITLE, detail }
}

// Only an explicit PENDING means the terminal is still processing the check-in.
export async function followOnSiteCheckIn(readCommand) {
  const started = performance.now()
  let pending = false
  for (let attempt = 0; attempt < POLL_ATTEMPTS; attempt += 1) {
    if (performance.now() - started >= POLL_INTERVAL * POLL_ATTEMPTS) break
    await new Promise((resolve) => { window.setTimeout(resolve, POLL_INTERVAL) })
    pending = false
    try {
      const command = await readCommand()
      if (command.status === 'APPLIED') return { kind: 'DONE' }
      if (command.status === 'REJECTED' || command.status === 'CANCELLED') {
        return {
          kind: 'FAILED',
          title: '操作未完成',
          detail: command.result_detail || '现场终端没有执行这次操作。'
        }
      }
      pending = command.status === 'PENDING'
    } catch (error) {
      if (error?.status === 401 || error?.code === 'ACCOUNT_LOGIN_REQUIRED') {
        return unknown('登录状态已失效，请重新登录。')
      }
      // A private command is hidden after sign-out or a change of account.
      if (error?.status === 404) return unknown()
    }
  }
  if (!pending) return unknown()
  return {
    kind: 'PENDING',
    title: '等待现场终端处理',
    detail: '操作仍在等待现场终端处理，请稍后刷新查看。'
  }
}
