<script setup>
// A position as one compact row (PositionRow): name and time on the left, its registrations on
// the right. The sub line keeps its words whole (positionSubKeptTogether).
import { computed } from 'vue'
import DotText from '../../queue/DotText.vue'

const props = defineProps({
  label: { type: String, required: true },
  sub: { type: String, default: null },
  playing: { type: Boolean, default: false },
  overtime: { type: Boolean, default: false },
  clickable: { type: Boolean, default: true }
})
const emit = defineEmits(['click'])

const WORDS = ['已游玩', '可以游玩', '很快', '可能', '最快', '分钟', '小时', '已暂停']
const keptSub = computed(() => {
  if (!props.sub) return null
  let text = props.sub.replace(/(\d+) (小时|分钟)/g, '$1 $2')
  WORDS.forEach((word) => { text = text.split(word).join([...word].join('⁠')) })
  return text
})
</script>

<template>
  <div class="m-position-row" :class="{ 'is-playing': playing, 'is-overtime': overtime }"
    :role="clickable ? 'button' : null" :tabindex="clickable ? 0 : null"
    @click.self="clickable && emit('click')" @keydown.enter.self="clickable && emit('click')">
    <div class="m-position-label" @click="clickable && emit('click')">
      <b><DotText :text="label" /></b>
      <span v-if="keptSub"><DotText :text="keptSub" /></span>
    </div>
    <div class="m-tiles"><slot /></div>
  </div>
</template>
