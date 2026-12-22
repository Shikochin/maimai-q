<script setup>
// The confirmations of 玩家操作现场队列 (mockup W3, and P5–P9 drawn as the website's dialogs;
// plan 5.2): the sentences, choices and buttons of the terminal and the management console, with
// the one line more that names who acts. [step].kind is endRound (结束本轮游玩, W3), endOnly (仅结束
// 本轮？), removeCurrent (移除本轮玩家的登记并开始下一轮？), remove (P6), noShow (P7), noShowConfirm
// ([step].resolution), advance (P8), withdraw (P9) or moveIntoPlaying (补入至游玩位置？, 1.4.1, the
// management app's). One registration of another player (1.4.1) is a list of one: the singular
// sentences follow from it. Emits `go` with the next step, `back` (取消, 返回) and `send` with
// { action, resolution }.
import { ChevronRight } from '@lucide/vue'
import { computed } from 'vue'
import OperationIcon from './OperationIcon.vue'
import {
  advanceConfirmationText,
  playingPositionName,
  quotedNames,
  CLOSING_GRACE_END_ROUND_NOTICE,
  moveIntoPlayingText,
  OWN_REMOVAL_TEXT,
  affectedOperatorNote,
  endRoundTexts,
  noShowChoices,
  noShowConfirmation,
  noShowReason,
  operatorNote,
  removalNoShowExplanation,
  removalFixedPairNotice,
  removalOperatorNote,
  removalReminder,
  withdrawConfirmationText,
  withdrawPairedNotice
} from './playerQueueActions.js'

const props = defineProps({
  step: { type: Object, required: true },
  machine: { type: Object, required: true },
  /** The chosen position's registrations; the playing ones for the three ways of ending a round. */
  registrations: { type: Array, required: true },
  playing: { type: Boolean, default: false },
  operatorName: { type: String, default: '' },
  /** Who enters the playing position next, and the name of the position they wait at. */
  next: { type: Array, default: () => [] },
  nextName: { type: String, default: '' },
  closingGrace: { type: Boolean, default: false },
  /**
   * 移除本轮玩家的登记并开始下一轮 is offered (positionActions' endRound.removeCurrent): not over
   * the player's own registration, which 退出排队 removes.
   */
  removeCurrent: { type: Boolean, default: true },
  extras: { type: Object, default: null },
  allowDefer: { type: Boolean, default: true },
  pairedMachineName: { type: String, default: '' },
  busy: { type: Boolean, default: false },
  registrationLine: { type: Function, required: true }
})
const emit = defineEmits(['go', 'back', 'send'])

const group = computed(() => props.registrations.length > 1)
const name = computed(() => props.operatorName)
const round = computed(() => endRoundTexts({ machine: props.machine, next: props.next, nextName: props.nextName, closingGrace: props.closingGrace }))
const choices = computed(() => (props.step.kind === 'noShow'
  ? noShowChoices({ machine: props.machine, registrations: props.registrations, playing: props.playing, extras: props.extras, allowDefer: props.allowDefer })
  : null))
const confirmation = computed(() => (props.step.kind === 'noShowConfirm'
  ? noShowConfirmation({ machine: props.machine, registrations: props.registrations, playing: props.playing, resolution: props.step.resolution })
  : null))
// The 未到场 button on a removal (plan 七): grey with the position menu's reason where it does not apply.
const removalNoShow = computed(() => (props.step.kind === 'remove' ? noShowReason(props.machine, props.registrations, props.extras) : ''))
const removalNoShowShown = computed(() => props.step.kind === 'remove' &&
  !props.registrations.some((registration) => registration.onlineRegistrationPendingCheckIn))
const withdrawNotice = computed(() => (props.step.kind === 'withdraw' ? withdrawPairedNotice(props.registrations, props.pairedMachineName) : ''))
const removalPairNotice = computed(() => (props.step.kind === 'remove' ? removalFixedPairNotice(props.registrations) : ''))
const removalNote = computed(() => removalOperatorNote(name.value, group.value))
const title = computed(() => {
  switch (props.step.kind) {
    case 'endRound': return '结束本轮游玩'
    case 'endOnly': return '仅结束本轮？'
    case 'removeCurrent': return '移除本轮玩家的登记并开始下一轮？'
    case 'remove': return group.value ? '移除这组登记？' : '移除这份登记？'
    case 'noShow': return choices.value.title
    case 'noShowConfirm': return confirmation.value.title
    case 'advance': return '推进至此位置？'
    case 'withdraw': return '撤回至等待顺序？'
    case 'moveIntoPlaying': return '补入至游玩位置？'
    default: return ''
  }
})

