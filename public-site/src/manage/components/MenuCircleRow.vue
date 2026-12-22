<script setup>
// The round buttons of a menu (MenuCircleRow): every name on one line under its circle, the
// circles at equal distances — a quarter of the row each where the names allow, further apart
// where a long name needs it — and the group centred. Names too long for that at the first size
// are all made smaller, down to the third. A grey button still answers a tap ('disabled'), so the
// sheet can say why.
// actions: [{ key, title, icon, enabled = true, destructive = false }]
import { computed, onBeforeUnmount, onMounted, ref } from 'vue'
import Icon from './Icon.vue'
import DotText from '../../queue/DotText.vue'

const props = defineProps({ actions: { type: Array, required: true } })
const emit = defineEmits(['select', 'disabled'])

const LABEL_SIZES = [10.32, 9.46, 8.6]
const CIRCLE = 52
const BUTTON_PADDING = 2
const NAME_GAP = 6

const row = ref(null)
const width = ref(0)
let observer = null
let canvas = null

function textWidth(text, size) {
  canvas = canvas || document.createElement('canvas')
  const context = canvas.getContext('2d')
  const family = getComputedStyle(document.body).fontFamily
  context.font = `600 ${size}px ${family}`
  return Math.ceil(context.measureText(text).width)
}

/** equallySpacedLefts of MenuCircleRow.kt. */
function equallySpacedLefts(widths, rowWidth, gap) {
  const count = widths.length
  if (!count) return []
  if (count === 1) return [Math.max(0, Math.floor((rowWidth - widths[0]) / 2))]
  const share = Math.floor(rowWidth / Math.max(count, 4))
  let needed = 0
  for (let index = 0; index < count - 1; index += 1) {
    needed = Math.max(needed, Math.floor((widths[index] + widths[index + 1] + 1) / 2) + gap)
  }
  const step = Math.max(share, needed)
  const lowest = Math.floor((widths[0] + 1) / 2)
  const highest = rowWidth - Math.floor(widths[count - 1] / 2) - (count - 1) * step
  if (lowest > highest) return null
  const firstCentre = Math.min(Math.max(Math.floor((rowWidth - (count - 1) * step) / 2), lowest), highest)
  return widths.map((itemWidth, index) => firstCentre + index * step - Math.floor(itemWidth / 2))
}

const layout = computed(() => {
  const rowWidth = width.value
  if (!rowWidth) return { size: LABEL_SIZES[0], lefts: props.actions.map(() => 0) }
  const least = CIRCLE + BUTTON_PADDING * 2
  // The interpunct and its spacing take one character (DotText), measured as one.
  const widthsAt = (size) => props.actions.map((action) => Math.max(textWidth(String(action.title).replace(/\s*·\s*/g, '中'), size) + BUTTON_PADDING * 2, least))
  let size = LABEL_SIZES[LABEL_SIZES.length - 1]
  for (const candidate of LABEL_SIZES) {
    if (equallySpacedLefts(widthsAt(candidate), rowWidth, NAME_GAP)) {
      size = candidate
      break
    }
  }
  const widths = widthsAt(size)
  let lefts = equallySpacedLefts(widths, rowWidth, NAME_GAP)
  if (!lefts) {
    // Even the smallest names are too long: the buttons share the free space evenly.
    const gap = Math.floor(Math.max(0, rowWidth - widths.reduce((sum, item) => sum + item, 0)) / (widths.length + 1))
    let x = gap
    lefts = widths.map((item) => {
      const left = x
      x += item + gap
      return left
    })
  }
  return { size, lefts, widths }
})

onMounted(() => {
  width.value = row.value?.clientWidth || 0
  observer = new ResizeObserver(() => { width.value = row.value?.clientWidth || 0 })
  if (row.value) observer.observe(row.value)
})
onBeforeUnmount(() => observer?.disconnect())

function tap(action) {
  if (action.enabled === false) emit('disabled', action)
  else emit('select', action)
}
</script>

<template>
  <div v-if="actions.length" ref="row" class="m-circles" :style="{ height: `${4 + CIRCLE + 8 + 16 + 4}px` }">
    <button v-for="(action, index) in actions" :key="action.key || action.title" type="button" class="m-circle"
      :class="{ 'is-danger': action.destructive && action.enabled !== false, 'is-off': action.enabled === false }"
      :style="{ left: `${layout.lefts[index] || 0}px`, minWidth: `${CIRCLE + BUTTON_PADDING * 2}px` }"
      :aria-disabled="action.enabled === false ? 'true' : null" @click="tap(action)">
      <span class="m-circle-disc"><Icon v-if="action.icon" :name="action.icon" :size="24" /></span>
      <span class="m-circle-label" :style="{ fontSize: `${layout.size}px` }"><DotText :text="action.title" /></span>
    </button>
  </div>
</template>
