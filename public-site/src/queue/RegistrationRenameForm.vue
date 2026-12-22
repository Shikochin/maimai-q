<script setup>
import { computed, ref } from 'vue'
import {
  REGISTRATION_RENAME_TEXT,
  limitRegistrationName,
  registrationNameTaken
} from './queueActionAvailability.js'

// 修改登记昵称, as the terminal's dialog of that name: the nickname this one registration shows,
// not the profile's. The field starts from the current nickname and takes at most 18 characters;
// a nickname that another registration of the queue shows is told under the field, and 确认 is grey
// for it and for an empty field, with the terminal's reasons. The terminal checks again.
// A page of its own under 我的排队: the title, the field, then 取消 and 确认 as on the terminal.
const props = defineProps({
  // The player's own registration as the account API reports it.
  registration: { type: Object, required: true },
  // The registrations of the public queue (queueActionAvailability.js, `pageRegistrations`).
  pageRegistrations: { type: Array, default: () => [] },
  disabled: { type: Boolean, default: false }
})
const emit = defineEmits(['cancel', 'save'])

const draft = ref(String(props.registration.display_id || ''))
const reason = ref('')
const taken = computed(() => (
  registrationNameTaken(draft.value, props.registration, props.pageRegistrations)
))
const unavailableReason = computed(() => {
  if (!draft.value.trim()) return REGISTRATION_RENAME_TEXT.missing
  return taken.value ? REGISTRATION_RENAME_TEXT.taken : ''
})

function handleInput(event) {
  draft.value = limitRegistrationName(event.target.value)
  if (event.target.value !== draft.value) event.target.value = draft.value
  reason.value = ''
}

function save() {
  if (props.disabled) return
  if (unavailableReason.value) {
    reason.value = unavailableReason.value
    return
  }
  reason.value = ''
  emit('save', draft.value.trim())
}
</script>

<template>
  <div class="registration-rename">
    <h1 class="q-page-title">{{ REGISTRATION_RENAME_TEXT.title }}</h1>
    <p class="q-intro">{{ REGISTRATION_RENAME_TEXT.intro }}</p>
    <label class="q-label" for="q-registration-rename">{{ REGISTRATION_RENAME_TEXT.label }}</label>
    <input id="q-registration-rename" class="q-input" :class="{ 'is-error': taken }" type="text" :value="draft"
      :disabled="disabled" :placeholder="REGISTRATION_RENAME_TEXT.placeholder" autocomplete="off"
      :aria-invalid="taken ? 'true' : 'false'" @input="handleInput" @keydown.enter.prevent="save" />
    <p v-if="taken || reason" class="q-hint is-red" role="alert">{{ taken ? REGISTRATION_RENAME_TEXT.takenHint : reason }}</p>
    <div class="q-confirm-row">
      <button type="button" class="q-secondary" @click="emit('cancel')">取消</button>
      <button type="button" class="q-primary" :class="{ 'is-off': unavailableReason }"
        :aria-disabled="unavailableReason ? 'true' : 'false'" :disabled="disabled" @click="save">
        确认
      </button>
    </div>
  </div>
</template>
