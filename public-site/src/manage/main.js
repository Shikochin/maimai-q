import { createApp } from 'vue'
import App from './App.vue'
import './manage.css'
import { registerManageWorker } from './pwa.js'

createApp(App).mount('#app')
registerManageWorker()
