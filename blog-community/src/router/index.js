import { createRouter, createWebHistory } from 'vue-router'

import { useUserStore } from '@/stores/user'

/**
 * 路由配置 + 路由守卫
 * 游客访问策略（重要）：
 * - 游客可访问：落地页 /、文章流 /feed、文章详情 /article/:id、热门 /hot、登录 /login
 * - 需登录页面：/following、/publish、/profile
 * - 未登录访问需登录页面：跳转 /login，并带 redirect，登录成功后自动返回
 */

const routes = [
  { path: '/', name: 'landing', component: () => import('@/views/Landing.vue') },
  { path: '/feed', name: 'feed', component: () => import('@/views/Home.vue') },
  { path: '/article/:id', name: 'article', component: () => import('@/views/ArticleDetail.vue') },
  { path: '/user/:id', name: 'userProfile', component: () => import('@/views/UserProfile.vue') },
  { path: '/hot', name: 'hot', component: () => import('@/views/Hot.vue') },
  { path: '/login', name: 'login', component: () => import('@/views/Login.vue') },
  {
    path: '/following',
    name: 'following',
    component: () => import('@/views/Following.vue'),
    meta: { requiresAuth: true },
  },
  {
    path: '/publish',
    name: 'publish',
    component: () => import('@/views/Publish.vue'),
    meta: { requiresAuth: true },
  },
  {
    path: '/profile',
    name: 'profile',
    component: () => import('@/views/Profile.vue'),
    meta: { requiresAuth: true },
  },
  {
    path: '/practice-room',
    name: 'practiceRoom',
    component: () => import('@/views/PracticeRoom.vue'),
    meta: { requiresAuth: true },
  },
  {
    path: '/practice-mistakes',
    name: 'practiceMistakes',
    component: () => import('@/views/PracticeMistakeBook.vue'),
    meta: { requiresAuth: true },
  },
  {
    path: '/assistant',
    name: 'assistantRag',
    component: () => import('@/views/AssistantRag.vue'),
    meta: { requiresAuth: true },
  },
  { path: '/:pathMatch(.*)*', redirect: '/' },
]

const router = createRouter({
  history: createWebHistory(),
  routes,
  scrollBehavior(to, from, saved) {
    if (saved) return saved
    if (to.path.startsWith('/article/')) return { top: 0 }
    return { top: 0 }
  },
})

router.beforeEach((to) => {
  const user = useUserStore()
  if (to.meta?.requiresAuth && !user.isLogin) {
    return {
      path: '/login',
      query: { redirect: to.fullPath },
      replace: true,
    }
  }
  return true
})

export default router
