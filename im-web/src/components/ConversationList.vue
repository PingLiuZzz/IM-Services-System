<template>
  <div class="conversation-list">
    <!-- 空状态 -->
    <div v-if="filteredConversations.length === 0 && chatStore.conversations.length === 0" class="conv-empty">
      <svg width="56" height="56" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="0.6" opacity="0.25">
        <path d="M21 15a2 2 0 0 1-2 2H7l-4 4V5a2 2 0 0 1 2-2h14a2 2 0 0 1 2 2z" />
      </svg>
      <span>暂无会话</span>
    </div>

    <!-- 搜索无结果 -->
    <div v-else-if="filteredConversations.length === 0" class="conv-empty">
      <span>未找到匹配的会话</span>
    </div>

    <!-- 会话列表 -->
    <div
      v-for="conv in filteredConversations"
      :key="conv.id"
      :class="['conv-item', { active: chatStore.activeRoomId === conv.id }]"
      @click="emit('select', conv.id)"
      @contextmenu.prevent="(e: MouseEvent) => handleConvContext(e, conv)"
    >
      <div class="conv-avatar-wrap">
        <div class="conv-avatar" :style="{ background: getAvatarColor(conv) }">
          <template v-if="conv.roomType === 2">{{ getFriendInitial(conv) }}</template>
          <template v-else-if="conv.roomType === 1">
            <svg width="22" height="22" viewBox="0 0 24 24" fill="currentColor"><path d="M16 11c1.66 0 2.99-1.34 2.99-3S17.66 5 16 5c-1.66 0-3 1.34-3 3s1.34 3 3 3zm-8 0c1.66 0 2.99-1.34 2.99-3S9.66 5 8 5C6.34 5 5 6.34 5 8s1.34 3 3 3zm0 2c-2.33 0-7 1.17-7 3.5V19h14v-2.5c0-2.33-4.67-3.5-7-3.5zm8 0c-.29 0-.62.02-.97.05 1.16.84 1.97 1.97 1.97 3.45V19h6v-2.5c0-2.33-4.67-3.5-7-3.5z"/></svg>
          </template>
          <template v-else>
            <svg width="22" height="22" viewBox="0 0 24 24" fill="currentColor"><path d="M20 2H4c-1.1 0-2 .9-2 2v18l4-4h14c1.1 0 2-.9 2-2V4c0-1.1-.9-2-2-2zm0 14H5.17L4 17.17V4h16v12z"/></svg>
          </template>
        </div>
        <!-- 在线指示点（私聊时显示） -->
        <span v-if="conv.roomType === 2 && isFriendOnline(conv)" class="conv-online-dot"></span>
      </div>
      <div class="conv-info">
        <div class="conv-top-row">
          <span class="conv-name">
            <svg v-if="conv.roomType === 1" class="conv-type-icon" width="14" height="14" viewBox="0 0 24 24" fill="currentColor"><path d="M16 11c1.66 0 2.99-1.34 2.99-3S17.66 5 16 5c-1.66 0-3 1.34-3 3s1.34 3 3 3zm-8 0c1.66 0 2.99-1.34 2.99-3S9.66 5 8 5C6.34 5 5 6.34 5 8s1.34 3 3 3zm0 2c-2.33 0-7 1.17-7 3.5V19h14v-2.5c0-2.33-4.67-3.5-7-3.5zm8 0c-.29 0-.62.02-.97.05 1.16.84 1.97 1.97 1.97 3.45V19h6v-2.5c0-2.33-4.67-3.5-7-3.5z"/></svg>
            {{ getDisplayName(conv) }}
          </span>
          <span class="conv-time">{{ formatConvTime(conv.lastMessageTime) }}</span>
        </div>
        <div class="conv-bottom-row">
          <div class="conv-preview">
            <!-- 消息类型图标 -->
            <span v-if="getMessageTypeIcon(conv)" class="conv-msg-type-icon">{{ getMessageTypeIcon(conv) }}</span>
            <span class="preview-text">{{ conv.lastMessage || getPreviewFallback(conv) }}</span>
          </div>
          <!-- 未读消息徽章 -->
          <span v-if="getUnreadCount(conv) > 0" class="conv-unread-badge">{{ getUnreadCount(conv) > 99 ? '99+' : getUnreadCount(conv) }}</span>
          <!-- 置顶图标 -->
          <svg v-if="conv.pinned" class="conv-pin-icon" width="14" height="14" viewBox="0 0 24 24" fill="currentColor"><path d="M16 12V4h1V2H7v2h1v8l-2 2v2h5.2v6h1.6v-6H18v-2l-2-2z"/></svg>
        </div>
      </div>
      <!-- Telegram 风格删除按钮：hover 时显示 -->
      <button class="conv-delete-btn" title="删除会话" @click.stop="handleDelete(conv)">
        <svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round"><line x1="18" y1="6" x2="6" y2="18" /><line x1="6" y1="6" x2="18" y2="18" /></svg>
      </button>
    </div>

    <!-- 右键菜单 -->
    <Teleport to="body">
      <div v-if="ctxMenuVisible" class="ctx-overlay" @click="ctxMenuVisible = false"></div>
      <div v-if="ctxMenuVisible" class="conv-ctx-menu" :style="{ left: ctxX + 'px', top: ctxY + 'px' }" @click.stop>
        <div class="conv-ctx-item" @click="handleCtxPin">
          <svg class="conv-ctx-icon" width="14" height="14" viewBox="0 0 24 24" fill="currentColor"><path d="M16 12V4h1V2H7v2h1v8l-2 2v2h5.2v6h1.6v-6H18v-2l-2-2z"/></svg>
          {{ ctxTargetConv?.pinned ? '取消置顶' : '置顶' }}
        </div>
        <div class="conv-ctx-sep"></div>
        <div class="conv-ctx-item" @click.stop="showNotifySubmenu = !showNotifySubmenu">
          <svg class="conv-ctx-icon" width="14" height="14" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><path d="M18 8A6 6 0 0 0 6 8c0 7-3 9-3 9h18s-3-2-3-9"/><path d="M13.73 21a2 2 0 0 1-3.46 0"/></svg>
          通知
          <svg class="conv-ctx-arrow" width="12" height="12" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><polyline points="9 18 15 12 9 6" /></svg>
        </div>
        <div v-if="showNotifySubmenu" class="conv-ctx-submenu">
          <div class="conv-ctx-item" @click="handleCtxNotify(0)">默认</div>
          <div class="conv-ctx-item" @click="handleCtxNotify(1)">开启通知</div>
          <div class="conv-ctx-item" @click="handleCtxNotify(2)">静音</div>
        </div>
        <div class="conv-ctx-sep"></div>
        <div class="conv-ctx-item danger" @click="handleCtxDelete">
          <svg class="conv-ctx-icon" width="14" height="14" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><polyline points="3 6 5 6 21 6"/><path d="M19 6v14a2 2 0 0 1-2 2H7a2 2 0 0 1-2-2V6m3 0V4a2 2 0 0 1 2-2h4a2 2 0 0 1 2 2v2"/></svg>
          {{ ctxTargetConv?.roomType === 2 ? '删除会话' : '归档会话' }}
        </div>
      </div>
    </Teleport>

    <!-- 已归档会话（Telegram Desktop 风格折叠区域） -->
    <div v-if="archivedConvs.length > 0" class="archived-section">
      <div class="archived-toggle" @click="showArchived = !showArchived">
        <svg class="toggle-arrow" :class="{ expanded: showArchived }" width="14" height="14" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><polyline points="6 9 12 15 18 9"/></svg>
        <span class="archived-label">已归档</span>
        <span class="archived-count">{{ archivedConvs.length }}</span>
      </div>
      <template v-if="showArchived">
        <div
          v-for="conv in archivedConvs"
          :key="'arch-' + conv.id"
          class="conv-item conv-item--archived"
          @click="handleUnarchive(conv)"
        >
          <div class="conv-avatar-wrap">
            <div class="conv-avatar" :style="{ background: getAvatarColor(conv) }">
              <template v-if="conv.roomType === 2">{{ getFriendInitial(conv) }}</template>
              <template v-else>
                <svg width="22" height="22" viewBox="0 0 24 24" fill="currentColor"><path d="M16 11c1.66 0 2.99-1.34 2.99-3S17.66 5 16 5c-1.66 0-3 1.34-3 3s1.34 3 3 3zm-8 0c1.66 0 2.99-1.34 2.99-3S9.66 5 8 5C6.34 5 5 6.34 5 8s1.34 3 3 3zm0 2c-2.33 0-7 1.17-7 3.5V19h14v-2.5c0-2.33-4.67-3.5-7-3.5zm8 0c-.29 0-.62.02-.97.05 1.16.84 1.97 1.97 1.97 3.45V19h6v-2.5c0-2.33-4.67-3.5-7-3.5z"/></svg>
              </template>
            </div>
          </div>
          <div class="conv-info">
            <div class="conv-top-row">
              <span class="conv-name">
                <svg class="conv-type-icon" width="14" height="14" viewBox="0 0 24 24" fill="currentColor"><path d="M16 11c1.66 0 2.99-1.34 2.99-3S17.66 5 16 5c-1.66 0-3 1.34-3 3s1.34 3 3 3zm-8 0c1.66 0 2.99-1.34 2.99-3S9.66 5 8 5C6.34 5 5 6.34 5 8s1.34 3 3 3zm0 2c-2.33 0-7 1.17-7 3.5V19h14v-2.5c0-2.33-4.67-3.5-7-3.5zm8 0c-.29 0-.62.02-.97.05 1.16.84 1.97 1.97 1.97 3.45V19h6v-2.5c0-2.33-4.67-3.5-7-3.5z"/></svg>
                {{ getDisplayName(conv) }}
              </span>
            </div>
            <div class="conv-bottom-row">
              <span class="preview-text archived-hint">点击恢复到会话列表</span>
            </div>
          </div>
        </div>
      </template>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, ref, onMounted } from 'vue'
