import axios from 'axios'
import type { ApiResult } from '@/types'
import { naiveMessage } from '@/composables/useNaiveDiscrete'

const request = axios.create({
  baseURL: '/api',
  timeout: 10000,
})

request.interceptors.request.use((config) => {
  const token = localStorage.getItem('im_token')
  if (token) {
    config.headers.Authorization = `Bearer ${token}`
  }
  return config
})

request.interceptors.response.use(
  (response) => {
    const result = response.data as ApiResult<unknown>
    if (result.code === 401) {
      localStorage.removeItem('im_token')
      localStorage.removeItem('im_user')
      naiveMessage.warning('登录已过期，请重新登录')
      window.location.href = '/login'
      return Promise.reject(new Error('登录已过期'))
    }
    if (result.code !== 200) {
      naiveMessage.error(result.message || '请求失败')
      return Promise.reject(new Error(result.message))
    }
    return response
  },
  (error) => {
    if (error.response?.status === 401) {
      localStorage.removeItem('im_token')
      localStorage.removeItem('im_user')
      window.location.href = '/login'
      return Promise.reject(error)
    }
    naiveMessage.error(error.response?.data?.message || '网络错误')
    return Promise.reject(error)
  },
)

export default request
