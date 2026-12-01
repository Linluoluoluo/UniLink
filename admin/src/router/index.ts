import { createRouter, createWebHashHistory } from 'vue-router'
import { getToken } from '@/utils/request'
import LayoutView from '@/views/LayoutView.vue'
import LoginView from '@/views/LoginView.vue'
import ForgotPasswordView from '@/views/ForgotPasswordView.vue'
import VerificationsView from '@/views/admin/VerificationsView.vue'
import TreeholeView from '@/views/admin/TreeholeView.vue'
import BuddyPostsView from '@/views/admin/BuddyPostsView.vue'
import ChatView from '@/views/admin/ChatView.vue'
import WorkflowView from '@/views/admin/WorkflowView.vue'
import TeamManageView from '@/views/admin/TeamManageView.vue'
import UsersView from '@/views/admin/UsersView.vue'

const router = createRouter({
  history: createWebHashHistory(),
  routes: [
    { path: '/login', name: 'login', component: LoginView },
    { path: '/forgot-password', name: 'forgot-password', component: ForgotPasswordView },
    {
      path: '/',
      component: LayoutView,
      redirect: '/verifications',
      children: [
        { path: 'verifications', name: 'verifications', component: VerificationsView },
        { path: 'users', name: 'users', component: UsersView },
        { path: 'treehole', name: 'treehole', component: TreeholeView },
        { path: 'buddy', name: 'buddy', component: BuddyPostsView },
        { path: 'chat', name: 'chat', component: ChatView },
        { path: 'workflow', name: 'workflow', component: WorkflowView },
        { path: 'teams', name: 'teams', component: TeamManageView },
      ],
    },
  ],
})

router.beforeEach((to) => {
  const token = getToken()
  const isPublic = to.path === '/login' || to.path === '/forgot-password'
  if (!isPublic && !token) {
    return { path: '/login' }
  }
  if (isPublic && token) {
    return { path: '/verifications' }
  }
  return true
})

export default router
