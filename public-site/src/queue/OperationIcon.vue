<script setup>
import { computed } from 'vue'
import { inkStyle } from './operationIconInk.js'
// The icons of the key queue operations, chosen by the maintainer on 2026-11-28 (mockups
// docs/mockups/operation-icons-mockup.html and operation-icons-final.html). The path
// data is the same as the terminal's (android/ui-common/src/main/java/com/abcccc/maimaiqueue/
// OperationIcons.kt), so the two cannot differ. Here are the operations the website offers and,
// since the visual 操作日志 (1.4.0, docs/plans/log-visualisation-2026-12.md), every other one,
// because each entry of the log carries the icon of its operation.
//
// Rules the maintainer set with them: only key operations have an icon (暂缓一次, 轮空一次, 暂时离开
// and 移至队尾 stay text only), and an operation that has one shows it on every button and title
// for it, on the terminal and here alike.
const ICONS = {
  // 加入排队 (every way of joining, also 线上加入排队 and 批量创建临时登记 in the log): a plus, the one
  // the management app drew for its create button (maintainer 2026-12-16).
  'join-queue': { paths: ['M12 5 v14 M5 12 h14'] },
  // 更改游玩偏好: three sliders, each with its knob.
  'change-preference': {
    paths: ['M3.5 6h9.5M17 6h3.5M3.5 12h2.5M10 12h10.5M3.5 18h11.5M19 18h1.5'],
    circles: [[15, 6, 2], [8, 12, 2], [17, 18, 2]]
  },
  // 转至: an arc from this machine (faint) over to the other one.
  transfer: {
    faintRects: [[1.5, 11, 6, 10, 1.6]],
    rects: [[16.5, 11, 6, 10, 1.6]],
    paths: ['M4.5 8.2C6.2 4.8 8.8 3.2 12 3.2s5.6 1.4 7 4.4M16.4 6.6l2.8 1.6 1-3']
  },
  // 延后游玩 (and its 取消……): a clock with a clockwise arrow.
  postpone: { paths: ['M20.5 12a8.5 8.5 0 1 1-2.5-6M20.5 3.5v4.4h-4.4M12 8v4.2l2.8 1.7'] },
  // 退出排队: walking out of a door.
  'leave-queue': { paths: ['M10 4H6a2 2 0 0 0-2 2v12a2 2 0 0 0 2 2h4M15 8l4 4-4 4M19 12H9'] },
  // 查看日志: a page of records.
  log: {
    paths: [
      'M7 3h8l4 4v12a2 2 0 0 1-2 2H7a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2z',
      'M15 3v4h4M9 12h6M9 16h4'
    ]
  },
  // 签到: a person and a check.
  'check-in': {
    circles: [[9, 8, 3.4]],
    paths: ['M2.8 20v-.8a5.2 5.2 0 0 1 5.2-5.2h2a5.2 5.2 0 0 1 5.2 5.2v.8M15.8 10.8l2.3 2.3 4.1-4.6']
  },
  // 组成固定组合: two links of a chain.
  'form-pair': {
    paths: ['M10 14a4 4 0 0 0 5.66 0l3-3a4 4 0 0 0-5.66-5.66l-1 1M14 10a4 4 0 0 0-5.66 0l-3 3a4 4 0 0 0 5.66 5.66l1-1']
  },
  // 解除固定组合: the chain broken.
  'dissolve-pair': {
    paths: ['M14.6 9.4l1.4-1.4a3.3 3.3 0 0 1 4.7 4.7l-1.4 1.4M9.4 14.6L8 16a3.3 3.3 0 0 1-4.7-4.7l1.4-1.4M4 4l16 16']
  },
  // 结束本轮: the return arrow (↵), drawn 1 lower than the mockup's, as everywhere (the maintainer,
  // 2026-11-28: its weight is in the long line at the top right).
  'end-round': { paths: ['M20.2 4.4 v12 H3.4 M8.7 11.1 l-5.3 5.3 l5.3 5.3'] },
  // 进入游玩位置: start.
  'enter-playing': {
    paths: ['M7.5 4.8 v14.4 a1 1 0 0 0 1.5 0.86 l11.2 -7.2 a1 1 0 0 0 0 -1.72 L9 3.94 a1 1 0 0 0 -1.5 0.86 z']
  },
  // 移除登记: a person and a minus.
  'remove-registration': {
    circles: [[9, 8, 3.4]],
    paths: ['M2.8 20 v-0.8 a5.2 5.2 0 0 1 5.2 -5.2 h2 a5.2 5.2 0 0 1 5.2 5.2 v0.8 M17 11 h5']
  },
  // 推进至此位置: skip to the next.
  'advance-to-position': {
    paths: ['M5.5 5.8 v12.4 a0.8 0.8 0 0 0 1.25 0.66 l8.6 -6.2 a0.8 0.8 0 0 0 0 -1.32 L6.75 5.14 A0.8 0.8 0 0 0 5.5 5.8 z M18.5 5 v14']
  },
  // 撤回至等待顺序: an arrow put back into the middle of the waiting order.
  'return-to-waiting': { paths: ['M11 6 h10 M11 12 h10 M11 18 h10 M2.5 12 h5.5 M6 9.5 L8.5 12 L6 14.5'] },
  // 补入至游玩位置: the same, put in at the top.
  'move-into-playing': { paths: ['M11 6 h10 M11 12 h10 M11 18 h10 M2.5 6 h5.5 M6 3.5 L8.5 6 L6 8.5'] },
  // 未到场: a person and a question mark.
  'no-show': {
    circles: [[9, 8, 3.4]],
    paths: [
      'M2.8 20 v-0.8 a5.2 5.2 0 0 1 5.2 -5.2 h2.4 M17.2 10.2 a2.4 2.4 0 1 1 3.3 2.2 c-0.7 0.3 -1.1 0.9 -1.1 1.6 v0.5 M19.4 18.3 v0.1'
    ]
  },
  // 扫码: four corners and a line, the player app's 扫码 tab (AppIcons.ScanTab; the website's
  // scan button since 2026-12-05, docs/mockups/web-scan-2026-12.html).
  scan: {
    paths: ['M3 8V5.5A2.5 2.5 0 0 1 5.5 3H8M16 3h2.5A2.5 2.5 0 0 1 21 5.5V8M21 16v2.5a2.5 2.5 0 0 1-2.5 2.5H16M8 21H5.5A2.5 2.5 0 0 1 3 18.5V16M7 12h10']
  }
}

const props = defineProps({
  name: { type: String, required: true },
  size: { type: Number, default: 18 }
})

// Follows the name: a button may change its operation (扫码 → 扫码签到 on the home page).
const icon = computed(() => ICONS[props.name])
</script>

<template>
  <svg class="operation-icon" :style="inkStyle(name)" :width="size" :height="size" viewBox="0 0 24 24" fill="none"
    stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">
    <rect v-for="(rect, index) in icon.faintRects || []" :key="`f${index}`" :x="rect[0]" :y="rect[1]"
      :width="rect[2]" :height="rect[3]" :rx="rect[4]" opacity=".45" />
    <rect v-for="(rect, index) in icon.rects || []" :key="`r${index}`" :x="rect[0]" :y="rect[1]"
      :width="rect[2]" :height="rect[3]" :rx="rect[4]" />
    <circle v-for="(circle, index) in icon.circles || []" :key="`c${index}`" :cx="circle[0]" :cy="circle[1]" :r="circle[2]" />
    <path v-for="(path, index) in icon.paths" :key="`p${index}`" :d="path" />
  </svg>
</template>

<style scoped>
.operation-icon { flex: 0 0 auto; }
</style>