import { useChatStore } from '@/stores/useChatStore'
import { useFriendStore } from '@/stores/useFriendStore'
import { leaveRoom, archiveRoom, unarchiveRoom, getArchivedRooms } from '@/api/chat'
import { setRoomNotifySetting } from '@/api/notify'
import { naiveMessage } from '@/composables/useNaiveDiscrete'
import type { Conversation } from '@/types'

const props = defineProps<{ searchQuery?: string }>()
const chatStore = useChatStore()
const friendStore = useFriendStore()
const emit = defineEmits<{ select: [roomId: string] }>()

// 右键菜单状态
const ctxMenuVisible = ref(false)
const ctxX = ref(0)
const ctxY = ref(0)
const ctxTargetConv = ref<Conversation | null>(null)
const showNotifySubmenu = ref(false)

// 已归档会话
const archivedConvs = ref<Conversation[]>([])
const showArchived = ref(false)

function handleConvContext(e: MouseEvent, conv: Conversation): void {
  // 边界检测：防止菜单超出视口
  const vw = window.innerWidth
  const vh = window.innerHeight
  let x = e.clientX
  let y = e.clientY
  if (x + 160 > vw) x = vw - 168
  if (y + 160 > vh) y = vh - 168
  ctxX.value = Math.max(8, x)
  ctxY.value = Math.max(8, y)
  ctxTargetConv.value = conv
  showNotifySubmenu.value = false
  ctxMenuVisible.value = true
}

