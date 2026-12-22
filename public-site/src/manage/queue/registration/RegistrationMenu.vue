<script setup>
// The registration menu (RegistrationMenu of ManagementQueueSheets.kt; mockups m_reg_sheet and
// m_reg_sheet_checkin): the name with the pencil, the pills, the terminal's status lines, the
// facts with 查看日志, 立即签到 for a pending online registration, the round buttons (only what
// applies; grey ones say why) and the two panels. Emits `step` with the step chosen.
import { computed, inject } from 'vue'
import Icon from '../../components/Icon.vue'
import MenuCircleRow from '../../components/MenuCircleRow.vue'
import QueuePanel from '../../components/QueuePanel.vue'
import QueuePanelButton from '../../components/QueuePanelButton.vue'
import QueuePencil from '../../components/QueuePencil.vue'
import QueuePill from '../../components/QueuePill.vue'
import SheetTextButton from '../../components/SheetTextButton.vue'
import { factPieces } from '../../format.js'
import { QUEUE_WAITING_REASON, isPending, joinDetail, open } from '../../store.js'
import { QUEUE_NO_EDIT_REASON } from '../sheetScope.js'
import { checkInMinutesLeft, fixedPartner, lastPlayedFactOf, registrationTime, transferLabel, transferTargetReason } from '../queueSheets.js'
import {
  CORRECTION_SECTION_TITLE,
  MOVE_INTO_PLAYING_ACTION,
  NO_SHOW_SECTION_TITLE,
  ONLINE_REGISTRATION_POSTPONE_REASON,
  REGISTRATION_LOG_ACTION,
  formatPositionWaitEstimate,
  soloPassingStatusText
} from '../queueTexts.js'
import {
  arrangementNotice,
  menuTags,
  pairedStatus,
  partnerTag,
  passingState,
  playingTime,
  positionNameOf,
  postponed,
  registrationNames,
  registrationPositionName,
  shownPositions
} from '../queueTab.js'
import MenuStatusLine from './MenuStatusLine.vue'
import { withdrawDescription } from './registrationRules.js'

const titleId = inject('managementSheetTitleId', null)
const props = defineProps({
  scope: { type: Object, required: true },
  machine: { type: Object, required: true },
  registration: { type: Object, required: true },
  /** Its waiting position (from 1); null the playing position. */
  index: { type: Number, default: null },
  /** registrationRules(…). */
  rules: { type: Object, required: true }
})
const emit = defineEmits(['step'])

const overview = computed(() => props.scope.overview)
const playing = computed(() => props.index === null)
const pending = computed(() => props.registration.pendingCheckIn)
const positionName = computed(() => registrationPositionName(overview.value, props.machine, props.registration))
const subject = computed(() => joinDetail(props.registration.displayId, positionName.value))
// On a stopped machine only 移除登记 and 转至 stay (and 编辑 of the profile, the log), as in the
// terminal's registration menu.
const stopped = computed(() => props.rules.stoppedReason)

function step(kind, extra = {}) {
  emit('step', { kind, ...extra })
}

function pencil() {
  if (stopped.value) props.scope.explain('修改登记昵称', stopped.value, null)
  else if (pending.value) props.scope.explain('修改登记昵称', '这份线上登记尚未完成现场签到，签到后才能修改昵称。', null)
  else if (props.registration.profileId !== null) step('pencilChoice')
  else step('rename')
}

function openProfile() {
  props.scope.close()
  open({ kind: 'profile', profileId: props.registration.profileId })
}

// 玩家资料 编辑 or 临时登记 认领: the kind from registration_type, 已认领登记 for one without a profile.
const kindPill = computed(() => {
  const registration = props.registration
  if (registration.registrationType === 'TEMPORARY') {
    return {
      text: '临时登记',
      action: props.scope.canEdit && !registration.pendingCheckIn ? '认领' : null,
      actionEnabled: !stopped.value,
      onAction: () => {
        if (stopped.value) props.scope.explain('认领临时登记', stopped.value, null)
        else step('claim')
      }
    }
  }
  if (registration.profileId !== null) {
    const exists = overview.value.profiles.some((profile) => profile.id === registration.profileId)
    // 查看, as on the terminal (maintainer 2026-12-16): the profile's page, where 编辑 is.
    return { text: '玩家资料', action: exists ? '查看' : null, actionEnabled: true, onAction: openProfile }
  }
  return { text: '已认领登记', action: null, actionEnabled: true, onAction: () => {} }
})

