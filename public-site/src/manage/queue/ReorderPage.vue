<script setup>
// 调整等待顺序 (ManagementReorderPage; mockup m_reorder): every waiting position of the machine as
// a row with its new and its former name; the three lines on the right drag the whole position
// (pointer events: mouse, pen and touch), so registrations of a position and fixed pairs stay
// together. 确认调整等待顺序 sends REPLACE_WAITING_POSITIONS with the positions in the new order;
// 还原 puts them back.
import { computed, onBeforeUnmount, ref, watch } from 'vue'
import BarButton from '../components/BarButton.vue'
import FullPage from '../components/FullPage.vue'
import Icon from '../components/Icon.vue'
import NoticeBox from '../components/NoticeBox.vue'
import PageNote from '../components/PageNote.vue'
import TextLink from '../components/TextLink.vue'
import { back, canOperate, isPending, queueAction, state } from '../store.js'
import { QUEUE_NO_EDIT_REASON } from './sheetScope.js'
import { positionNameOf } from './queueTab.js'

const props = defineProps({ page: { type: Object, required: true } })

/** The terminal's notice for a screen that cannot tell in advance which registrations will be moved. */
const PAIRED_MACHINE_PLACE_GIVEN_UP_GENERAL_NOTICE = '已允许系统在两台机台之间安排的登记被移动后，游玩一轮之前不会被安排到另一机台。'

const overview = computed(() => state.overview)
const machine = computed(() => overview.value?.machines.find((item) => item.id === props.page.machineId) || null)
const positions = computed(() => (machine.value ? machine.value.waitingPositions.filter((position) => position.registrations.length) : []))
// Starts again when the terminal's order changes underneath.
const signature = computed(() => JSON.stringify(positions.value.map((position) => position.registrations.map((registration) => registration.registrationId))))

const order = ref([])
const dragging = ref(null)
const offset = ref(0)
const slots = {}
let pointerId = null
let lastY = 0

function startOver() {
  stopFollowing()
  order.value = positions.value.map((_, index) => index)
  dragging.value = null
  offset.value = 0
}
watch(signature, startOver, { immediate: true })

const changed = computed(() => order.value.some((original, slot) => original !== slot))
const busy = computed(() => Boolean(machine.value) && isPending(machine.value.id))
const reason = computed(() => {
  if (!overview.value) return ''
  if (!overview.value.capabilities.queueReorder) return QUEUE_NO_EDIT_REASON
  if (positions.value.length < 2) return '等待位置少于 2 个，不需要调整顺序。'
  return ''
})
const pairedNotice = computed(() => positions.value.some((position) =>
  position.registrations.some((registration) => registration.alsoQueuesAtPairedMachine)))

function height(original) {
  return slots[original]?.offsetHeight ?? Number.MAX_SAFE_INTEGER
}

function move(from, to) {
  const next = [...order.value]
  next.splice(to, 0, next.splice(from, 1)[0])
  order.value = next
}

// The move and the release are followed on the window: the dragged row moves in the page as
// the order changes, which may cost its handle the pointer capture.
function onDown(event, original) {
  if (pointerId !== null || (event.pointerType === 'mouse' && event.button !== 0)) return
  event.preventDefault()
  pointerId = event.pointerId
  lastY = event.clientY
  dragging.value = original
  offset.value = 0
  window.addEventListener('pointermove', onMove)
  window.addEventListener('pointerup', onEnd)
  window.addEventListener('pointercancel', onEnd)
}

function onMove(event) {
  const original = dragging.value
  if (original === null || event.pointerId !== pointerId) return
  event.preventDefault()
  offset.value += event.clientY - lastY
  lastY = event.clientY
  const current = order.value.indexOf(original)
  if (offset.value > 0 && current < order.value.length - 1) {
    const below = height(order.value[current + 1])
    if (offset.value > below / 2) {
      move(current, current + 1)
      offset.value -= below
    }
  } else if (offset.value < 0 && current > 0) {
    const above = height(order.value[current - 1])
    if (-offset.value > above / 2) {
      move(current, current - 1)
      offset.value += above
    }
  }
}

function stopFollowing() {
  window.removeEventListener('pointermove', onMove)
  window.removeEventListener('pointerup', onEnd)
  window.removeEventListener('pointercancel', onEnd)
  pointerId = null
}

function onEnd(event) {
  if (event.pointerId !== pointerId) return
  stopFollowing()
  dragging.value = null
  offset.value = 0
}
onBeforeUnmount(stopFollowing)