function handleCtxPin(): void {
  if (ctxTargetConv.value) {
    chatStore.togglePin(ctxTargetConv.value.id)
  }
  ctxMenuVisible.value = false
}

function handleCtxDelete(): void {
  if (ctxTargetConv.value) {
    handleDelete(ctxTargetConv.value)
  }
  ctxMenuVisible.value = false
}

async function handleCtxNotify(notifyType: number): Promise<void> {
  if (ctxTargetConv.value) {
    try {
      await setRoomNotifySetting(ctxTargetConv.value.id, notifyType)
    } catch (err) {
      console.error('设置通知失败:', err)
    }
  }
  ctxMenuVisible.value = false
  showNotifySubmenu.value = false
}

const AVATAR_COLORS = ['#E17076','#7BC862','#EE7E6D','#6EC9CB','#65AADD','#A695E7','#EE7EAE','#6EC9CB','#FAA774','#7BC862']

/** 按搜索关键字过滤会话 */
const filteredConversations = computed(() => {
  const keyword = (props.searchQuery || '').trim().toLowerCase()
  if (!keyword) return chatStore.conversations
  return chatStore.conversations.filter(conv => {
    const name = getDisplayName(conv).toLowerCase()
    const preview = (conv.lastMessage || '').toLowerCase()
    return name.includes(keyword) || preview.includes(keyword)
  })
})