const qqNumber = computed(() => props.registration.qqNumber?.trim() || null)

// 可能转至 B3 as on its tile, in blue.
const arrangement = computed(() => arrangementNotice(overview.value, props.machine, props.registration))
const tagColors = computed(() => {
  const registration = props.registration
  if (registration.pendingCheckIn) return ['var(--onlineBg)', 'var(--online)']
  if (postponed(registration)) return ['var(--absenceBg)', 'var(--absence)']
  if (registration.noShowCount > 0) return ['var(--badge)', 'var(--noshow)']
  if (arrangement.value !== null && arrangement.value !== undefined) return ['var(--badge)', 'var(--blue)']
  return ['var(--badge)', 'var(--text2)']
})
// Its state as on its tile; who it plays with (预计与“Yuki”共同游玩) as the terminal's menu says
// it, in place of the play preference.
const tags = computed(() => menuTags(
  props.registration,
  registrationNames(overview.value),
  arrangement.value ?? null,
  partnerTag(overview.value, props.machine, props.registration) ?? null
))

// The terminal's line while the system may arrange the registration between the two machines.
const pairedLine = computed(() => pairedStatus(overview.value, props.machine, props.registration, props.scope.nowMillis) || null)
// The terminal's line while the registration lets others pass (soloPassingStatusText).
const passingLine = computed(() => {
  const registration = props.registration
  if (!(registration.allowsPassing && props.machine.capacity > 1 && (registration.fixedPair || registration.preference === 'SOLO'))) return null
  return soloPassingStatusText(passingState(overview.value, registration.registrationId), registration.fixedPair)
})

// As the mockup: when it was created, where it stands, then its wait, or the check-in time left of
// a pending online registration (the terminal's 45 minutes, which pause while the machine is
// stopped, so then the time left is not shown).
const facts = computed(() => {
  const registration = props.registration
  const machine = props.machine
  const now = props.scope.nowMillis
  const list = []
  if (registration.createdAtMillis !== null) list.push(`${registrationTime(registration.createdAtMillis, now)}创建`)
  const lastPlayed = lastPlayedFactOf(registration, playing.value, now)
  if (lastPlayed) list.push(lastPlayed)
  list.push(positionName.value)
  const checkInLeft = machine.operational ? checkInMinutesLeft(registration, now) : null
  if (playing.value) {
    const time = playingTime(machine, now)
    if (time) list.push(time)
  } else if (registration.pendingCheckIn) {
    if (checkInLeft !== null) list.push(`签到剩余 ${checkInLeft} 分钟`)
  } else if (machine.operational && !registration.temporarilyAway) {
    // The wait of its position as the tab shows it (with the previews of a pair).
    const position = shownPositions(overview.value, machine)
      .find((shown) => shown.registrations.some((item) => item.registrationId === registration.registrationId))
    list.push(formatPositionWaitEstimate(position?.estimatedWaitMinutes ?? null, position?.estimatedWaitUncertain === true))
  }
  if (registration.temporaryAwaySkippedTurns > 0) list.push(`已轮空 ${registration.temporaryAwaySkippedTurns} 次`)
  return factPieces(list)
})

// 立即签到 first for a pending online registration.
const checkInReason = computed(() => (props.scope.canEdit ? stopped.value : QUEUE_NO_EDIT_REASON))
function checkIn() {
  if (checkInReason.value) {
    props.scope.explain('立即签到', checkInReason.value, 'check-in')
    return
  }
  props.scope.send(
    { action: 'CHECK_IN', machine: props.machine, registrationIds: [props.registration.registrationId], reason: '管理端立即签到' },
    '立即签到',
    subject.value
  )
}

