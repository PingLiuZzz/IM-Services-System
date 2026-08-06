<template>
  <!--
    Chat.vue - IM 系统主聊天视图
    角色定位：整个 IM 客户端的核心容器和交互编排中心，负责协调所有子组件、管理 WebSocket 消息路由、
              处理用户交互事件、维护聊天会话生命周期。

    布局架构（三段式）：
      - 左侧边栏（ChatSidebar）：会话列表 / 通讯录切换、搜索、汉堡菜单
      - 中间聊天区（ChatMain）：消息列表 + 输入区域 + 连接状态 + 置顶消息 + 拖拽上传
      - 右侧面板堆叠（PanelStack）：用户资料、群组设置、通知设置等

    数据流向：
      - 全局状态来自 Pinia Store（userStore, chatStore, friendStore, connectionStore）
      - WebSocket 消息由 useWebSocket composable 管理，通过 onMessage(type, handler) 注册
      - 子组件通过 emit 向上通知事件，Chat.vue 统一处理并分发给对应 store 或 WebSocket

    关键设计决策：
      - 会话切换时自动清理右侧面板（防止旧会话的群成员列表残留到新会话）
      - 文件上传、语音录制、表情插入的逻辑都在 Chat.vue 中统一处理，子组件只负责 UI 交互
      - WebSocket 重连后自动刷新会话列表和当前会话的消息，保证数据不丢失
  -->
  <div class="chat-container">
    <!-- ====== 左侧 IconBar（Telegram 风格窄图标列） ====== -->
    <IconBar
      :active-tab="activeMode"
      :unread-total="unreadTotal"
      :pending-count="friendStore.pendingRequests.length"
      @toggle-menu="showMenu = !showMenu"
      @select-tab="handleModeSwitch"
    />

    <!-- ====== 汉堡菜单（Telegram Desktop 风格） ====== -->
    <HamburgerMenu
      :visible="showMenu"
      :active-tab="activeMode"
      :is-dark="themeStore.isDark"
      @close="showMenu = false"
      @create-group="handleCreateGroup"
      @switch-tab="handleMenuSwitchTab"
      @open-settings="handleMenuOpenSettings"
      @toggle-theme="toggleTheme"
    />

    <!-- ====== 中间面板（会话列表 / 通讯录列表） ====== -->
    <ChatSidebar
      :mode="activeMode"
      @select-room="handleSelectRoom"
      @open-private-chat="handleOpenPrivateChat"
      @open-profile="handleOpenFriendProfile"
      @view-request-profile="handleViewRequestProfile"
      @friend-deleted="handleFriendDeleted"
    />

    <!--
      ====== 右侧主区域 ======
      activeMode === 'chat': 聊天视图 / 空状态
      activeMode === 'contacts': 联系人详情 / 空占位
    -->
    <main class="chat-main" @click="closeRightPanels"
      @dragover.prevent="isDragging = true"
      @dragleave.prevent="handleDragLeave"
      @drop.prevent="handleDrop"
    >
      <transition name="conn-bar">
        <div v-if="connectionStore.status === 'connecting'" class="connection-bar">
          <div class="conn-spinner"></div>
          <span>连接已断开，正在重连...</span>
        </div>
      </transition>

      <transition name="drop-fade">
        <div v-if="isDragging && chatStore.activeRoomId && activeMode === 'chat'" class="drop-overlay">
          <div class="drop-content">
            <svg width="48" height="48" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.2"><path d="M21.44 11.05l-9.19 9.19a6 6 0 01-8.49-8.49l9.19-9.19a4 4 0 015.66 5.66l-9.2 9.19a2 2 0 01-2.83-2.83l8.49-8.48"/></svg>
            <span>拖放文件到此处发送</span>
          </div>
        </div>
      </transition>

      <!-- 全部聊天模式 + 已选中会话 → 聊天视图 -->
      <template v-if="activeMode === 'chat' && chatStore.activeRoomId">
        <ChatHeader @click.stop
          :title="headerTitle"
          :subtitle="headerSubtitle"
          :is-online="activeConv?.roomType === 2 && !!activeFriend?.online"
          :avatar-color="getHeaderAvatarColor()"
          :initial="getHeaderInitial()"
          :room-type="activeConv?.roomType ?? 2"
          @open-profile="openProfilePanel"
          @search="panelStackRef?.clearAll(); showSearchPanel = true"
          @call="handleStartCall"
        />

        <div v-if="pinnedMessage && activeConv?.roomType === 1" class="pinned-msg-bar" @click="jumpToPinnedMessage">
          <div class="pinned-bar-left">
            <svg class="pinned-bar-icon" width="14" height="14" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><path d="M12 2L2 7l10 5 10-5-10-5z"/><path d="M2 17l10 5 10-5"/><path d="M2 12l10 5 10-5"/></svg>
            <span class="pinned-bar-label">置顶消息</span>
            <span class="pinned-bar-content">{{ formatMessagePreview(pinnedMessage) }}</span>
          </div>
          <button v-if="canPinMessage" class="pinned-bar-close" @click.stop="handleUnpinBar" title="取消置顶">
            <svg width="14" height="14" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><line x1="18" y1="6" x2="6" y2="18"/><line x1="6" y1="6" x2="18" y2="18"/></svg>
          </button>
        </div>

        <MessageList
          ref="messageListRef"
          :messages="chatStore.messages"
          :my-user-id="String(userStore.userInfo?.userId ?? '')"
          :my-nickname="userStore.userInfo?.nickname ?? ''"
          :room-type="activeConv?.roomType ?? 2"
          :sender-names="senderNames"
          :recalled-msg-ids="recalledMsgIds"
          :has-more-history="hasMoreHistory"
          @message-context="handleMessageContext"
          @preview-image="handlePreviewImage"
          @play-video="handlePlayVideo"
          @reply="handleBubbleReply"
          @load-more="loadMoreHistory"
        />

        <div v-if="typingSenderId" class="typing-hint">
          <span class="typing-text">typing</span>
          <span class="typing-dots">
            <span class="dot"></span><span class="dot"></span><span class="dot"></span>
          </span>
        </div>

        <div class="input-area">
          <ChatInput
            ref="chatInputRef"
            :connected="connectionStore.status === 'connected'"
            :reply-msg="replyToMsg"
            :reply-sender-name="replyToMsg ? getReplySenderName(replyToMsg) : undefined"
            @send="handleSend"
            @voice="handleVoiceDone"
            @cancel-reply="replyToMsg = null"
            @keydown="handleKeyDown"
            @input="handleInputEvent"
            @toggle-attach="showAttachMenu = !showAttachMenu; if (showAttachMenu) showEmojiPicker = false"
            @toggle-emoji="showEmojiPicker = !showEmojiPicker; if (showEmojiPicker) showAttachMenu = false"
          />

          <EmojiPicker :visible="showEmojiPicker" @select="handleEmojiSelect" @close="showEmojiPicker = false" />

          <MentionList
            :visible="showMentionList"
            :members="mentionableMembers"
            :query="mentionQuery"
            :selected-index="selectedMentionIndex"
            @select="handleMentionSelect"
          />

          <div v-if="showAttachMenu" class="attach-menu" @click.stop>
            <label class="attach-item">
              <svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.5"><rect x="3" y="3" width="18" height="18" rx="2" /><circle cx="8.5" cy="8.5" r="1.5" /><path d="M21 15l-5-5L5 21" /></svg>
              <span>图片</span>
              <input type="file" accept="image/*" hidden @change="handleFileUpload($event, 'image')" />
            </label>
            <label class="attach-item">
              <svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.5"><polygon points="23 7 16 12 23 17 23 7" /><rect x="1" y="5" width="15" height="14" rx="2" /></svg>
              <span>视频</span>
              <input type="file" accept="video/*" hidden @change="handleFileUpload($event, 'video')" />
            </label>
            <label class="attach-item">
              <svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.5"><path d="M14 2H6a2 2 0 00-2 2v16a2 2 0 002 2h12a2 2 0 002-2V8z"/><polyline points="14 2 14 8 20 8"/></svg>
              <span>文件</span>
              <input type="file" hidden @change="handleFileUpload($event, 'file')" />
            </label>
          </div>
        </div>
      </template>

      <!-- 全部聊天模式 + 未选中会话 → Telegram Desktop 空状态 -->
      <div v-else-if="activeMode === 'chat'" class="chat-empty">
        <div class="empty-illustration">
          <svg width="120" height="120" viewBox="0 0 240 240" fill="none">
            <circle cx="120" cy="120" r="100" fill="var(--bg-secondary)" />
            <path d="M80 130a40 40 0 0 1 80 0" stroke="var(--text-tertiary)" stroke-width="4" fill="none" stroke-linecap="round" opacity="0.4"/>
            <circle cx="100" cy="100" r="6" fill="var(--text-tertiary)" opacity="0.4"/>
            <circle cx="140" cy="100" r="6" fill="var(--text-tertiary)" opacity="0.4"/>
            <path d="M96 130 Q120 150 144 130" stroke="var(--text-tertiary)" stroke-width="4" fill="none" stroke-linecap="round" opacity="0.4"/>
          </svg>
        </div>
        <p class="empty-title">选择一个聊天开始对话</p>
        <p class="empty-hint">从左侧选择已有的会话，或通过通讯录发起新的聊天</p>
      </div>

      <!-- 通讯录模式 → 占位视图 -->
      <div v-else class="contacts-placeholder">
        <div class="contacts-placeholder-inner">
          <div class="contacts-placeholder-avatar" :style="{ background: avatarColor }">{{ initial }}</div>
          <h2 class="contacts-placeholder-name">{{ userStore.userInfo?.nickname || '' }}</h2>
          <p class="contacts-placeholder-username">@{{ userStore.userInfo?.username || '' }}</p>
          <p class="contacts-placeholder-hint">选择一位好友开始私聊</p>
        </div>
      </div>
    </main>

    <!-- ====== 右侧面板堆叠管理器 ====== -->
    <!-- 支持多层面板叠加（如资料面板 + 群设置），弹出/回退效果类似 Telegram Web -->
    <PanelStack
      ref="panelStackRef"
      @send-message="handleSendMessageFromPanel"
      @accept-request="handleAcceptRequestFromPanel"
      @reject-request="handleRejectRequestFromPanel"
      @friend-deleted="handleFriendDeleted"
      @refresh="handleGroupRefresh"
    />

    <!-- ====== 消息搜索面板 ====== -->
    <MessageSearchPanel
      :visible="showSearchPanel"
      :room-id="chatStore.activeRoomId ?? undefined"
      :sender-names="senderNames"
      :my-user-id="String(userStore.userInfo?.userId ?? '')"
      :my-nickname="userStore.userInfo?.nickname ?? ''"
      @close="showSearchPanel = false"
      @jump-to="handleJumpToMessage"
    />

    <!-- ====== 创建群聊对话框 ====== -->
    <CreateGroupDialog v-model:visible="showCreateGroupDialog" @close="showCreateGroupDialog = false" />

    <!-- ====== 图片全屏预览 ====== -->
    <ImagePreview :visible="showImagePreview" :src="previewImageSrc" @close="showImagePreview = false" />

    <!-- ====== 视频全屏播放器 ====== -->
    <VideoPlayer :visible="showVideoPlayer" :src="videoPlayerSrc" @close="showVideoPlayer = false" />

    <!-- ====== 语音/视频通话对话框 ====== -->
    <CallDialog ref="callDialogRef" @call-end="handleCallEnd" />

    <!-- ====== 右键菜单 ====== -->
    <!-- 消息右键弹出的上下文菜单：回复、编辑（仅自己的文本消息）、转发、置顶（仅群聊管理员）、撤回、复制 -->
    <ContextMenu :visible="contextMenuVisible" :x="contextMenuX" :y="contextMenuY" @close="contextMenuVisible = false">
      <div class="ctx-item" @click="handleReplyMsg">
        <svg class="ctx-icon" width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><polyline points="9 17 4 12 9 7"/><path d="M20 18v-2a4 4 0 0 0-4-4H4"/></svg>
        回复
      </div>
      <!-- 编辑：仅自己的且未被编辑过的文本消息可编辑 -->
      <div v-if="contextTargetMsg && String(contextTargetMsg.senderId) === String(userStore.userInfo?.userId) && !contextTargetMsg.editedAt" class="ctx-item" @click="handleEditMsg">
        <svg class="ctx-icon" width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><path d="M11 4H4a2 2 0 0 0-2 2v14a2 2 0 0 0 2 2h14a2 2 0 0 0 2-2v-7"/><path d="M18.5 2.5a2.121 2.121 0 0 1 3 3L12 15l-4 1 1-4 9.5-9.5z"/></svg>
        编辑
      </div>
      <div class="ctx-item" @click="handleForwardMsg">
        <svg class="ctx-icon" width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><polyline points="15 17 20 12 15 7"/><path d="M4 20v-7a4 4 0 0 1 4-4h12"/></svg>
        转发
      </div>
      <!-- 置顶：仅群聊且当前用户为管理员/群主时显示 -->
      <div v-if="activeConv?.roomType === 1 && canPinMessage" class="ctx-item" @click="handlePinMsg">
        <svg class="ctx-icon" width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><path d="M12 2L2 7l10 5 10-5-10-5z"/><path d="M2 17l10 5 10-5"/><path d="M2 12l10 5 10-5"/></svg>
        {{ pinnedMsgId ? '取消置顶' : '置顶' }}
      </div>
      <!-- 撤回：仅自己的消息且在 2 分钟内 -->
      <div v-if="contextTargetMsg && String(contextTargetMsg.senderId) === String(userStore.userInfo?.userId)" class="ctx-item ctx-danger" @click="handleRecall">撤回</div>
      <div class="ctx-item" @click="handleCopyMsg">复制</div>
    </ContextMenu>

    <!-- ====== 转发对话框 ====== -->
    <ForwardDialog v-if="showForwardDialog" :msg-id="forwardMsgId" :content-preview="formatMessagePreview(contextTargetMsg!)" @close="showForwardDialog = false" @forwarded="handleForwarded" />
  </div>
