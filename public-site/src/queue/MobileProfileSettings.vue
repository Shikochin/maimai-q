<script setup>
import ProfileChoices from './ProfileChoices.vue'
import { NOTIFICATION_KINDS, NOTIFICATIONS_LINE, NOTIFICATIONS_OFF_LINE, NOTIFICATIONS_SWITCH_TITLE } from './notificationKinds.js'

defineProps({
  settings: { type: Object, required: true },
  showVisibility: { type: Boolean, default: true },
  // The small heading 排队通知; a page of that title leaves it out (玩家账户 › 排队通知).
  showHeading: { type: Boolean, default: true },
  // Shown and not changed: a profile kept in this browser without an account (1.4.0).
  readOnly: { type: Boolean, default: false }
})

const emit = defineEmits(['change'])

function update(key, value) {
  emit('change', { key, value })
}
</script>

<template>
  <!-- QQ 显示范围 and 排队通知 of a player profile (1.2.0 redraw): radio cells and a list of
    switches, as on the terminal's profile form. -->
  <template v-if="showVisibility">
    <ProfileChoices :model-value="settings.qq_visibility" kind="visibility" @update:model-value="update('qq_visibility', $event)" />
  </template>
  <p v-if="showHeading" class="q-label">排队通知</p>
  <div class="q-list profile-settings-switches">
    <button type="button" class="q-li" role="switch" :aria-checked="settings.notification_enabled ? 'true' : 'false'"
      :disabled="readOnly" @click="update('notification_enabled', !settings.notification_enabled)">
      <span class="q-li-main"><b>{{ NOTIFICATIONS_SWITCH_TITLE }}</b><span>{{ NOTIFICATIONS_OFF_LINE }}</span></span>
      <span class="q-switch" :class="{ 'is-on': settings.notification_enabled }" aria-hidden="true"></span>
    </button>
  </div>
  <!-- The four kinds, each with its switch, in a list of their own: as on the terminal and the phone. -->
  <div class="q-list profile-settings-switches profile-settings-kinds">
    <button v-for="kind in NOTIFICATION_KINDS" :key="kind.field" type="button" class="q-li" role="switch"
      :aria-checked="settings[kind.field] ? 'true' : 'false'" :disabled="readOnly || !settings.notification_enabled"
      @click="update(kind.field, !settings[kind.field])">
      <span class="q-li-main"><b>{{ kind.title }}</b><span>{{ kind.line }}</span></span>
      <span class="q-switch" :class="{ 'is-on': settings[kind.field], 'is-off': !settings.notification_enabled }" aria-hidden="true"></span>
    </button>
  </div>
  <p class="q-hint">{{ NOTIFICATIONS_LINE }}</p>
</template>

<style scoped>
.profile-settings-switches .q-li:disabled { cursor: default; }
.profile-settings-switches .q-li:disabled .q-li-main b { color: var(--q-tert); }
.profile-settings-kinds { margin-top: 10px; }
</style>
