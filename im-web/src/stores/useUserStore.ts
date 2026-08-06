/**
 * 用户认证与身份状态管理 (useUserStore)
 *
 * 【核心职责】
 * 管理当前登录用户的身份信息（userInfo）和 JWT 认证令牌（token），
 * 并提供登录、注册、退出、资料更新的完整生命周期。
 *
 * 【持久化策略】
 * token 和 userInfo 分别存储到 localStorage 的独立 key 中：
 * - im_token：纯 JWT 字符串，供 WebSocket 连接和 API 请求头使用
 * - im_user：完整用户信息 JSON，供页面渲染（昵称、头像等）
 * 分开存储的原因：token 需要在发起 WebSocket 连接前就能独立读取，
 * 且 token 的读写频率远高于用户信息（每次 API 调用都需要）。
 *
 * 【退出清理】
 * logout 只清除 localStorage 中的认证数据，不清除聊天相关数据
 * （会话列表、未读计数、置顶状态等由 useChatStore.$reset 负责），
 * 这些数据按 userId 隔离，不同账号互不干扰。
 */
import { defineStore } from 'pinia'
import { ref } from 'vue'
import type { UserInfo, LoginRequest, RegisterRequest } from '@/types'
import { login as loginApi, register as registerApi } from '@/api/auth'
import { updateProfile as apiUpdateProfile } from '@/api/user'

export const useUserStore = defineStore('user', () => {
  const userInfo = ref<UserInfo | null>(null)
  const token = ref<string>('')

  /**
   * 设置登录信息并持久化到 localStorage
   * 【为什么同时写内存和 localStorage】内存（ref）供 Vue 响应式系统追踪，驱动页面渲染；
   *   localStorage 供页面刷新后恢复登录态，避免每次刷新都重新登录。
   */
  function setLoginInfo(info: UserInfo) {
    userInfo.value = info
    token.value = info.token
    localStorage.setItem('im_token', info.token)
    localStorage.setItem('im_user', JSON.stringify(info))
  }

  /**
   * 从 localStorage 恢复登录态
   * 【触发时机】应用初始化时由 main.ts 或 App.vue 调用
   * 【为什么 token 和 userInfo 都存在才恢复】只有 token 没有用户信息说明数据不完整，
   *   可能是存储被清除或损坏，此时不做部分恢复，引导用户重新登录更安全。
   */
  function loadFromStorage() {
    const savedToken = localStorage.getItem('im_token')
    const savedUser = localStorage.getItem('im_user')
    if (savedToken && savedUser) {
      token.value = savedToken
      try {
        userInfo.value = JSON.parse(savedUser)
      } catch {
        // JSON 解析失败，清除损坏的数据
        console.warn('用户数据解析失败，清除本地存储')
        localStorage.removeItem('im_token')
        localStorage.removeItem('im_user')
        token.value = ''
        userInfo.value = null
      }
    }
  }

  async function login(data: LoginRequest) {
    const res = await loginApi(data)
    setLoginInfo(res.data.data)
  }

  async function register(data: RegisterRequest) {
    const res = await registerApi(data)
    setLoginInfo(res.data.data)
  }

  function logout() {
    userInfo.value = null
    token.value = ''
    localStorage.removeItem('im_token')
    localStorage.removeItem('im_user')
  }

  /**
   * 更新个人资料
   * 【为什么先调 API 再更新本地】只有服务端确认修改成功后，本地数据才更新，
   *   避免 API 失败时本地状态与服务端不一致。
   * 【为什么更新后重新写 localStorage】保证页面刷新后资料保持最新。
   */
  async function updateProfile(data: { nickname?: string; bio?: string; avatar?: string }) {
    await apiUpdateProfile(data)
    if (userInfo.value) {
      if (data.nickname) userInfo.value.nickname = data.nickname
      if (data.bio) userInfo.value.bio = data.bio
      if (data.avatar) userInfo.value.avatar = data.avatar
      localStorage.setItem('im_user', JSON.stringify(userInfo.value))
    }
  }

  return { userInfo, token, login, register, logout, loadFromStorage, updateProfile }
})
