<script setup>
// A full page (FullPage): 返回, the step it is of a flow, the title and the line under it; the
// content scrolls with the page; the bottom slot stays at the bottom over a fade of the page colour.
import BackLink from './BackLink.vue'
import { back } from '../store.js'
import DotText from '../../queue/DotText.vue'
import Icon from './Icon.vue'

const props = defineProps({
  title: { type: String, default: '' },
  subtitle: { type: String, default: null },
  stepLabel: { type: String, default: null },
  /** The operation's icon before the title (加入排队). */
  icon: { type: String, default: null },
  centred: { type: Boolean, default: false },
  /** false for a page without 返回; a function to go back another way. */
  onBack: { type: [Function, Boolean], default: null }
})

function goBack() {
  if (typeof props.onBack === 'function') props.onBack()
  else back()
}
</script>

<template>
  <div class="m-page" :class="{ 'has-bottom': $slots.bottom, 'is-centred': centred }">
    <div class="m-page-wrap">
      <BackLink v-if="onBack !== false" @click="goBack" />
      <div v-if="stepLabel" class="m-page-step">{{ stepLabel }}</div>
      <h1 v-if="title" class="m-page-title" :class="{ 'has-icon': icon }"><Icon v-if="icon" :name="icon" :size="22" /><DotText :text="title" /></h1>
      <p v-if="subtitle" class="m-page-subtitle"><DotText :text="subtitle" /></p>
      <slot />
    </div>
    <div v-if="$slots.bottom" class="m-bottom-bar"><slot name="bottom" /></div>
  </div>
</template>
