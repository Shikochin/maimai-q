<script setup>
// 创建玩家资料 (ManagementCreateProfilePage; C4): the terminal's fields, defaults, rules and sentences
// on one page; the terminal creates the profile.
import { computed, nextTick, ref } from 'vue'
import BarButton from '../components/BarButton.vue'
import FieldHelp from '../components/FieldHelp.vue'
import InputField from '../components/InputField.vue'
import PageNote from '../components/PageNote.vue'
import RadioRow from '../components/RadioRow.vue'
import RowGroup from '../components/RowGroup.vue'
import SectionLabel from '../components/SectionLabel.vue'
import * as api from '../api.js'
import { back, canOperate, isPending, state, track } from '../store.js'
import ProfileFullPage from './ProfileFullPage.vue'
import ProfileGenderCells from './ProfileGenderCells.vue'
import { CREATE_PROFILE_KEY, nicknameTaken } from './profileCreate.js'
import { QQ_TAKEN, cutCodePoints, isTopPage, qqProblem } from './profilesTab.js'

const props = defineProps({ page: { type: Object, required: true } })

const nickname = ref('')
const gender = ref('UNDISCLOSED')
const qq = ref('')
// The terminal's defaults for a new profile.
const visibility = ref('PUBLIC_WEBSITE')
const preference = ref('ASK_EVERY_TIME')
const checked = ref(false)

const overview = computed(() => state.overview)
const pending = computed(() => isPending(CREATE_PROFILE_KEY))
const nicknameProblem = computed(() => {
  if (overview.value && nicknameTaken(nickname.value, overview.value)) return '这个昵称已经存在于玩家资料库或当前队列中。'
  if (checked.value && !nickname.value.trim()) return '请填写玩家昵称。'
  return null
})
const currentQqProblem = computed(() => qqProblem(qq.value, overview.value?.profiles || [], true))
const shownQqProblem = computed(() => {
  const problem = currentQqProblem.value
  return problem && (checked.value || problem === QQ_TAKEN) ? problem : null
})
// As the app: also a terminal that creates profiles (PROFILE_CREATE), where the page is open when
// the capability goes.
const creatable = computed(() => !pending.value && Boolean(overview.value?.capabilities?.profileEditAll) &&
  overview.value?.capabilities?.profileCreate === true && canOperate())

/** Closes this page if it is still on top (rememberPageCloser). */
function close() {
  if (isTopPage(props.page)) back()
}

/** Sets [target] to what was typed, then to [kept] once shown, so that the field shows [kept]. */
function keep(target, value, kept) {
  target.value = value
  if (kept !== value) nextTick(() => { target.value = kept })
}

function onNickname(value) {
  keep(nickname, value, cutCodePoints(value, 18))
}

function onQq(value) {
  keep(qq, value, value.replace(/[^0-9]/g, '').slice(0, 12))
}

function create() {
  if (!creatable.value) return
  checked.value = true
  const name = nickname.value.trim()
  if (!name || (overview.value && nicknameTaken(name, overview.value)) || currentQqProblem.value) return
  const number = qq.value.trim()
  const chosen = { gender: gender.value, preference: preference.value, visibility: visibility.value }
  track(
    { operation: '创建玩家资料', subject: name, success: '玩家资料已创建。' },
    [CREATE_PROFILE_KEY],
    close,
    () => api.createProfile({ nickname: name, gender: chosen.gender, defaultPreference: chosen.preference, qqNumber: number, qqVisibility: chosen.visibility })
  )
}
</script>

<template>
  <ProfileFullPage title="创建玩家资料" subtitle="创建后仍可在玩家资料库中编辑。">
    <SectionLabel text="玩家昵称" />
    <InputField :model-value="nickname" placeholder="输入现场容易辨认的昵称" label="玩家昵称" :error="Boolean(nicknameProblem)"
      @update:model-value="onNickname" />
    <FieldHelp :text="nicknameProblem || '昵称会显示在排队登记中，最多 18 个字符。'" :error="Boolean(nicknameProblem)" />
    <SectionLabel text="性别" />
    <ProfileGenderCells v-model="gender" />

    <SectionLabel text="QQ 号" />
    <InputField :model-value="qq" placeholder="输入 QQ 号" label="QQ 号" inputmode="numeric" :error="Boolean(shownQqProblem)"
      @update:model-value="onQq" />
    <FieldHelp :text="shownQqProblem || 'QQ 号为 5 至 12 位数字。'" :error="Boolean(shownQqProblem)" />
    <SectionLabel text="QQ 显示范围" />
    <PageNote text="终端登记详情始终可以查看 QQ；网页端只会按照这里的选择显示。" style="margin-top: 6px" />
    <RowGroup style="--m-divider-inset: 48px">
      <RadioRow :selected="visibility === 'TERMINAL_ONLY'" title="仅终端显示" description="网页端登记详情不会显示 QQ。" @click="visibility = 'TERMINAL_ONLY'" />
      <RadioRow :selected="visibility === 'PUBLIC_WEBSITE'" title="允许网页端显示" description="网页端登记详情可以显示 QQ，便于现场联系。" @click="visibility = 'PUBLIC_WEBSITE'" />
    </RowGroup>

    <SectionLabel text="默认游玩偏好" />
    <PageNote text="使用这份资料创建登记时，默认采用这里的选择。" style="margin-top: 6px" />
    <RowGroup style="--m-divider-inset: 48px">
      <RadioRow :selected="preference === 'SOLO'" title="单人游玩" description="创建的登记将独自占用一个等待位置。" @click="preference = 'SOLO'" />
      <RadioRow :selected="preference === 'OPEN_TO_JOIN'" title="允许他人加入" description="创建的登记接受系统分配的共同游玩，以缩短等待时间。" @click="preference = 'OPEN_TO_JOIN'" />
      <RadioRow :selected="preference === 'ASK_EVERY_TIME'" title="每次询问" description="每次创建登记时，再选择本次游玩偏好。" @click="preference = 'ASK_EVERY_TIME'" />
    </RowGroup>

    <template #bottom>
      <BarButton :text="pending ? '正在创建' : '创建玩家资料'" :enabled="creatable" @click="create" />
    </template>
  </ProfileFullPage>
</template>
