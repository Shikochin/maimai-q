<script setup>
// A white group of rows with a border (RowGroup); the rows are divided by hairlines from 14 on.
defineProps({ top: { type: Number, default: 10 } })
</script>

<template>
  <div class="m-group" :style="top !== 10 ? { marginTop: `${top}px` } : null"><slot /></div>
</template>
