<script setup>
// Registration closed, outside business hours, terminal offline, test sync (QueueNotices).
import { computed } from 'vue'
import NoticeBox from '../components/NoticeBox.vue'
import { evaluateBusinessHours } from '../model.js'
import { viewTest } from '../store.js'

const props = defineProps({
  overview: { type: Object, required: true },
  nowMillis: { type: Number, required: true },
  serverUnreachable: { type: Boolean, default: false }
})

const CLOSED = '登记排队已经关闭；现场手动开启后，可以继续使用登记排队。'

const hoursNotice = computed(() => {
  const hours = evaluateBusinessHours(props.overview.terminalSettings.businessHours, props.nowMillis)
  if (hours.closingGracePeriod) return { title: '不在营业时间', text: '今日营业时间已结束，现场正在完成现有队列；收尾期间不再接收新的排队登记。' }
  if (hours.outsideBusinessHours && props.overview.registrationOpen) return { title: '不在营业时间', text: '现场已在营业时间外手动开启登记排队。' }
  if (hours.outsideBusinessHours) return { title: '不在营业时间', text: CLOSED }
  if (!props.overview.registrationOpen) return { title: '当前未使用登记排队', text: CLOSED }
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
  return '测试同步中。这里显示正式数据，网页端和移动端正在显示测试数据。' +
    (session.thisTerminal ? '现场终端正在测试，测试结束后才能处理这里的操作。' : '') +
    (session.sessionId && !session.ready ? '正在测试的终端上传队列后，可以在这里查看测试数据。' : '')
})
const canViewTest = computed(() => {
  const session = props.overview.testSession
  return Boolean(session?.sessionId && session.ready && !session.viewing)
})
</script>

<template>
  <NoticeBox v-if="hoursNotice" :title="hoursNotice.title" :text="hoursNotice.text" tone="warning" />
  <!-- Unknown while the server cannot be reached (the line under the venue says so). -->
  <NoticeBox v-if="!overview.terminalOnline && !serverUnreachable" title="现场终端离线"
    text="这里显示的是现场终端最后一次同步的队列；现场终端恢复连接后，才会处理这里的操作。" tone="danger" />
  <NoticeBox v-if="testNotice" :text="testNotice" tone="warning" />
  <button v-if="canViewTest" type="button" class="q-test-view" @click="viewTest(overview.testSession.sessionId)">查看测试数据</button>
</template>

<style scoped>
.q-test-view { margin-top: 4px; padding: 10px 13px; border-radius: 10px; font-size: 12.04px; font-weight: 500; color: var(--blue); }
</style>
