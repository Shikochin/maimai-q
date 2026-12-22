<script setup>
// The registration sheet (ManagementRegistrationSheet): the registration menu and every step it
// leads to (修改登记昵称, 认领, 查看日志, 延后游玩, 更改游玩偏好, 转至, 移除, 未到场, 撤回, 补入)
// inside the same sheet. The registration is looked up anew on every refresh and followed to
// another machine; a registration that is gone, or a step that no longer applies, says that the
// queue changed, once and for good, instead of closing under the operator's finger.
// sheet = { kind: 'registration', machineId, registrationId }.
import { computed, ref, watch } from 'vue'
import AppSheet from '../components/AppSheet.vue'
import QueueChoiceRow from '../components/QueueChoiceRow.vue'
import RowGroup from '../components/RowGroup.vue'
import SheetNotice from '../components/SheetNotice.vue'
import SheetPrimary from '../components/SheetPrimary.vue'
import SheetText from '../components/SheetText.vue'
import SheetTextButton from '../components/SheetTextButton.vue'
import SheetTitle from '../components/SheetTitle.vue'
import { canOperate, joinDetail, open } from '../store.js'
import QueueSheetChanged from './QueueSheetChanged.vue'
import { claimPreference, fixedPartner } from './queueSheets.js'
import { MOVE_INTO_PLAYING_ACTION, pairedMachinePlaceGivenUpNotice, removalReminder } from './queueTexts.js'
import { registrationPositionName } from './queueTab.js'
import NoShowChoices from './flows/NoShowChoices.vue'
import NoShowConfirm from './flows/NoShowConfirm.vue'
import PostponeChoices from './flows/PostponeChoices.vue'
import PostponeConfirm from './flows/PostponeConfirm.vue'
import PreferenceContent from './flows/PreferenceContent.vue'
import QueueProfileChooser from './flows/QueueProfileChooser.vue'
import RegistrationLog from './flows/RegistrationLog.vue'
import TransferChoices from './flows/TransferChoices.vue'
import TransferConfirm from './flows/TransferConfirm.vue'
import ClaimPreferenceChoice from './registration/ClaimPreferenceChoice.vue'
import RegistrationMenu from './registration/RegistrationMenu.vue'
import RemovalNoShowPanel from './registration/RemovalNoShowPanel.vue'
import RenameContent from './registration/RenameContent.vue'
import { moveIntoPlayingText, registrationRules, registrationStepAllowed, withdrawConfirmText } from './registration/registrationRules.js'

const props = defineProps({
  sheet: { type: Object, required: true },
  scope: { type: Object, required: true }
})

// Looked up anew on every refresh; a registration moved to another machine is followed there.
const found = computed(() => {
  for (const machine of props.scope.overview?.machines || []) {
    const registration = [...machine.playing, ...machine.waiting].find((item) => item.registrationId === props.sheet.registrationId)
    if (registration) return { machine, registration }
  }
  return null
})
const machine = computed(() => found.value?.machine || null)
const registration = computed(() => found.value?.registration || null)
const playing = computed(() => registration.value?.position === 'PLAYING')
const index = computed(() => {
  if (!found.value || playing.value) return null
  const position = machine.value.waitingPositions
    .find((item) => item.registrations.some((entry) => entry.registrationId === registration.value.registrationId))
  return position ? position.index : null
})

/** The step shown: { kind: 'menu' | 'pencilChoice' | 'rename' | 'claim' | 'claimConfirm' (profileId) | 'log' | 'postpone' | 'postponeConfirm' (action) | 'preference' | 'transferChoose' | 'transferConfirm' (machineId) | 'remove' | 'noShow' | 'noShowConfirm' (resolution) | 'withdraw' | 'moveIntoPlaying' }. */
const chosen = ref({ kind: 'menu' })
// Where the registration stood when a step was chosen: a step chosen for the playing position or
// for one machine is not carried out once the registration is elsewhere; nor one that no longer
// applies (a stopped machine, a registration that is no longer next). The sheet then says that
// the queue changed (the terminal's showStalePositionActionNotApplied).
const place = computed(() => (machine.value ? `${machine.value.id}:${playing.value}` : null))
const chosenAt = ref(null)
const changed = ref(false)

const rules = computed(() => (found.value ? registrationRules(props.scope, machine.value, registration.value, index.value) : null))
const target = computed(() => (chosen.value.kind === 'transferConfirm' ? props.scope.machine(chosen.value.machineId) : null))
const stale = computed(() => {
  if (changed.value || !found.value) return true
  const step = chosen.value
  if (step.kind === 'menu') return false
  if (chosenAt.value !== place.value || !registrationStepAllowed(rules.value, step, props.scope, registration.value)) return true
  return step.kind === 'transferConfirm' && !target.value
})
watch(stale, (value) => { if (value) changed.value = true }, { immediate: true })

