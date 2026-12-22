<script setup>
// The top of a registration's menu, as the terminal draws it (RegistrationMenuMain; 2026-12-22):
// the avatar where there is one, the nickname (dashed where a tap renames the registration) with
// the QQ number under it, › to the player profile; the state in bold coloured words with the turns
// missed; the time, who it plays with and what holds it; then the log rows (the slot). Tinted to
// the edges while an online registration awaits check-in or after a no-show.
import { ChevronRight } from '@lucide/vue'
import DotText from './DotText.vue'
import GenderMark from './GenderMark.vue'
import { REGISTRATION_RENAME_ENTRY_LABEL } from './queueActionAvailability.js'

defineProps({
  /** registrationMenuView() of QueueStatusPanel.vue. */
  view: { type: Object, required: true },
  avatarUrl: { type: String, default: '' },
  /** The player's own, from the profile: the queue tells nobody the gender of others. */
  gender: { type: String, default: '' },
  renamable: { type: Boolean, default: false },
  profileOpens: { type: Boolean, default: false },
  /** Nothing follows it, so no line does either. */
  last: { type: Boolean, default: false }
})
const emit = defineEmits(['rename', 'profile'])
</script>

<template>
  <div class="q-menu-top" :class="[view.tone ? `is-${view.tone}` : null, { 'is-last': last }]">
    <div class="q-menu-head">
      <span v-if="avatarUrl" class="q-avatar" :style="{ width: '56px', height: '56px', fontSize: '22px' }"><img :src="avatarUrl" alt="" /></span>
      <div class="q-menu-who">
        <h2>
          <button v-if="renamable" class="q-rename-name" type="button" :aria-label="`${REGISTRATION_RENAME_ENTRY_LABEL}：${view.name}`"
            @click="emit('rename')">{{ view.name }}</button>
          <template v-else>{{ view.name }}</template><GenderMark v-if="gender && !view.temporary" :gender="gender" />
        </h2>
        <p v-if="view.qq" class="q-menu-qq">QQ：{{ view.qq }}</p>
        <p v-else-if="view.temporary" class="q-menu-qq">临时登记</p>
      </div>
      <button v-if="profileOpens" class="q-menu-go" type="button" aria-label="玩家账户" @click="emit('profile')">
        <ChevronRight :size="20" aria-hidden="true" />
      </button>
    </div>
    <p class="q-menu-headline">
      <span v-for="(part, index) in view.headline" :key="index" :class="[part.tone ? `is-${part.tone}` : null, { 'is-count': index > 0 }]">{{ part.text }}</span>
    </p>
    <p v-for="line in view.seconds" :key="line" class="q-menu-second"><DotText :text="line" /></p>
    <p v-for="(note, index) in view.notes" :key="`note-${index}`" class="q-menu-note" :class="note.tone ? `is-${note.tone}` : null">
      <DotText :text="note.before" /><em v-if="note.highlighted && !note.tone"><DotText :text="note.highlighted" /></em><b v-else-if="note.highlighted"><DotText :text="note.highlighted" /></b><DotText v-if="note.after" :text="note.after" />
    </p>
    <slot />
  </div>
</template>
