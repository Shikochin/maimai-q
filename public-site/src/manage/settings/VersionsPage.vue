<script setup>
// 各端版本 (VersionsPage of ManagementSettingsTab.kt): /api/versions, a row a part, opened to its lines.
import DotText from '../../queue/DotText.vue'
import { onMounted, ref } from 'vue'
import FullPage from '../components/FullPage.vue'
import Icon from '../components/Icon.vue'
import PageNote from '../components/PageNote.vue'
import RowGroup from '../components/RowGroup.vue'
import SettingsActionRow from './SettingsActionRow.vue'
import SettingsKeyValueRow from './SettingsKeyValueRow.vue'
import { rememberVersionList, versionRowSummary } from './settingsTab.js'

// The version of this page, set at build time (vite.config.js), as the website's version list
// shows it under 网页端; a copy built elsewhere may not set it.
// eslint-disable-next-line no-undef
const PAGE_VERSION = typeof __QUEUE_SITE_VERSION__ === 'string' ? __QUEUE_SITE_VERSION__ : null

const versions = rememberVersionList()
const expanded = ref(null)
onMounted(versions.read)

function toggle(key) {
  expanded.value = expanded.value === key ? null : key
}
</script>

<template>
  <FullPage title="各端版本">
    <PageNote v-if="versions.result.value === null" text="正在读取版本信息" centred class="s-top-note" />
    <template v-else-if="!versions.result.value.list">
      <PageNote text="暂时无法读取版本信息，请稍后重试。" centred class="s-top-note" />
      <SettingsActionRow text="重新获取" centred @click="versions.read" />
    </template>
    <template v-else>
      <PageNote :text="versions.result.value.list.caption" />
      <RowGroup>
        <div v-for="row in versions.result.value.list.rows" :key="row.key">
          <button type="button" class="s-version" :aria-expanded="expanded === row.key ? 'true' : 'false'" @click="toggle(row.key)">
            <span class="s-version-name">{{ row.name }}</span>
            <span class="s-version-summary" :class="{ 'is-attention': row.tone === 'ATTENTION' }"><DotText :text="versionRowSummary(row)" /></span>
            <Icon class="m-chevron" name="chevron" :size="14" />
          </button>
          <template v-if="expanded === row.key">
            <!-- As the app names the version installed here, the website's row names this page's. -->
            <SettingsKeyValueRow v-if="row.key === 'website' && PAGE_VERSION" label="当前页面" :value="PAGE_VERSION" />
            <SettingsKeyValueRow v-for="line in row.lines" :key="line.label" :label="line.label" :value="line.value" />
            <p v-if="row.notice" class="s-version-notice"><DotText :text="row.notice" /></p>
          </template>
        </div>
      </RowGroup>
    </template>
  </FullPage>
</template>

<style scoped>
.s-top-note { margin-top: 18px; }
.s-version { display: flex; align-items: center; width: 100%; min-height: 52px; padding: 0 10px 0 14px; text-align: left; }
.s-version-name { flex: 1; font-size: 12.9px; color: var(--text); }
.s-version-summary { padding-left: 10px; margin-right: 4px; font-size: 12.04px; color: var(--text2); text-align: right; }
.s-version-summary.is-attention { color: var(--warn); }
.s-version .m-chevron { color: var(--faint); }
.s-version-notice { margin: 0; padding: 0 14px 10px; font-size: 9.46px; line-height: 14.19px; color: var(--text2); }
</style>