// The round buttons: only what applies; grey ones say why.
const actions = computed(() => {
  const scope = props.scope
  const machine = props.machine
  const registration = props.registration
  const others = scope.otherMachines(machine)
  const list = []
  if (machine.capacity > 1 || machine.pairedMachineId !== null) {
    let reason = ''
    if (!scope.canEdit) reason = QUEUE_NO_EDIT_REASON
    else if (stopped.value) reason = stopped.value
    else if (registration.pendingCheckIn) reason = '这份线上登记尚未完成现场签到，签到后才能更改游玩偏好。'
    // Its boxes start from the overview, which does not show a change still with the terminal
    // (such as 允许后方的登记越过 from the position menu).
    else if (isPending(registration.registrationId)) reason = QUEUE_WAITING_REASON
    list.push({ key: 'preference', title: '更改游玩偏好', description: reason, enabled: !reason, icon: 'change-preference', run: () => step('preference') })
  }
  if (others.length) {
    let reason = ''
    if (!scope.canEdit) reason = QUEUE_NO_EDIT_REASON
    else if (playing.value) reason = `处于${positionName.value}的登记不能转至其他机台。`
    else if (registration.pendingCheckIn) reason = '这份线上登记尚未完成现场签到，签到后才能转至其他机台。'
    else if (others.length === 1) reason = transferTargetReason(others[0], [registration])
    else if (others.every((target) => transferTargetReason(target, [registration]))) reason = '其他机台当前都不能接收这份登记。'
    list.push({
      key: 'transfer',
      title: transferLabel(others),
      description: reason,
      enabled: !reason,
      icon: 'transfer',
      run: () => (others.length === 1 ? step('transferConfirm', { machineId: others[0].id }) : step('transferChoose'))
    })
  }
  if (!playing.value && !registration.pendingCheckIn) {
    let cancel = null
    if (registration.deferredOnce) cancel = ['取消暂缓一次', 'CANCEL_DEFER_ONE_ROUND', '管理端取消暂缓一次']
    else if (registration.skipsOneTurn) cancel = ['取消轮空一次', 'CANCEL_SKIP_ONE_TURN', '管理端取消轮空一次']
    else if (registration.temporarilyAway) cancel = ['取消暂时离开', 'CANCEL_TEMPORARY_LEAVE', '管理端取消暂时离开']
    if (cancel) {
      const [title, action, reasonText] = cancel
      const reason = scope.canEdit ? stopped.value : QUEUE_NO_EDIT_REASON
      list.push({
        key: 'cancel',
        title,
        description: reason,
        enabled: !reason,
        icon: 'postpone',
        run: () => scope.send({ action, machine, registrationIds: [registration.registrationId], reason: reasonText }, title, subject.value)
      })
    } else {
      let reason = ''
      if (!scope.canEdit) reason = QUEUE_NO_EDIT_REASON
      else if (stopped.value) reason = stopped.value
      else if (registration.onlineRegistrationNotPlayed) reason = ONLINE_REGISTRATION_POSTPONE_REASON
      list.push({ key: 'postpone', title: '延后游玩', description: reason, enabled: !reason, icon: 'postpone', run: () => step('postpone') })
    }
  }
  list.push({
    key: 'remove',
    title: '移除登记',
    description: scope.canEdit ? '' : QUEUE_NO_EDIT_REASON,
    enabled: scope.canEdit,
    destructive: true,
    icon: 'remove-registration',
    run: () => step('remove')
  })
  return list
})

// 屏幕记录与现场不一致时: 撤回至等待顺序 from the playing position, 补入至游玩位置 from the first waiting one.
const correctionShown = computed(() => playing.value || props.rules.canMoveIn)
const correction = computed(() => (playing.value
  ? { title: '撤回至等待顺序', icon: 'return-to-waiting', next: 'withdraw', description: withdrawDescription(props.machine, props.registration) }
  : {
    title: MOVE_INTO_PLAYING_ACTION,
    icon: 'move-into-playing',
    next: 'moveIntoPlaying',
    description: `如果现场已有两名玩家共同游玩，但屏幕上的${positionNameOf(props.machine, null)} 中只有一份登记，可将这份登记补入其中。`
  }))
const correctionReason = computed(() => (props.scope.canEdit ? stopped.value : QUEUE_NO_EDIT_REASON))
function correctionTap() {
  const { title, icon, next } = correction.value
  if (correctionReason.value) props.scope.explain(title, correctionReason.value, icon)
  else step(next)
}

// 玩家不在现场时: while it plays or is in the group that enters next (the terminal's canMarkNoShow).
// A fixed pair is recorded together, as on the terminal, so it is named as a group.
const noShowWho = computed(() =>
  (fixedPartner(props.registration, [...props.machine.playing, ...props.machine.waiting]) ? '这组玩家' : '这名玩家'))
