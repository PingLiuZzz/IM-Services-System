<template>
  <!--
    MessageList - 消息列表容器组件
    角色定位：消息列表的滚动容器，负责消息的时间分割、连续消息聚合判定、滚动控制和消息高亮定位。

    为什么不是虚拟滚动：
      IM 场景的消息列表有其特殊性 —— 每条消息高度不固定（文本、图片、文件、语音、视频高度差异大），
      且需要支持搜索跳转、复制、右键等 DOM 操作，虚拟滚动会大幅增加复杂度。
      当前通过"加载更多"分页（每次 ~50 条）来控制 DOM 数量，实际聊天中可视范围内的消息通常不超过 100 条，
      在此量级下原生 DOM 渲染性能完全可接受。

    核心功能：
      - shouldShowTimestamp：消息间隔超过 5 分钟时插入时间分割线，符合 Telegram/微信等主流 IM 的时间展示惯例
      - isConsecutiveMessage：同一发送者在 30 秒内的连续消息视为"连续消息"，聚合显示
      - scrollToMessage：从搜索面板跳转到指定消息时，平滑滚动 + 2.5 秒高亮动画
      - loadMoreHistory：滚动到顶部时触发加载更多，加载完成后保持滚动位置不跳动
  -->
  <div class="chat-messages" ref="messagesRef" @scroll="handleScroll">
    <!-- ====== 加载更多历史消息指示器 ====== -->
    <div v-if="loadingMore" class="load-more-indicator">
      <div class="load-more-spinner"></div>
      <span>加载中...</span>
    </div>

    <!-- ====== 消息列表渲染 ====== -->
    <template v-for="(msg, index) in messages" :key="msg.id ?? msg.msgId">
      <!-- 时间分割线：当两条消息间隔超过 5 分钟时插入，帮助用户定位对话时间线 -->
      <div v-if="shouldShowTimestamp(index)" class="time-divider">
        <span class="time-divider-text">{{ formatDividerTime(msg) }}</span>
      </div>

      <!-- 消息包装层：用于高亮动画和新消息入场动画 -->
      <div
        :ref="el => setMessageRef(msg, el as HTMLElement | null)"
        :class="['message-wrapper', { 'highlight-msg': highlightedMsgId === String(msg.id ?? msg.msgId) }, { 'msg-new': isNewMessage(msg) }]"
      >
      <MessageBubble
        :msg="msg"
        :is-self="String(msg.senderId) === myUserId"
        :consecutive="isConsecutiveMessage(index)"
        :show-sender="roomType !== 2"
        :sender-name="getSenderName(msg.senderId)"
        :sender-color="getAvatarColor(msg.senderId)"
        :avatar-color="getAvatarColor(msg.senderId)"
        :self-initial="getUserInitial(myNickname)"
        :is-recalled="isMessageRecalled(msg)"
        :reply-content="getReplyContent(msg)"
        @contextmenu="(e: MouseEvent, m: ChatMessage) => emit('messageContext', e, m)"
        @preview-image="(u: string) => emit('previewImage', u)"
        @play-video="(u: string) => emit('playVideo', u)"
        @reply="(m: ChatMessage) => emit('reply', m)"
      />
      </div>
    </template>

    <!-- ====== 滚动到底部悬浮按钮 ====== -->
    <!-- 用户向上翻看历史消息时自动显示，点击一键滚动到底部 -->
    <transition name="fab">
      <button v-if="showScrollFab" class="scroll-to-bottom-fab" @click="scrollToBottom">
        <svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><polyline points="6 9 12 15 18 9" /></svg>
      </button>
    </transition>
  </div>
</template>

<script setup lang="ts">
/**
 * MessageList - 消息列表容器组件（script 逻辑层）
 *
 * 数据流向：
 *   messages 数组由父组件 Chat.vue 通过 chatStore 管理，MessageList 只负责渲染和滚动交互
 *   所有用户操作（右键、预览图片、播放视频、回复）均通过 emit 向上通知，由 Chat.vue 统一处理
 *
 * 关键设计决策：
 *   - messageElMap（Map<string, HTMLElement>）维护消息 ID 到 DOM 元素的映射，用于 scrollToMessage 的精准定位
 *   - 连续消息判定使用 30 秒阈值，这是 Telegram 的实际阈值，既保证视觉聚合又不会误合并间隔较长的消息
 *   - 时间分割线使用 5 分钟阈值，超过 5 分钟的无消息间隔被认为是"新对话片段"
 *   - loadMoreHistory 使用 RAF 轮询检测 scrollHeight 变化（最多 20 帧），确保在 DOM 更新完成后恢复滚动位置
 */
