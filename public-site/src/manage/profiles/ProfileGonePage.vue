<script setup>
// A profile that is gone (deleted meanwhile): 返回 and the sentence the app already uses.
import PageNote from '../components/PageNote.vue'
import ProfileFullPage from './ProfileFullPage.vue'
</script>

<template>
  <ProfileFullPage>
    <PageNote text="玩家资料已不存在。" centred style="margin-top: 60px" />
  </ProfileFullPage>
</template>
