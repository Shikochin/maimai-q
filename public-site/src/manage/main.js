import { createApp } from 'vue'
import App from './App.vue'
import './manage.css'
import { registerManageWorker } from './pwa.js'
import { preventPageZoom } from '../noPageZoom.js'

preventPageZoom()
createApp(App).mount('#app')
registerManageWorker()