</template>

<script setup lang="ts">
/**
 * Chat.vue - IM 系统主聊天视图（script 逻辑层）
 *
 * 这是整个前端 IM 客户端的核心控制器，承载约 80% 的业务逻辑。按功能模块分为以下几个区域：
 *
 *   1. 状态管理区（ref/reactive）：控制 UI 显隐的响应式状态
 *   2. 计算属性区（computed）：从 Store 读取的派生状态
 *   3. 会话切换与数据加载：handleSelectRoom, loadGroupMembers, loadMoreHistory
 *   4. 消息发送与文件上传：handleSend, handleFileUpload, handleVoiceDone
 *   5. 消息操作（右键菜单）：撤回、编辑、转发、置顶、回复、复制
 *   6. WebSocket 消息处理器：CHAT, ACK, RECALL, TYPING, 通话信令, 群通知等
 *   7. 通知与提示音：通知权限、提示音播放、应用内通知
 *   8. 全局快捷键与生命周期：Ctrl+F 搜索, Escape 关闭面板, 组件挂载/卸载
 *
 * 事件分发模式：
 *   所有子组件的事件都通过 emit 通知到 Chat.vue，由 Chat.vue 统一处理后分发到：
 *     - Pinia Store（chatStore, friendStore, userStore）
 *     - WebSocket（send）
 *     - REST API（getOrCreatePrivateRoom, editMessage, pinMessage 等）
 *     - UI 状态更新（ref 值切换）
 */
import { ref, computed, onMounted, onUnmounted, nextTick, watch } from 'vue'
import { useRouter } from 'vue-router'
import { useUserStore } from '@/stores/useUserStore'
import { useChatStore } from '@/stores/useChatStore'
import { useFriendStore } from '@/stores/useFriendStore'
import { useConnectionStore } from '@/stores/useConnectionStore'
import { useWebSocket } from '@/composables/useWebSocket'
import { naiveMessage, naiveNotification } from '@/composables/useNaiveDiscrete'
import { getOrCreatePrivateRoom, getMessagesAround, editMessage, pinMessage, unpinMessage, getPinnedMessage } from '@/api/chat'
import { getNotifySettings } from '@/api/user'
import { getGroupMembers } from '@/api/group'
import { getRoomNotifySetting } from '@/api/notify'
import { uploadFile } from '@/api/file'
import request from '@/api/request'
import type { ChatMessage, FriendInfo, GroupMember, Conversation, WSMessage } from '@/types'

// 子组件
import ChatSidebar from '@/components/ChatSidebar.vue'
import IconBar from '@/components/IconBar.vue'
import { useThemeStore } from '@/stores/useThemeStore'
import ChatHeader from '@/components/ChatHeader.vue'
import ChatInput from '@/components/ChatInput.vue'
import MessageList from '@/components/MessageList.vue'
import CreateGroupDialog from '@/components/CreateGroupDialog.vue'
import PanelStack from '@/components/PanelStack.vue'
import ImagePreview from '@/components/ImagePreview.vue'
import ContextMenu from '@/components/ContextMenu.vue'
import HamburgerMenu from '@/components/HamburgerMenu.vue'
import MentionList from '@/components/MentionList.vue'
import VideoPlayer from '@/components/VideoPlayer.vue'
import EmojiPicker from '@/components/EmojiPicker.vue'
import MessageSearchPanel from '@/components/MessageSearchPanel.vue'
import CallDialog from '@/components/CallDialog.vue'
import ForwardDialog from '@/components/ForwardDialog.vue'

const router = useRouter()
const userStore = useUserStore()
const chatStore = useChatStore()
const friendStore = useFriendStore()
const connectionStore = useConnectionStore()
const { connect, disconnect, send, onMessage, onReconnect } = useWebSocket()

// ====== 模板引用（ref 绑定到子组件实例） ======
const messageListRef = ref<InstanceType<typeof MessageList>>()
const chatInputRef = ref<InstanceType<typeof ChatInput>>()
const callDialogRef = ref<InstanceType<typeof CallDialog>>()
const panelStackRef = ref<InstanceType<typeof PanelStack>>()

// ====== 响应式状态管理 ======
// 所有响应式状态按功能分组，便于查找和维护

// --- 消息显示辅助 ---
// senderNames 缓存发送者昵称（群聊成员通过 loadGroupMembers 预加载，私聊好友在打开聊天时注入）
const senderNames = ref<Map<string, string>>(new Map())
// notifyCache 缓存房间通知设置，避免每次收到消息都调 API 查询
const notifyCache = ref<Map<string, number>>(new Map())
// 全局通知设置：控制提示音、消息预览、桌面通知、通话通知的开关
const globalNotify = ref({ notifySound: 1, notifyPreview: 1, notifyDesktop: 1, notifyCall: 1 })

// --- 侧边栏 ---
const activeMode = ref<'chat' | 'contacts'>('chat')
const showMenu = ref(false)
const themeStore = useThemeStore()

function toggleTheme() {
  themeStore.toggleTheme()
}
const showCreateGroupDialog = ref(false)
const groupMembers = ref<GroupMember[]>([])

// 通讯录占位视图头像颜色和首字母（Telegram 风格，复用已有的 AVATAR_COLORS）
const avatarColor = computed(() => {
  const id = userStore.userInfo?.userId
  return AVATAR_COLORS[Math.abs(parseInt(id || '0', 10)) % AVATAR_COLORS.length]
})
const initial = computed(() => {
  const name = userStore.userInfo?.nickname
  return name ? name.charAt(0).toUpperCase() : '?'
})

// --- 输入区域 ---
const showAttachMenu = ref(false)
const showEmojiPicker = ref(false)

// --- 多媒体预览 ---
const previewImageSrc = ref('')
const showImagePreview = ref(false)
const showVideoPlayer = ref(false)
const videoPlayerSrc = ref('')

// --- 搜索 ---
const showSearchPanel = ref(false)

// --- "正在输入"提示 ---
const typingSenderId = ref<string | null>(null)
let typingTimer: ReturnType<typeof setTimeout> | null = null
let lastTypingSent = 0

// --- 右键菜单 ---
const contextMenuVisible = ref(false)
const contextMenuX = ref(0)
const contextMenuY = ref(0)
const contextTargetMsg = ref<ChatMessage | null>(null)
// recalledMsgIds 用于在本地标记已撤回的消息，不影响服务端数据
const recalledMsgIds = ref<Set<string>>(new Set())

// --- 编辑、转发、置顶 ---
const showForwardDialog = ref(false)
const forwardMsgId = ref('')
const editingMsgId = ref<string | null>(null)
const pinnedMsgId = ref<string | null>(null)
const pinnedMessage = ref<ChatMessage | null>(null)
/**
 * 当前用户是否有置顶消息的权限
 * 条件：必须是群聊（roomType=1），且当前成员角色为群主(2)或管理员(1)
 */
const canPinMessage = computed(() => {
  const conv = activeConv.value
  if (!conv) return false
  if (conv.roomType === 2) return false
  const myMember = groupMembers.value.find(m => String(m.userId) === String(userStore.userInfo?.userId))
  return myMember?.role === 2 || myMember?.role === 1
})

// --- @提及 ---
const showMentionList = ref(false)
const mentionQuery = ref('')
const selectedMentionIndex = ref(-1)

// --- 回复引用 ---
const replyToMsg = ref<ChatMessage | null>(null)

// --- 历史消息分页 ---
const hasMoreHistory = ref(true)

// --- 拖拽上传 ---
const isDragging = ref(false)

// --- 共享 AudioContext（提示音复用，避免重复创建） ---
let sharedAudioContext: AudioContext | null = null

// ====== 计算属性 ======

/**
 * 当前激活的会话对象
 * 从 chatStore 中获取，返回 undefined 表示未选中任何会话
 */
const activeConv = computed<Conversation | undefined>(() => chatStore.getActiveConversation())

/** 所有会话未读消息总数（用于侧边栏角标） */
const unreadTotal = computed(() => {
  return chatStore.conversations.reduce((sum, conv) => sum + (conv.unreadCount ?? 0), 0)
})

/** 群成员中排除自己，用于 @提及列表的候选项 */
const mentionableMembers = computed(() => {
  const myUserId = String(userStore.userInfo?.userId ?? '')
  return groupMembers.value.filter(m => String(m.userId) !== myUserId)
})

/** 当前会话的好友信息（仅私聊场景有效） */
const activeFriend = computed<FriendInfo | undefined>(() => {
  const conv = activeConv.value
  if (!conv || conv.roomType !== 2 || !conv.friendId) return undefined
  return friendStore.friends.find(f => f.friendId === conv.friendId)
})

/**
 * 聊天头部标题
 * 私聊：优先显示备注 -> 昵称 -> 缓存名称 -> 会话原始名称
 * 群聊/公共聊天室：直接显示会话名称
 */
const headerTitle = computed(() => {
  const conv = activeConv.value
  if (!conv) return ''
  if (conv.roomType === 2) {
    const friend = activeFriend.value
    return friend?.remark || friend?.nickname || conv.cachedName || conv.name
  }
  return conv.name
})

/**
 * 聊天头部副标题（状态信息）
 * 私聊：在线/离线
 * 群聊：成员数量
 * 公共聊天室：固定文字
 */
const headerSubtitle = computed(() => {
  const conv = activeConv.value
  if (!conv) return ''
  if (conv.roomType === 2) {
    return activeFriend.value?.online ? '在线' : '离线'
  }
  if (conv.roomType === 1) return `${conv.memberCount} 名成员`
  return `公共聊天室`
})

// ====== 头像工具函数 ======
// 使用 userId / conversationId 的哈希值从 10 色调色板中选取固定颜色，保证同一用户头像颜色始终一致
const AVATAR_COLORS = ['#E17076','#7BC862','#EE7E6D','#6EC9CB','#65AADD','#A695E7','#EE7EAE','#6EC9CB','#FAA774','#7BC862']

