<script setup>
// The round buttons of a menu, as the terminal's (OperationCircleRow; the management console's
// MenuCircleRow): every name on one line under its circle, the circles at equal distances — a
// quarter of the row each where the names allow, further apart where a long name needs it — and
// the group centred. Names too long for that at the first size are all made smaller. A grey
// button still answers a tap, so that the page can say why.
// actions: [{ key, label, icon, off, danger, run }].
import { computed, onBeforeUnmount, onMounted, ref } from 'vue'
import DotText from './DotText.vue'
import OperationIcon from './OperationIcon.vue'

const props = defineProps({
  actions: { type: Array, required: true },
  disabled: { type: Boolean, default: false }
})

const LABEL_SIZES = [12, 11]
const CIRCLE = 56
const BUTTON_PADDING = 2
const NAME_GAP = 10

const row = ref(null)
const width = ref(0)
let observer = null
let canvas = null

function textWidth(text, size) {
  canvas = canvas || document.createElement('canvas')
  const context = canvas.getContext('2d')
  context.font = `600 ${size}px ${getComputedStyle(row.value || document.body).fontFamily}`
  return Math.ceil(context.measureText(text).width)
}

/** The left edge of each button, or null where the names do not fit at equal distances. */
function equallySpacedLefts(widths, rowWidth) {
  const count = widths.length
  if (count === 1) return [Math.max(0, Math.floor((rowWidth - widths[0]) / 2))]
  let step = Math.floor(rowWidth / Math.max(count, 4))
  for (let index = 0; index < count - 1; index += 1) {
    step = Math.max(step, Math.ceil((widths[index] + widths[index + 1]) / 2) + NAME_GAP)
  }
  const lowest = Math.ceil(widths[0] / 2)
  const highest = rowWidth - Math.ceil(widths[count - 1] / 2) - (count - 1) * step
  if (lowest > highest) return null
  const firstCentre = Math.min(Math.max(Math.floor((rowWidth - (count - 1) * step) / 2), lowest), highest)
  return widths.map((itemWidth, index) => firstCentre + index * step - itemWidth / 2)
}

const layout = computed(() => {
  const rowWidth = width.value
  if (!rowWidth || !props.actions.length) return null
  // The interpunct and its spacing take one character (DotText), measured as one.
  const widthsAt = (size) => props.actions.map((action) => (
    Math.max(textWidth(String(action.label).replace(/\s*·\s*/g, '中'), size), CIRCLE) + BUTTON_PADDING * 2
  ))
  for (const size of LABEL_SIZES) {
    const widths = widthsAt(size)
    const lefts = equallySpacedLefts(widths, rowWidth)
    if (lefts) return { size, widths, lefts }
  }
  // Even the smaller names are too long: the buttons share the free space evenly.
  const size = LABEL_SIZES[LABEL_SIZES.length - 1]
  const widths = widthsAt(size)
  const gap = Math.max(0, rowWidth - widths.reduce((sum, item) => sum + item, 0)) / (widths.length + 1)
  let x = gap
  const lefts = widths.map((item) => {
    const left = x
    x += item + gap
    return left
  })
  return { size, widths, lefts }
})

onMounted(() => {
  width.value = row.value?.clientWidth || 0
  observer = new ResizeObserver(() => { width.value = row.value?.clientWidth || 0 })
  if (row.value) observer.observe(row.value)
})
onBeforeUnmount(() => observer?.disconnect())
</script>

<template>
  <div ref="row" class="q-circles">
    <template v-if="layout">
      <button v-for="(action, index) in actions" :key="action.key" type="button" class="q-op"
        :class="{ 'is-danger': action.danger, 'is-off': action.off }" :disabled="disabled"
        :aria-disabled="action.off ? 'true' : null"
        :style="{ left: `${layout.lefts[index]}px`, width: `${layout.widths[index]}px` }" @click="action.run()">
        <span class="q-op-circle"><OperationIcon :name="action.icon" :size="26" /></span>
        <span class="q-op-name" :style="{ fontSize: `${layout.size}px` }"><DotText :text="action.label" /></span>
      </button>
    </template>
  </div>
</template>
