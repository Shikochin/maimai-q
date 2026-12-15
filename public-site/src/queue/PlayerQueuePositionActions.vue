<script setup>
// 玩家操作现场队列 in the position dialog (mockups W1, W2, W4; plan 5.2): above the registrations
// the gate (在现场扫码后可以操作 with 扫码, or why nothing can be done), 结束本轮 on the playing
// position (and on 位置 A1, with the terminal's sentence under it, 1.4.1) and the label 此位置中的登记
// with 移除登记 on its right; the list itself is the slot; under it the two light panels
// 屏幕记录与现场不一致时 and 玩家不在现场时. [actions] is positionActions() of playerQueueActions.js;
// without it only the list is shown, as before.
//
// [kind] registration (1.4.1): another player's registration, with registrationActions(): the
// gate above the details (the slot), then the two panels; 移除登记 is the small text beside 查看日志
// in the details (2026-12-16), with why it is grey under them here.
//
// Under 在现场扫码后可以操作 every grey button still answers a tap (`gated`), and the page asks for
// the scan (spec 二.4); other grey buttons say why beside them, as before. [notice] is the result
// of that scan ({ ok, title, text }, spec 二.5), shown where the gate was.
import OperationIcon from './OperationIcon.vue'
import { computed } from 'vue'
import { CORRECTION_SECTION_TITLE, NO_SHOW_SECTION_TITLE } from './playerQueueActions.js'

const props = defineProps({
  actions: { type: Object, default: null },
  kind: { type: String, default: 'position' },
  notice: { type: Object, default: null }
})
const emit = defineEmits(['scan', 'gated', 'end-round', 'remove', 'correction', 'no-show'])

const scanGated = computed(() => props.actions?.gate?.kind === 'scan')

function tap(part, event) {
  if (part.enabled) emit(event)
  else if (scanGated.value) emit('gated')
}
</script>

<template>
  <div v-if="notice" class="pq-gate" :class="{ 'is-reason': !notice.ok, 'is-above': kind === 'registration' }" role="status">
    <div class="pq-gate-text"><b v-if="notice.ok">{{ notice.title }}</b><span>{{ notice.text }}</span></div>
  </div>
  <template v-if="actions">
    <template v-if="!notice">
      <div v-if="actions.gate?.kind === 'scan'" class="pq-gate" :class="{ 'is-above': kind === 'registration' }">
        <div class="pq-gate-text"><b>{{ actions.gate.title }}</b><span>{{ actions.gate.text }}</span></div>
        <button class="pq-gate-btn" type="button" @click="emit('scan')"><OperationIcon name="scan" :size="16" />扫码</button>
      </div>
      <div v-else-if="actions.gate" class="pq-gate is-reason" :class="{ 'is-above': kind === 'registration' }" role="status"><span>{{ actions.gate.text }}</span></div>
    </template>
    <template v-if="actions.endRound">
      <button class="q-primary pq-end" :class="{ 'is-off': !actions.endRound.enabled }" type="button"
        :aria-disabled="actions.endRound.enabled ? 'false' : 'true'" :disabled="!actions.endRound.enabled && !scanGated"
        @click="tap(actions.endRound, 'end-round')">
        <OperationIcon name="end-round" :size="18" />结束本轮
      </button>
      <p v-if="actions.endRound.reason || actions.endRound.description" class="pq-reason">
        {{ actions.endRound.reason || actions.endRound.description }}
      </p>
    </template>
    <div v-if="kind === 'position'" class="pq-label">
      <span>此位置中的登记</span>
      <button class="pq-remove" :class="{ 'is-off': !actions.remove.enabled }" type="button"
        :aria-disabled="actions.remove.enabled ? 'false' : 'true'" :disabled="!actions.remove.enabled && !scanGated"
        @click="tap(actions.remove, 'remove')"><OperationIcon name="remove-registration" :size="14" />{{ actions.remove.title }}</button>
    </div>
  </template>
  <slot />
  <template v-if="actions">
    <p v-if="actions.remove.reason" class="pq-reason">{{ actions.remove.reason }}</p>
    <div v-if="actions.correction" class="pq-panel">
      <b>{{ CORRECTION_SECTION_TITLE }}</b>
      <div class="pq-panel-row">
        <p>{{ actions.correction.description }}</p>
        <button class="pq-panel-act" :class="{ 'is-off': !actions.correction.enabled }" type="button"
          :aria-disabled="actions.correction.enabled ? 'false' : 'true'" :disabled="!actions.correction.enabled && !scanGated"
          @click="tap(actions.correction, 'correction')">
          <OperationIcon :name="actions.correction.icon" :size="16" />{{ actions.correction.title }}
        </button>
      </div>
    </div>
    <div v-if="actions.noShow" class="pq-panel">
      <b>{{ NO_SHOW_SECTION_TITLE }}</b>
      <div class="pq-panel-row">
        <p>{{ actions.noShow.description }}</p>
        <button class="pq-panel-act" :class="{ 'is-off': !actions.noShow.enabled }" type="button"
          :aria-disabled="actions.noShow.enabled ? 'false' : 'true'" :disabled="!actions.noShow.enabled && !scanGated"
          @click="tap(actions.noShow, 'no-show')">
          <OperationIcon name="no-show" :size="16" />{{ actions.noShow.title }}
        </button>
      </div>
    </div>
  </template>
