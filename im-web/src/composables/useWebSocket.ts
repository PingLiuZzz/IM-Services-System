/**
 * WebSocket 连接管理 composable (useWebSocket)
 *
 * 【整体架构】
 * 封装原生 WebSocket 的完整生命周期：连接 → 心跳保活 → 消息分发 → 断线重连 → 资源清理。
 * 不依赖 Pinia Store（除了 useConnectionStore 用于状态上报），
 * 保持纯逻辑层与状态层的解耦，便于单元测试。
 *
 * 【消息分发机制】
 * 使用 Map<string, handler> 存储消息处理器，按 WSMessage.type 路由到对应的处理函数。
 * 这种设计避免了在一个巨大的 switch-case 中处理所有消息类型，各业务模块独立注册自己的处理器。
 *
 * 【心跳机制】
 * 每 20 秒发送一次 PING，保持连接活跃。
 * 为什么是 20 秒：大多数反向代理（Nginx、HAProxy）的默认空闲超时为 60 秒，
 * 20 秒间隔留足三次容错空间，即使一次心跳丢失也不会被代理断开。
 *
 * 【重连策略——指数退避】
 * 首次重连延迟 = 1000ms * 2^1 = 2s
 * 第二次 = 1000ms * 2^2 = 4s
 * ...
 * 上限 = 30000ms（30秒）
 * 最大重试次数 = 10 次
 * 指数退避避免在服务端短暂不可用时所有客户端同时重连造成"惊群效应"（thundering herd）。
 *
 * 【连接生命周期】
 *   connect(token) → ws.onopen → startHeartbeat() → 正常通信
 *                                  → (如果是重连) 触发 onReconnectCallbacks
 *   ws.onclose → stopHeartbeat() → scheduleReconnect(token) → connect(token) → ...
 *                              → (超过最大重试) → setDisconnected → 停止
 *
 * 【disconnect 清理顺序】
 *   1. hasConnectedOnce = false（防止后续重连逻辑误触）
 *   2. stopHeartbeat()（停止定时器）
 *   3. clearTimeout(reconnectTimer)（取消待执行的重连）
 *   4. ws.onclose = null; ws.onerror = null（防止 close() 触发重连）
 *   5. ws.close()
 *   6. setDisconnected()
 *   这个顺序确保不会有残留的定时器或事件回调在断开后继续执行。
 */
import { onUnmounted } from 'vue'
import { useConnectionStore } from '@/stores/useConnectionStore'
import type { WSMessage } from '@/types'

const MAX_RECONNECT_ATTEMPTS = 10

// 模块级单例状态 —— 确保所有组件共享同一个 WebSocket 连接
let ws: WebSocket | null = null
let heartbeatTimer: ReturnType<typeof setInterval> | null = null
let reconnectTimer: ReturnType<typeof setTimeout> | null = null
// 模块级连接标记，与具体调用方无关
let hasConnectedOnce = false

// 消息处理器映射表：按消息类型注册处理函数，实现关注点分离
const messageHandlers = new Map<string, (data: unknown) => void>()
// 重连回调列表：支持多个组件独立注册，互不影响
const onReconnectCallbacks: Array<() => void> = []

