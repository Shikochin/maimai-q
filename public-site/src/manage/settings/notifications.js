// The console's notifications on this device (plan 二, decision 6; contract 七): 现场终端离线 and
// 操作未执行, each switched on its own, both off at first. They use the website's web push: this
// browser's subscription of the console's own worker (/manage/), saved with the server for this
// session only; 退出登录 removes it on the server.
import { computed, reactive } from 'vue'
import * as api from '../api.js'
import { ManageApiError } from '../api.js'
import { failureText } from '../store.js'
import { inAppBrowser, isIos, isStandalone, readyManageWorker } from '../pwa.js'

/** Why the switches cannot be used here, in the website's sentences for its own push. */
export const PUSH_LINES = {
  IOS_NOT_INSTALLED: 'iPhone 需要先将网页端管理端添加到主屏幕，并从主屏幕打开后才能开启通知。',
  DENIED: '这台设备已关闭网页端管理端的通知权限，请在系统设置中允许后再开启。',
  UNSUPPORTED: '当前浏览器不支持推送通知。',
  NOT_CONFIGURED: '机厅实例服务端未配置网页推送，暂时不能开启通知。',
  // The key or this browser's subscription could not be read; read again on reconnecting.
  READ_FAILED: '暂时无法读取通知设置，请稍后重试。'
}

export const notifications = reactive({
  loaded: false,
  loading: false,
  /** AVAILABLE, IOS_NOT_INSTALLED, DENIED, UNSUPPORTED, NOT_CONFIGURED or READ_FAILED. */
  environment: 'AVAILABLE',
  terminalOffline: false,
  commandFailed: false,
  busy: false,
  error: ''
})

/** 已开启 N 类 for the row of 设置; 未开启 when none. */
export const notificationSummary = computed(() => {
  const count = (notifications.terminalOffline ? 1 : 0) + (notifications.commandFailed ? 1 : 0)
  return count ? `已开启 ${count} 类` : '未开启'
})

let publicKey = ''

function pushEnvironment() {
  const supported = 'serviceWorker' in navigator && 'PushManager' in window && 'Notification' in window
  if (!supported) return isIos() && !isStandalone() && !inAppBrowser() ? 'IOS_NOT_INSTALLED' : 'UNSUPPORTED'
  return Notification.permission === 'denied' ? 'DENIED' : 'AVAILABLE'
}

function keyBytes(base64url) {
  const padded = base64url.replace(/-/g, '+').replace(/_/g, '/').padEnd(Math.ceil(base64url.length / 4) * 4, '=')
  return Uint8Array.from(atob(padded), (character) => character.charCodeAt(0))
}

function sameKey(subscription) {
  const key = subscription?.options?.applicationServerKey
  if (!key) return true
  const current = new Uint8Array(key)
  const wanted = keyBytes(publicKey)
  return current.length === wanted.length && current.every((byte, index) => byte === wanted[index])
}

async function currentSubscription() {
  const registration = await readyManageWorker()
  return registration ? registration.pushManager.getSubscription() : null
}

/** Only the server's 503 PUSH_NOT_CONFIGURED says that it has no web push. */
function notConfigured(error) {
  return error instanceof ManageApiError && error.status === 503 && error.code === 'PUSH_NOT_CONFIGURED'
}

/**
 * Reads what this session receives; the switches are off where this browser has no subscription.
 * A reading that fails for another reason (no network, a server error) says so, and the switches
 * stay unusable until it is read again: on reconnecting, or when 通知 is opened again.
 */