/**
 * Telegram 风格删除逻辑：
 *   私聊（roomType=2）：直接退出房间（可通过通讯录找回）
 *   群聊/公共聊天室：归档（隐藏会话，保留成员身份），通过底部"已归档"区域可恢复
 */
async function handleDelete(conv: Conversation): Promise<void> {
  const roomId = conv.id
  if (conv.roomType === 2) {
    // 私聊：直接退出
    chatStore.removeConversation(roomId)
    try {
      await leaveRoom(roomId)
    } catch {
      naiveMessage.error('删除失败')
      chatStore.fetchRooms()
    }
    return
  }
  // 群聊/公共聊天室：归档
  chatStore.removeConversation(roomId)
  try {
    await archiveRoom(roomId)
    archivedConvs.value.push(conv)
    naiveMessage.success('会话已归档')
  } catch {
    naiveMessage.error('归档失败')
    chatStore.fetchRooms()
  }
}

/** 取消归档：恢复到主会话列表 */
async function handleUnarchive(conv: Conversation): Promise<void> {
  try {
    await unarchiveRoom(conv.id)
    archivedConvs.value = archivedConvs.value.filter(c => c.id !== conv.id)
    chatStore.addConversation(conv, false)
    chatStore.fetchRooms()
    naiveMessage.success('会话已恢复')
  } catch {
    naiveMessage.error('恢复失败')
  }
}

/** 加载已归档会话列表 */
async function loadArchived(): Promise<void> {
  try {
    const res = await getArchivedRooms()
    const rooms = res.data.data
    archivedConvs.value = rooms.map((room: any) => ({
      id: String(room.id),
      name: room.name,
      roomType: room.roomType,
      creatorId: String(room.creatorId ?? '0'),
      memberCount: room.memberCount,
      avatar: room.avatar ?? '',
      announcement: room.announcement ?? '',
      status: room.status,
      unreadCount: room.unreadCount ?? 0,
      pinned: false,
      lastMessage: room.lastMessage,
      lastMessageTime: room.lastMessageTime,
    }))
  } catch { /* 忽略 */ }
}

function getAvatarColor(conv: Conversation): string {
  if (conv.roomType === 2 && conv.friendId) {
    return AVATAR_COLORS[Math.abs(parseInt(conv.friendId, 10) || 0) % AVATAR_COLORS.length]
  }
  return AVATAR_COLORS[Math.abs(parseInt(conv.id, 10) || 0) % AVATAR_COLORS.length]
}

function getFriendInitial(conv: Conversation): string {
  if (conv.roomType === 2 && conv.friendId) {
    const friend = friendStore.friends.find(f => f.friendId === conv.friendId)
    const name = friend?.remark || friend?.nickname || conv.cachedName
    return name ? name.charAt(0).toUpperCase() : '?'
  }
  return (conv.name || '?').charAt(0).toUpperCase()
}

function getDisplayName(conv: Conversation): string {
  if (conv.roomType === 2 && conv.friendId) {
    const friend = friendStore.friends.find(f => f.friendId === conv.friendId)
    if (friend?.remark || friend?.nickname) return friend.remark || friend.nickname
    // 删除好友后，使用加载时缓存的名称，而非降级为"私聊"
    if (conv.cachedName) return conv.cachedName
  }
  return conv.name
}

function getPreviewFallback(conv: Conversation): string {
  const labels: Record<number, string> = { 0: '公共聊天室', 1: '群聊', 2: '私聊' }
  return `${labels[conv.roomType] ?? ''} · ${conv.memberCount}人`
}

