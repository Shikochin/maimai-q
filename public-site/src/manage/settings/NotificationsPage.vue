<script setup>
// 通知 (B6): 现场终端离线 and 操作未执行, each switched on its own on this device.
import { onMounted } from 'vue'
import FieldHelp from '../components/FieldHelp.vue'
import FullPage from '../components/FullPage.vue'
import NoticeBox from '../components/NoticeBox.vue'
import RowGroup from '../components/RowGroup.vue'
import SwitchRow from '../components/SwitchRow.vue'
import TextLink from '../components/TextLink.vue'
import { open } from '../store.js'
import { PUSH_LINES, loadNotifications, notifications, setNotification } from './notifications.js'

defineProps({ page: { type: Object, default: null } })
onMounted(loadNotifications)
</script>

<template>
  <FullPage title="通知" subtitle="在这台设备上接收管理端通知。关闭浏览器或管理端页面后，这台设备仍可收到通知。">
    <NoticeBox v-if="notifications.loaded && notifications.environment !== 'AVAILABLE'" :text="PUSH_LINES[notifications.environment]" tone="warning" />
    <TextLink v-if="notifications.environment === 'IOS_NOT_INSTALLED'" text="添加到主屏幕" :centred="false" @click="open({ kind: 'install' })" />
    <RowGroup :top="14">
      <SwitchRow title="现场终端离线" description="现场终端与服务器断开连接时发送通知，恢复连接时再发送一次。"
        :checked="notifications.terminalOffline" :enabled="notifications.loaded && notifications.environment === 'AVAILABLE' && !notifications.busy"
        @change="setNotification('terminalOffline', $event)" />
      <SwitchRow title="操作未执行" description="在这台设备上发出的操作被现场终端拒绝或超时未执行时发送通知。"
        :checked="notifications.commandFailed" :enabled="notifications.loaded && notifications.environment === 'AVAILABLE' && !notifications.busy"
        @change="setNotification('commandFailed', $event)" />
    </RowGroup>
    <FieldHelp v-if="notifications.error" :text="notifications.error" error />
  </FullPage>
</template>