// Without a network every operation is unavailable (plan 二): the sheet closes, as it cannot be opened then.
watch(() => canOperate(), (ok) => { if (!ok) props.scope.close() }, { immediate: true })

// Named as the terminal's home screen names it (with the previews of a pair counted).
const positionName = computed(() => (found.value ? registrationPositionName(props.scope.overview, machine.value, registration.value) : ''))
const subject = computed(() => joinDetail(registration.value?.displayId, positionName.value))
// A fixed pair is reported together, as at the terminal (openRegistrationNoShow): settling a
// no-show acts on both registrations, so both are listed and both are sent.
const noShowRegistrations = computed(() => {
  if (!found.value) return []
  const all = [...machine.value.playing, ...machine.value.waiting]
  const partner = fixedPartner(registration.value, all)
  if (!partner) return [registration.value]
  return all.filter((item) => item.registrationId === registration.value.registrationId || item.registrationId === partner.registrationId)
})
const noShowSubject = computed(() => (noShowRegistrations.value.length > 1
  ? joinDetail(noShowRegistrations.value.map((item) => item.displayId).join('、'), positionName.value)
  : subject.value))

function choose(step) {
  chosenAt.value = place.value
  chosen.value = step
}
function go(kind, extra = {}) {
  chosen.value = { kind, ...extra }
}
const toMenu = () => go('menu')

function editProfile() {
  props.scope.close()
  if (registration.value.profileId) open({ kind: 'profile', profileId: registration.value.profileId })
}

// 认领: as the terminal, no preference is sent unless the profile's default differs, and then it
// asks first; a machine for one sends 单人游玩. A preference sent dissolves a fixed pair even when
// it is the same, so it is never sent idly.
const claimProfile = computed(() => (chosen.value.kind === 'claimConfirm'
  ? props.scope.overview.profiles.find((profile) => profile.id === chosen.value.profileId) || null
  : null))
watch(() => chosen.value.kind === 'claimConfirm' && !claimProfile.value, (missing) => { if (missing) go('claim') })
const claimDecision = computed(() => (claimProfile.value
  ? claimPreference(machine.value.capacity, registration.value, claimProfile.value.defaultPreference)
  : null))
const claimPartner = computed(() => (found.value
  ? fixedPartner(registration.value, [...machine.value.playing, ...machine.value.waiting])
  : null))
function claim(preference) {
  props.scope.send(
    {
      action: 'CLAIM_WITH_PLAYER_PROFILE',
      machine: machine.value,
      registrationIds: [registration.value.registrationId],
      profileId: claimProfile.value.id,
      preference,
      reason: '管理端关联临时登记与玩家资料'
    },
    '认领临时登记',
    subject.value
  )
}

function remove() {
  props.scope.send(
    { action: 'REMOVE_REGISTRATIONS', machine: machine.value, registrationIds: [registration.value.registrationId], reason: '管理端移除登记' },
    '移除登记',
    subject.value
  )
}

const withdrawNotice = computed(() => {
  if (!found.value) return null
  const pairedName = props.scope.pairedMachineName(machine.value)
  if (pairedName === null) return null
  const registrations = [registration.value].filter((item) => item.alsoQueuesAtPairedMachine && !item.skipsPairedMachineThisRound)
  return pairedMachinePlaceGivenUpNotice(registrations.map((item) => item.displayId), '撤回', pairedName)
})
function withdraw() {
  props.scope.send(
    {
      action: 'RETURN_PLAYING_TO_WAITING_FRONT',
      machine: machine.value,
      registrationIds: [registration.value.registrationId],
      reason: '管理端将游玩登记退回队首'
    },
    '撤回至等待顺序',
    subject.value
  )
}

function moveIntoPlaying() {
  props.scope.send(
    {
      action: 'MOVE_WAITING_REGISTRATION_INTO_CURRENT_ROUND',
      machine: machine.value,
      registrationIds: [registration.value.registrationId],
      reason: '管理端补入至游玩位置'
    },
    MOVE_INTO_PLAYING_ACTION,
    subject.value
  )
}

function transferBack() {
  go(props.scope.otherMachines(machine.value).length > 1 ? 'transferChoose' : 'menu')
}
</script>

