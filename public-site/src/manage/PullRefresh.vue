<script setup>
// 下拉可立即刷新: pulling the page down from its top reads everything again (the app's
// PullToRefreshBox), on touch screens.
import { ref } from 'vue'
import Spinner from './components/Spinner.vue'
import { refresh, state } from './store.js'

const pull = ref(0)
let startY = null

function onStart(event) {
  if (window.scrollY > 0 || event.touches.length !== 1 || document.body.dataset.sheets > 0) {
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

function onEnd() {
  if (startY !== null && pull.value >= 56 && !state.loading) refresh({ pulled: true })
  startY = null
  pull.value = 0
}
</script>

<template>
  <div @touchstart.passive="onStart" @touchmove.passive="onMove" @touchend="onEnd" @touchcancel="onEnd">
    <div class="m-pull" :style="{ height: `${state.loading && pull === 0 ? 0 : pull}px` }">
      <Spinner v-if="pull >= 56" :size="18" />
    </div>
    <slot />
  </div>
</template>