function getAvatarColor(id: string | number): string {
  return AVATAR_COLORS[Math.abs(Number(id)) % AVATAR_COLORS.length]
}

/** 头部头像的首字母：私聊取好友名称首字母，群聊取群名称首字母 */
function getHeaderInitial(): string {
  const conv = activeConv.value
  if (!conv) return '?'
  if (conv.roomType === 2) {
    const friend = activeFriend.value
    const name = friend?.remark || friend?.nickname || conv.cachedName
    return name ? name.charAt(0).toUpperCase() : '?'
  }
  return conv.name.charAt(0).toUpperCase()
}

function getHeaderAvatarColor(): string {
  const conv = activeConv.value
  if (!conv) return AVATAR_COLORS[0]
  if (conv.roomType === 2 && conv.friendId) {
    return getAvatarColor(conv.friendId)
  }
  return getAvatarColor(conv.id)
}

// ====== 滚动到底部 ======
// 使用 nextTick 确保 DOM 已更新后再滚动，否则可能滚动到错误位置
function scrollToBottom(): void {
  nextTick(() => { messageListRef.value?.scrollToBottom() })
}

// ====== 加载更多历史消息 ======
/**
 * 加载更早的历史消息
 * 触发条件：用户滚动到消息列表顶部，且 hasMoreHistory 为 true
 * 终止条件：加载前后消息数量相同（说明已到最早消息）→ hasMoreHistory = false
 */
async function loadMoreHistory(): Promise<void> {
  if (!chatStore.activeRoomId || chatStore.messages.length === 0) return
  const oldestMsg = chatStore.messages[0]
  const lastMsgId = oldestMsg?.id ?? oldestMsg?.msgId
  if (!lastMsgId) return
  const prevCount = chatStore.messages.length
  await chatStore.loadHistory(chatStore.activeRoomId, String(lastMsgId))
  if (chatStore.messages.length === prevCount) {
    hasMoreHistory.value = false
  }
}

// ====== 资料/设置面板管理 ======
function openProfilePanel(): void {
  showSearchPanel.value = false
  panelStackRef.value?.clearAll()
  panelStackRef.value?.pushPanel('Profile', {
    conversation: activeConv.value,
    friendInfo: activeFriend.value,
    members: groupMembers.value,
    currentUserId: String(userStore.userInfo?.userId ?? '')
  })
}

function openSettings(): void {
  // 如果设置面板已打开，不做任何操作（与侧边栏其他导航按钮行为一致：不 toggle 关闭）
  if (panelStackRef.value && panelStackRef.value.panels.length > 0) {
    const top = panelStackRef.value.panels[panelStackRef.value.panels.length - 1]
    if (top?.type === 'Settings') return
  }
  panelStackRef.value?.clearAll()
  panelStackRef.value?.pushPanel('Settings')
}

// ====== 从面板堆叠中的 UserProfilePanel 发起私聊 ======
/**
 * 处理从用户资料面板发起的私聊
 * 流程：检查是否已是好友 → 是则直接打开私聊 → 否则先调用 getOrCreatePrivateRoom 创建房间
 */
async function handleSendMessageFromPanel(userId: string): Promise<void> {
  const friend = friendStore.friends.find(f => String(f.friendId) === String(userId))
  if (friend) {
    panelStackRef.value?.clearAll()
    await handleOpenPrivateChat(friend)
    return
  }
  try {
    panelStackRef.value?.clearAll()
    const res = await getOrCreatePrivateRoom(userId)
    const room = res.data.data
    const conv: Conversation = {
      id: String(room.id), name: `用户${userId}`,
      roomType: 2, creatorId: '0', memberCount: 2,
      avatar: '', announcement: '', status: 1,
      friendId: String(userId),
      unreadCount: 0, pinned: false,
    }
    chatStore.addConversation(conv)
    await chatStore.selectRoom(String(room.id))
    activeMode.value = 'chat'
    scrollToBottom()
  } catch { /* 拦截器已处理 */ }
}

// ====== 从面板堆叠中的 UserProfilePanel 同意/拒绝好友请求 ======
async function handleAcceptRequestFromPanel(userId: string): Promise<void> {
  const pending = friendStore.pendingRequests.find(r => String(r.fromUserId) === String(userId))
  if (pending) {
    await friendStore.acceptRequest(pending.id)
  }
  panelStackRef.value?.clearAll()
}

async function handleRejectRequestFromPanel(userId: string): Promise<void> {
  const pending = friendStore.pendingRequests.find(r => String(r.fromUserId) === String(userId))
  if (pending) {
    await friendStore.rejectRequest(pending.id)
  }
  panelStackRef.value?.clearAll()
}

// ====== 好友被删除后的处理 ======
/**
 * Telegram 风格：删除好友不删除会话和消息
 * 仅关闭面板并刷新好友列表以更新 UI 状态
 */
function handleFriendDeleted(_userId: string): void {
  panelStackRef.value?.clearAll()
  friendStore.fetchFriends()
}

// ====== 搜索面板：跳转到消息 ======
/**
 * 从搜索面板跳转到指定消息
 * 流程：
 *   1. 根据 senderId/receiverId/chatType 找到目标会话 roomId（可能需自动创建私聊房间）
 *   2. 如果不在目标房间，先切换
 *   3. 如果消息已在当前列表中，直接 scrollToMessage
 *   4. 否则通过 getMessagesAround 加载上下文消息并替换当前列表
 */
async function handleJumpToMessage(msg: ChatMessage): Promise<void> {
  showSearchPanel.value = false
  const targetRoomId = await findOrCreateTargetRoomId(msg)
  if (!targetRoomId) return

  const targetMsgId = msg.id ?? msg.msgId
  if (!targetMsgId) return

  if (targetRoomId !== chatStore.activeRoomId) {
    await chatStore.selectRoom(targetRoomId)
    const conv = chatStore.getActiveConversation()
    if (conv?.roomType === 1) loadGroupMembers(targetRoomId)
  }

  const alreadyLoaded = chatStore.messages.some(
    m => String(m.id ?? m.msgId) === String(targetMsgId)
  )

  if (alreadyLoaded) {
    messageListRef.value?.scrollToMessage(String(targetMsgId))
    return
  }

  // 消息不在本地列表中：从后端加载上下文消息（包含目标消息及其前后消息）
  try {
    const res = await getMessagesAround(targetRoomId, String(targetMsgId))
    const contextMessages: ChatMessage[] = res.data.data.map((m: ChatMessage) => {
      if (m.forwarded != null && typeof m.forwarded !== 'boolean') m.forwarded = !!m.forwarded
      return m
    })
    if (contextMessages.length > 0) {
      chatStore.messages = contextMessages
      await nextTick()
      messageListRef.value?.scrollToMessage(String(targetMsgId))
    }
  } catch {
    scrollToBottom()
  }
}

// ====== 语音/视频通话 ======
/**
 * 发起通话
 * 限制：仅支持私聊（群聊通话涉及 WebRTC mesh/SFU，未实现）
 */
function handleStartCall(type: 'audio' | 'video'): void {
  const conv = activeConv.value
  if (!conv) return
  if (conv.roomType !== 2) {
    naiveMessage.warning('通话功能仅支持私聊')
    return
  }
  const friend = activeFriend.value
  const targetId = String(conv.friendId ?? '')
  const targetName = friend?.remark || friend?.nickname || '用户'
  callDialogRef.value?.startCall(type, targetId, targetName, (signalData) => {
    send(signalData as WSMessage)
  })
}

// ====== 通话结束处理 ======
/**
 * 通话结束时生成通话记录消息
 * 消息通过 WebSocket 发送触发后端持久化，同时更新本地会话列表预览
 * 注意：即使当前不在该私聊窗口，也需要更新侧边栏预览
 */
function handleCallEnd(info: { callType: 'audio' | 'video'; peerId: string; peerName: string; duration: number; state: string }): void {
  const peerIdStr = String(info.peerId)
  const targetConv = chatStore.conversations.find(c => String(c.friendId) === peerIdStr)
  if (!targetConv) return

  const targetRoomId = targetConv.id
  const isVideo = info.callType === 'video'
  const callLabel = isVideo ? '视频通话' : '语音通话'
  let content: string

  if (info.state === 'connected' && info.duration > 0) {
    const min = Math.floor(info.duration / 60)
    const sec = info.duration % 60
    const durationStr = min > 0 ? `${min}分${sec}秒` : `${sec}秒`
    content = `${callLabel} ${durationStr}`
  } else if (info.state === 'calling') {
    content = `${callLabel}已取消`
  } else if (info.state === 'ringing') {
    content = `${callLabel}未接听`
  } else {
    content = `${callLabel}已结束`
  }

  // 更新侧边栏会话预览
  chatStore.updateConversationLastMessage(targetRoomId, content, Date.now())

  // 通过 WebSocket 发送通话记录消息
  const msgId = `call_${Date.now()}_${Math.random().toString(36).slice(2, 9)}`
  const callMsg: ChatMessage = {
    msgId,
    senderId: userStore.userInfo!.userId,
    receiverId: peerIdStr,
    chatType: 0,
    msgType: 0,
    content: `[${content}]`,
    timestamp: Date.now(),
    status: 'sending',
  }
  send({ type: 'CHAT', data: callMsg, timestamp: Date.now() })

  // 如果当前正在该私聊窗口，直接添加消息
  if (chatStore.activeRoomId === targetRoomId) {
    chatStore.addMessage(callMsg)
    scrollToBottom()
  }
}

// ====== 选择聊天房间 ======
/**
 * 切换到指定会话的核心流程
 * 步骤：
 *   1. 关闭搜索面板和右侧面板
 *   2. 重置 hasMoreHistory 标志
 *   3. 通过 chatStore 加载会话消息
 *   4. 清除未读计数
 *   5. 群聊：加载成员列表和置顶消息
 *   6. 私聊：缓存好友昵称到 senderNames
 */
async function handleSelectRoom(roomId: string): Promise<void> {
  showSearchPanel.value = false
  hasMoreHistory.value = true
  await chatStore.selectRoom(roomId)
  chatStore.clearUnread(roomId)
  scrollToBottom()
  const conv = chatStore.getActiveConversation()
  if (conv?.roomType === 1) loadGroupMembers(roomId)
  if (conv?.roomType === 1) loadPinnedMessage()
  else { pinnedMsgId.value = null; pinnedMessage.value = null }
  if (conv?.roomType === 2 && conv.friendId) {
    const friend = friendStore.friends.find(f => String(f.friendId) === String(conv.friendId))
    if (friend) senderNames.value.set(String(conv.friendId), friend.nickname)
  }
}

/** 加载群成员列表并缓存昵称到 senderNames */
async function loadGroupMembers(roomId: string): Promise<void> {
  try {
    const res = await getGroupMembers(roomId)
    groupMembers.value = res.data.data
    for (const member of groupMembers.value) {
      senderNames.value.set(member.userId, member.nickname)
    }
  } catch { groupMembers.value = [] }
}

/** 群聊操作后刷新数据：重新加载成员列表和会话列表，并同步更新已打开的 Profile 面板 */
async function handleGroupRefresh(): Promise<void> {
  const roomId = chatStore.activeRoomId
  if (!roomId) return
  const conv = chatStore.getActiveConversation()
  if (conv?.roomType === 1) {
    await loadGroupMembers(roomId)
  }
  await chatStore.fetchRooms()
  // 同步更新 PanelStack 中 Profile 面板的 props，确保成员列表/角色/禁言状态即时生效
  if (panelStackRef.value) {
    const panelList = panelStackRef.value.panels
    const profileIdx = panelList.findIndex(p => p.type === 'Profile')
    if (profileIdx >= 0 && panelList[profileIdx].props) {
      panelList[profileIdx].props = {
        ...panelList[profileIdx].props,
        conversation: activeConv.value,
        friendInfo: activeFriend.value,
        members: groupMembers.value,
        currentUserId: String(userStore.userInfo?.userId ?? '')
      }
    }
  }
}