import { ref, nextTick, onUnmounted } from 'vue'
import type { ChatMessage } from '@/types'
import MessageBubble from './MessageBubble.vue'

const props = defineProps<{
  messages: ChatMessage[]
  myUserId: string
  myNickname: string
  roomType: number
  senderNames: Map<string, string>
  recalledMsgIds: Set<string>
  hasMoreHistory?: boolean
}>()

const emit = defineEmits<{
  messageContext: [event: MouseEvent, msg: ChatMessage]
  previewImage: [url: string]
  playVideo: [url: string]
  reply: [msg: ChatMessage]
  loadMore: []
}>()

const messagesRef = ref<HTMLDivElement>()
const highlightedMsgId = ref<string | null>(null)
const showScrollFab = ref(false)
/** 消息 ID 到 DOM 元素的映射，用于 scrollToMessage 直接定位 */
const messageElMap = new Map<string, HTMLElement>()
let highlightTimer: ReturnType<typeof setTimeout> | null = null

/**
 * 组件卸载时清理资源
 * - 清空 Map 防止内存泄漏
 * - 清除高亮定时器，避免组件已销毁但定时器仍运行
 */
onUnmounted(() => {
  messageElMap.clear()
  if (highlightTimer) {
    clearTimeout(highlightTimer)
    highlightTimer = null
  }
})

/** 建立/删除消息 ID 与 DOM 元素的关联，供 scrollToMessage 使用 */
function setMessageRef(msg: ChatMessage, el: HTMLElement | null): void {
  const key = String(msg.id ?? msg.msgId)
  if (el) {
    messageElMap.set(key, el)
  } else {
    messageElMap.delete(key)
  }
}

/** 头像颜色调色板（与 Chat.vue 保持一致），通过 userId 哈希取模分配固定颜色 */
const AVATAR_COLORS = ['#E17076','#7BC862','#EE7E6D','#6EC9CB','#65AADD','#A695E7','#EE7EAE','#6EC9CB','#FAA774','#7BC862']
function getAvatarColor(id: string | number): string { return AVATAR_COLORS[Math.abs(Number(id)) % AVATAR_COLORS.length] }
function getUserInitial(name: string): string { return name ? name.charAt(0).toUpperCase() : '?' }

/** 获取发送者名称：自己显示昵称（或"我"），其他人从 senderNames 缓存中取，兜底从 localStorage 读取历史名称 */
function getSenderName(senderId: string): string {
  if (String(senderId) === props.myUserId) return props.myNickname || '我'
  const cached = props.senderNames.get(String(senderId))
  if (cached) return cached
  // 尝试 localStorage 缓存的名称（被移出群聊的用户可能不在当前成员列表中）
  try {
    const raw = localStorage.getItem('im_cached_names')
    if (raw) {
      const map = JSON.parse(raw)
      const name = map[String(senderId)]
      if (name) return name
    }
  } catch {}
  return '已退出的用户'
}

/**
 * 获取消息时间戳（毫秒）
 * 兼容多种时间格式，原因：后端不同版本/不同序列化方式可能返回不同格式
 */
function getMsgTime(msg: ChatMessage): number {
  if (msg.timestamp) {
    const ts = typeof msg.timestamp === 'string' ? parseInt(msg.timestamp, 10) : msg.timestamp
    if (!isNaN(ts)) return ts
  }
  if (msg.createdAt) {
    if (typeof msg.createdAt === 'string') {
      const parsed = Date.parse(msg.createdAt)
      if (!isNaN(parsed)) return parsed
    }
    if (Array.isArray(msg.createdAt)) {
      const [y, mo, d, h = 0, min = 0, sec = 0] = msg.createdAt as number[]
      return new Date(y, mo - 1, d, h, min, sec).getTime()
    }
  }
  return Date.now()
}

/**
 * 连续消息判定
 * 条件：当前消息与上一条消息的发送者相同，且时间差小于 30 秒
 * 30 秒阈值参考 Telegram 的实践经验：超过 30 秒的间隔通常意味着话题切换或用户离开再回来
 */
function isConsecutiveMessage(index: number): boolean {
  if (index === 0) return false
  const prev = props.messages[index - 1]
  const curr = props.messages[index]
  // 系统消息和邀请卡片不参与连续消息合并（均使用 msgType=-1）
  if ((prev.msgType as number) === -1 || (curr.msgType as number) === -1) return false
  return String(prev.senderId) === String(curr.senderId) && (getMsgTime(curr) - getMsgTime(prev)) < 30000
}

/**
 * 时间分割线判定
 * 条件：第一条消息、或与前一条消息时间差超过 5 分钟
 * 5 分钟是主流 IM 的通用阈值，比"换天"更细粒度，帮助用户定位具体时间点
 */
