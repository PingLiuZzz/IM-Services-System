/**
 * WebSocket 连接状态管理 (useConnectionStore)
 *
 * 【核心职责】
 * 集中管理 WebSocket 的三种连接状态（disconnected/connecting/connected）
 * 以及自动重连的尝试次数。本身不负责连接逻辑，只作为状态容器。
 *
 * 【为什么连接状态需要独立的 Store】
 * 连接状态被多个组件消费：导航栏显示连接指示器、消息页面禁用发送按钮、
 * 登录页显示重连进度。放到独立的 Store 中避免各组件各自维护一份状态。
 *
 * 【状态机】
 *   disconnected → connecting → connected → disconnected → ...
 *                                    ↓ (已达最大重试)
 *                                   disconnected（停止重连）
 *
 * 【retryCount 的设计意图】
 * retryCount 由 useWebSocket composable 在每次重连前递增，
 * 连接成功后归零。存储在此 Store 而非 composable 内部的原因是：
 * composable 实例可能被销毁/重建（如组件卸载重挂载），Store 的生命周期
 * 与页面一致，不会因为组件销毁导致重试计数丢失。
 */
import { defineStore } from 'pinia'
import { ref } from 'vue'

export type ConnectionStatus = 'disconnected' | 'connecting' | 'connected'

export const useConnectionStore = defineStore('connection', () => {
  const status = ref<ConnectionStatus>('disconnected')
  const retryCount = ref(0)

  function setConnecting() {
    status.value = 'connecting'
  }

  function setConnected() {
    status.value = 'connected'
    retryCount.value = 0
  }

  function setDisconnected() {
    status.value = 'disconnected'
  }

  function incrementRetry() {
    retryCount.value++
  }

  function resetRetry() {
    retryCount.value = 0
  }

  return { status, retryCount, setConnecting, setConnected, setDisconnected, incrementRetry, resetRetry }
})