// ====== 模式切换（IconBar 驱动） ======
/** 切换模式时加载对应数据：通讯录模式需要加载好友列表 + 待处理请求 */
async function handleModeSwitch(mode: 'chat' | 'contacts'): Promise<void> {
  activeMode.value = mode
  if (mode === 'contacts') {
    await Promise.all([friendStore.fetchFriends(), friendStore.fetchPendingRequests()])
  }
}

// ====== 从通讯录查看好友详情/发起私聊 ======
function handleOpenFriendProfile(friend: FriendInfo): void {
  panelStackRef.value?.pushPanel('UserProfile', { userId: friend.friendId })
}

function handleViewRequestProfile(data: { fromUserId: string; requestId: string }): void {
  panelStackRef.value?.pushPanel('UserProfile', { userId: data.fromUserId })
}

/**
 * 从通讯录发起私聊
 * 流程：调用 getOrCreatePrivateRoom → 创建/获取私聊房间 → 构造 Conversation 对象 → 加入会话列表
 */
async function handleOpenPrivateChat(friend: FriendInfo): Promise<void> {
  try {
    const res = await getOrCreatePrivateRoom(friend.friendId)
    const room = res.data.data
    const conv: Conversation = {
      id: String(room.id), name: friend.remark || friend.nickname,
      roomType: 2, creatorId: '0', memberCount: 2,
      avatar: friend.avatar, announcement: '', status: 1,
      friendId: String(friend.friendId),
      unreadCount: 0, pinned: false,
    }
    chatStore.addConversation(conv)
    await chatStore.selectRoom(String(room.id))
    senderNames.value.set(String(friend.friendId), friend.nickname)
    scrollToBottom()
    activeMode.value = 'chat'
  } catch { /* 已被拦截器处理 */ }
}

// ====== 输入事件处理 ======
function handleInputEvent(_event: Event): void {
  autoResize()
}

/**
 * 输入框自动调整高度
 * 同时处理 "正在输入" 推送和 @提及 解析
 *
 * @提及 解析策略：
 *   监听光标前的字符，匹配 /@([^@\s]*)$/ 模式
 *   仅在群聊（roomType=1）中启用，私聊无需 @提及
 */
function autoResize(): void {
  const el = chatInputRef.value?.textareaRef
  const text = chatInputRef.value?.getText() ?? ''
  if (el) {
    el.style.height = 'auto'
    el.style.height = Math.min(el.scrollHeight, 120) + 'px'
  }
  sendTyping()

  // @提及解析
  if (!activeConv.value || activeConv.value.roomType !== 1) {
    showMentionList.value = false
    selectedMentionIndex.value = -1
    return
  }
  const cursorPos = el?.selectionStart ?? text.length
  const beforeCursor = text.substring(0, cursorPos)
  const atMatch = beforeCursor.match(/@([^@\s]*)$/)
  if (atMatch) {
    showMentionList.value = true
    mentionQuery.value = atMatch[1]
    selectedMentionIndex.value = -1
  } else {
    showMentionList.value = false
    selectedMentionIndex.value = -1
  }
}

// ====== 键盘事件处理 ======
/**
 * 键盘交互策略：
 *   - @提及列表激活时：方向键上下导航，Enter 选中高亮项，Tab 快速选择第一项，Esc 关闭
 *   - 正常状态：Enter 发送（无 Shift），Shift+Enter 换行由 textarea 原生行为处理
 */
function handleKeyDown(event: KeyboardEvent): void {
  // @提及列表键盘导航
  if (showMentionList.value) {
    const count = mentionableMembers.value.length

    if (event.key === 'Escape') {
      showMentionList.value = false
      selectedMentionIndex.value = -1
      event.preventDefault()
      return
    }
    if (event.key === 'ArrowDown') {
      event.preventDefault()
      selectedMentionIndex.value = selectedMentionIndex.value < count - 1
        ? selectedMentionIndex.value + 1 : 0
      return
    }
    if (event.key === 'ArrowUp') {
      event.preventDefault()
      selectedMentionIndex.value = selectedMentionIndex.value > 0
        ? selectedMentionIndex.value - 1 : count - 1
      return
    }
    if (event.key === 'Enter') {
      if (selectedMentionIndex.value >= 0) {
        event.preventDefault()
        handleMentionSelect(mentionableMembers.value[selectedMentionIndex.value])
        return
      }
      showMentionList.value = false
      selectedMentionIndex.value = -1
    }
    if (event.key === 'Tab') {
      event.preventDefault()
      const idx = selectedMentionIndex.value >= 0 ? selectedMentionIndex.value : 0
      handleMentionSelect(mentionableMembers.value[idx])
      return
    }
  }

  // 正常状态下 Enter 发送
  if (event.key === 'Enter' && !event.shiftKey) {
    event.preventDefault()
    handleSend()
  }
}

// ====== 发送文本消息 ======
/**
 * 文本消息发送流程：
 *   1. 获取并 trim 输入文本
 *   2. 群聊禁言检查（muted 成员无法发送）
 *   3. 构造消息对象（含 replyTo 引用快照）
 *   4. 通过 WebSocket 发送 CHAT 消息
 *   5. 本地添加到消息列表（乐观更新：先显示 sending 状态）
 *   6. 清空输入框，滚动到底部
 */
function handleSend(): void {
  const text = (chatInputRef.value?.getText() ?? '').trim()
  if (!text || !chatStore.activeRoomId) return
  const conv = activeConv.value
  // 群聊禁言检查
  if (conv?.roomType === 1) {
    const myMember = groupMembers.value.find(m => String(m.userId) === String(userStore.userInfo?.userId))
    if (myMember?.muted) {
      naiveMessage.warning('你已被管理员禁言，无法发送消息')
      return
    }
  }
  // chatType: 0=私聊, 1=群聊/公共聊天室
  const chatType = conv?.roomType === 0 || conv?.roomType === 1 ? 1 : 0
  const receiverId = chatType === 0 && conv?.friendId ? conv.friendId : chatStore.activeRoomId
  const msgId = `${Date.now()}_${Math.random().toString(36).slice(2, 9)}`
  // 构造回复引用快照，让本地消息立即显示引用块
  const replyToSnapshot = replyToMsg.value
    ? {
        senderId: String(replyToMsg.value.senderId),
        senderName: getReplySenderName(replyToMsg.value),
        text: formatMessagePreview(replyToMsg.value),
      }
    : undefined
  const msg: ChatMessage = {
    msgId, senderId: userStore.userInfo!.userId, receiverId,
    chatType, msgType: 0, content: text, timestamp: Date.now(),
    status: 'sending',
    replyTo: replyToMsg.value?.id ?? replyToMsg.value?.msgId,
    replyToSnapshot,
  }
  send({ type: 'CHAT', data: msg, timestamp: Date.now() })
  chatStore.addMessage(msg)
  chatStore.updateConversationLastMessage(chatStore.activeRoomId, `你: ${text}`, Date.now())
  chatInputRef.value?.setText('')
  chatInputRef.value?.resetHeight()
  replyToMsg.value = null
  scrollToBottom()
}

// ====== 文件上传 ======
/**
 * 处理附件菜单中的文件上传
 * 类型映射：image -> msgType=1, file -> msgType=2, voice -> msgType=3, video -> msgType=4
 */
async function handleFileUpload(event: Event, type: 'image' | 'file' | 'voice' | 'video'): Promise<void> {
  const input = event.target as HTMLInputElement
  const file = input.files?.[0]
  if (!file || !chatStore.activeRoomId) return
  showAttachMenu.value = false
  // 群聊禁言检查
  if (activeConv.value?.roomType === 1) {
    const myMember = groupMembers.value.find(m => String(m.userId) === String(userStore.userInfo?.userId))
    if (myMember?.muted) {
      naiveMessage.warning('你已被管理员禁言，无法发送消息')
      input.value = ''
      return
    }
  }
  try {
    const res = await uploadFile(file, type)
    const { url, fileName, fileSize } = res.data.data
    const conv = activeConv.value
    const chatType = conv?.roomType === 0 || conv?.roomType === 1 ? 1 : 0
    const receiverId = chatType === 0 && conv?.friendId ? conv.friendId : chatStore.activeRoomId
    const msgId = `${Date.now()}_${Math.random().toString(36).slice(2, 9)}`
    const msgType = type === 'image' ? 1 : type === 'file' ? 2 : type === 'voice' ? 3 : 4
    const content = JSON.stringify({ url, fileName, fileSize })
    const msg: ChatMessage = {
      msgId, senderId: userStore.userInfo!.userId, receiverId,
      chatType, msgType, content, timestamp: Date.now(), status: 'sending',
    }
    send({ type: 'CHAT', data: msg, timestamp: Date.now() })
    chatStore.addMessage(msg)
    const preview = type === 'image' ? '[图片]' : type === 'voice' ? '[语音消息]' : type === 'video' ? '[视频]' : `[文件] ${fileName}`
    chatStore.updateConversationLastMessage(chatStore.activeRoomId, `你: ${preview}`, Date.now())
    scrollToBottom()
  } catch { /* 拦截器已处理 */ }
  input.value = ''
}

// ====== 语音录制完成 ======
/**
 * 语音录制完成后上传并发送
 * 音频格式固定为 webm（MediaRecorder 默认）
 * content 为 JSON.stringify({ url, fileName, fileSize, duration })
 */
async function handleVoiceDone(blob: Blob, duration: number): Promise<void> {
  if (!chatStore.activeRoomId) return
  const conv = activeConv.value
  if (conv?.roomType === 1) {
    const myMember = groupMembers.value.find(m => String(m.userId) === String(userStore.userInfo?.userId))
    if (myMember?.muted) {
      naiveMessage.warning('你已被管理员禁言，无法发送消息')
      return
    }
  }
  const file = new File([blob], `voice_${Date.now()}.webm`, { type: 'audio/webm' })
  try {
    const res = await uploadFile(file, 'voice')
    const { url, fileName, fileSize } = res.data.data
    const chatType = conv?.roomType === 0 || conv?.roomType === 1 ? 1 : 0
    const receiverId = chatType === 0 && conv?.friendId ? conv.friendId : chatStore.activeRoomId
    const msgId = `${Date.now()}_${Math.random().toString(36).slice(2, 9)}`
    const content = JSON.stringify({ url, fileName, fileSize, duration })
    const msg: ChatMessage = {
      msgId, senderId: userStore.userInfo!.userId, receiverId,
      chatType, msgType: 3, content, timestamp: Date.now(), status: 'sending',
    }
    send({ type: 'CHAT', data: msg, timestamp: Date.now() })
    chatStore.addMessage(msg)
    chatStore.updateConversationLastMessage(chatStore.activeRoomId, '[语音消息]', Date.now())
  } catch { /* 拦截器已处理 */ }
}

// ====== "正在输入"提示 ======
/**
 * 每 3 秒最多推送一次 TYPING 消息
 * 防抖策略：3 秒阈值避免高频推送，同时保证对方能及时看到"正在输入"状态
 */
function sendTyping(): void {
  const now = Date.now()
  if (now - lastTypingSent < 3000) return
  lastTypingSent = now
  if (!chatStore.activeRoomId) return
  const conv = activeConv.value
  const chatType = conv?.roomType === 0 || conv?.roomType === 1 ? 1 : 0
  const receiverId = chatType === 0 && conv?.friendId ? conv.friendId : chatStore.activeRoomId
  send({ type: 'TYPING', data: { chatType, receiverId }, timestamp: Date.now() })
}

// ====== 右键菜单 ======
function handleMessageContext(event: MouseEvent, msg: ChatMessage): void {
  contextMenuX.value = event.clientX
  contextMenuY.value = event.clientY
  contextTargetMsg.value = msg
  contextMenuVisible.value = true
}

