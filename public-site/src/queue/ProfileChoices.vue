<script setup>
// The choices of a player profile, one radio everywhere (maintainer 2026-12-22: “请把他们统一”): 性别 and
// QQ 显示范围 as cells side by side, 默认游玩偏好 as a list with its sentences, as in the phone app
// (GenderCells, ProfilePages.kt) and on the terminal.
import GenderMark from './GenderMark.vue'

const props = defineProps({
  kind: { type: String, required: true }, // 'gender' | 'preference' | 'visibility'
  modelValue: { type: String, default: '' }
})
const emit = defineEmits(['update:modelValue'])

const CHOICES = {
  gender: {
    label: '性别',
    rows: [
      { value: 'MALE', title: '男' },
      { value: 'FEMALE', title: '女' },
      { value: 'UNDISCLOSED', title: '不愿透露' }
    ]
  },
  // In the terminal's order: 仅现场终端显示 first.
  visibility: {
    label: 'QQ 显示范围',
    rows: [
      { value: 'TERMINAL_ONLY', title: '仅现场终端显示' },
      { value: 'PUBLIC_WEBSITE', title: '在所有设备上显示' }
    ]
  },
  preference: {
    label: '默认游玩偏好',
    rows: [
      { value: 'SOLO', title: '单人游玩', text: '创建的登记将独自占用一个等待位置。' },
      { value: 'OPEN_TO_JOIN', title: '允许他人加入', text: '创建的登记接受系统分配的共同游玩，以缩短等待时间。' },
      { value: 'ASK_EVERY_TIME', title: '每次询问', text: '每次创建登记时，再选择本次游玩偏好。' }
    ]
  }
}
</script>

<template>
  <p class="q-label">{{ CHOICES[props.kind].label }}</p>
  <div v-if="props.kind === 'preference'" class="q-list" role="radiogroup" :aria-label="CHOICES[props.kind].label">
    <button v-for="row in CHOICES[props.kind].rows" :key="row.value" type="button" class="q-li q-choice" role="radio"
      :class="{ 'is-on': row.value === props.modelValue }" :aria-checked="row.value === props.modelValue ? 'true' : 'false'"
      @click="emit('update:modelValue', row.value)">
      <span class="q-radio" :class="{ 'is-on': row.value === props.modelValue }" aria-hidden="true"></span>
      <span class="q-li-main"><b>{{ row.title }}</b><span>{{ row.text }}</span></span>
    </button>
  </div>
  <div v-else class="q-cells" role="radiogroup" :aria-label="CHOICES[props.kind].label">
    <button v-for="row in CHOICES[props.kind].rows" :key="row.value" type="button" role="radio"
      :class="{ 'is-on': row.value === props.modelValue }" :aria-checked="row.value === props.modelValue ? 'true' : 'false'"
      @click="emit('update:modelValue', row.value)">
      <span class="q-radio" :class="{ 'is-on': row.value === props.modelValue }" aria-hidden="true"></span>
      <span>{{ row.title }}<GenderMark v-if="props.kind === 'gender'" :gender="row.value" /></span>
    </button>
  </div>
</template>