export function useWebSocket() {
  const connectionStore = useConnectionStore()

  function connect(token: string) {
    // 防止重复连接：已有活跃连接时直接返回
    if (ws && ws.readyState === WebSocket.OPEN) return

    // 超过最大重试次数，停止重连，不再尝试
    if (connectionStore.retryCount >= MAX_RECONNECT_ATTEMPTS) {
      console.warn('[WebSocket] 已达最大重试次数，停止重连')
      connectionStore.setDisconnected()
      return
    }

    connectionStore.setConnecting()
    // 根据当前页面协议自动选择 ws:// 或 wss://，避免混合内容警告
    const protocol = window.location.protocol === 'https:' ? 'wss:' : 'ws:'
    const host = window.location.hostname
    ws = new WebSocket(`${protocol}//${host}:9090/ws?token=${token}`)

    ws.onopen = () => {
      const isReconnect = hasConnectedOnce
      hasConnectedOnce = true
      connectionStore.setConnected()
      connectionStore.resetRetry()
      startHeartbeat()
      /**
       * 仅断线重连时触发回调，初次连接不触发
       * 【为什么区分】初次连接时各组件还在初始化（尚未完成数据加载和事件注册），
       *   此时触发重连回调无意义且可能导致空引用错误。
       */
      if (isReconnect) {
        onReconnectCallbacks.forEach(cb => cb())
      }
    }

    ws.onmessage = (event) => {
      try {
        const msg: WSMessage = JSON.parse(event.data)
        // 心跳响应无需业务处理，直接忽略，减少不必要的日志和处理器查找
        if (msg.type === 'HEARTBEAT') return
        console.log('[WebSocket 收到消息]', msg.type, msg.data)
        const handler = messageHandlers.get(msg.type)
        if (handler) {
          handler(msg.data)
        } else {
          // 有消息类型但没有注册处理器：可能是新消息类型尚未实现，或是遗留类型
          console.warn('[WebSocket] 无匹配的处理器:', msg.type)
        }
      } catch (err) {
        // JSON 解析失败：可能是非标准格式消息或中间代理注入的数据
        console.error('[WebSocket] 消息解析失败:', err)
      }
    }

    ws.onclose = () => {
      connectionStore.setDisconnected()
      stopHeartbeat()
      scheduleReconnect(token)
    }

    ws.onerror = () => {
      // onError 也需要触发重连
      connectionStore.setDisconnected()
      stopHeartbeat()
      scheduleReconnect(token)
    }
  }

  /**
   * 主动断开连接（如退出登录）
   * 【清理顺序的重要性】必须先清空事件回调再调用 ws.close()，
   *   否则 close() 会触发 onclose 回调，进而触发 scheduleReconnect，形成"断开即重连"的循环。
   */
  function disconnect() {
    hasConnectedOnce = false
    stopHeartbeat()
    if (reconnectTimer) {
      clearTimeout(reconnectTimer)
      reconnectTimer = null
    }
    if (ws) {
      ws.onclose = null
      ws.onerror = null
      ws.close()
      ws = null
    }
    connectionStore.setDisconnected()
  }

  /**
   * 发送消息
   * 【静默失败设计】如果连接未就绪，直接丢弃消息不做任何提示。
   *   这看似不合理，但实际上：WebSocket 的 onclose/onerror 会自动进入重连流程，
   *   重连期间的消息发送失败是预期行为。提示用户反而会造成干扰。
   *   UI 层通过 connectionStore.status 控制发送按钮的启用状态，从根本上避免用户
   *   在断连状态下尝试发送。
   */
  function send(message: WSMessage) {
    if (ws && ws.readyState === WebSocket.OPEN) {
      ws.send(JSON.stringify(message))
    }
  }

  /**
   * 注册消息处理器
   * 【为什么使用 Map 而非 Object】Map 的 key 可以是任意类型，且迭代顺序有保证。
   *   这里虽然 key 是 string，但 Map 语义更清晰（这是一个"映射表"而非"数据对象"）。
   *   set 覆盖同名处理器是预期行为：一个消息类型只有一个处理器。
   */
  function onMessage(type: string, handler: (data: unknown) => void) {
    messageHandlers.set(type, handler)
  }

  /**
   * 注册重连回调
   * 【为什么支持多个回调而不互相覆盖】断线重连后可能需要同时：
   *   - 重新拉取好友列表（好友在线状态可能已变化）
   *   - 重新拉取会话列表（离线期间可能收到新消息）
   *   - 重新订阅某些实时频道
   *   多个回调独立注册，互不影响。
   */
  function onReconnect(callback: () => void) {
    // 支持多个回调，不覆盖
    if (!onReconnectCallbacks.includes(callback)) {
      onReconnectCallbacks.push(callback)
    }
  }

  function startHeartbeat() {
    stopHeartbeat()
    heartbeatTimer = setInterval(() => {
      send({ type: 'HEARTBEAT', data: 'PING', timestamp: Date.now() })
    }, 20000)
  }

  function stopHeartbeat() {
    if (heartbeatTimer) {
      clearInterval(heartbeatTimer)
      heartbeatTimer = null
    }
  }

  /**
   * 调度重连（指数退避算法）
   * 【为什么用 setTimeout 而非 setInterval】重连是单次操作，setInterval 会导致多次并发 connect。
   *   每次 connect 成功后会 resetRetry，失败后 onclose 再调用 scheduleReconnect，
   *   形成"尝试→失败→延迟→再尝试"的链式单次调用。
   * 【为什么有 reconnectTimer 时直接 return】防止 onclose 和 onerror 双重触发导致多次调度。
   *   两个事件可能几乎同时触发，但只需要一次重连调度。
   */
  function scheduleReconnect(token: string) {
    if (reconnectTimer) return
    if (connectionStore.retryCount >= MAX_RECONNECT_ATTEMPTS) return

    connectionStore.incrementRetry()
    const delay = Math.min(1000 * Math.pow(2, connectionStore.retryCount), 30000)
    reconnectTimer = setTimeout(() => {
      reconnectTimer = null
      connect(token)
    }, delay)
  }

  /**
   * 组件卸载时自动断开连接
   * 【为什么使用 onUnmounted】此 composable 在 App.vue 中使用，App.vue 只在应用退出时卸载。
   *   这确保了 WebSocket 连接的生命周期与整个应用一致，而非与某个子页面一致。
   *   如果在聊天页面中使用此 composable，用户切换到设置页就会断开连接，这不符合 IM 需求。
   */
  onUnmounted(() => {
    disconnect()
  })

  return { connect, disconnect, send, onMessage, onReconnect }
}
