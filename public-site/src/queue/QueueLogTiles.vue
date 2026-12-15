<script setup>
// The name tiles of a log entry (操作日志可视化 二.2, docs/plans/log-visualisation-2026-12.md): one
// tile for each registration the entry names, coloured by what became of it, in the colours the
// queue page already uses; the two registrations of a fixed pair share one tile with a line
// between the names. [isSelf] marks the player's own registrations with the blue outline of the
// queue page (website only; the web management console passes none). Shared by the website and
// the web management console; each draws it in its own sizes (queue/ui.css, manage/manage.css).
const props = defineProps({
  subjects: { type: Array, required: true },
  isSelf: { type: Function, default: null }
})

const OUTCOME_CLASSES = {
  PLAYING: 'is-play',
  PENDING_CHECK_IN: 'is-online',
  POSTPONED: 'is-postponed',
  NO_SHOW: 'is-noshow',
  NEW: 'is-new',
  REMOVED: 'is-removed',
  ENDED: 'is-ended'
}

function tileClass(subject) {
  return [OUTCOME_CLASSES[subject.outcome] || '', { 'is-self': Boolean(props.isSelf?.(subject)) }]
}
</script>

<template>
  <span class="lv-tiles">
    <span v-for="(subject, index) in subjects" :key="`${subject.registrationIds.join('-')}-${index}`" class="lv-tile"
      :class="tileClass(subject)">
      <template v-for="(name, nameIndex) in subject.names" :key="nameIndex"><i v-if="nameIndex" class="lv-divider"></i>{{ name }}</template>
    </span>
  </span>
</template>
