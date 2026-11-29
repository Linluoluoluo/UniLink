import { createRouter, createWebHashHistory } from 'vue-router'
import { getToken } from '@/utils/request'
import LayoutView from '@/views/LayoutView.vue'
import LoginView from '@/views/LoginView.vue'
import ForgotPasswordView from '@/views/ForgotPasswordView.vue'
import VerificationsView from '@/views/admin/VerificationsView.vue'
import AlumniView from '@/views/admin/AlumniView.vue'
import TreeholeView from '@/views/admin/TreeholeView.vue'
import BuddyPostsView from '@/views/admin/BuddyPostsView.vue'
import ChatView from '@/views/admin/ChatView.vue'
import GroupView from '@/views/admin/GroupView.vue'
import WorkflowView from '@/views/admin/WorkflowView.vue'
import TeamManageView from '@/views/admin/TeamManageView.vue'
import InfoView from '@/views/admin/InfoView.vue'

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
        { path: 'alumni', name: 'alumni', component: AlumniView },
        { path: 'treehole', name: 'treehole', component: TreeholeView },
        { path: 'buddy', name: 'buddy', component: BuddyPostsView },
        { path: 'chat', name: 'chat', component: ChatView },
        { path: 'groups', name: 'groups', component: GroupView },
        { path: 'workflow', name: 'workflow', component: WorkflowView },
        { path: 'teams', name: 'teams', component: TeamManageView },
        { path: 'info', name: 'info', component: InfoView },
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