function shouldShowTimestamp(index: number): boolean {
  if (index === 0) return true
  return (getMsgTime(props.messages[index]) - getMsgTime(props.messages[index - 1])) > 5 * 60 * 1000
}

/**
 * 格式化分割线时间
 * 当天的消息显示"今天 HH:MM"，更早的显示"MM/DD HH:MM"
 */
function formatDividerTime(msg: ChatMessage): string {
  const ts = getMsgTime(msg)
  if (isNaN(ts)) return ''
  const date = new Date(ts)
  const now = new Date()
  const time = date.toLocaleTimeString('zh-CN', { hour: '2-digit', minute: '2-digit' })
  if (date.toDateString() === now.toDateString()) return `今天 ${time}`
  return `${date.getMonth() + 1}/${date.getDate()} ${time}`
}

function isMessageRecalled(msg: ChatMessage): boolean {
  const msgId = msg.id ?? msg.msgId
  return msgId ? props.recalledMsgIds.has(String(msgId)) : false
}

/** 判断是否为新消息（5秒内），用于触发入场动画 */
const NEW_MSG_THRESHOLD = 5000
function isNewMessage(msg: ChatMessage): boolean {
  const ts = getMsgTime(msg)
  return (Date.now() - ts) < NEW_MSG_THRESHOLD
}

/**
 * 获取消息的回复引用内容
 * 优先级：
 *   1. replyToSnapshot（服务端或本地填充的快照，刷新后依然存在）
 *   2. 在当前已加载的 messages 中查找引用目标
 *   3. 都没找到则显示"原消息不可见"占位（被引用的消息可能已被删除或不在当前分页内）
 */
function getReplyContent(msg: ChatMessage): { senderName: string; text: string } | null {
  if (!msg.replyTo) return null

  // 优先使用快照，快照在发送和接收时已填充完整（senderName + text）
  const snap = msg.replyToSnapshot
  if (snap && (snap.senderName || snap.text)) {
    const senderName = String(snap.senderId) === props.myUserId
      ? props.myNickname || '我'
      : snap.senderName || props.senderNames.get(String(snap.senderId)) || `用户${snap.senderId}`
    return { senderName, text: snap.text }
  }

  // 兜底：在当前已加载的消息中查找引用目标
  const targetMsg = props.messages.find(m => {
    const key = m.id ?? m.msgId
    return key && String(key) === String(msg.replyTo)
  })
  if (!targetMsg) {
    // 引用消息不在加载范围内：保留引用块结构，不直接隐藏以维持 UI 一致性
    return { senderName: '消息', text: '原消息不可见' }
  }
  const senderName = String(targetMsg.senderId) === props.myUserId
    ? props.myNickname || '我'
    : props.senderNames.get(String(targetMsg.senderId)) ?? `用户${targetMsg.senderId}`
  const text = targetMsg.msgType === 0
    ? targetMsg.content
    : targetMsg.msgType === 1 ? '[图片]' : targetMsg.msgType === 3 ? '[语音消息]' : targetMsg.msgType === 4 ? '[视频]' : '[文件]'
  return { senderName, text }
}

/** 当距离底部超过 200px 时显示"滚动到底部"悬浮按钮 */
const SCROLL_FAB_THRESHOLD = 200
/** 距离顶部小于 50px 时触发加载更多 */
const SCROLL_TOP_THRESHOLD = 50
const loadingMore = ref(false)

function handleScroll(): void {
  const el = messagesRef.value
  if (!el) return
  const distFromBottom = el.scrollHeight - el.scrollTop - el.clientHeight
  showScrollFab.value = distFromBottom > SCROLL_FAB_THRESHOLD

  // 滚动到顶部时自动加载更多历史消息
  if (el.scrollTop < SCROLL_TOP_THRESHOLD && props.hasMoreHistory !== false && !loadingMore.value && props.messages.length > 0) {
    loadMoreHistory()
  }
}

/**
 * 加载更多历史消息
 * 关键挑战：新消息插入到列表顶部时，浏览器会自然滚动到顶部。
 * 解决方案：在加载前记录 scrollHeight，加载后通过 RAF 轮询检测 DOM 更新完成，
 * 然后将 scrollTop 补偿为 scrollHeight 的增量，保持视觉位置不跳动。
 * 最多轮询 20 帧（约 333ms），超时则放弃补偿，避免无限等待。
 */