// ====== 消息撤回 ======
/**
 * 撤回消息的前置检查：
 *   - 必须是自己的消息
 *   - 时间不能超过 2 分钟（与微信一致的撤回窗口）
 * 撤回后通过 WebSocket 通知对方，更新双方的会话列表预览
 */
async function handleRecall(): Promise<void> {
  contextMenuVisible.value = false
  const msg = contextTargetMsg.value
  if (!msg) return
  const msgId = msg.id ?? msg.msgId
  if (!msgId) return
  const msgTime = msg.timestamp ?? (msg.createdAt ? new Date(msg.createdAt).getTime() : 0)
  if (Date.now() - msgTime > 2 * 60 * 1000) {
    naiveMessage.warning('消息已超过 2 分钟，无法撤回')
    return
  }
  try {
    await request.post(`/message/recall/${msgId}`)
  } catch { return }
  recalledMsgIds.value.add(String(msgId))
  const conv = activeConv.value
  const chatType = conv?.roomType === 0 || conv?.roomType === 1 ? 1 : 0
  const receiverId = chatType === 0 && conv?.friendId ? conv.friendId : chatStore.activeRoomId
  // 更新自己的会话列表预览
  if (chatStore.activeRoomId) {
    chatStore.updateConversationLastMessage(chatStore.activeRoomId, '你撤回了一条消息', Date.now())
  }
  send({ type: 'RECALL', data: { msgId, chatType, receiverId }, timestamp: Date.now() })
}

function handleCopyMsg(): void {
  contextMenuVisible.value = false
  if (contextTargetMsg.value?.msgType === 0) {
    navigator.clipboard.writeText(contextTargetMsg.value.content)
  }
}

// ====== 消息编辑 ======
/**
 * 编辑消息流程：
 *   通过浏览器 prompt 获取新内容 → 调用 editMessage API → 更新本地消息对象 → WebSocket 通知对方
 * 注意：仅文本消息（msgType=0）支持编辑，编辑后显示"已编辑"标记
 */
async function handleEditMsg(): Promise<void> {
  contextMenuVisible.value = false
  const msg = contextTargetMsg.value
  if (!msg || msg.msgType !== 0) return
  const newContent = prompt('编辑消息:', msg.content)
  if (!newContent || newContent === msg.content) return
  const msgId = msg.id ?? msg.msgId
  if (!msgId) return
  try {
    const res = await editMessage(String(msgId), newContent)
    const updated = res.data.data
    msg.content = updated.content
    msg.editedAt = updated.editedAt
    // 通过 WebSocket 通知对方更新
    const conv = activeConv.value
    const chatType = conv?.roomType === 0 || conv?.roomType === 1 ? 1 : 0
    const receiverId = chatType === 0 && conv?.friendId ? conv.friendId : chatStore.activeRoomId
    send({
      type: 'MESSAGE_EDIT',
      data: { msgId: String(msgId), content: newContent, editedAt: updated.editedAt, chatType, receiverId },
      timestamp: Date.now()
    })
  } catch { /* 拦截器已处理 */ }
}

// ====== 消息转发 ======
function handleForwardMsg(): void {
  contextMenuVisible.value = false
  const msg = contextTargetMsg.value
  if (!msg) return
  forwardMsgId.value = String(msg.id ?? msg.msgId)
  showForwardDialog.value = true
}

function handleForwarded(): void {
  showForwardDialog.value = false
}

// ====== 置顶消息 ======
/**
 * 置顶/取消置顶切换
 * 仅群聊管理员/群主可用（由 canPinMessage 计算属性控制菜单项显示）
 * 操作后通过 WebSocket 广播 MESSAGE_PIN 通知所有群成员
 */
async function handlePinMsg(): Promise<void> {
  contextMenuVisible.value = false
  const msg = contextTargetMsg.value
  if (!msg) return
  const roomId = chatStore.activeRoomId
  if (!roomId) return
  try {
    if (pinnedMsgId.value) {
      await unpinMessage(roomId)
      pinnedMsgId.value = null
      pinnedMessage.value = null
      naiveMessage.success('已取消置顶')
    } else {
      const msgId = msg.id ?? msg.msgId
      if (!msgId) return
      await pinMessage(String(msgId))
      pinnedMsgId.value = String(msgId)
      pinnedMessage.value = msg
      naiveMessage.success('消息已置顶')
      send({
        type: 'MESSAGE_PIN',
        data: { roomId, msgId: String(msgId), action: 'pin' },
        timestamp: Date.now()
      })
    }
  } catch { /* 拦截器已处理 */ }
}

async function loadPinnedMessage(): Promise<void> {
  if (!chatStore.activeRoomId || activeConv.value?.roomType !== 1) return
  try {
    const res = await getPinnedMessage(chatStore.activeRoomId)
    const msg = res.data.data
    if (msg?.id) {
      pinnedMsgId.value = String(msg.id)
      pinnedMessage.value = msg as ChatMessage
    } else {
      pinnedMsgId.value = null
      pinnedMessage.value = null
    }
  } catch { pinnedMsgId.value = null; pinnedMessage.value = null }
}

function jumpToPinnedMessage(): void {
  if (!pinnedMsgId.value) return
  messageListRef.value?.scrollToMessage(pinnedMsgId.value)
}

async function handleUnpinBar(): Promise<void> {
  const roomId = chatStore.activeRoomId
  if (!roomId) return
  try {
    await unpinMessage(roomId)
    pinnedMsgId.value = null
    pinnedMessage.value = null
    naiveMessage.success('已取消置顶')
    send({
      type: 'MESSAGE_PIN',
      data: { roomId, action: 'unpin' },
      timestamp: Date.now()
    })
  } catch { /* 拦截器已处理 */ }
}

// ====== 回复消息 ======
function handleReplyMsg(): void {
  contextMenuVisible.value = false
  if (contextTargetMsg.value) {
    replyToMsg.value = contextTargetMsg.value
    chatInputRef.value?.focus()
  }
}

/** 悬浮操作栏的回复按钮 */
function handleBubbleReply(msg: ChatMessage): void {
  replyToMsg.value = msg
  chatInputRef.value?.focus()
}

// ====== 图片预览 ======
function handlePreviewImage(url: string): void {
  previewImageSrc.value = url
  showImagePreview.value = true
}

// ====== 视频全屏播放 ======
function handlePlayVideo(url: string): void {
  videoPlayerSrc.value = url
  showVideoPlayer.value = true
}

// ====== 表情选择 ======
/**
 * 插入表情到光标位置（而非末尾追加）
 * 使用 selectionStart/selectionEnd 获取光标位置，在光标处插入后恢复光标到插入点之后
 * 这样可以连续输入表情而不需要重新定位光标
 */
function handleEmojiSelect(emoji: string): void {
  const el = chatInputRef.value?.textareaRef
  const currentText = chatInputRef.value?.getText() ?? ''
  if (!el) {
    chatInputRef.value?.setText(currentText + emoji)
    return
  }
  const start = el.selectionStart ?? currentText.length
  const end = el.selectionEnd ?? start
  const newText = currentText.slice(0, start) + emoji + currentText.slice(end)
  chatInputRef.value?.setText(newText)
  showEmojiPicker.value = false
  nextTick(() => {
    const pos = start + emoji.length
    el.focus()
    el.setSelectionRange(pos, pos)
  })
}

// ====== @提及选择 ======
/**
 * 将光标前的 @query 替换为 @nickname
 * 替换策略：匹配 @ 之后到光标之前的文本（不含空格），用选中的成员昵称替换
 */
function handleMentionSelect(member: GroupMember): void {
  const text = chatInputRef.value?.getText() ?? ''
  const el = chatInputRef.value?.textareaRef
  const cursorPos = el?.selectionStart ?? text.length
  const beforeCursor = text.substring(0, cursorPos)
  const afterCursor = text.substring(cursorPos)
  const replaced = beforeCursor.replace(/@([^@\s]*)$/, `@${member.nickname} `)
  chatInputRef.value?.setText(replaced + afterCursor)
  showMentionList.value = false
  selectedMentionIndex.value = -1
  el?.focus()
}

// ====== 菜单操作 ======
function handleCreateGroup(): void {
  showMenu.value = false
  showCreateGroupDialog.value = true
}

/** 从汉堡菜单切换到指定模式 */
function handleMenuSwitchTab(tab: 'chat' | 'contacts'): void {
  showMenu.value = false
  handleModeSwitch(tab)
}

/** 从汉堡菜单打开设置面板 */
function handleMenuOpenSettings(): void {
  showMenu.value = false
  openSettings()
}

// ====== WebSocket 消息路由辅助 ======

/**
 * 判断收到的消息是否属于当前打开的房间
 * 私聊（roomType=2）：需要双向匹配 senderId 和 receiverId/friendId
 * 群聊（roomType=1）：receiverId 等于当前 roomId 即可
 *
 * 为什么私聊需要双向匹配：
 *   私聊消息的 receiverId 可能是 roomId 也可能是 peerId（friendId），两者都需要支持
 */
function isMessageForCurrentRoom(msg: ChatMessage, currentRoomId: string | null): boolean {
  if (!currentRoomId) return false
  const conv = activeConv.value
  if (!conv) return false

  const roomId = String(currentRoomId)
  const senderId = String(msg.senderId)
  const receiverId = String(msg.receiverId)
  const myUserId = String(userStore.userInfo?.userId ?? '')

  if (conv.roomType === 2) {
    const peerId = String(conv.friendId)
    const isFromMe = senderId === myUserId
    if (isFromMe) {
      return receiverId === peerId || receiverId === roomId
    }
    return senderId === peerId && (receiverId === myUserId || receiverId === peerId || receiverId === roomId)
  }
  return receiverId === roomId
}

/**
 * 为不属于当前房间的消息找到目标会话
 * 匹配策略（按优先级）：
 *   1. 群聊消息：receiverId 就是 roomId
 *   2. 私聊消息：通过 friendId 匹配现有会话
 *   3. 通过 roomId 兜底匹配
 *   4. 都不匹配时，如果对方是好友则自动创建私聊会话
 */
async function findOrCreateTargetRoomId(msg: ChatMessage): Promise<string | null> {
  const myUserId = String(userStore.userInfo?.userId ?? '')
  const senderId = String(msg.senderId)
  const receiverId = String(msg.receiverId)
  console.log('[diagnose] findOrCreateTargetRoomId: senderId=', senderId, 'receiverId=', receiverId, 'myUserId=', myUserId, 'chatType=', msg.chatType)
  if (msg.chatType === 1) return receiverId
  const peerId = senderId === myUserId ? receiverId : senderId
  console.log('[diagnose] peerId=', peerId, '| 现有会话 friendIds=', chatStore.conversations.map(c => c.friendId))
  const targetConv = chatStore.conversations.find(c => String(c.friendId ?? '') === peerId)
  if (targetConv) {
    console.log('[diagnose] 通过 friendId 找到现有会话:', targetConv.id)
    return targetConv.id
  }
  const roomMatch = chatStore.conversations.find(c => String(c.id) === receiverId)
  if (roomMatch) {
    console.log('[diagnose] 通过 roomId 找到现有会话:', roomMatch.id)
    return roomMatch.id
  }
  // 自动创建私聊会话
  const friend = friendStore.friends.find(f => String(f.friendId) === peerId)
  if (friend) {
    try {
      console.log('[diagnose] 调用 getOrCreatePrivateRoom API: peerId=', peerId)
      const res = await getOrCreatePrivateRoom(peerId)
      const room = res.data.data
      console.log('[diagnose] getOrCreatePrivateRoom 返回: roomId=', room.id, '(type:', typeof room.id, ')', 'name=', room.name)
      const newConv: Conversation = {
        id: String(room.id),
        name: friend.remark || friend.nickname,
        roomType: 2,
        creatorId: '0',
        memberCount: 2,
        avatar: friend.avatar,
        announcement: '',
        status: 1,
        friendId: String(friend.friendId),
        unreadCount: 0,
        pinned: false,
      }
      chatStore.addConversation(newConv, false)
      console.log('[diagnose] 新会话已添加: id=', newConv.id, 'friendId=', newConv.friendId, '| 会话总数=', chatStore.conversations.length)
      return String(room.id)
    } catch (e) {
      console.error('[diagnose] getOrCreatePrivateRoom 失败:', e)
      return null
    }
  }
  console.warn('[diagnose] 未找到好友记录，peerId=', peerId, '| 好友列表=', friendStore.friends.map(f => f.friendId))
  return null
}

