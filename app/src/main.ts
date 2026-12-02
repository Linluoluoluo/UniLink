import { createSSRApp } from 'vue'
import '@tdesign/uniapp/theme-light.css'
import './styles/tdesign-theme.css'
import './styles/tdesign-dark.css'
import App from './App.vue'
import { pinia } from './stores'

export function createApp() {
  const app = createSSRApp(App)
  app.use(pinia)
  return {
    app,
  }
}