/** The arrow keys on a focused handle move its position by one, for a keyboard. */
function onKey(event, original) {
  const current = order.value.indexOf(original)
  if (event.key === 'ArrowUp' && current > 0) move(current, current - 1)
  else if (event.key === 'ArrowDown' && current < order.value.length - 1) move(current, current + 1)
  else return
  event.preventDefault()
}

function restore() {
  startOver()
}

function confirm() {
  if (!changed.value || reason.value || busy.value || !canOperate() || !machine.value) return
  queueAction(
    {
      action: 'REPLACE_WAITING_POSITIONS',
      machine: machine.value,
      desiredWaitingPositions: order.value.map((index) => positions.value[index].registrations.map((registration) => registration.registrationId)),
      reason: '管理端调整等待位置顺序'
    },
    '调整等待顺序',
    machine.value.name
  )
  back()
}
</script>

<template>
  <FullPage v-if="!overview || !machine" title="调整等待顺序">
    <PageNote :text="overview ? '这台机台已不在当前配置中。' : '正在读取'" centred style="margin-top: 40px" />
  </FullPage>
  <FullPage v-else title="调整等待顺序" :subtitle="`${machine.name}。按住右侧的横线拖动整个位置；位置中的登记和固定组合不会拆开。`">
    <NoticeBox v-if="pairedNotice" :text="PAIRED_MACHINE_PLACE_GIVEN_UP_GENERAL_NOTICE" tone="info" />
    <div class="q-ro-space"></div>
    <div class="q-ro-list" :class="{ 'is-dragging': dragging !== null }">
      <div v-for="(original, slot) in order" :key="original" :ref="(element) => { if (element) slots[original] = element }"
        class="q-ro-slot" :class="{ 'is-lifted': dragging === original }"
        :style="dragging === original ? { transform: `translateY(${offset}px)` } : null">
        <div class="q-ro-row" :class="{ 'is-lifted': dragging === original }">
          <div class="q-ro-key">
            <b :class="{ 'is-moved': slot !== original }">{{ positionNameOf(machine, positions[slot].index) }}</b>
            <span>原 {{ machine.id }}{{ positions[original].index }}</span>
          </div>
          <div class="q-ro-names">
            <span v-for="registration in positions[original].registrations" :key="registration.registrationId">{{ registration.displayId }}</span>
          </div>
          <button type="button" class="q-ro-handle" :aria-label="`拖动${positionNameOf(machine, positions[slot].index)}`"
            @pointerdown="onDown($event, original)" @keydown="onKey($event, original)">
            <Icon name="drag" :size="22" />
          </button>
        </div>
      </div>
    </div>
    <template #bottom>
      <div>
        <p v-if="reason" class="q-ro-reason">{{ reason }}</p>
        <BarButton text="确认调整等待顺序" :enabled="changed && !reason && !busy && canOperate()" @click="confirm" />
        <TextLink v-if="changed" text="还原" @click="restore" />
      </div>
    </template>
  </FullPage>
</template>

<style scoped>
.q-ro-space { height: 4px; }
.q-ro-list.is-dragging { user-select: none; -webkit-user-select: none; }
.q-ro-slot { position: relative; padding-top: 8px; }
.q-ro-slot.is-lifted { z-index: 1; }
.q-ro-row {
  display: flex; align-items: center; min-height: 60px; padding: 8px 4px 8px 12px; border-radius: 14px; background: #fff;
  box-shadow: inset 0 0 0 1px var(--sep);
}
.q-ro-row.is-lifted { box-shadow: 0 8px 22px rgba(0, 0, 0, .16), inset 0 0 0 1.5px var(--blue); }
.q-ro-key { width: 58px; flex: none; }
.q-ro-key b { display: block; font-size: 10.32px; font-weight: 600; line-height: 16px; color: var(--text2); }
.q-ro-key b.is-moved { color: var(--blue); }
.q-ro-key span { display: block; font-size: 9.46px; line-height: 15px; color: var(--text3); }
.q-ro-names { flex: 1; min-width: 0; display: flex; flex-wrap: wrap; gap: 6px; margin-left: 8px; }
.q-ro-names span {
  max-width: 100%; padding: 6px 8px; border-radius: 10px; background: var(--page); font-size: 12.04px; line-height: 19px; color: var(--text);
  white-space: nowrap; overflow: hidden; text-overflow: ellipsis;
}
.q-ro-handle {
  flex: none; width: 44px; height: 44px; border-radius: 10px; display: flex; align-items: center; justify-content: center;
  color: var(--text3); touch-action: none; cursor: grab; user-select: none; -webkit-user-select: none;
}
.q-ro-slot.is-lifted .q-ro-handle { cursor: grabbing; }
.q-ro-reason { margin: 0 0 8px 4px; font-size: 11.18px; line-height: 18px; color: var(--text2); }
</style>
