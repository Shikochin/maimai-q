<script setup>
// A profile's avatar (ProfileAvatar, CreateAvatar): its picture where it has one, served by this
// server whatever origin avatar_url names; otherwise its first character on one of the terminal's
// six colours. [grey] for a profile that is queued already.
import { computed, ref, watch } from 'vue'
import { avatarColor, firstCharacter } from '../../queue/avatarColor.js'

const props = defineProps({
  profile: { type: Object, required: true },
  size: { type: Number, default: 40 },
  fontSize: { type: Number, default: null },
  grey: { type: Boolean, default: false }
})

const API_ROOT = (import.meta.env.VITE_QUEUE_MANAGEMENT_API_URL || '').trim().replace(/\/+$/, '')
const failed = ref(false)
const address = computed(() => {
  const url = props.profile.avatarUrl?.trim()
  if (!url) return null
  try {
    const parsed = new URL(url, window.location.origin)
    if (!parsed.pathname.startsWith('/')) return url
    return `${API_ROOT}${parsed.pathname}${parsed.search}`
  } catch {
    return null
  }
})
watch(address, () => { failed.value = false })
const background = computed(() => (props.grey ? '#C7C7CC' : avatarColor(props.profile.id)))
</script>

<template>
  <span class="m-avatar" :style="{ width: `${size}px`, height: `${size}px`, background, fontSize: `${fontSize || size * 0.4 * 0.86}px` }" aria-hidden="true">
    <img v-if="address && !failed" :src="address" alt="" :style="grey ? { opacity: .45 } : null" @error="failed = true" />
    <template v-else>{{ firstCharacter(profile.nickname) }}</template>
  </span>
</template>