/** 检查私聊好友是否在线 */
function isFriendOnline(conv: Conversation): boolean {
  if (conv.roomType !== 2 || !conv.friendId) return false
  const friend = friendStore.friends.find(f => f.friendId === conv.friendId)
  return friend?.online ?? false
}

/** 消息类型图标（根据预览文本推断） */
function getMessageTypeIcon(conv: Conversation): string {
  const msg = conv.lastMessage || ''
  if (msg.includes('[图片]')) return '📷'
  if (msg.includes('[语音]')) return '🎤'
  if (msg.includes('[文件]')) return '📎'
  return ''
}

/** 获取未读消息数 */
function getUnreadCount(conv: Conversation): number {
  if (chatStore.activeRoomId === conv.id) return 0
  return conv.unreadCount ?? 0
}

function formatConvTime(time?: number): string {
  if (!time) return ''
  const date = new Date(time)
  const now = new Date()
  if (isNaN(date.getTime())) return ''
  if (date.toDateString() === now.toDateString()) {
    return date.toLocaleTimeString('zh-CN', { hour: '2-digit', minute: '2-digit' })
  }
  const yesterday = new Date(now)
  yesterday.setDate(yesterday.getDate() - 1)
  if (date.toDateString() === yesterday.toDateString()) return '昨天'
  const diffDays = Math.floor((now.getTime() - date.getTime()) / (1000 * 60 * 60 * 24))
  if (diffDays < 7) {
    const weekdays = ['周日','周一','周二','周三','周四','周五','周六']
    return weekdays[date.getDay()]
  }
  return `${date.getMonth() + 1}/${date.getDate()}`
}

onMounted(loadArchived)
</script>

<style scoped>
.conversation-list {
  flex: 1;
  overflow-y: auto;
}
.conversation-list::-webkit-scrollbar { width: 6px; }
.conversation-list::-webkit-scrollbar-thumb { background: var(--scrollbar-thumb); border-radius: 3px; }

/* 空状态 */
.conv-empty {
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 10px;
  padding: 80px 0;
  color: var(--text-secondary);
  font-size: 14px;
}

