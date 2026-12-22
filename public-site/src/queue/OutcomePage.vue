<script setup>
// What a page says while it waits for the terminal, and how it ended: the mark, the title and the
// text in the middle, the buttons fixed at the bottom, as the phone app's ResultPage and
// WaitingLayout (ScanJoin.kt). Every such page of the website uses it (2026-12-22; before, the title
// of one page stood left and of another in the middle, and a failure had no title at all).
import { TriangleAlert, X } from '@lucide/vue'
import TickMark from './TickMark.vue'
import DotText from './DotText.vue'
import MoreIconText from './MoreIconText.vue'

defineProps({
  // WAITING, DONE, FAILED, WARNING, or none where the page only tells something (已在排队).
  mark: { type: String, default: '' },
  title: { type: String, required: true },
  text: { type: String, default: '' },
  note: { type: String, default: '' }
})
</script>

<template>
  <div class="q-outcome" :class="{ 'is-plain': !mark }" aria-live="polite">
    <div v-if="mark === 'WAITING'" class="q-spinner"></div>
    <TickMark v-else-if="mark === 'DONE'" class="q-outcome-mark" :size="44" :stroke-width="2.6" aria-hidden="true" />
    <X v-else-if="mark === 'FAILED'" class="q-outcome-mark" :size="44" :stroke-width="2.6" aria-hidden="true" />
    <TriangleAlert v-else-if="mark === 'WARNING'" class="q-outcome-mark" :size="44" :stroke-width="2" aria-hidden="true" />
    <h1>{{ title }}</h1>
    <p v-if="text"><MoreIconText v-if="text.includes('⋮')" :text="text" /><DotText v-else :text="text" /></p>
    <p v-if="note" class="q-outcome-note"><MoreIconText v-if="note.includes('⋮')" :text="note" /><DotText v-else :text="note" /></p>
    <slot />
  </div>
  <div v-if="$slots.actions" class="q-fixed"><div class="q-outcome-actions"><slot name="actions" /></div></div>
</template>
