<script setup>
// Registration closed, outside business hours, terminal offline, test sync (QueueNotices).
import { computed } from 'vue'
import NoticeBox from '../components/NoticeBox.vue'
import { evaluateBusinessHours } from '../model.js'
import { viewTest } from '../store.js'
import { registrationReopenPlace } from './queueTab.js'

const props = defineProps({
  overview: { type: Object, required: true },
  nowMillis: { type: Number, required: true },
  serverUnreachable: { type: Boolean, default: false }
})


const hoursNotice = computed(() => {
  const hours = evaluateBusinessHours(props.overview.terminalSettings.businessHours, props.nowMillis)
  if (hours.closingGracePeriod) return { title: '今日营业时间已结束', text: '闭店收尾期间不再接收新登记。所有机台均无登记时，登记排队会自动关闭。如果闭店 20 分钟后仍有登记，剩余的登记会自动移除，登记排队随之关闭。' }
  if (hours.outsideBusinessHours && props.overview.registrationOpen) return { title: '不在营业时间', text: '登记排队已在营业时间外手动开启。' }
  if (hours.outsideBusinessHours) return { title: '不在营业时间', text: `登记排队已关闭。${registrationReopenPlace(props.overview)}` }
  if (!props.overview.registrationOpen) return { title: '未使用登记排队', text: `登记排队已关闭。${registrationReopenPlace(props.overview)}` }
  return null
})

/**
 * ManagementTestSession.notice: a test sync is shown to the players; what is shown here is the
 * venue's own data. While the page looks at the test (查看测试数据, 1.4.0), the line over the page
 * says so instead.
 */
const testNotice = computed(() => {
  const session = props.overview.testSession
  if (!session || session.viewing) return null
  return '测试同步中。这里显示正式数据，移动设备正在显示测试数据。' +
    (session.thisTerminal ? '现场终端正在测试，测试结束后才能处理这里的操作。' : '') +
    (session.sessionId && !session.ready ? '正在测试的终端上传队列后，可以在这里查看测试数据。' : '')
})
const canViewTest = computed(() => {
  const session = props.overview.testSession
  return Boolean(session?.sessionId && session.ready && !session.viewing)
})
</script>

<template>
  <!-- The closing period is a reminder: the amber container, as the terminal's. -->
  <NoticeBox v-if="hoursNotice" :title="hoursNotice.title" :text="hoursNotice.text" tone="warning" boxed />
  <!-- The terminal being offline is said once, under the venue (QueueVenueLines). -->
  <NoticeBox v-if="testNotice" :text="testNotice" tone="warning" />
  <button v-if="canViewTest" type="button" class="q-test-view" @click="viewTest(overview.testSession.sessionId)">查看测试数据</button>
</template>

<style scoped>
.q-test-view { margin-top: 4px; padding: 10px 13px; border-radius: 10px; font-size: 12.04px; font-weight: 500; color: var(--blue); }
</style>