function send(action, resolution = null) {
  if (!props.busy) emit('send', { action, resolution })
}
</script>

<template>
  <section class="q-dialog pq-dialog" role="alertdialog" aria-modal="true" :aria-label="title">
    <!-- 结束本轮游玩 (W3): neither way of ending the round carries the icon (maintainer, 2026-11-28). -->
    <template v-if="step.kind === 'endRound'">
      <h2 class="q-dialog-title"><OperationIcon name="end-round" :size="22" />{{ title }}</h2>
      <p>{{ round.main }}</p>
      <div v-if="next.length && !closingGrace" class="pq-next">
        <span class="pq-next-label">{{ nextName || '下一轮' }}</span>
        <div class="pq-tiles">
          <div v-for="registration in next" :key="registration.registrationId" class="pq-tile">
            <b>{{ registration.displayId }}</b><span>{{ registrationLine(registration) }}</span>
          </div>
        </div>
      </div>
      <div v-if="closingGrace" class="pq-amber">{{ CLOSING_GRACE_END_ROUND_NOTICE }}</div>
      <p class="pq-note">{{ operatorNote(name) }}</p>
      <template v-if="closingGrace">
        <button v-if="removeCurrent" class="q-danger" type="button" :disabled="busy" @click="emit('go', 'removeCurrent')">
          <OperationIcon name="remove-registration" :size="18" />移除本轮玩家的登记并开始下一轮
        </button>
        <!-- The only way to end the round here; 结束本轮 is grey for it, unless closing grace began meanwhile. -->
        <p v-else class="pq-note">{{ OWN_REMOVAL_TEXT }}</p>
      </template>
      <template v-else>
        <button class="q-primary" type="button" :disabled="busy" @click="send('FINISH_ROUND')">确认结束本轮并开始下一轮</button>
        <button v-if="removeCurrent" class="q-secondary pq-outline is-danger" type="button" :disabled="busy" @click="emit('go', 'removeCurrent')">
          <OperationIcon name="remove-registration" :size="18" />移除本轮玩家的登记并开始下一轮
        </button>
        <button class="q-secondary pq-outline" type="button" :disabled="busy" @click="emit('go', 'endOnly')">仅结束本轮</button>
      </template>
      <div class="q-dialog-close"><button class="q-text-btn" type="button" @click="emit('back')">取消</button></div>
    </template>

    <!-- 仅结束本轮 has no icon: the arrow would not tell it from 结束本轮并开始下一轮. -->
    <template v-else-if="step.kind === 'endOnly'">
      <h2 class="q-dialog-title">{{ title }}</h2>
      <p>{{ round.endOnly }}</p>
      <p class="pq-note">{{ operatorNote(name) }}</p>
      <button class="q-primary" type="button" :disabled="busy" @click="send('END_ROUND_ONLY')">确认仅结束本轮</button>
      <div class="q-dialog-close"><button class="q-text-btn" type="button" @click="emit('back')">返回</button></div>
    </template>

    <template v-else-if="step.kind === 'removeCurrent'">
      <h2 class="q-dialog-title"><OperationIcon name="remove-registration" :size="22" />{{ title }}</h2>
      <p>{{ round.remove }}</p>
      <p class="pq-note">{{ removalOperatorNote(name, machine.playing.length > 1) }}</p>
      <button class="q-danger" type="button" :disabled="busy" @click="send('REMOVE_CURRENT_ROUND_AND_START_NEXT')">
        <OperationIcon name="remove-registration" :size="18" />确认移除并开始下一轮
      </button>
      <div class="q-dialog-close"><button class="q-text-btn" type="button" @click="emit('back')">返回</button></div>
    </template>

    <!-- 移除登记 (P6): the reminder, then the 未到场 button in its panel without a heading. -->
    <template v-else-if="step.kind === 'remove'">
      <h2 class="q-dialog-title"><OperationIcon name="remove-registration" :size="22" />{{ title }}</h2>
      <p>{{ group
        ? `确认后将同时移除这个位置中的 ${registrations.length} 份登记。玩家如需继续游玩，须重新加入排队。`
        : `确认后将移除“${registrations[0]?.displayId ?? ''}”的登记。玩家如需继续游玩，须重新加入排队。` }}</p>
      <div v-if="removalPairNotice" class="pq-amber">{{ removalPairNotice }}</div>
      <div class="pq-amber">{{ removalReminder(group) }}</div>
      <div v-if="removalNoShowShown" class="pq-panel">
        <div class="pq-panel-row">
          <p>{{ removalNoShow || removalNoShowExplanation(group) }}</p>
          <button class="pq-panel-act" :class="{ 'is-off': removalNoShow }" type="button" :disabled="Boolean(removalNoShow) || busy"
            @click="emit('go', 'noShow')">
            <OperationIcon name="no-show" :size="16" />{{ group ? '这组玩家未到场' : '这名玩家未到场' }}
          </button>
        </div>
      </div>
      <p class="pq-note">{{ removalNote }}</p>
      <button class="q-danger" type="button" :disabled="busy" @click="send('REMOVE_REGISTRATIONS')">
        <OperationIcon name="remove-registration" :size="18" />确认移除
      </button>
      <div class="q-dialog-close"><button class="q-text-btn" type="button" @click="emit('back')">取消</button></div>
    </template>

    <!-- 未到场 (P7): the three cards of the terminal; a card then asks once more. -->
    <template v-else-if="step.kind === 'noShow'">
      <h2 class="q-dialog-title"><OperationIcon name="no-show" :size="22" />{{ title }}</h2>
      <div v-if="choices.playingNotice" class="pq-info">{{ choices.playingNotice }}</div>
      <p>{{ choices.intro }}</p>
      <div v-if="choices.pairedNotice" class="pq-amber">{{ choices.pairedNotice }}</div>
      <button v-for="card in choices.cards" :key="card.resolution" class="q-postpone-card"
        :class="{ 'is-off': card.reason, 'pq-card-danger': card.destructive }" type="button" :disabled="busy"
        @click="card.reason || emit('go', 'noShowConfirm', { resolution: card.resolution })">
        <span class="q-pc-head"><b><OperationIcon v-if="card.destructive" name="remove-registration" :size="18" />{{ card.title }}</b><ChevronRight v-if="!card.reason" class="q-chev" :size="16" aria-hidden="true" /></span>
        <p class="q-pc-sum">{{ card.reason || card.summary }}</p>
        <dl><template v-for="[label, text] in card.facts" :key="label"><dt>{{ label }}</dt><dd>{{ text }}</dd></template></dl>
      </button>
      <p class="pq-note">{{ removalNote }}</p>
      <div class="q-dialog-close"><button class="q-text-btn" type="button" @click="emit('back')">取消</button></div>
    </template>

    <template v-else-if="step.kind === 'noShowConfirm'">
      <h2 class="q-dialog-title"><OperationIcon v-if="confirmation.remove" name="remove-registration" :size="22" />{{ title }}</h2>
      <p>{{ confirmation.text }}</p>
      <p class="pq-note">{{ removalNote }}</p>
      <button :class="confirmation.remove ? 'q-danger' : 'q-primary'" type="button" :disabled="busy" @click="send('MARK_NO_SHOW', step.resolution)">
        <OperationIcon v-if="confirmation.remove" name="remove-registration" :size="18" />{{ confirmation.confirm }}
      </button>
      <div class="q-dialog-close"><button class="q-text-btn" type="button" @click="emit('back')">返回</button></div>
    </template>

    <template v-else-if="step.kind === 'advance'">
      <h2 class="q-dialog-title"><OperationIcon name="advance-to-position" :size="22" />{{ title }}</h2>
      <p>{{ advanceConfirmationText('所选位置', quotedNames(registrations), playingPositionName(machine)) }}</p>
      <p class="pq-note">{{ affectedOperatorNote(name) }}</p>
      <button class="q-primary" type="button" :disabled="busy" @click="send('ADVANCE_TO_WAITING_POSITION')">
        <OperationIcon name="advance-to-position" :size="18" />确认并补记轮次
      </button>
      <div class="q-dialog-close"><button class="q-text-btn" type="button" @click="emit('back')">取消</button></div>
    </template>

    <template v-else-if="step.kind === 'withdraw'">
      <h2 class="q-dialog-title"><OperationIcon name="return-to-waiting" :size="22" />{{ title }}</h2>
      <p>{{ withdrawConfirmationText(machine, registrations) }}</p>
      <div v-if="withdrawNotice" class="pq-amber">{{ withdrawNotice }}</div>
      <p class="pq-note">{{ affectedOperatorNote(name) }}</p>
      <button class="q-primary" type="button" :disabled="busy" @click="send('RETURN_PLAYING_TO_WAITING_FRONT')">
        <OperationIcon name="return-to-waiting" :size="18" />确认撤回
      </button>
      <div class="q-dialog-close"><button class="q-text-btn" type="button" @click="emit('back')">取消</button></div>
    </template>

    <template v-else-if="step.kind === 'moveIntoPlaying'">
      <h2 class="q-dialog-title"><OperationIcon name="move-into-playing" :size="22" />{{ title }}</h2>
      <p>{{ registrations.length === 1 ? moveIntoPlayingText(machine, registrations[0]) : '' }}</p>
      <p class="pq-note">{{ affectedOperatorNote(name) }}</p>
      <button class="q-primary" type="button" :disabled="busy" @click="send('MOVE_WAITING_REGISTRATION_INTO_CURRENT_ROUND')">
        <OperationIcon name="move-into-playing" :size="18" />确认补入
      </button>
      <div class="q-dialog-close"><button class="q-text-btn" type="button" @click="emit('back')">取消</button></div>
    </template>
  </section>