export async function loadNotifications() {
  if (notifications.loading) return
  notifications.loading = true
  try {
    try {
      publicKey = await api.fetchPushPublicKey()
    } catch (error) {
      publicKey = ''
      notifications.environment = notConfigured(error) ? 'NOT_CONFIGURED' : 'READ_FAILED'
      notifications.terminalOffline = false
      notifications.commandFailed = false
      return
    }
    if (!publicKey) {
      notifications.environment = 'READ_FAILED'
      return
    }
    notifications.environment = pushEnvironment()
    if (notifications.environment !== 'AVAILABLE') {
      notifications.terminalOffline = false
      notifications.commandFailed = false
      return
    }
    const subscription = await currentSubscription().catch(() => null)
    if (!subscription || !sameKey(subscription)) {
      notifications.terminalOffline = false
      notifications.commandFailed = false
      return
    }
    // {subscribed, endpoint, terminal_offline, command_failed, push_configured} (contract,
    // 服务端实现时的调整 8): the switches show what the server keeps for this browser's subscription.
    const saved = await api.readPushSubscription()
    if (saved?.push_configured === false) {
      notifications.environment = 'NOT_CONFIGURED'
      notifications.terminalOffline = false
      notifications.commandFailed = false
      return
    }
    const ours = saved?.subscribed === true && (!saved.endpoint || saved.endpoint === subscription.endpoint)
    notifications.terminalOffline = ours && saved.terminal_offline === true
    notifications.commandFailed = ours && saved.command_failed === true
  } catch (error) {
    // What this session receives could not be read: the switches would only guess.
    notifications.environment = notConfigured(error) ? 'NOT_CONFIGURED' : 'READ_FAILED'
    notifications.terminalOffline = false
    notifications.commandFailed = false
  } finally {
    notifications.loaded = true
    notifications.loading = false
  }
}

/**
 * Switches one kind ('terminalOffline' or 'commandFailed') on or off. The first one on asks the
 * system's permission (only now) and subscribes this browser; the last one off removes the
 * subscription on the server and in the browser.
 */
export async function setNotification(kind, enabled) {
  if (notifications.busy || notifications.environment !== 'AVAILABLE') return
  notifications.busy = true
  notifications.error = ''
  const next = {
    terminalOffline: kind === 'terminalOffline' ? enabled : notifications.terminalOffline,
    commandFailed: kind === 'commandFailed' ? enabled : notifications.commandFailed
  }
  try {
    if (!next.terminalOffline && !next.commandFailed) {
      const subscription = await currentSubscription().catch(() => null)
      await api.deletePushSubscription().catch((error) => {
        if (!(error instanceof ManageApiError && error.status === 404)) throw error
      })
      await subscription?.unsubscribe().catch(() => {})
    } else {
      const permission = await Notification.requestPermission()
      if (permission !== 'granted') {
        notifications.environment = pushEnvironment()
        if (notifications.environment === 'AVAILABLE') notifications.error = '没有取得通知权限，通知没有开启。'
        return
      }
      const registration = await readyManageWorker()
      if (!registration) throw new Error('')
      let subscription = await registration.pushManager.getSubscription()
      // A subscription made with an earlier key of the server cannot be used any more.
      if (subscription && !sameKey(subscription)) {
        await subscription.unsubscribe().catch(() => {})
        subscription = null
      }
      if (!subscription) {
        subscription = await registration.pushManager.subscribe({ userVisibleOnly: true, applicationServerKey: keyBytes(publicKey) })
      }
      await api.savePushSubscription({ subscription: subscription.toJSON(), terminalOffline: next.terminalOffline, commandFailed: next.commandFailed })
    }
    notifications.terminalOffline = next.terminalOffline
    notifications.commandFailed = next.commandFailed
  } catch (error) {
    if (notConfigured(error)) {
      notifications.environment = 'NOT_CONFIGURED'
      return
    }
    notifications.error = failureText(error, enabled ? '暂时无法开启通知，请稍后重试。' : '暂时无法关闭通知，请稍后重试。')
  } finally {
    notifications.busy = false
  }
}

// Back online after a failed reading: read again (the console's own 恢复连接后自动刷新).
if (typeof window !== 'undefined') {
  window.addEventListener('online', () => {
    if (notifications.environment === 'READ_FAILED' && notifications.loaded) loadNotifications()
  })
}

/** Forgets this device's subscription when the session ends (the server removes its own copy). */
export async function forgetNotifications() {
  notifications.terminalOffline = false
  notifications.commandFailed = false
  notifications.loaded = false
  const subscription = await currentSubscription().catch(() => null)
  await subscription?.unsubscribe().catch(() => {})
}
