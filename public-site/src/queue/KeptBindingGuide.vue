<script setup>
// 绑定玩家账户 for a profile kept in this browser (A5 on the website): five steps from the
// terminal's home page, 扫描二维码 opens the scan page, whose binding QR leads to setting the
// password; the same dialog from 我的排队 and from the account page.
import { computed } from 'vue'
import MoreIconText from './MoreIconText.vue'
import { BIND_ACCOUNT, KEPT_BINDING_FOOT, keptBindingSteps } from './keptProfile.js'

const props = defineProps({ nickname: { type: String, default: '' } })
const emit = defineEmits(['scan', 'close'])
const steps = computed(() => keptBindingSteps(props.nickname))
</script>

<template>
  <div class="q-dim" @click.self="emit('close')">
    <section class="q-dialog" role="dialog" aria-modal="true" :aria-label="BIND_ACCOUNT">
      <h2 class="q-dialog-title">{{ BIND_ACCOUNT }}</h2>
      <ol class="kept-steps">
        <li v-for="(step, index) in steps" :key="index"><b>{{ index + 1 }}</b><span><MoreIconText :text="step" /></span></li>
      </ol>
      <p class="is-small">{{ KEPT_BINDING_FOOT }}</p>
      <button class="q-primary" type="button" @click="emit('scan')">扫描二维码</button>
      <div class="q-dialog-close"><button class="q-text-btn" type="button" @click="emit('close')">关闭</button></div>
    </section>
  </div>
</template>

<style scoped>
.kept-steps { list-style: none; margin: 6px 0 14px; padding: 0; display: grid; gap: 12px; }
.kept-steps li { display: flex; gap: 10px; font-size: var(--fs-control); line-height: 1.35; color: var(--q-text); }
.kept-steps b { flex: none; width: 12px; font-weight: 600; color: var(--q-blue); }
</style>
