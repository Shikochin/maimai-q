<script setup>
// The gender of the player app's 填写昵称和性别 (ProfileGenderCells): three cells side by side, the
// round mark and the symbol.
import { genderMark } from './profilesTab.js'

defineProps({ modelValue: { type: String, required: true } })
const emit = defineEmits(['update:modelValue'])

const CELLS = [['MALE', '男'], ['FEMALE', '女'], ['UNDISCLOSED', '不愿透露']].map(([value, label]) => ({ value, label, mark: genderMark(value) }))
</script>

<template>
  <div class="m-gender-cells" role="radiogroup" aria-label="性别">
    <button v-for="cell in CELLS" :key="cell.value" type="button" class="m-gender-cell" :class="{ 'is-on': cell.value === modelValue }"
      role="radio" :aria-checked="cell.value === modelValue ? 'true' : 'false'" @click="emit('update:modelValue', cell.value)">
      <span class="m-gender-cell-mark"></span>
      <span class="m-gender-cell-label">{{ cell.label }}</span>
      <span v-if="cell.mark" class="m-gender-cell-symbol" :style="{ color: cell.mark.color }">{{ cell.mark.mark }}</span>
    </button>
  </div>
</template>

<style scoped>
.m-gender-cells { display: flex; gap: 8px; margin-top: 10px; }
.m-gender-cell {
  flex: 1 1 0; min-width: 0; height: 52px; padding: 0 10px; border-radius: 12px; background: var(--card);
  box-shadow: inset 0 0 0 1px var(--sep); display: flex; align-items: center; justify-content: center;
}
.m-gender-cell.is-on { background: var(--selRow); box-shadow: inset 0 0 0 2px var(--blue); }
.m-gender-cell-mark {
  width: 20px; height: 20px; border-radius: 50%; background: var(--card); box-shadow: inset 0 0 0 1.5px var(--input);
  flex: none; display: flex; align-items: center; justify-content: center; margin-right: 8px;
}
.m-gender-cell.is-on .m-gender-cell-mark { box-shadow: inset 0 0 0 2px var(--blue); }
.m-gender-cell.is-on .m-gender-cell-mark::after { content: ""; width: 9px; height: 9px; border-radius: 50%; background: var(--blue); }
.m-gender-cell-label { font-size: 12.9px; color: var(--text); white-space: nowrap; overflow: hidden; text-overflow: ellipsis; }
.m-gender-cell-symbol { font-size: 12.9px; font-weight: 500; margin-left: 3px; flex: none; }
</style>