async function loadMoreHistory(): Promise<void> {
  loadingMore.value = true
  const el = messagesRef.value
  const prevScrollHeight = el?.scrollHeight ?? 0
  emit('loadMore')
  await nextTick()
  // 通过 RAF 循环检测 scrollHeight 变化，DOM 更新完成后立即恢复滚动位置
  await new Promise<void>(resolve => {
    let checks = 0
    function check(): void {
      if (!el) { resolve(); return }
      if (el.scrollHeight !== prevScrollHeight || checks > 20) {
        el.scrollTop = el.scrollHeight - prevScrollHeight
        loadingMore.value = false
        resolve()
      } else {
        checks++
        requestAnimationFrame(check)
      }
    }
    requestAnimationFrame(check)
  })
}

/** 滚动到底部：直接将 scrollTop 设为 scrollHeight，随后隐藏 FAB */
function scrollToBottom() {
  if (messagesRef.value) {
    messagesRef.value.scrollTop = messagesRef.value.scrollHeight
    showScrollFab.value = false
  }
}

/**
 * 滚动到指定消息
 * 交互流程：搜索面板选中消息 -> emit('jumpTo', msg) -> Chat.vue 调用 scrollToMessage(msgId) -> 平滑滚动 + 高亮
 * 高亮持续 2.5 秒后自动消失（通过 CSS animation-fill-mode: forwards）
 */
function scrollToMessage(msgId: string): void {
  nextTick(() => {
    const el = messageElMap.get(String(msgId))
    if (el && messagesRef.value) {
      el.scrollIntoView({ behavior: 'smooth', block: 'center' })
      highlightedMsgId.value = String(msgId)

      if (highlightTimer) {
        clearTimeout(highlightTimer)
      }
      highlightTimer = setTimeout(() => {
        highlightedMsgId.value = null
        highlightTimer = null
      }, 2500)
    }
  })
}

defineExpose({ messagesRef, scrollToBottom, scrollToMessage })
</script>

<style scoped>
.chat-messages { flex: 1; overflow-y: auto; padding: 8px 14px; background: var(--bg-chat); position: relative; }
.chat-messages::-webkit-scrollbar { width: 5px; }
.chat-messages::-webkit-scrollbar-thumb { background: var(--scrollbar-thumb); border-radius: 3px; }

/* ====== 加载指示器 ====== */
.load-more-indicator { display: flex; align-items: center; justify-content: center; gap: 8px; padding: 8px 0; font-size: 13px; color: var(--text-secondary); }
.load-more-spinner { width: 14px; height: 14px; border: 2px solid var(--border-color); border-top-color: var(--accent); border-radius: 50%; animation: connSpin 0.7s linear infinite; }
@keyframes connSpin { to { transform: rotate(360deg); } }

/* ====== 时间分割线 ====== */
.time-divider { display: flex; align-items: center; justify-content: center; padding: 16px 0 10px; }
.time-divider-text {
  font-size: 12px; color: var(--text-secondary);
  background: rgba(0,0,0,0.06); padding: 3px 14px; border-radius: 14px;
  font-weight: 500; letter-spacing: 0.2px;
}

/* ====== 消息包装层动画 ====== */
.message-wrapper { border-radius: 8px; transition: background-color 0.3s ease; }
/* 搜索跳转后的高亮闪烁动画：2.5 秒内从半透明蓝色渐变到透明 */
.message-wrapper.highlight-msg { background: rgba(42, 171, 238, 0.15); animation: highlightFade 2.5s ease-out forwards; }
@keyframes highlightFade { 0% { background: rgba(42, 171, 238, 0.3); } 100% { background: transparent; } }

/* 新消息入场动画：从下方 10px 淡入滑入 */
.message-wrapper.msg-new { animation: msgSlideIn 0.25s ease-out; }
@keyframes msgSlideIn { from { opacity: 0; transform: translateY(10px); } to { opacity: 1; transform: translateY(0); } }

/* ====== 滚动到底部悬浮按钮 ====== */
.scroll-to-bottom-fab {
  position: sticky; bottom: 12px; margin-right: -2px; float: right; z-index: 10;
  width: 36px; height: 36px; border-radius: 50%; border: none;
  background: var(--bg-primary); color: var(--text-secondary);
  box-shadow: 0 2px 12px rgba(0,0,0,0.12); cursor: pointer;
  display: flex; align-items: center; justify-content: center;
  transition: all 0.15s;
}
.scroll-to-bottom-fab:hover { background: var(--bg-hover); color: var(--accent); transform: scale(1.06); }

.fab-enter-active { transition: opacity 0.2s ease, transform 0.2s ease; }
.fab-leave-active { transition: opacity 0.15s ease, transform 0.15s ease; }
.fab-enter-from, .fab-leave-to { opacity: 0; transform: scale(0.8); }
</style>
