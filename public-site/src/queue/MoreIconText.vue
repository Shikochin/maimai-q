<script setup>
// A sentence that names the 更多 button of the terminal (the website's top bar has the same
// button): ⋮ in the text is drawn as the button itself, blue dots on light blue, not as the word
// (maintainer 2026-12-14: “所有的更多都改成logo”). The terminal and the app do the same
// (MoreIconText.kt), and the server's messages carry the same ⋮.
import { EllipsisVertical } from '@lucide/vue'
import { computed } from 'vue'

const props = defineProps({ text: { type: String, default: '' } })
const parts = computed(() => props.text.split('⋮'))
</script>

<template>
  <template v-for="(part, index) in parts" :key="index"><span
    v-if="index > 0" class="q-more-mark" role="img" aria-label="更多"><EllipsisVertical
    :size="13" :stroke-width="2.6" aria-hidden="true" /></span>{{ part }}</template>
</template>

<style scoped>
.q-more-mark {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 1.55em;
  height: 1.3em;
  margin: 0 .15em;
  vertical-align: -.3em;
  border-radius: 5px;
  background: var(--q-soft);
  box-shadow: inset 0 0 0 1px color-mix(in srgb, var(--q-blue) 22%, transparent);
  color: var(--q-blue);
}
</style>
