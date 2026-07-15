import { createApp } from 'vue'
import { createPinia } from 'pinia'
import ElementPlus from 'element-plus'
import 'element-plus/dist/index.css'
import App from './App.vue'
import { router } from './router'
import { AUTH_SESSION_INVALID_EVENT } from './utils/authSession'
import './styles/index.css'

window.addEventListener(AUTH_SESSION_INVALID_EVENT, () => {
  const route = router.currentRoute.value
  if (route.meta.requiresAuth) {
    void router.replace({ name: 'login', query: { redirect: route.fullPath, reason: 'expired' } })
  }
})

createApp(App).use(createPinia()).use(router).use(ElementPlus).mount('#app')
