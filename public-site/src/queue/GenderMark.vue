<script setup>
// The sign after a nickname (nothing for 不愿透露), on the website and in the web management app.
// Drawn and not taken from the font, whose ♂ and ♀ look different and sit at another height on
// every device. ♂ leans 45°, ♀ stands upright (maintainer 2026-12-22: “只有男倾斜45度，女还是保持竖直”);
// both are as high as the letters (“上下与文字齐平”) and go .07em below the baseline, about 1 px at 14
// (“两个符号都向下大约一个像素”), in the grey of secondary text. The Android clients draw the same paths with
// the same measures (GenderMark.kt).
defineProps({ gender: { type: String, default: '' } })

const PATHS = {
  MALE: 'M12.9 13 a5.9 5.9 0 1 1 -11.8 0 a5.9 5.9 0 1 1 11.8 0 z M11.17 8.83 L18.9 1.1 M12.7 1.1 H18.9 V7.3',
  FEMALE: 'M12.9 7 a5.9 5.9 0 1 1 -11.8 0 a5.9 5.9 0 1 1 11.8 0 z M7 12.9 V18.9 M3.7 15.9 H10.3'
}
</script>

<template><svg v-if="PATHS[gender]" class="gender-mark" :class="{ 'is-female': gender === 'FEMALE' }" :viewBox="gender === 'FEMALE' ? '0 0 14 20' : '0 0 20 20'" fill="none" stroke="currentColor" stroke-width="2.2"
  stroke-linecap="round" stroke-linejoin="round" role="img" :aria-label="gender === 'MALE' ? '男' : '女'"><path :d="PATHS[gender]" /></svg></template>

<style>
/* In the nickname's own line and size: put it in the same element as the nickname, or in a flex row
   aligned by the baseline. */
svg.gender-mark { display: inline-block; flex: none; width: .74em; height: .74em; margin-left: .38em; vertical-align: baseline; position: relative; top: .07em; color: var(--q-gender, var(--gender)); }
svg.gender-mark.is-female { width: .518em; }
</style>
