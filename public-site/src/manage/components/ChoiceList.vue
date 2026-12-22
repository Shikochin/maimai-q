<script setup>
// A single choice as the terminal's radio list (DialogChoiceList, the 延后游玩 style; 2026-12-22):
// in one rounded box, a row for each choice with its ring, its name and at most one sentence; the
// chosen row on a faint blue. A grey row still answers a tap ('disabled'), so the sheet can say
// why. choices: [{ key, title, description, enabled = true, reason, opensMore }].
import Icon from './Icon.vue'
import DotText from '../../queue/DotText.vue'

defineProps({
  choices: { type: Array, required: true },
  selected: { type: [String, Number], default: null }
})
const emit = defineEmits(['select', 'disabled'])

function tap(choice) {
  if (choice.enabled === false) emit('disabled', choice)
  else emit('select', choice)
}
</script>

<template>
  <div class="m-choice-box" role="radiogroup">
    <button v-for="choice in choices" :key="choice.key" type="button" class="m-choice-item"
      :class="{ 'is-selected': choice.key === selected, 'is-disabled': choice.enabled === false, 'is-top': choice.description }"
      role="radio" :aria-checked="choice.key === selected ? 'true' : 'false'"
      :aria-disabled="choice.enabled === false ? 'true' : null" @click="tap(choice)">
      <span class="m-radio" :class="{ 'is-on': choice.key === selected, 'is-off': choice.enabled === false }"></span>
      <span class="m-choice-item-main">
        <span class="m-choice-item-title"><DotText :text="choice.title" /></span>
        <span v-if="choice.description" class="m-choice-item-text"><DotText :text="choice.description" /></span>
      </span>
      <Icon v-if="choice.opensMore" name="chevron" :size="17.2" class="m-choice-item-go" />
    </button>
  </div>
</template>
