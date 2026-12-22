<script setup>
// The top area of a menu, as the terminal's (DialogTopArea): across the sheet, tinted by [tone]
// (teal while an online registration awaits check-in, red after a no-show); a line under it,
// edge to edge under a tint and stopping at the margins under white.
defineProps({ tone: { type: String, default: null } })
</script>

<template>
  <div class="m-menu-top" :class="tone ? `is-${tone}` : null"><slot /></div>
</template>
