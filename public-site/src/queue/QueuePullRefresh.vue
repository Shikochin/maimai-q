<script setup>
// 下拉刷新 (maintainer 2026-12-15, when ⋮ and its 刷新 went from the home page): pulling the queue
// or the log down from the top of the page reads them again at once, as the player app's
// PullToRefreshBox does on its 排队状态 and 操作日志 tabs; on touch screens. It reads the data
// again, not the whole page (刷新页面 under 这台设备 on 机厅与系统 does that).
import { onBeforeUnmount, onMounted, ref } from 'vue'

const props = defineProps({
  // Reads the page's data again; the spinner stays until it ends.
  refresh: { type: Function, required: true }
})

// How far the page has to be pulled (half the finger's way) before letting go reads again.
const READY = 56
// The spinner gives way after this long even when a slow connection has not answered yet, so the
// page can be pulled again (the read itself goes on and still shows what it brings).
const LONGEST_SPIN_MS = 10000
const pull = ref(0)
const pulled = ref(false)
let startY = null

function onStart(event) {
  // Not under a dialog (the page behind it does not move), and only from the top of the page.
  if (window.scrollY > 0 || event.touches.length !== 1 || pulled.value || document.querySelector('.q-dim')) {
    startY = null
    return
  }
  startY = event.touches[0].clientY
}

function onMove(event) {
  if (startY === null) return
  const distance = event.touches[0].clientY - startY
  pull.value = distance > 0 && window.scrollY <= 0 ? Math.min(distance * 0.5, 64) : 0
}

async function onEnd() {
  const ready = startY !== null && pull.value >= READY
  startY = null
  pull.value = 0
  if (!ready) return
  pulled.value = true
  let timer = null
  try {
    await Promise.race([props.refresh(), new Promise((resolve) => { timer = setTimeout(resolve, LONGEST_SPIN_MS) })])
  } finally {
    clearTimeout(timer)
    pulled.value = false
  }
}

// A touch the system takes over (a gesture, a call) is not a pull let go: nothing is read.
function onCancel() {
  startY = null
  pull.value = 0
}

onMounted(() => {
  // The browser's own pull-to-reload (Chrome on Android) would reload the whole page as well.
  document.documentElement.style.overscrollBehaviorY = 'contain'
  window.addEventListener('touchstart', onStart, { passive: true })
  window.addEventListener('touchmove', onMove, { passive: true })
  window.addEventListener('touchend', onEnd)
  window.addEventListener('touchcancel', onCancel)
})
onBeforeUnmount(() => {
  document.documentElement.style.overscrollBehaviorY = ''
  window.removeEventListener('touchstart', onStart)
  window.removeEventListener('touchmove', onMove)
  window.removeEventListener('touchend', onEnd)
  window.removeEventListener('touchcancel', onCancel)
})
</script>

<template>
  <div class="q-pull" :class="{ 'is-moving': pull > 0 }" :style="{ height: `${pull > 0 ? pull : pulled ? 44 : 0}px` }"
    :aria-hidden="!pulled" :role="pulled ? 'status' : undefined" :aria-label="pulled ? '正在刷新' : undefined">
    <span v-if="pull >= READY || pulled" class="q-pull-spinner"></span>
  </div>
</template>