/* 会话行 */
.conv-item {
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 8px 12px;
  cursor: pointer;
  transition: background 0.1s;
  position: relative;
  border-bottom: 1px solid var(--border-light);
}
.conv-item:hover { background: var(--bg-hover); }
.conv-item.active {
  background: var(--bg-active);
  border-bottom-color: transparent;
}
.conv-item.active .conv-name,
.conv-item.active .conv-time,
.conv-item.active .preview-text,
.conv-item.active .conv-msg-type-icon { color: #fff; }

/* Telegram 风格删除按钮 */
.conv-delete-btn {
  position: absolute;
  right: 8px;
  top: 50%;
  transform: translateY(-50%);
  width: 28px;
  height: 28px;
  border: none;
  background: var(--bg-secondary);
  border-radius: 50%;
  color: var(--text-secondary);
  cursor: pointer;
  display: none;
  align-items: center;
  justify-content: center;
  transition: background 0.15s, color 0.15s;
  z-index: 1;
}
.conv-item:hover .conv-delete-btn { display: flex; }
.conv-delete-btn:hover { background: var(--text-danger); color: #fff; }
.conv-item.active .conv-delete-btn { background: rgba(255,255,255,0.2); color: rgba(255,255,255,0.7); }
.conv-item.active .conv-delete-btn:hover { background: var(--text-danger); color: #fff; }

/* 头像容器 */
.conv-avatar-wrap {
  position: relative;
  flex-shrink: 0;
}
.conv-avatar {
  width: 54px;
  height: 54px;
  border-radius: 50%;
  display: flex;
  align-items: center;
  justify-content: center;
  color: #fff;
  font-size: 20px;
  font-weight: 600;
  user-select: none;
}
/* 在线指示点 */
.conv-online-dot {
  position: absolute;
  bottom: 1px;
  right: 1px;
  width: 10px;
  height: 10px;
  border-radius: 50%;
  background: #4DCD5E;
  border: 2px solid var(--bg-sidebar);
}

/* 信息区域 */
.conv-info {
  flex: 1;
  min-width: 0;
  overflow: hidden;
  display: flex;
  flex-direction: column;
  justify-content: center;
  gap: 3px;
  height: 54px;
  padding-right: 24px;
}
.conv-top-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
}
.conv-name {
  font-size: 15px;
  font-weight: 500;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
  display: flex;
  align-items: center;
  gap: 4px;
  color: var(--text-primary);
}
.conv-type-icon { flex-shrink: 0; opacity: 0.45; color: var(--text-primary); }
.conv-item.active .conv-type-icon { opacity: 0.7; color: #fff; }
.conv-time {
  font-size: 12px;
  color: var(--text-tertiary);
  white-space: nowrap;
  flex-shrink: 0;
}

/* 底部行 */
.conv-bottom-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 6px;
}
.conv-preview {
  display: flex;
  align-items: center;
  gap: 3px;
  flex: 1;
  min-width: 0;
}
.conv-msg-type-icon {
  flex-shrink: 0;
  font-size: 13px;
  color: var(--text-tertiary);
}
.preview-text {
  font-size: 14px;
  color: var(--text-secondary);
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}
.conv-item.active .preview-text { color: rgba(255,255,255,0.85); }

/* 未读消息徽章 */
.conv-unread-badge {
  flex-shrink: 0;
  min-width: 20px; height: 20px;
  border-radius: 10px; padding: 0 6px;
  background: var(--accent); color: #fff;
  font-size: 11px; font-weight: 600;
  display: flex; align-items: center; justify-content: center;
  line-height: 1;
}
.conv-item.active .conv-unread-badge { background: rgba(255,255,255,0.9); color: var(--accent); }

/* 置顶图标 */
.conv-pin-icon {
  flex-shrink: 0;
  color: var(--text-tertiary);
  opacity: 0.5;
}
.conv-item.active .conv-pin-icon { color: rgba(255,255,255,0.7); }

/* 右键菜单 */
.ctx-overlay { position: fixed; inset: 0; z-index: 999; }
.conv-ctx-menu {
  position: fixed; z-index: 1000;
  background: var(--bg-menu); border-radius: 10px; box-shadow: var(--shadow-lg);
  padding: 6px 0; min-width: 150px;
}
.conv-ctx-item {
  display: flex; align-items: center; gap: 10px;
  padding: 8px 16px; font-size: 14px; cursor: pointer; color: var(--text-primary);
}
.conv-ctx-item:hover { background: var(--bg-hover); }
.conv-ctx-item.danger { color: var(--text-danger); }
.conv-ctx-icon { flex-shrink: 0; color: var(--text-secondary); }
.conv-ctx-item.danger .conv-ctx-icon { color: var(--text-danger); }
.conv-ctx-sep { height: 1px; background: var(--border-color); margin: 4px 0; }
.conv-ctx-arrow { margin-left: auto; color: var(--text-tertiary); }
.conv-ctx-submenu { padding-left: 24px; }

/* 已归档会话区域（Telegram Desktop 风格） */
.archived-section {
  border-top: 1px solid var(--border-light);
  margin-top: auto;
}
.archived-toggle {
  display: flex;
  align-items: center;
  gap: 6px;
  padding: 10px 16px;
  cursor: pointer;
  user-select: none;
  transition: background 0.1s;
}
.archived-toggle:hover { background: var(--bg-hover); }
.toggle-arrow {
  transition: transform 0.2s;
  color: var(--text-secondary);
  flex-shrink: 0;
}
.toggle-arrow.expanded { transform: rotate(180deg); }
.archived-label {
  font-size: 13px;
  font-weight: 500;
  color: var(--text-secondary);
}
.archived-count {
  font-size: 11px;
  color: var(--text-tertiary);
  background: var(--bg-secondary);
  padding: 1px 6px;
  border-radius: 8px;
}
.conv-item--archived {
  opacity: 0.7;
}
.conv-item--archived:hover {
  opacity: 1;
}
.archived-hint {
  color: var(--text-tertiary) !important;
  font-size: 12px !important;
}
</style>
