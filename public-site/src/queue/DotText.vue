<script setup>
import { computed } from 'vue'
import { DOT, dotParts } from './dotText.js'

// Text whose interpuncts are a little under one character wide and never begin or end a line (dotText.js).
const props = defineProps({ text: { type: [String, Number], default: '' } })
const parts = computed(() => dotParts(props.text))
</script>

<template><span class="q-dot-text"><template v-for="(part, index) in parts" :key="index"><template v-if="part.run"><span class="q-dot-run"><template v-for="(item, at) in part.run" :key="at"><span v-if="item === DOT" class="q-dot">{{ DOT }}</span><template v-else>{{ item }}</template></template></span></template><template v-else>{{ part.text }}</template></template></span></template>

<style>
/* Always inline and in the text's own font and colour, whatever the container says of its spans
   (several lists set span to block, smaller and grey). One wrapper, so that a flex container takes
   the text as one item and keeps its spaces. */
span.q-dot-text, span.q-dot-run, span.q-dot { margin: 0 !important; padding: 0 !important; color: inherit !important; font: inherit !important; }
span.q-dot-text { display: inline !important; }
span.q-dot-run { display: inline !important; white-space: nowrap; }
/* .86em: one pixel less on each side than a full character at size 14 (maintainer 2026-12-22). The
   Android clients have the same share, APP_MIDDLE_DOT_WIDTH_EM. */
span.q-dot { display: inline-block !important; width: .86em; text-align: center; }
</style>
