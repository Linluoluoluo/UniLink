import { createRouter, createWebHashHistory } from 'vue-router'
import { getToken } from '@/utils/request'
import LayoutView from '@/views/LayoutView.vue'
import LoginView from '@/views/LoginView.vue'
import VerificationsView from '@/views/admin/VerificationsView.vue'

const router = createRouter({
  history: createWebHashHistory(),
  routes: [
    { path: '/login', name: 'login', component: LoginView },
    {
      path: '/',
      component: LayoutView,
      redirect: '/verifications',
      children: [{ path: 'verifications', name: 'verifications', component: VerificationsView }],
    },
  ],
})

router.beforeEach((to) => {
  const token = getToken()
  if (to.path !== '/login' && !token) {
    return { path: '/login' }
  }
  if (to.path === '/login' && token) {
    return { path: '/verifications' }
  }
  return true
})

export default router