/** 根据撤回消息数据找到目标会话 roomId */
function findRecallTargetRoomId(info: { chatType?: number; receiverId?: string | number; senderId?: string | number }): string | null {
  const myUserId = String(userStore.userInfo?.userId ?? '')
  const chatType = info.chatType ?? 0
  const senderId = String(info.senderId ?? '')
  const receiverId = String(info.receiverId ?? '')

  if (chatType === 1) return receiverId
  const peerId = senderId === myUserId ? receiverId : senderId
  const targetConv = chatStore.conversations.find(c => String(c.friendId ?? '') === peerId)
  return targetConv?.id ?? null
}

// ====== 通知相关 ======

/**
 * 播放 Telegram 风格提示音
 * 使用 Web Audio API 的 OscillatorNode 生成 880Hz 正弦波，120ms 快速衰减
 * 复用单个 AudioContext 实例，避免频繁创建/销毁
 *
 * 为什么不使用 <audio> 标签播放音频文件：
 *   Web Audio API 延迟更低，且不需要额外的音频文件资源
 */
function playNotificationSound(): void {
  try {
    if (!sharedAudioContext) {
      sharedAudioContext = new AudioContext()
    }

    // 浏览器的自动播放策略可能挂起 AudioContext，需要手动恢复
    if (sharedAudioContext.state === 'suspended') {
      sharedAudioContext.resume()
    }

    const osc = sharedAudioContext.createOscillator()
    const gain = sharedAudioContext.createGain()
    osc.connect(gain)
    gain.connect(sharedAudioContext.destination)
    osc.frequency.value = 880
    osc.type = 'sine'
    gain.gain.value = 0.08
    osc.start(sharedAudioContext.currentTime)
    gain.gain.exponentialRampToValueAtTime(0.001, sharedAudioContext.currentTime + 0.12)
    osc.stop(sharedAudioContext.currentTime + 0.12)
  } catch { /* 忽略音频错误 */ }
}

/** 根据 msgType 生成会话列表预览文本 */
function formatMessagePreview(msg: ChatMessage): string {
  switch (msg.msgType) {
    case 1: return '[图片]'
    case 2: {
      try { return `[文件] ${JSON.parse(msg.content).fileName ?? ''}` } catch { return '[文件]' }
    }
    case 3: return '[语音消息]'
    case 4: return '[视频]'
    default: return msg.content
  }
}

/** 从 localStorage 读取历史缓存的用户名（被移出群聊的用户可能不在成员列表中） */
function getCachedSenderName(senderId: string): string | null {
  try {
    const raw = localStorage.getItem('im_cached_names')
    if (!raw) return null
    const map: Record<string, string> = JSON.parse(raw)
    return map[String(senderId)] || null
  } catch { return null }
}

/** 获取回复目标消息的发送者名字 */
function getReplySenderName(msg: ChatMessage): string {
  if (String(msg.senderId) === String(userStore.userInfo?.userId)) return userStore.userInfo?.nickname ?? '我'
  return senderNames.value.get(String(msg.senderId)) ?? getCachedSenderName(String(msg.senderId)) ?? '已退出的用户'
}

/** 获取发送者名字（通用方法） */
function getSenderName(senderId: string): string {
  if (String(senderId) === String(userStore.userInfo?.userId)) return userStore.userInfo?.nickname ?? '我'
  const sid = String(senderId)
  return senderNames.value.get(sid) ?? getCachedSenderName(sid) ?? '已退出的用户'
}

/**
 * 构建会话列表最后消息的预览文本
 * 规则：
 *   - 自己发送的消息前缀"你: "
 *   - 私聊且非自己的消息不显示发送者名称（仅显示内容）
 *   - 群聊消息格式："发送者: 内容"
 */
function buildLastMessagePreview(msg: ChatMessage, targetConv?: Conversation): string {
  const isFromMe = String(msg.senderId) === String(userStore.userInfo?.userId)
  const preview = formatMessagePreview(msg)
  if (isFromMe) return `你: ${preview}`
  if (targetConv?.roomType === 2) return preview
  return `${getSenderName(msg.senderId)}: ${preview}`
}

/** 获取房间的通知设置类型（带缓存），-1=未设置(走全局), 0=通知, 1=静音仅计数, 2=完全静音 */
async function getNotifyType(roomId: string): Promise<number> {
  const cached = notifyCache.value.get(roomId)
  if (cached !== undefined) return cached
  try {
    const res = await getRoomNotifySetting(roomId)
    const notifyType = res.data.data
    notifyCache.value.set(roomId, notifyType)
    return notifyType
  } catch {
    return 0
  }
}

/**
 * 收到非当前房间的消息时弹出通知
 * 通知策略：
 *   - 不为自己发送的消息弹出通知
 *   - 房间设置为静音（notifyType=2）时不通知
 *   - 页面不可见时使用浏览器原生 Notification API
 *   - 页面可见时使用应用内通知（naiveNotification）
 *   - 全局设置控制：notifySound 关闭时不播放提示音、notifyPreview 关闭时隐藏消息内容
 */
async function showChatNotification(msg: ChatMessage, targetConv?: Conversation): Promise<void> {
  if (msg.senderId === userStore.userInfo?.userId) return

  const roomId = targetConv?.id
  if (roomId) {
    const notifyType = await getNotifyType(roomId)
    if (notifyType === 2) return
  }

  const senderName = getSenderName(msg.senderId)
  const isPrivate = targetConv?.roomType === 2
  const title = isPrivate ? senderName : (targetConv?.name ?? '新消息')
  const preview = formatMessagePreview(msg)
  const rawMsg = isPrivate ? preview : `${senderName}: ${preview}`
  const content = globalNotify.value.notifyPreview === 0
    ? '收到一条新消息'
    : (rawMsg.length > 50 ? rawMsg.slice(0, 50) + '...' : rawMsg)

  if (globalNotify.value.notifySound === 1) {
    playNotificationSound()
  }

  // 页面不聚焦时使用浏览器原生通知
  if (document.hidden && Notification.permission === 'granted' && globalNotify.value.notifyDesktop === 1) {
    new Notification(title, { body: content })
    return
  }
  // 页面聚焦时使用应用内通知
  naiveNotification.info({ title, content, duration: 4000 })
}

// ====== WebSocket 消息处理器 ======
// 所有 WebSocket 消息通过 onMessage(type, handler) 注册，useWebSocket composable 负责底层的分发

function getMsgTime(msg: ChatMessage): number {
  if (msg.timestamp) return msg.timestamp
  if (msg.createdAt) return new Date(msg.createdAt).getTime()
  return Date.now()
}

/**
 * 确保消息引用快照已填充
 * 如果服务端下发的消息有 replyTo 但没有 replyToSnapshot，从本地消息列表中查找引用目标并填充
 * 这样可以避免引用块在接收方显示为"原消息不可见"
 */
function ensureReplySnapshot(msg: ChatMessage): void {
  if (!msg.replyTo || msg.replyToSnapshot) return
  const target = chatStore.messages.find(m => {
    const key = m.id ?? m.msgId
    return key && String(key) === String(msg.replyTo)
  })
  if (!target) return
  msg.replyToSnapshot = {
    senderId: String(target.senderId),
    senderName: getReplySenderName(target),
    text: formatMessagePreview(target),
  }
}

/**
 * 处理收到的聊天消息（CHAT）
 *
 * 核心流程：
 *   1. 去重检查：通过 id 和 msgId 双字段防止重复
 *   2. 填充引用快照：确保回复引用能在接收方正常显示
 *   3. 路由判定：消息属于当前房间 → 直接添加；属于其他房间 → 更新侧边栏预览 + 未读 + 通知
 *   4. 对于当前房间的消息：更新 senderNames 缓存、会话列表预览、滚动到底部
 */
onMessage('CHAT', async (data) => {
  const msg = data as ChatMessage
  if (!msg.timestamp && !msg.createdAt) {
    msg.timestamp = Date.now()
  }
  msg.senderId = String(msg.senderId)
  msg.receiverId = String(msg.receiverId)

  // 去重：同时检查 id 和 msgId
  const isDuplicate = chatStore.messages.some(m => {
    if (msg.id && m.id && String(m.id) === String(msg.id)) return true
    if (msg.msgId && m.msgId && String(m.msgId) === String(msg.msgId)) return true
    return false
  })
  if (isDuplicate) return

  ensureReplySnapshot(msg)

  const currentRoomId = chatStore.activeRoomId
  const isForCurrentRoom = isMessageForCurrentRoom(msg, currentRoomId)

  const targetRoomId = isForCurrentRoom ? currentRoomId! : await findOrCreateTargetRoomId(msg)
  const targetConv = targetRoomId
    ? chatStore.conversations.find(c => String(c.id) === String(targetRoomId))
    : undefined
  const preview = buildLastMessagePreview(msg, targetConv)

  if (!isForCurrentRoom) {
    if (targetRoomId) {
      chatStore.updateConversationLastMessage(targetRoomId, preview, getMsgTime(msg))
      // 自己发送的消息不增加未读
      if (String(msg.senderId) !== String(userStore.userInfo?.userId)) {
        const peerId = msg.chatType === 0
          ? (String(msg.senderId) === String(userStore.userInfo?.userId) ? msg.receiverId : msg.senderId)
          : undefined
        chatStore.incrementUnread(targetRoomId, peerId)
      }
    }
    showChatNotification(msg, targetConv)
    return
  }

  chatStore.addMessage(msg)
  if (String(msg.senderId) !== String(userStore.userInfo?.userId)) {
    const member = groupMembers.value.find(m => String(m.userId) === String(msg.senderId))
    const friend = friendStore.friends.find(f => String(f.friendId) === String(msg.senderId))
    const name = (member?.nickname || friend?.nickname) || getCachedSenderName(String(msg.senderId)) || '已退出的用户'
    senderNames.value.set(String(msg.senderId), name)
  }
  chatStore.updateConversationLastMessage(currentRoomId!, preview, getMsgTime(msg))
  scrollToBottom()
})

/** ACK 确认：服务端收到消息后返回，将消息状态从 'sending' 更新为 'sent' */
onMessage('ACK', (data) => {
  const ack = data as { msgId: string }
  if (ack.msgId) chatStore.updateMessageStatus(ack.msgId, 'sent')
})

/** 用户上线通知：更新 friendStore 中的在线状态 */
onMessage('USER_ONLINE', (data) => {
  const info = data as { userId: string; nickname: string }
  friendStore.updateFriendOnlineStatus(info.userId, true)
})

/** 用户离线通知 */
onMessage('USER_OFFLINE', (data) => {
  const info = data as { userId: string }
  friendStore.updateFriendOnlineStatus(info.userId, false)
})

/**
 * 好友资料变更通知
 * 同步更新多个数据源：
 *   1. friendStore 本地记录
 *   2. senderNames 缓存（消息列表中的发送者名称）
 *   3. localStorage cachedName（删除好友后的兜底名称）
 *   4. chatStore 中私聊会话的 cachedName 引用
 */
