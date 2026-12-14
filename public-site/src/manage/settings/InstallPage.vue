<script setup>
// 添加到主屏幕 (B5), written as the website's page: Android browsers that can install show the
// button of the system's prompt; Safari on iPhone says where the share button is; inside QQ or
// WeChat the page says to open it in a browser first. The console is installed as
// “maimai Q 管理端”, apart from the website's “maimai Q”.
import { ref } from 'vue'
import BarButton from '../components/BarButton.vue'
import FieldHelp from '../components/FieldHelp.vue'
import FullPage from '../components/FullPage.vue'
import NoticeBox from '../components/NoticeBox.vue'
import { back } from '../store.js'
import { inAppBrowser, installPrompt, isIos, promptInstall } from '../pwa.js'

defineProps({ page: { type: Object, default: null } })
const insideApp = inAppBrowser()
const iphone = isIos()
const copied = ref(false)

async function copyAddress() {
  const address = `${window.location.origin}/manage/`
  try {
    await navigator.clipboard.writeText(address)
    copied.value = true
  } catch {
    window.prompt('复制网页端管理端地址', address)
  }
}

async function install() {
  if (await promptInstall()) back()
}
</script>

<template>
  <FullPage title="添加到主屏幕" subtitle="添加后，管理端可以像应用一样从主屏幕打开；无网络时也可以打开，页面将显示上次读取的排队状态，并在恢复连接后自动刷新。">
    <template v-if="insideApp">
      <NoticeBox title="请先在浏览器中打开" text="QQ 和微信内打开的网页不能添加到主屏幕。请点按右上角的“…”，选择在浏览器中打开，再按浏览器中的说明添加。" tone="info" />
      <div style="margin-top: 16px"><BarButton :text="copied ? '已复制网页端管理端地址' : '复制网页端管理端地址'" secondary @click="copyAddress" /></div>
    </template>
    <FieldHelp v-else-if="iphone" text="iPhone：点按浏览器底部的“分享”，在列表中选择“添加到主屏幕”，再点按“添加”。首次从主屏幕打开时需要重新登录。" style="margin-top: 12px" />
    <template v-else-if="installPrompt">
      <FieldHelp text="点按下方按钮后，在系统的确认中选择“安装”。" style="margin-top: 12px" />
      <div style="margin-top: 16px"><BarButton text="添加到主屏幕" @click="install" /></div>
    </template>
    <FieldHelp v-else text="请在浏览器的菜单中查找“添加到主屏幕”或“安装应用”。" style="margin-top: 12px" />
  </FullPage>
</template>
