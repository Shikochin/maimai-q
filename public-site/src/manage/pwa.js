// The web management console as an app on the home screen (plan 二, “作为应用安装”): its own
// worker (/manage/sw.js, built from src/manage/sw-template.js) with the scope /manage/ only, so it
// is installed apart from the website's “maimai Q”. A new version waits until the console's
// notice 网页端管理端已更新 › 重新载入, as the website's does; it never reloads by itself.
import { ref } from 'vue'

export { inAppBrowser, installOffered, installPrompt, isIos, isStandalone, promptInstall } from '../queue/pwa.js'

export const manageUpdateWaiting = ref(false)
let registration = null

export function registerManageWorker() {
  if (typeof window === 'undefined' || !('serviceWorker' in navigator) || import.meta.env.DEV) return
  const register = async () => {
    try {
      registration = await navigator.serviceWorker.register('/manage/sw.js', { scope: '/manage/' })
    } catch {
      return
    }
    const noticeWaiting = async () => {
      const waiting = registration.waiting
      if (!waiting || !navigator.serviceWorker.controller) return
      if (await pageIsVersionOf(waiting)) {
        waiting.postMessage({ type: 'SKIP_WAITING' })
        return
      }
      manageUpdateWaiting.value = true
    }
    noticeWaiting()
    registration.addEventListener('updatefound', () => {
      const worker = registration.installing
      worker?.addEventListener('statechange', () => {
        if (worker.state === 'installed') noticeWaiting()
      })
    })
    window.setInterval(() => { registration.update().catch(() => {}) }, 30 * 60 * 1000)
    document.addEventListener('visibilitychange', () => {
      if (document.visibilityState === 'visible') registration.update().catch(() => {})
    })
  }
  if (document.readyState === 'complete') register()
  else window.addEventListener('load', register, { once: true })
}

async function pageIsVersionOf(worker) {
  const script = document.querySelector('script[type="module"][src]')
  if (!script) return false
  const path = new URL(script.src, window.location.href).pathname
  const files = await new Promise((resolve) => {
    const channel = new MessageChannel()
    const timer = window.setTimeout(() => resolve(null), 2000)
    channel.port1.onmessage = (event) => {
      window.clearTimeout(timer)
      resolve(event.data)
    }
    worker.postMessage({ type: 'PRECACHE' }, [channel.port2])
  })
  return Array.isArray(files) && files.includes(path)
}

/** 重新载入: the waiting version takes over, then the page loads again. */
export function applyManageUpdate() {
  const waiting = registration?.waiting
  if (!waiting || !navigator.serviceWorker?.controller) {
    window.location.reload()
    return
  }
  navigator.serviceWorker.addEventListener('controllerchange', () => window.location.reload(), { once: true })
  waiting.postMessage({ type: 'SKIP_WAITING' })
}

/** The console's own worker once it is ready (push); null without one. */
export async function readyManageWorker(timeoutMs = 8000) {
  if (typeof window === 'undefined' || !('serviceWorker' in navigator)) return null
  const found = await navigator.serviceWorker.getRegistration('/manage/').catch(() => null)
  if (found?.active) return found
  return Promise.race([
    navigator.serviceWorker.ready.then((ready) => (ready.scope.endsWith('/manage/') ? ready : null)),
    new Promise((resolve) => { window.setTimeout(() => resolve(null), timeoutMs) })
  ])
}
