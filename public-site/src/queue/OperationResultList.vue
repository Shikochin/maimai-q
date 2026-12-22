<script setup>
// 确认后的变化 (the terminal's DialogResultList): one row for each registration or place, its
// nickname with its outcomes under it, one a line; a change of a place is a plain sentence. When
// any row has an icon, every row keeps the icon's column. rows: operationDialogs.js.
import { computed } from 'vue'
import DotText from './DotText.vue'
import OperationIcon from './OperationIcon.vue'

const props = defineProps({ rows: { type: Array, required: true } })
const iconColumn = computed(() => props.rows.some((row) => row.icon))
</script>

<template>
  <div class="q-changes">
    <div v-for="(row, index) in rows" :key="index" class="q-change-row" :class="{ 'is-text': !iconColumn }">
      <span v-if="iconColumn" class="q-change-icon" :class="row.tone ? `is-${row.tone}` : null">
        <OperationIcon v-if="row.icon" :name="row.icon" :size="18" />
      </span>
      <div class="q-change-main">
        <p v-if="row.place" class="q-change-place"><DotText :text="row.place" /></p>
        <template v-else>
          <p class="q-change-name">{{ row.name }}</p>
          <p v-for="(outcome, at) in row.outcomes" :key="at" class="q-change-outcome" :class="outcome.tone ? `is-${outcome.tone}` : null">
            <DotText :text="outcome.text" />
          </p>
        </template>
      </div>
    </div>
  </div>
</template>