</template>

<style scoped>
/* The sizes of the mockup (web.html: .nextrow, .tile, .opnote, .secondary.red2) and of P6, P7. */
.pq-note { font-size: 12px; color: var(--q-muted); margin: 0 0 12px; }
.pq-next { display: flex; align-items: center; gap: 10px; border-radius: 14px; box-shadow: inset 0 0 0 1px var(--q-sep); padding: 6px 6px 6px 12px; margin: 0 0 10px; }
.pq-next-label { flex: none; font-size: 13px; font-weight: 600; }
.pq-tiles { flex: 1; min-width: 0; display: flex; gap: 8px; }
.pq-tile { flex: 1 1 0; min-width: 0; background: var(--q-card); border-radius: 10px; padding: 8px 6px 8px 10px; }
.pq-tile b { display: block; font-size: 15px; font-weight: 500; white-space: nowrap; overflow: hidden; text-overflow: ellipsis; }
.pq-tile span { display: block; font-size: 12px; color: var(--q-muted); white-space: nowrap; overflow: hidden; text-overflow: ellipsis; }
.pq-outline { margin-top: 8px; }
.pq-outline.is-danger { color: var(--q-red); box-shadow: inset 0 0 0 1px var(--q-red-line); }
.pq-amber { background: var(--q-warn-bg); box-shadow: inset 0 0 0 1px var(--q-warn-line); border-radius: 12px; padding: 10px 12px; margin: 0 0 12px; color: var(--q-warn); font-size: 13px; line-height: 1.5; }
.pq-info { background: var(--q-soft); border-radius: 12px; padding: 10px 12px; margin: 0 0 12px; color: var(--q-text); font-size: 13px; line-height: 1.5; }
.pq-panel { background: var(--q-page); border-radius: 12px; padding: 10px 12px; margin: 0 0 12px; }
.pq-panel-row { display: flex; align-items: center; gap: 10px; }
.pq-panel-row p { flex: 1; min-width: 0; margin: 0; font-size: 13px; color: var(--q-muted); line-height: 1.45; }
.pq-panel-act { flex: none; display: flex; align-items: center; gap: 6px; height: 40px; padding: 0 12px; border-radius: 10px; background: var(--q-card); color: var(--q-red); font-size: 14px; font-weight: 600; white-space: nowrap; }
.pq-panel-act.is-off { color: var(--q-tert); cursor: default; }
.pq-dialog .q-postpone-card { cursor: pointer; }
.pq-dialog .q-postpone-card .q-chev { color: var(--q-tert); }
.pq-dialog .q-postpone-card.is-off { cursor: default; }
.q-pc-head b { display: inline-flex; align-items: center; gap: 6px; }
.pq-card-danger .q-pc-head b, .pq-card-danger .q-pc-sum { color: var(--q-red); }
.pq-card-danger.is-off .q-pc-head b, .pq-card-danger.is-off .q-pc-sum { color: var(--q-tert); }
</style>
