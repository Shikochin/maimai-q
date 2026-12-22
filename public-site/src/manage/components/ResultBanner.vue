<script setup>
// The result banner over the top of every tab and page (FloatingResultBanner with
// keepWhileRunning): blue while the terminal is waited for (no ×, it changes into the result),
// green or red with × and gone after 10 seconds.
import { watch } from 'vue'
import Icon from './Icon.vue'
import Spinner from './Spinner.vue'
import { STILL_WAITING, closeBanner, state } from '../store.js'
import DotText from '../../queue/DotText.vue'

// Kept while an operation is followed, except the note after 30 seconds: a terminal that is
// offline can leave it for minutes over the page, so it closes as the others do and the result
// still comes as a banner of its own. A kept banner lets taps through to the page under it
// (返回 sits there), as the app's does.
const kept = (banner) => banner.kind === 'RUNNING' && banner.title !== STILL_WAITING

let timer = null
watch(() => state.banner, (banner) => {
  clearTimeout(timer)
  if (banner && !kept(banner)) timer = setTimeout(() => {
    if (state.banner?.id === banner.id) closeBanner()
  }, 10000)
}, { immediate: true })
</script>

<template>
  <div class="m-banner-host">
    <Transition name="m-banner">
      <div v-if="state.banner" :key="state.banner.id" class="m-banner"
        :class="{ 'is-success': state.banner.kind === 'SUCCESS', 'is-failure': state.banner.kind === 'FAILURE', 'is-running': state.banner.kind === 'RUNNING', 'is-kept': kept(state.banner) }"
        role="status" aria-live="polite">
        <span class="m-banner-icon">
          <Icon v-if="state.banner.kind === 'SUCCESS'" name="check" :size="18" />
          <Icon v-else-if="state.banner.kind === 'FAILURE'" name="close" :size="16" />
          <Spinner v-else :size="16" />
        </span>
        <div class="m-banner-body">
          <div class="m-banner-title"><DotText :text="state.banner.title" /></div>
          <div v-if="state.banner.detail" class="m-banner-detail"><DotText :text="state.banner.detail" /></div>
        </div>
        <button v-if="!kept(state.banner)" type="button" class="m-banner-close" aria-label="关闭" @click="closeBanner">×</button>
      </div>
    </Transition>
  </div>
</template>