function noShowTap() {
  const reason = props.rules.noShowReason
  if (reason) props.scope.explain(`${noShowWho.value}未到场`, reason, 'no-show')
  else step('noShow')
}
</script>

<template>
  <!-- Name with the pencil at the top right. -->
  <div class="q-reg-head">
    <h2 :id="titleId" class="q-reg-name">{{ registration.displayId }}</h2>
    <QueuePencil v-if="scope.canEdit" @click="pencil" />
  </div>
  <div class="m-pills">
    <QueuePill :text="kindPill.text" :action="kindPill.action" :action-enabled="kindPill.actionEnabled" @action="kindPill.onAction()" />
    <QueuePill v-if="qqNumber" :text="`QQ ${qqNumber}`" />
    <QueuePill v-for="(tag, tagIndex) in tags" :key="`${tagIndex}-${tag}`" :text="tag"
      :background="tagIndex === 0 ? tagColors[0] : null" :color="tagIndex === 0 ? tagColors[1] : null" />
  </div>
  <MenuStatusLine v-if="pairedLine" :status="pairedLine" />
  <MenuStatusLine v-if="passingLine" :status="passingLine" />
  <div class="q-facts-row">
    <!-- Piece by piece, so a line wraps only after a dot and never inside a fact. -->
    <p class="q-facts"><span v-for="(piece, pieceIndex) in facts" :key="pieceIndex" class="q-fact">{{ piece }}</span></p>
    <button type="button" class="q-log-link" @click="step('log')"><Icon name="log" :size="15" />{{ REGISTRATION_LOG_ACTION }}</button>
  </div>
  <button v-if="registration.pendingCheckIn" type="button" class="q-check-in" :class="{ 'is-off': checkInReason }"
    :aria-disabled="checkInReason ? 'true' : null" @click="checkIn">
    <Icon name="check-in" :size="18" />立即签到
  </button>
  <!-- The mockup's 18 above the circles: their row keeps 4 of its own. -->
  <MenuCircleRow :actions="actions" class="q-circles" @select="(action) => action.run()"
    @disabled="(action) => scope.explain(action.title, action.description, action.icon)" />
  <QueuePanel v-if="correctionShown" :title="CORRECTION_SECTION_TITLE" :description="correction.description" :top="8">
    <QueuePanelButton :text="correction.title" :icon="correction.icon" danger :enabled="!correctionReason" @click="correctionTap" />
  </QueuePanel>
  <QueuePanel v-if="rules.noShowReason !== null" :title="NO_SHOW_SECTION_TITLE" :description="`${noShowWho}轮到时不在现场，可在此记录未到场。`"
    :top="correctionShown ? 12 : 8">
    <QueuePanelButton :text="`${noShowWho}未到场`" icon="no-show" danger :enabled="!rules.noShowReason" @click="noShowTap" />
  </QueuePanel>
  <div class="q-gap-4"></div>
  <SheetTextButton text="关闭" @click="scope.close()" />
</template>

<style scoped>
.q-reg-head { display: flex; align-items: center; }
.q-reg-name {
  flex: 1; min-width: 0; margin: 0; font-size: 18.92px; font-weight: 600; line-height: 28px;
  white-space: nowrap; overflow: hidden; text-overflow: ellipsis;
}
/* 12 above and nothing around 查看日志, so the line sits where the mockup has it. */
.q-facts-row { display: flex; align-items: center; gap: 10px; margin-top: 12px; }
.q-facts { flex: 1; min-width: 0; margin: 0; font-size: 10.32px; color: var(--text2); line-height: 17px; }
.q-fact { display: inline-block; white-space: nowrap; }
.q-log-link {
  flex: none; display: inline-flex; align-items: center; gap: 4px; border-radius: 8px;
  color: var(--blue); font-size: 12.04px; font-weight: 500; line-height: 17px; white-space: nowrap;
}
.q-check-in {
  display: flex; width: 100%; height: 52px; margin-top: 16px; border-radius: 12px; align-items: center; justify-content: center; gap: 8px;
  background: var(--online); color: #fff; font-size: 12.9px; font-weight: 600;
}
.q-check-in.is-off { background: var(--disabled); color: var(--text3); }
.q-circles { margin-top: 14px; }
.q-gap-4 { height: 4px; }
@media (min-width: 900px) {
  .q-reg-name { font-size: 20px; }
}
</style>