onMessage('USER_PROFILE_UPDATED', (data) => {
  const info = data as { userId: string; nickname: string; avatar: string }
  if (!info.userId) return
  friendStore.updateFriendProfile(info.userId, info.nickname || '', info.avatar || '')
  if (info.nickname) {
    senderNames.value.set(String(info.userId), info.nickname)
  }
  try {
    const raw = localStorage.getItem('im_cached_names')
    const map: Record<string, string> = raw ? JSON.parse(raw) : {}
    if (info.nickname) map[String(info.userId)] = info.nickname
    localStorage.setItem('im_cached_names', JSON.stringify(map))
  } catch { /* 忽略 */ }
  for (const conv of chatStore.conversations) {
    if (String(conv.friendId) === String(info.userId) && info.nickname) {
      conv.cachedName = info.nickname
    }
  }
})

/** 系统消息：如被踢出群聊、禁言通知等 */
onMessage('SYSTEM', (data) => {
  const info = data as { content?: string }
  if (info.content) {
    naiveMessage.warning(info.content)
  }
})

/** 离线消息同步：上线后服务端一次性推送积压消息 */
onMessage('SYNC', (data) => {
  const messages = data as string[]
  if (!Array.isArray(messages)) return
  for (const msgJson of messages) {
    try {
      const parsed = JSON.parse(msgJson)
      const chatMsg = parsed.data as ChatMessage
      if (!chatMsg) continue
      const isSyncDup = chatStore.messages.some(m => {
        if (chatMsg.id && m.id && String(m.id) === String(chatMsg.id)) return true
        if (chatMsg.msgId && m.msgId && String(m.msgId) === String(chatMsg.msgId)) return true
        return false
      })
      if (isSyncDup) continue
      ensureReplySnapshot(chatMsg)
      chatStore.addMessage(chatMsg)
    } catch { /* 忽略解析失败 */ }
  }
  scrollToBottom()
})

/** 好友请求推送 */
onMessage('FRIEND_REQUEST', (data) => {
  const req = data as { requestId: number; fromUserId: number; fromNickname: string }
  naiveNotification.info({ title: '好友请求', content: `${req.fromNickname} 请求添加你为好友`, duration: 5000 })
  friendStore.fetchPendingRequests()
})

/** 好友请求被接受推送 */
onMessage('FRIEND_ACCEPTED', (data) => {
  const info = data as { friendId: string; nickname: string }
  naiveNotification.success({ title: '好友请求已通过', content: `${info.nickname} 已接受你的好友请求`, duration: 5000 })
  friendStore.fetchFriends()
})

/** 群聊通知：如新成员加入、移出、设置变更等 — 同时显示 toast 和 Telegram 风格居中系统消息 */
onMessage('GROUP_NOTIFY', (data) => {
  const notify = data as { roomId: number; content: string }
  naiveNotification.info({ title: '群聊通知', content: notify.content, duration: 5000 })
  // 插入 Telegram 风格系统消息到当前房间的消息列表
  if (chatStore.activeRoomId === String(notify.roomId)) {
    const sysMsg: ChatMessage = {
      msgId: `sys_${Date.now()}_${Math.random().toString(36).slice(2, 9)}`,
      senderId: '0',
      receiverId: String(notify.roomId),
      chatType: 1,
      msgType: -1,
      content: notify.content,
      timestamp: Date.now(),
      status: 'sent',
    }
    chatStore.addMessage(sysMsg)
  }
  chatStore.fetchRooms()
})

/**
 * 成员角色变更通知
 * 立即更新本地群成员列表中的角色，自己的角色变更时重新加载整个成员列表以确保权限同步
 */
onMessage('MEMBER_ROLE_CHANGE', (data) => {
  const info = data as { roomId: number; userId: number; role: number }
  const roomId = String(info.roomId)
  const userId = String(info.userId)
  const myUserId = String(userStore.userInfo?.userId ?? '')

  if (chatStore.activeRoomId === roomId) {
    const member = groupMembers.value.find(m => String(m.userId) === userId)
    if (member) {
      member.role = info.role
    }
    // 自己角色变更需刷新整个成员列表
    if (userId === myUserId) {
      loadGroupMembers(roomId)
    }
  }

  if (userId === myUserId) {
    if (info.role === 1) {
      naiveMessage.info('你已被设为管理员')
    } else if (info.role === 0) {
      naiveMessage.info('你已被取消管理员')
    }
  }
})

/**
 * 成员禁言状态变更通知
 * 自己被禁言时弹出警告提示，无论当前在哪个房间
 */
onMessage('MEMBER_MUTE_CHANGE', (data) => {
  const info = data as { roomId: number; userId: number; muted: boolean }
  const roomId = String(info.roomId)
  const userId = String(info.userId)
  const myUserId = String(userStore.userInfo?.userId ?? '')

  if (chatStore.activeRoomId === roomId) {
    const member = groupMembers.value.find(m => String(m.userId) === userId)
    if (member) {
      member.muted = info.muted
    }
  }

  if (userId === myUserId) {
    if (info.muted) {
      naiveMessage.warning('你已被管理员禁言')
    } else {
      naiveMessage.success('你已被取消禁言')
    }
  }
})

/**
 * "正在输入"通知
 * 接收后设置 typingSenderId，3 秒后自动清除
 * 3 秒超时后如果没收到新的 TYPING 消息，自动隐藏提示
 */
onMessage('TYPING', (data) => {
  const info = data as { senderId: string; chatType: number; receiverId: string | number }
  const myUserId = String(userStore.userInfo?.userId ?? '')
  if (String(info.senderId) === myUserId) return
  if (!isMessageForCurrentRoom({ senderId: info.senderId, receiverId: String(info.receiverId), chatType: info.chatType } as ChatMessage, chatStore.activeRoomId)) return
  typingSenderId.value = String(info.senderId)
  if (typingTimer) clearTimeout(typingTimer)
  typingTimer = setTimeout(() => { typingSenderId.value = null }, 3000)
})

/**
 * 消息撤回通知
 * 将消息 ID 加入 recalledMsgIds，并更新对应会话的预览文本
 */
onMessage('RECALL', (data) => {
  const info = data as { msgId: string; chatType?: number; receiverId?: string | number; senderId?: string | number }
  if (!info.msgId) return
  recalledMsgIds.value.add(String(info.msgId))

  const targetRoomId = findRecallTargetRoomId(info)
  if (targetRoomId) {
    const isFromMe = String(info.senderId) === String(userStore.userInfo?.userId)
    const preview = isFromMe ? '你撤回了一条消息' : '消息已被撤回'
    chatStore.updateConversationLastMessage(targetRoomId, preview, Date.now())
  }
})

/**
 * 消息编辑实时通知
 * 对方编辑消息后，查找本地消息并更新 content 和 editedAt
 */
onMessage('MESSAGE_EDIT', (data) => {
  const info = data as { msgId: string; content: string; editedAt: string }
  if (!info.msgId) return
  const msg = chatStore.messages.find(m =>
    String(m.id ?? m.msgId) === String(info.msgId)
  )
  if (msg) {
    msg.content = info.content
    msg.editedAt = info.editedAt
  }
})

/**
 * 置顶消息实时通知
 * action === 'pin' 时设置置顶消息，否则清除
 */
onMessage('MESSAGE_PIN', async (data) => {
  const info = data as { roomId: string; msgId?: string; action?: string }
  if (info.action === 'pin' && info.msgId) {
    pinnedMsgId.value = info.msgId
    const found = chatStore.messages.find(m => String(m.id ?? m.msgId) === String(info.msgId))
    if (found) {
      pinnedMessage.value = found
    } else {
      try {
        const res = await getPinnedMessage(info.roomId)
        pinnedMessage.value = (res.data.data as ChatMessage) ?? null
      } catch { pinnedMessage.value = null }
    }
  } else {
    pinnedMsgId.value = null
    pinnedMessage.value = null
  }
})

// ====== 通话信令处理 ======
// WebRTC 信令通过 WebSocket 转发，不建立独立的信令通道

onMessage('CALL_OFFER', (data) => {
  const info = data as { fromUserId: string; fromNickname: string; callType: 'audio' | 'video' }
  callDialogRef.value?.handleIncomingCall(info.fromUserId, info.fromNickname, info.callType)
})

onMessage('CALL_ANSWER', (_data) => {
  // 对方接听通话，建立 WebRTC 连接
  callDialogRef.value?.establishConnection(
    new RTCSessionDescription({ type: 'answer', sdp: '' }),
    (signalData) => { send(signalData as WSMessage) }
  )
})

onMessage('CALL_REJECT', (_data) => {
  callDialogRef.value?.handleHangup()
})

onMessage('CALL_ICE', (_data) => {
  // ICE candidate 透传，CallDialog 内部处理连接建立
})

onMessage('CALL_HANGUP', (_data) => {
  callDialogRef.value?.handleHangup()
})

// ====== 拖拽文件上传 ======
/**
 * handleDragLeave 需要计算是否真正离开了 chat-main 容器
 * 因为子元素（消息列表、输入框等）也会触发 dragleave 事件
 * 通过比较鼠标坐标和容器边界来判断是否真正离开
 */
function handleDragLeave(event: DragEvent): void {
  const target = event.currentTarget as HTMLElement
  const rect = target.getBoundingClientRect()
  const { clientX, clientY } = event
  if (clientX <= rect.left || clientX >= rect.right || clientY <= rect.top || clientY >= rect.bottom) {
    isDragging.value = false
  }
}

/** 处理拖拽释放的文件，根据 MIME 类型自动分类 */
async function handleDrop(event: DragEvent): Promise<void> {
  isDragging.value = false
  const files = event.dataTransfer?.files
  if (!files || files.length === 0 || !chatStore.activeRoomId) return
  for (const file of Array.from(files)) {
    const type: 'image' | 'file' | 'voice' | 'video' = file.type.startsWith('image/') ? 'image' : file.type.startsWith('video/') ? 'video' : 'file'
    await handleFileUploadFromDrop(file, type)
  }
}

/** 从拖拽发起的文件上传（逻辑与 handleFileUpload 相同，仅入口不同） */
async function handleFileUploadFromDrop(file: File, type: 'image' | 'file' | 'voice' | 'video'): Promise<void> {
  if (!chatStore.activeRoomId) return
  const conv = activeConv.value
  if (conv?.roomType === 1) {
    const myMember = groupMembers.value.find(m => String(m.userId) === String(userStore.userInfo?.userId))
    if (myMember?.muted) {
      naiveMessage.warning('你已被管理员禁言，无法发送消息')
      return
    }
  }
  try {
    const res = await uploadFile(file, type)
    const { url, fileName, fileSize } = res.data.data
    const chatType = conv?.roomType === 0 || conv?.roomType === 1 ? 1 : 0
    const receiverId = chatType === 0 && conv?.friendId ? conv.friendId : chatStore.activeRoomId
    const msgId = `${Date.now()}_${Math.random().toString(36).slice(2, 9)}`
    const msgType = type === 'image' ? 1 : type === 'file' ? 2 : type === 'voice' ? 3 : 4
    const content = JSON.stringify({ url, fileName, fileSize })
    const msg: ChatMessage = {
      msgId, senderId: userStore.userInfo!.userId, receiverId,
      chatType, msgType, content, timestamp: Date.now(), status: 'sending',
    }
    send({ type: 'CHAT', data: msg, timestamp: Date.now() })
    chatStore.addMessage(msg)
    const preview = type === 'image' ? '[图片]' : type === 'voice' ? '[语音消息]' : type === 'video' ? '[视频]' : `[文件] ${fileName}`
    chatStore.updateConversationLastMessage(chatStore.activeRoomId, `你: ${preview}`, Date.now())
    scrollToBottom()
  } catch { /* 拦截器已处理 */ }
}

// ====== Watchers ======
/** 每当有新消息添加到列表时自动滚动到底部 */
watch(() => chatStore.messages.length, () => { scrollToBottom() })

/**
 * WebSocket 重连后的数据恢复
 * 必须刷新会话列表和当前会话的消息，因为断开期间可能有新消息
 * 【防幻读】重连后重新清除当前会话的未读计数，避免 Edge 等
 * 浏览器因 tab 休眠导致 markRoomAsRead 失败而产生幻读
 */
