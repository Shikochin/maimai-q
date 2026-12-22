<script setup>
import DotText from './DotText.vue'
// 这项操作刚完成时 (操作日志可视化 二.5, mockup W2 and M2): the queue of each machine the entry
// concerns right after the operation, drawn as the queue page draws its positions, a size
// smaller. Each position: its name, and in blue where a registration came from (原 A1); its
// registrations with their name and state, those the operation did not concern in grey; the
// playing position in the playing style; the registrations that left the queue in dashed boxes
// at the end (原游玩位置 A, 本轮已结束). Two machines (转至) stand one under the other. Shared by the
// website and the web management console, each in its own sizes.
defineProps({
  /** normalizeLogLayout: { machines: [{ machineId, name, positions }] }. */
  layout: { type: Object, required: true }
})

const TONE_CLASSES = {
  NEW: 'is-new',
  POSTPONED: 'is-postponed',
  PENDING_CHECK_IN: 'is-online',
  NO_SHOW: 'is-noshow',
  REMOVED: 'is-removed',
  ENDED: 'is-ended'
}

function tileClass(tile) {
  return [{ 'is-dim': !tile.involved }, TONE_CLASSES[tile.tone] || '']
}
</script>

<template>
  <div class="lv-diagram">
    <div v-for="(machine, machineIndex) in layout.machines" :key="machine.machineId || machineIndex" class="lv-machine">
      <p class="lv-machine-name"><DotText :text="machine.name" /></p>
      <div v-for="(position, index) in machine.positions" :key="`${position.label}-${index}`" class="lv-pos"
        :class="{ 'is-playing': position.playing && !position.departed, 'is-departed': position.departed }">
        <div class="lv-pos-label">
          <b>{{ position.label }}</b>
          <span v-if="position.previous">{{ position.previous }}</span>
        </div>
        <div class="lv-pos-tiles">
          <div v-for="(tile, tileIndex) in position.tiles" :key="tile.registrationId || tileIndex" class="lv-ptile"
            :class="tileClass(tile)">
            <b>{{ tile.name }}</b>
            <span v-if="tile.state">{{ tile.state }}</span>
          </div>
          <span v-if="!position.tiles.length && position.playing && !position.departed" class="lv-pos-empty">暂无登记</span>
        </div>
      </div>
    </div>
  </div>
</template>
