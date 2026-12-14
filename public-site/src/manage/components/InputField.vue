<script setup>
// An input field, 56 high (InputField): red while [error], blue while focused; a password field
// can show what is typed (显示 / 隐藏).
import { nextTick, onMounted, ref } from 'vue'

const props = defineProps({
  modelValue: { type: String, default: '' },
  placeholder: { type: String, default: '' },
  error: { type: Boolean, default: false },
  password: { type: Boolean, default: false },
  showsPasswordOnRequest: { type: Boolean, default: false },
  enabled: { type: Boolean, default: true },
  autofocus: { type: Boolean, default: false },
  inputmode: { type: String, default: null },
  autocomplete: { type: String, default: 'off' },
  maxlength: { type: Number, default: null },
  label: { type: String, default: null }
})
const emit = defineEmits(['update:modelValue', 'enter'])
const shown = ref(false)
const input = ref(null)

onMounted(() => {
  if (props.autofocus) nextTick(() => setTimeout(() => input.value?.focus(), 150))
})

/**
 * Passes what is typed on; where the page keeps something else (a limit, characters it drops)
 * the field shows what the page kept, even when that equals the value it held before, which Vue
 * would not draw again. Not while an input method is still composing.
 */
function onInput(event) {
  emit('update:modelValue', event.target.value)
  if (event.isComposing) return
  nextTick(() => {
    if (input.value && input.value.value !== props.modelValue) input.value.value = props.modelValue
  })
}

function onCompositionEnd(event) {
  onInput(event)
}

defineExpose({ focus: () => input.value?.focus() })
</script>

<template>
  <label class="m-field" :class="{ 'is-error': error, 'is-disabled': !enabled }">
    <span v-if="label" class="m-sr">{{ label }}</span>
    <input ref="input" :value="modelValue" :placeholder="placeholder" :disabled="!enabled"
      :type="password && !shown ? 'password' : 'text'" :inputmode="inputmode" :autocomplete="autocomplete"
      :maxlength="maxlength" autocapitalize="off" spellcheck="false"
      @input="onInput" @compositionend="onCompositionEnd" @keydown.enter="emit('enter')" />
    <button v-if="password && showsPasswordOnRequest && modelValue" type="button" class="m-field-toggle"
      @click.prevent="shown = !shown">{{ shown ? '隐藏' : '显示' }}</button>
  </label>
</template>
