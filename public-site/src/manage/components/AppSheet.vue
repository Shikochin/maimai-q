<script setup>
// A bottom sheet over the page (AppSheet); from 900 px wide a dialog in the middle of the screen
// with the same content (B3). [dismissible] false while it must not be closed by a tap beside it
// or Escape.
import { onBeforeUnmount, onMounted, provide, ref, useId } from 'vue'

const props = defineProps({
  dismissible: { type: Boolean, default: true },
  label: { type: String, default: null }
})
const emit = defineEmits(['close'])
// Nested steps change the visible heading while the same dialog remains open.
const titleId = useId()
provide('managementSheetTitleId', titleId)
const panel = ref(null)
let lastFocus = null

function onKey(event) {
  if (event.key === 'Escape' && props.dismissible) {
    event.stopPropagation()
    emit('close')
  }
}

onMounted(() => {
  lastFocus = document.activeElement
  document.body.dataset.sheets = String(Number(document.body.dataset.sheets || 0) + 1)
  document.body.style.overflow = 'hidden'
  window.addEventListener('keydown', onKey)
  panel.value?.focus({ preventScroll: true })
})

onBeforeUnmount(() => {
  const open = Math.max(0, Number(document.body.dataset.sheets || 1) - 1)
  document.body.dataset.sheets = String(open)
  if (!open) document.body.style.overflow = ''
  window.removeEventListener('keydown', onKey)
  if (lastFocus && typeof lastFocus.focus === 'function') lastFocus.focus({ preventScroll: true })
})
</script>

<template>
  <Teleport to="body">
    <div class="m-scrim" @click.self="dismissible && emit('close')">
      <div ref="panel" class="m-sheet" role="dialog" aria-modal="true" :aria-labelledby="titleId" :aria-label="label" tabindex="-1">
        <div class="m-sheet-handle"></div>
        <slot :title-id="titleId" />
      </div>
    </div>
  </Teleport>
</template>