onReconnect(async () => {
  await chatStore.fetchRooms()
  if (chatStore.activeRoomId) {
    await chatStore.selectRoom(chatStore.activeRoomId)
    chatStore.clearUnread(chatStore.activeRoomId)
    scrollToBottom()
  }
})

/**
 * 页面可见性变化监听（处理 Edge Sleeping Tabs 等）
 * Edge 等浏览器会将后台 tab 休眠，唤醒后 WebSocket 可能已断开但尚未触发重连，
 * 此时服务端数据已更新但客户端仍持有过期的未读状态。
 * 通过在 tab 重新可见时主动同步，防止幻读。
 */
function handleVisibilityChange(): void {
  if (document.visibilityState === 'visible' && connectionStore.status === 'disconnected') {
    // Tab 恢复可见但 WebSocket 已断开，主动触发重连
    connect(userStore.token)
  }
}
document.addEventListener('visibilitychange', handleVisibilityChange)

// ====== 点击外部关闭菜单（全局：侧边栏菜单、表情、附件） ======
function handleClickOutside(): void {
  showMenu.value = false
  showEmojiPicker.value = false
  showAttachMenu.value = false
}

// ====== 点击聊天主区域关闭右侧面板 ======
function closeRightPanels(): void {
  panelStackRef.value?.clearAll()
  showSearchPanel.value = false
}

// ====== 全局键盘快捷键 ======
/**
 * 快捷键定义：
 *   - Ctrl+F: 打开/关闭消息搜索面板
 *   - Escape: 关闭当前最顶层的面板/对话框（搜索面板 > 资料面板 > 图片预览 > 视频播放器）
 *   - Ctrl+Shift+N: 新建群聊
 * 输入框内只响应 Ctrl+F 和 Escape（因为 Escape 在输入框中通常用于取消操作）
 */
function handleGlobalKeyDown(e: KeyboardEvent): void {
  const isInputFocused = ['INPUT', 'TEXTAREA'].includes((e.target as HTMLElement)?.tagName ?? '')
  if (e.ctrlKey && e.key === 'f') {
    e.preventDefault()
    showSearchPanel.value = !showSearchPanel.value
    panelStackRef.value?.clearAll()
    return
  }
  // Escape 的关闭顺序：按 z-index 从高到低依次关闭
  if (e.key === 'Escape') {
    if (showSearchPanel.value) { showSearchPanel.value = false; return }
    if (panelStackRef.value && panelStackRef.value.panels.length > 0) {
      panelStackRef.value.popPanel()
      return
    }
    if (showImagePreview.value) { showImagePreview.value = false; return }
    if (showVideoPlayer.value) { showVideoPlayer.value = false; return }
    return
  }
  if (e.ctrlKey && e.shiftKey && (e.key === 'N' || e.key === 'n')) {
    e.preventDefault()
    showCreateGroupDialog.value = true
    return
  }
  // 非输入框内才响应的快捷键
  if (isInputFocused) return
  if (e.key === 'Escape') {
    showMenu.value = false
  }
}

/**
 * 全局事件监听注册/注销
 * click: 关闭弹出菜单（侧边栏菜单、表情选择器、附件菜单）
 * keydown: 全局快捷键
 */
onMounted(() => {
  document.addEventListener('click', handleClickOutside)
  document.addEventListener('keydown', handleGlobalKeyDown)
})
onUnmounted(() => {
  document.removeEventListener('click', handleClickOutside)
  document.removeEventListener('keydown', handleGlobalKeyDown)
  document.removeEventListener('visibilitychange', handleVisibilityChange)

  // 清理定时器，防止组件销毁后定时器仍触发状态更新
  if (typingTimer) {
    clearTimeout(typingTimer)
    typingTimer = null
  }

  // 关闭共享 AudioContext，释放音频资源
  if (sharedAudioContext) {
    sharedAudioContext.close()
    sharedAudioContext = null
  }
})

// ====== 组件初始化 ======
/**
 * 初始化流程：
 *   1. 从 localStorage 恢复用户登录状态
 *   2. 无 token 则跳转到登录页
 *   3. 并行加载会话列表、好友列表、待处理好友请求
 *   4. 请求浏览器通知权限
 *   5. 加载全局通知设置
 *   6. 建立 WebSocket 连接
 *   7. 如果已恢复之前选中的会话，加载其消息和群成员；否则默认选择第一个会话
 */
onMounted(async () => {
  userStore.loadFromStorage()
  if (!userStore.token) { router.push('/login'); return }
  await Promise.all([chatStore.fetchRooms(), friendStore.fetchFriends(), friendStore.fetchPendingRequests()])
  // 请求浏览器通知权限
  if ('Notification' in window && Notification.permission === 'default') {
    Notification.requestPermission()
  }
  try {
    const notifyRes = await getNotifySettings()
    globalNotify.value = notifyRes.data.data as Record<string, number> as typeof globalNotify.value
  } catch { /* 使用默认值 */ }
  connect(userStore.token)
  // 恢复之前的会话状态，或默认选择第一个会话
  if (chatStore.conversations.length > 0 && !chatStore.activeRoomId) {
    await handleSelectRoom(chatStore.conversations[0].id)
  } else if (chatStore.activeRoomId) {
    const conv = chatStore.getActiveConversation()
    if (conv?.roomType === 1) loadGroupMembers(chatStore.activeRoomId)
    scrollToBottom()
  }
})
</script>

<style scoped>
.chat-container {
  display: flex;
  height: 100vh;
  background: var(--bg-chat);
  font-family: -apple-system, BlinkMacSystemFont, 'Segoe UI', 'PingFang SC', 'Microsoft YaHei', sans-serif;
  color: var(--text-primary);
}

/* ====== 中间聊天区 ====== */
.chat-main { flex: 1; display: flex; flex-direction: column; min-width: 0; position: relative; }

/* ====== 连接状态横条 ====== */
.connection-bar {
  display: flex; align-items: center; justify-content: center; gap: 8px;
  padding: 6px 16px; font-size: 13px; color: #fff;
  background: linear-gradient(90deg, #e6a23c, #f56c6c);
  flex-shrink: 0; z-index: 10;
}
.conn-spinner {
  width: 14px; height: 14px; border: 2px solid rgba(255,255,255,0.3);
  border-top-color: #fff; border-radius: 50%;
  animation: connSpin 0.8s linear infinite;
}
@keyframes connSpin { to { transform: rotate(360deg); } }
.conn-bar-enter-active, .conn-bar-leave-active { transition: all 0.3s ease; }
.conn-bar-enter-from, .conn-bar-leave-to { height: 0; padding: 0 16px; opacity: 0; overflow: hidden; }

/* ====== 置顶消息栏 ====== */
.pinned-msg-bar {
  display: flex; align-items: center; gap: 8px;
  padding: 6px 16px; cursor: pointer; flex-shrink: 0;
  background: var(--bg-secondary); border-bottom: 1px solid var(--border-light);
  transition: background 0.12s; font-size: 13px;
}
.pinned-msg-bar:hover { background: var(--bg-hover); }
.pinned-bar-icon { color: var(--text-secondary); flex-shrink: 0; }
.pinned-bar-left { display: flex; align-items: center; gap: 6px; min-width: 0; flex: 1; }
.pinned-bar-label { color: var(--text-secondary); flex-shrink: 0; font-size: 12px; }
.pinned-bar-content { color: var(--text-primary); overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.pinned-bar-close {
  display: flex; align-items: center; justify-content: center;
  width: 22px; height: 22px; border: none; background: transparent;
  border-radius: 4px; color: var(--text-secondary); cursor: pointer; flex-shrink: 0;
}
.pinned-bar-close:hover { background: var(--border-light); color: var(--text-primary); }
.pin-fade-enter-active, .pin-fade-leave-active { transition: all 0.2s ease; }
.pin-fade-enter-from, .pin-fade-leave-to { max-height: 0; padding-top: 0; padding-bottom: 0; opacity: 0; border-bottom-width: 0; overflow: hidden; }

/* ====== 拖拽上传覆盖层 ====== */
.drop-overlay {
  position: absolute; inset: 0; z-index: 40;
  background: rgba(42, 171, 238, 0.08);
  border: 3px dashed var(--accent);
  border-radius: 12px; margin: 8px;
  display: flex; align-items: center; justify-content: center;
}
.drop-content {
  display: flex; flex-direction: column; align-items: center; gap: 12px;
  color: var(--accent); font-size: 16px; font-weight: 500;
}
.drop-fade-enter-active, .drop-fade-leave-active { transition: opacity 0.2s ease; }
.drop-fade-enter-from, .drop-fade-leave-to { opacity: 0; }

/* ====== 输入区域容器：为表情/附件菜单提供定位上下文 ====== */
.input-area { position: relative; flex-shrink: 0; }

/* ====== 空状态（Telegram Desktop 风格） ====== */
.chat-empty { flex: 1; display: flex; flex-direction: column; align-items: center; justify-content: center; gap: 12px; background: var(--bg-chat); padding: 40px; }
.empty-illustration { margin-bottom: 8px; opacity: 0.7; }
.empty-title { font-size: 18px; font-weight: 500; color: var(--text-secondary); margin: 0; }
.empty-hint { font-size: 13px; color: var(--text-tertiary); margin: 0; text-align: center; max-width: 300px; line-height: 1.5; }

/* ====== 通讯录占位视图（Telegram 风格） ====== */
.contacts-placeholder { flex: 1; display: flex; align-items: center; justify-content: center; background: var(--bg-chat); }
.contacts-placeholder-inner { display: flex; flex-direction: column; align-items: center; gap: 8px; padding: 40px; }
.contacts-placeholder-avatar {
  width: 80px; height: 80px; border-radius: 50%;
  display: flex; align-items: center; justify-content: center;
  color: #fff; font-size: 32px; font-weight: 600;
  margin-bottom: 8px;
}
.contacts-placeholder-name { font-size: 18px; font-weight: 600; color: var(--text-primary); margin: 0; }
.contacts-placeholder-username { font-size: 14px; color: var(--text-secondary); margin: 0; }
.contacts-placeholder-hint { font-size: 13px; color: var(--text-tertiary); margin-top: 16px; }

/* ====== 附件菜单 ====== */
.attach-menu {
  position: absolute; bottom: 100%; left: 12px;
  background: var(--bg-menu); border-radius: 10px; box-shadow: var(--shadow-lg);
  padding: 6px 0; min-width: 120px; margin-bottom: 4px; z-index: 50;
}
.attach-item { display: flex; align-items: center; gap: 10px; padding: 10px 16px; cursor: pointer; font-size: 14px; color: var(--text-primary); }
.attach-item:hover { background: var(--bg-hover); }

/* ====== "正在输入"指示器 ====== */
.typing-hint { display: flex; align-items: center; gap: 6px; padding: 4px 16px 8px; font-size: 14px; color: var(--text-secondary); font-style: italic; }
.typing-dots { display: flex; gap: 3px; }
.typing-dots .dot { width: 4px; height: 4px; border-radius: 50%; background: var(--text-secondary); animation: typingBounce 1.4s ease-in-out infinite; }
.typing-dots .dot:nth-child(1) { animation-delay: 0s; }
.typing-dots .dot:nth-child(2) { animation-delay: 0.2s; }
.typing-dots .dot:nth-child(3) { animation-delay: 0.4s; }
@keyframes typingBounce { 0%, 80%, 100% { transform: scale(0); } 40% { transform: scale(1); } }

/* ====== 右键菜单项 ====== */
.ctx-item { display: flex; align-items: center; gap: 10px; padding: 8px 16px; font-size: 14px; cursor: pointer; color: var(--text-primary); }
.ctx-item:hover { background: var(--bg-hover); }
.ctx-icon { flex-shrink: 0; color: var(--text-secondary); }
.ctx-danger { color: var(--text-danger); font-weight: 500; }
</style>