</template>

<style scoped>
/* The sizes of the mockup (tmp/claude-work/ui-review/remote-operations/web/web.html: .gate, .lab,
   .red-link, .pnl). */
.pq-gate { display: flex; align-items: center; gap: 10px; background: var(--q-soft); border-radius: 12px; padding: 10px 10px 10px 12px; margin: 2px 0 0; }
.pq-gate-text { flex: 1; min-width: 0; }
.pq-gate b { display: block; font-size: 14px; font-weight: 600; color: var(--q-blue); }
.pq-gate span { display: block; font-size: 12px; color: var(--q-muted); }
.pq-gate.is-reason { background: var(--q-page); padding: 10px 12px; }
.pq-gate.is-reason span { font-size: 13px; }
/* Above a registration's details, apart from their blue status box. */
.pq-gate.is-above { margin-bottom: 10px; }
.pq-gate-btn { flex: none; display: flex; align-items: center; gap: 4px; height: 36px; padding: 0 12px; border-radius: 10px; background: var(--q-blue); color: #fff; font-size: 14px; font-weight: 600; }
.pq-end { margin-top: 12px; }
.pq-end.is-off { cursor: default; }
.pq-reason { margin: 6px 0 0; font-size: 12px; color: var(--q-muted); }
.pq-label { display: flex; justify-content: space-between; align-items: center; gap: 12px; font-size: 12px; font-weight: 600; color: var(--q-muted); margin: 14px 0 6px; }
.pq-remove { display: inline-flex; align-items: center; gap: 4px; min-height: 32px; color: var(--q-red); font-size: 13px; font-weight: 600; }
.pq-remove.is-off { color: var(--q-tert); cursor: default; }
.pq-panel { background: var(--q-page); border-radius: 12px; padding: 10px 12px; margin-top: 10px; }
.pq-panel b { display: block; font-size: 13px; font-weight: 600; color: var(--q-text); }
.pq-panel-row { display: flex; align-items: center; gap: 10px; margin-top: 4px; }
.pq-panel-row p { flex: 1; min-width: 0; margin: 0; font-size: 13px; color: var(--q-muted); line-height: 1.45; }
.pq-panel-act { flex: none; display: flex; align-items: center; gap: 6px; height: 40px; padding: 0 12px; border-radius: 10px; background: var(--q-card); color: var(--q-red); font-size: 14px; font-weight: 600; white-space: nowrap; }
.pq-panel-act.is-off { color: var(--q-tert); cursor: default; }
</style>
