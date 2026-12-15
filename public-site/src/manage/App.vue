<script setup>
// The web management console (plan docs/plans/management-additions-2026-12.md, 二): the
// management app's four tabs, the pages over them and the sheets, behind 登录. Narrow screens
// are the app (tabs at the bottom); from 900 px the tabs are on the left (B2).
import { computed, onMounted } from 'vue'
import Icon from './components/Icon.vue'
import ResultBanner from './components/ResultBanner.vue'
import LoginPage from './LoginPage.vue'
import PullRefresh from './PullRefresh.vue'
import UpdateNotice from './UpdateNotice.vue'
import QueueSheetHost from './queue/QueueSheetHost.vue'
import { PAGES, TABS } from './pages.js'
import { forgetNotifications } from './settings/notifications.js'
import { TEST_VIEW_LEAVE, TEST_VIEW_LINE, canOperate, checkSession, leaveTest, selectTab, signOut, state } from './store.js'

onMounted(checkSession)

const page = computed(() => state.pages[state.pages.length - 1] || null)
const pageComponent = computed(() => (page.value ? PAGES[page.value.kind] || null : null))
const pageKey = computed(() => `${state.pages.length}:${JSON.stringify(page.value)}`)
const venueName = computed(() => state.overview?.venueName || '')

/**
 * 退出登录 of the side bar, as the row of 设置: the session ends and this device forgets its
 * notifications; where it could not sign out, the banner says so and everything stays.
 */
async function leave() {
  if (await signOut()) forgetNotifications()
}
</script>

<template>
  <LoginPage v-if="state.session === 'signedOut'" />
  <div v-else-if="state.session === 'signedIn'" class="m-app is-wide-ready" :class="{ 'is-offline': !canOperate(), 'is-testing': state.testSessionId }">
    <nav class="m-side" aria-label="管理端">
      <div class="m-side-brand">maimai Q 管理端</div>
      <div class="m-side-venue">{{ venueName }}</div>
      <button v-for="(tab, index) in TABS" :key="tab.label" type="button" class="m-side-item"
        :class="{ 'is-on': state.tab === index && !page }" @click="selectTab(index)">
        <Icon :name="tab.icon" :size="20" />{{ tab.label }}
      </button>
      <button type="button" class="m-side-out" @click="leave">退出登录</button>
    </nav>
    <!-- Everything a tab or page holds belongs to the data it was read from (查看测试数据, 1.4.0). -->
    <main :key="state.testSessionId || 'venue'" class="m-main">
      <div v-if="state.testSessionId" class="m-test-line" role="status">
        <span>{{ TEST_VIEW_LINE }}</span>
        <button type="button" @click="leaveTest()">{{ TEST_VIEW_LEAVE }}</button>
      </div>
      <component :is="pageComponent" v-if="pageComponent" :key="pageKey" :page="page" />
      <div v-show="!pageComponent" class="m-tab-main">
        <UpdateNotice />
        <PullRefresh>
          <KeepAlive>
            <component :is="TABS[state.tab].component" :key="state.tab" />
          </KeepAlive>
        </PullRefresh>
      </div>
    </main>
    <nav v-if="!pageComponent" class="m-tabbar" aria-label="管理端">
      <button v-for="(tab, index) in TABS" :key="tab.label" type="button" class="m-tab"
        :class="{ 'is-on': state.tab === index }" :aria-current="state.tab === index ? 'page' : null" @click="selectTab(index)">
        <Icon :name="tab.icon" :size="26" />{{ tab.label }}
      </button>
    </nav>
    <QueueSheetHost />
    <ResultBanner />
  </div>
</template>
