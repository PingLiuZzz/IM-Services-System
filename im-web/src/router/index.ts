import { createRouter, createWebHistory } from 'vue-router'

const router = createRouter({
  history: createWebHistory(),
  routes: [
    {
      path: '/login',
      name: 'Login',
      component: () => import('@/views/Login.vue'),
    },
    {
      path: '/register',
      name: 'Register',
      component: () => import('@/views/Register.vue'),
    },
    {
      path: '/chat',
      name: 'Chat',
      component: () => import('@/views/Chat.vue'),
    },
    {
      path: '/join/:token',
      name: 'JoinGroup',
      component: () => import('@/views/JoinGroup.vue'),
    },
    {
      path: '/',
      redirect: '/login',
    },
  ],
})

/**
 * 动态导入失败自动重试（Edge 等浏览器增强安全模式下可能首次加载失败）
 * 最多重试 2 次，间隔 300ms，全部失败后刷新页面
 */
router.onError((error, to) => {
  if (error.message?.includes('Failed to fetch dynamically imported module')) {
    const retryKey = `router_retry:${to.path}`
    const retries = Number(sessionStorage.getItem(retryKey) || '0')
    if (retries < 2) {
      sessionStorage.setItem(retryKey, String(retries + 1))
      setTimeout(() => router.push(to.fullPath), 300)
    } else {
      sessionStorage.removeItem(retryKey)
      window.location.href = to.fullPath
    }
  }
})

router.beforeEach((to) => {
  const token = localStorage.getItem('im_token')
  // 邀请链接页面：未登录时跳转登录页，登录后回到邀请链接
  if (to.name === 'JoinGroup') {
    if (!token) return { name: 'Login', query: { redirect: to.fullPath } }
    return
  }
  if (to.name !== 'Login' && to.name !== 'Register' && !token) {
    return { name: 'Login' }
  }
})

export default router
