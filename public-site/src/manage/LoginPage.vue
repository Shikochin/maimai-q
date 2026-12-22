<script setup>
// 登录网页端管理端 (B1): the venue server's management token; the server answers with a session
// that only it can read (an HttpOnly cookie), so the token is never kept in the browser.
// 在此设备上保持登录 30 天 keeps the session for 30 days; without it the session ends when the
// browser closes or after 12 hours (plan 二, decision 2). Narrow screens draw it as the app's
// first page (连接服务端), wide screens as the card of B1.
import DotText from '../queue/DotText.vue'
import { computed, onMounted, ref } from 'vue'
import BarButton from './components/BarButton.vue'
import FieldHelp from './components/FieldHelp.vue'
import InputField from './components/InputField.vue'
import NoticeBox from './components/NoticeBox.vue'
import SectionLabel from './components/SectionLabel.vue'
import TickBox from './components/TickBox.vue'
import { failureText, signIn, state } from './store.js'
import { isWide } from './wide.js'

const token = ref('')
const remember = ref(false)
const busy = ref(false)
const error = ref('')
const venueName = ref('')

const API_ROOT = (import.meta.env.VITE_QUEUE_MANAGEMENT_API_URL || '').trim().replace(/\/+$/, '')

// The venue's name from the public queue state, which needs no sign-in.
onMounted(async () => {
  try {
    const response = await fetch(`${API_ROOT}/api/queue-status`, { cache: 'no-store', credentials: 'omit' })
    const data = await response.json()
    venueName.value = String(data?.venue?.name || '').trim()
  } catch {
    venueName.value = ''
  }
})

const subtitle = computed(() => [venueName.value, '输入机厅实例服务端的管理令牌。'].filter(Boolean).join('·'))
const canSubmit = computed(() => token.value.trim() !== '' && !busy.value)

async function submit() {
  if (!canSubmit.value) return
  busy.value = true
  error.value = ''
  try {
    await signIn(token.value.trim(), remember.value)
    token.value = ''
  } catch (failure) {
    error.value = failureText(failure, '请求没有送达服务端，请稍后再试。')
  } finally {
    busy.value = false
  }
}
</script>

<template>
  <div class="m-login" :class="{ 'is-wide': isWide }">
    <form class="m-login-card" @submit.prevent="submit">
      <h1 class="m-login-title">登录网页端管理端</h1>
      <p class="m-login-subtitle"><DotText :text="subtitle" /></p>
      <NoticeBox v-if="state.sessionMessage" :text="state.sessionMessage" tone="warning" />
      <SectionLabel text="管理令牌" />
      <InputField v-model="token" placeholder="输入管理令牌" password shows-password-on-request autocomplete="current-password"
        label="管理令牌" :error="Boolean(error)" autofocus @enter="submit" />
      <FieldHelp v-if="error" :text="error" error />
      <div class="m-login-keep" role="checkbox" :aria-checked="remember ? 'true' : 'false'" tabindex="0"
        @click="remember = !remember" @keydown.space.prevent="remember = !remember">
        <TickBox :checked="remember" />在此设备上保持登录 30 天
      </div>
      <FieldHelp text="不勾选时，关闭浏览器或 12 小时后需要重新登录。在公共设备上请勿勾选。" />
      <div v-if="isWide" class="m-login-button"><BarButton text="登录" :enabled="canSubmit" @click="submit" /></div>
      <div v-else class="m-bottom-bar"><BarButton text="登录" :enabled="canSubmit" @click="submit" /></div>
    </form>
  </div>
</template>

<style scoped>
.m-login { min-height: 100vh; min-height: 100dvh; padding: calc(env(safe-area-inset-top) + 104px) 16px 150px; }
.m-login-title { margin: 0; font-size: 24px; font-weight: 600; line-height: 34px; text-align: center; }
.m-login-subtitle { margin: 6px 0 0; font-size: 12.04px; color: var(--text2); line-height: 20px; text-align: center; }
.m-login-keep { display: flex; align-items: center; gap: 10px; margin-top: 14px; font-size: 12.04px; cursor: pointer; min-height: 32px; }
.m-login.is-wide { padding: 120px 16px 40px; }
.m-login.is-wide .m-login-card { width: 380px; margin: 0 auto; background: #fff; border-radius: 20px; padding: 28px 24px 22px; box-shadow: inset 0 0 0 1px var(--sep); }
.m-login.is-wide .m-login-title { font-size: 24px; text-align: left; line-height: 32px; }
.m-login.is-wide .m-login-subtitle { font-size: 12.9px; text-align: left; line-height: 19px; }
.m-login.is-wide .m-login-keep { font-size: 14.62px; }
.m-login-button { margin-top: 16px; }
</style>
