<script setup>
// What will happen, as a list (DialogResultList): one row for each registration or place, its
// nickname with its outcomes under it, one a line; a change of a place is a plain sentence. When
// any row has an icon, every row keeps the icon's column. rows: [{ icon, iconColor, name,
// outcomes: [{ text, color }], place }].
import { computed } from 'vue'
import Icon from './Icon.vue'
import DotText from '../../queue/DotText.vue'

const props = defineProps({ rows: { type: Array, required: true } })
const iconColumn = computed(() => props.rows.some((row) => row.icon))
</script>

<template>
  <div class="m-choice-box">
    <div v-for="(row, index) in rows" :key="index" class="m-result-row" :class="{ 'is-text': !iconColumn }">
      <span v-if="iconColumn" class="m-result-icon" :style="{ color: row.iconColor || 'var(--text)' }">
        <Icon v-if="row.icon" :name="row.icon" :size="15.48" />
      </span>
      <div class="m-result-main">
        <p v-if="row.place" class="m-result-place"><DotText :text="row.place" /></p>
        <template v-else>
          <p v-if="row.name" class="m-result-name"><DotText :text="row.name" /></p>
          <p v-for="(outcome, at) in row.outcomes || []" :key="at" class="m-result-outcome"
            :style="{ color: outcome.color || 'var(--text2)' }"><DotText :text="outcome.text" /></p>
        </template>
      </div>
    </div>
  </div>
</template>