<template>
  <QueueSheetChanged v-if="stale" :scope="scope" />
  <AppSheet v-else :label="registration.displayId" @close="scope.close()">
    <RegistrationMenu v-if="chosen.kind === 'menu'" :scope="scope" :machine="machine" :registration="registration" :index="index"
      :rules="rules" @step="choose" />

    <template v-else-if="chosen.kind === 'pencilChoice'">
      <SheetTitle :title="registration.displayId" />
      <RowGroup :top="14">
        <QueueChoiceRow title="修改这份登记的昵称" description="只修改这份登记显示的昵称，不会修改玩家资料。" @click="go('rename')" />
        <QueueChoiceRow title="编辑玩家资料" @click="editProfile" />
      </RowGroup>
      <SheetTextButton text="返回" @click="toMenu" />
    </template>

    <RenameContent v-else-if="chosen.kind === 'rename'" :scope="scope" :machine="machine" :registration="registration"
      :position-name="positionName" @back="toMenu" />

    <template v-else-if="chosen.kind === 'claim'">
      <SheetTitle title="认领临时登记" />
      <SheetText text="选择用于认领这份临时登记的玩家资料。" />
      <QueueProfileChooser :scope="scope" @pick="(profile) => go('claimConfirm', { profileId: profile.id })" />
      <SheetTextButton text="返回" @click="toMenu" />
    </template>

    <template v-else-if="chosen.kind === 'claimConfirm'">
      <template v-if="claimProfile">
        <ClaimPreferenceChoice v-if="claimDecision.kind === 'ask'" :profile="claimProfile" :registration="registration"
          :profile-preference="claimDecision.profilePreference" :partner="claimPartner"
          @keep="claim(null)" @use-default="claim(claimDecision.profilePreference)" />
        <template v-else>
          <SheetTitle :title="`关联“${claimProfile.nickname}”的玩家资料？`" />
          <SheetText :text="`临时登记“${registration.displayId}”将改用这份玩家资料中的昵称和其他信息。`" />
          <SheetPrimary text="确认关联" @click="claim(claimDecision.kind === 'solo' ? 'SOLO' : null)" />
        </template>
        <SheetTextButton text="返回" @click="go('claim')" />
      </template>
    </template>

    <RegistrationLog v-else-if="chosen.kind === 'log'" :scope="scope" :registration="registration" @back="toMenu" />

    <PostponeChoices v-else-if="chosen.kind === 'postpone'" :scope="scope" :registration="registration"
      @select="(action) => go('postponeConfirm', { action })" @back="toMenu" />

    <PostponeConfirm v-else-if="chosen.kind === 'postponeConfirm'" :scope="scope" :machine="machine" :registration="registration"
      :action="chosen.action" :banner-subject="subject" @back="go('postpone')" />

    <PreferenceContent v-else-if="chosen.kind === 'preference'" :scope="scope" :machine="machine" :registration="registration"
      :banner-subject="subject" @back="toMenu" />

    <TransferChoices v-else-if="chosen.kind === 'transferChoose'" :scope="scope" :machine="machine" :registrations="[registration]"
      @select="(machineChosen) => go('transferConfirm', { machineId: machineChosen.id })" @back="toMenu" />

    <TransferConfirm v-else-if="chosen.kind === 'transferConfirm'" :scope="scope" :machine="machine" :registrations="[registration]"
      :target="target" :banner-subject="subject" @back="transferBack" />

    <template v-else-if="chosen.kind === 'remove'">
      <SheetTitle title="移除这份登记？" icon="remove-registration" />
      <SheetText :text="`确认后将移除“${registration.displayId}”的登记。玩家如需继续游玩，须重新加入排队。`" />
      <SheetNotice v-if="registration.fixedPair" text="固定组合也将解除，另一份登记将保留在原位置，本次游玩偏好将改为“允许他人加入”。" />
      <SheetNotice :text="removalReminder(noShowRegistrations.length > 1)" />
      <RemovalNoShowPanel :scope="scope" :machine="machine" :registrations="noShowRegistrations" @no-show="go('noShow')" />
      <SheetPrimary text="确认移除" danger icon="remove-registration" @click="remove" />
      <SheetTextButton text="取消" @click="toMenu" />
    </template>

    <NoShowChoices v-else-if="chosen.kind === 'noShow'" :scope="scope" :machine="machine" :registrations="noShowRegistrations"
      :playing="playing" @select="(resolution) => go('noShowConfirm', { resolution })" @cancel="toMenu" />

    <NoShowConfirm v-else-if="chosen.kind === 'noShowConfirm'" :scope="scope" :machine="machine" :registrations="noShowRegistrations"
      :playing="playing" :resolution="chosen.resolution" :banner-subject="noShowSubject" @back="go('noShow')" />

    <template v-else-if="chosen.kind === 'withdraw'">
      <SheetTitle title="撤回至等待顺序？" icon="return-to-waiting" />
      <SheetText :text="withdrawConfirmText(machine, [registration], false)" />
      <SheetNotice v-if="withdrawNotice" :text="withdrawNotice" />
      <SheetPrimary text="确认撤回" icon="return-to-waiting" @click="withdraw" />
      <SheetTextButton text="取消" @click="toMenu" />
    </template>

    <template v-else-if="chosen.kind === 'moveIntoPlaying'">
      <SheetTitle title="补入至游玩位置？" icon="move-into-playing" />
      <SheetText :text="moveIntoPlayingText(machine, registration)" />
      <SheetPrimary text="确认补入" icon="move-into-playing" @click="moveIntoPlaying" />
      <SheetTextButton text="取消" @click="toMenu" />
    </template>
  </AppSheet>
</template>
