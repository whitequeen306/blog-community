import axios from 'axios'

import router from '@/router'
import { useUserStore } from '@/stores/user'

/**
 * axios 封装
 * - baseURL: /api
 * - 请求拦截：自动携带 token（Header: Authorization）
 * - 响应拦截：401 时清除 token 并跳转登录页
 */

/** 默认超时；单次 AI 出题等长请求请在调用处覆盖 timeout */
const api = axios.create({
  baseURL: '/api',
  timeout: 60_000,
})

export function shouldSilenceError(error) {
  return Boolean(error?.__silenceToast)
}

api.interceptors.request.use(
  (config) => {
    const user = useUserStore()
    if (user.token) {
      config.headers = config.headers || {}
      config.headers.Authorization = `Bearer ${user.token}`
    }
    return config
  },
  (error) => Promise.reject(error),
)

api.interceptors.response.use(
  (resp) => resp,
  async (error) => {
    const status = error?.response?.status
    if (status === 401) {
      error.__silenceToast = true
      const user = useUserStore()
      user.logout()
      const to = router.currentRoute.value
      const redirect = to?.fullPath && to.fullPath !== '/login' ? to.fullPath : '/feed'
      if (router.currentRoute.value.path !== '/login') {
        router.replace({ path: '/login', query: { redirect } })
      }
    }
    return Promise.reject(error)
  },
)

export default api
