<template>
  <!--
    MessageBubble - 消息气泡渲染组件
    角色定位：IM 系统中消息展示的最小渲染单元，负责将一条 ChatMessage 数据转换为可视化的气泡 UI。

    渲染策略：
      - 一条消息可能有多种状态：正常显示、已撤回、递归引用转发，通过顶层的条件分支切换
      - 消息类型（msgType）决定气泡内部布局：0=文本、1=图片、2=文件、3=语音、4=视频
      - 连续消息（consecutive）时隐藏头像和发送者名字，模拟 Telegram 的消息聚合风格
      - 自己发送的消息靠右对齐（flex-direction: row-reverse），对方消息靠左对齐，这是 IM 通用惯例
  -->

  <!-- ====== 系统消息（加入/离开/转让等群通知） ====== -->
  <div v-if="msg.msgType === -1" class="system-message">
    {{ msg.content }}
  </div>

  <!-- ====== 撤回状态 ====== -->
  <!-- 消息被撤回后不再显示原始内容，用居中的斜体提示文字替代，符合 Telegram/微信等主流 IM 的交互惯例 -->
  <div v-else-if="isRecalled" class="recall-hint">
    {{ isSelf ? '你' : senderName }} 撤回了一条消息
  </div>

  <!-- ====== 正常消息渲染 ====== -->
  <div v-else :class="['message-row', { 'message-self': isSelf, 'message-consecutive': consecutive }]">
    <!-- ====== 对方头像（左侧） ====== -->
    <div v-if="!isSelf" class="message-avatar">
      <div v-if="!consecutive" class="avatar" :style="{ background: avatarColor }">{{ initial }}</div>
    </div>

    <div class="message-body">
      <!-- ====== 群聊发送者名称 ====== -->
      <div v-if="!isSelf && !consecutive && showSender" class="message-sender" :style="{ color: senderColor }">
        {{ senderName }}
      </div>

      <!-- 气泡外层容器 -->
      <div class="message-bubble-wrap" @contextmenu.prevent="emit('contextmenu', $event, msg)">
        <!-- ====== 悬浮操作栏 ====== -->
        <div class="msg-hover-actions">
          <button class="msg-action-btn" title="回复" @click.stop="emitReply">
            <svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><polyline points="9 17 4 12 9 7"/><path d="M20 18v-2a4 4 0 0 0-4-4H4"/></svg>
          </button>
          <button class="msg-action-btn" title="复制" @click.stop="handleCopy">
            <svg width="15" height="15" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><rect x="9" y="9" width="13" height="13" rx="2"/><path d="M5 15H4a2 2 0 0 1-2-2V4a2 2 0 0 1 2-2h9a2 2 0 0 1 2 2v1"/></svg>
          </button>
        </div>

        <!-- ====== 回复引用块 ====== -->
        <div v-if="replyContent" class="reply-quote" @click.stop="emitReply">
          <div class="reply-quote-line"></div>
          <div class="reply-quote-body">
            <span class="reply-quote-name">{{ replyContent.senderName }}</span>
            <span class="reply-quote-text">{{ replyPreviewText }}</span>
          </div>
        </div>

        <!-- ====== 转发标记 ====== -->
        <div v-if="msg.forwarded" class="forward-tag">
          <svg width="12" height="12" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><polyline points="15 17 20 12 15 7"/><path d="M4 20v-7a4 4 0 0 1 4-4h12"/></svg>
          <span>转发{{ msg.forwardFrom ? ` · 来自 ${msg.forwardFrom}` : '' }}</span>
        </div>

        <!-- ====== 邀请卡片（Telegram Desktop 风格，嵌入正常消息流） ====== -->
        <div v-if="isInviteCard" class="message-bubble invite-card-bubble">
          <div class="invite-card">
            <div class="invite-card-header">
              <div class="invite-card-icon">
                <svg width="24" height="24" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.5">
                  <path d="M17 21v-2a4 4 0 0 0-4-4H5a4 4 0 0 0-4 4v2"/><circle cx="9" cy="7" r="4"/>
                  <path d="M23 21v-2a4 4 0 0 0-3-3.87"/><path d="M16 3.13a4 4 0 0 1 0 7.75"/>
                </svg>
              </div>
              <div class="invite-card-body">
                <div class="invite-card-title">{{ inviteInfo.groupName }}</div>
                <div class="invite-card-meta">{{ inviteInfo.memberCount }} 名成员</div>
              </div>
            </div>
            <div class="invite-card-footer">
              <template v-if="inviteDetail?.expired">
                <span class="invite-card-status expired">
                  <svg width="14" height="14" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><circle cx="12" cy="12" r="10"/><polyline points="12 6 12 12 16 14"/></svg>
                  链接已过期
                </span>
              </template>
              <template v-else-if="inviteDetail?.revoked">
                <span class="invite-card-status revoked">
                  <svg width="14" height="14" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><circle cx="12" cy="12" r="10"/><line x1="15" y1="9" x2="9" y2="15"/><line x1="9" y1="9" x2="15" y2="15"/></svg>
                  链接已撤销
                </span>
              </template>
              <template v-else-if="inviteState === 'member' || inviteState === 'joined'">
                <span class="invite-card-status joined">
                  <svg width="14" height="14" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.5"><polyline points="20 6 9 17 4 12"/></svg>
                  已是群成员
                </span>
              </template>
              <template v-else-if="inviteState === 'success'">
                <span class="invite-card-status joined">
                  <svg width="14" height="14" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.5"><polyline points="20 6 9 17 4 12"/></svg>
                  已加入
                </span>
              </template>
              <template v-else>
                <button class="invite-join-btn" :disabled="inviteLoading" @click.stop="handleInviteJoin">
                  {{ inviteLoading ? '加入中...' : '加入群聊' }}
                </button>
              </template>
            </div>
            <div v-if="inviteDetail?.expireAt && !inviteDetail.expired && inviteState === 'join'" class="invite-card-expire">
              链接有效期至 {{ formatExpireTime(inviteDetail.expireAt) }}
            </div>
            <div v-if="inviteState === 'error'" class="invite-card-error">{{ inviteError }}</div>
          </div>
          <span class="message-meta">
            <svg v-if="isSending" class="msg-status-icon sending" width="14" height="14" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><circle cx="12" cy="12" r="10"/><polyline points="12 6 12 12 16 14"/></svg>
            <svg v-else-if="isSelf" class="msg-status-icon check" width="14" height="14" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.5" stroke-linecap="round" stroke-linejoin="round"><polyline points="20 6 9 17 4 12"/></svg>
            <span class="message-time-inline">{{ formattedTime }}</span>
          </span>
        </div>

        <!-- ====== 文本消息（msgType=0） ====== -->
        <div v-else-if="msgType === 0" class="message-bubble">
          <span class="message-text" v-html="renderContent"></span>
          <span v-if="msg.editedAt" class="edited-tag">已编辑</span>
          <span class="message-meta">
            <svg v-if="isSending" class="msg-status-icon sending" width="14" height="14" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><circle cx="12" cy="12" r="10"/><polyline points="12 6 12 12 16 14"/></svg>
            <svg v-else-if="isSelf" class="msg-status-icon check" width="14" height="14" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.5" stroke-linecap="round" stroke-linejoin="round"><polyline points="20 6 9 17 4 12"/></svg>
            <span class="message-time-inline">{{ formattedTime }}</span>
          </span>
        </div>

        <!-- ====== 图片消息（msgType=1） ====== -->
        <!-- 图片气泡：无边距，图片撑满气泡，时间以半透明覆盖层显示在右下角 -->
        <div v-else-if="msgType === 1" class="message-bubble bubble-image" @click="emit('preview-image', mediaUrl)">
          <img v-if="mediaUrl" :src="mediaUrl" class="bubble-image-img" loading="lazy" />
          <div class="bubble-image-overlay">
            <span class="message-time-inline img-time">{{ formattedTime }}</span>
          </div>
        </div>

        <!-- ====== 文件消息（msgType=2） ====== -->
        <!-- 文件气泡：左侧文件类型图标（圆形容器），中间文件名+大小，右侧下载图标 -->
        <div v-else-if="msgType === 2" class="message-bubble bubble-file" @click="downloadFile">
          <div class="file-icon" :style="{ background: fileIconColor }">{{ fileExt }}</div>
          <div class="file-info">
            <div class="file-name">{{ mediaFileName }}</div>
            <div class="file-size">{{ formatFileSize(mediaFileSize) }}</div>
          </div>
          <!-- 下载图标，点击触发浏览器默认下载行为 -->
          <div class="file-download-icon">
            <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><path d="M21 15v4a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2v-4"/><polyline points="7 10 12 15 17 10"/><line x1="12" y1="15" x2="12" y2="3"/></svg>
          </div>
          <span class="message-meta">
            <svg v-if="isSelf" class="msg-status-icon check" width="14" height="14" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.5" stroke-linecap="round" stroke-linejoin="round"><polyline points="20 6 9 17 4 12"/></svg>
            <span class="message-time-inline">{{ formattedTime }}</span>
          </span>
        </div>

        <!-- ====== 语音消息（msgType=3） ====== -->
        <!-- 语音气泡布局：播放按钮 + CSS 模拟的波形图 + 时长 + 隐藏的 audio 元素 -->
        <!-- 波形图使用 28 根竖条模拟，played 条数根据 currentTime/duration 比例动态计算 -->
        <div v-else-if="msgType === 3" class="message-bubble bubble-voice" @click="toggleVoicePlay">
          <div class="voice-play-btn">
            <svg v-if="!voicePlaying" width="12" height="14" viewBox="0 0 24 24" fill="white"><polygon points="5 3 19 12 5 21 5 3"/></svg>
            <svg v-else width="12" height="14" viewBox="0 0 24 24" fill="white"><rect x="6" y="4" width="4" height="16"/><rect x="14" y="4" width="4" height="16"/></svg>
          </div>
          <!-- 28 根波形条，每根的高度取自预定义的 waveHeights 数组，产生不规则的自然波形效果 -->
          <div class="voice-waveform">
            <div v-for="(_, i) in 28" :key="i" class="wave-bar"
              :class="{ played: i < voicePlayedBars }"
              :style="{ height: waveHeights[i % waveHeights.length] + 'px' }">
            </div>
          </div>
          <!-- 显示当前播放进度或总时长 -->
          <span class="voice-duration">{{ formatVoiceTime(voicePlaying ? voiceCurrentTime : mediaDuration) }}"</span>
          <span class="message-meta">
            <svg v-if="isSelf" class="msg-status-icon check" width="14" height="14" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.5" stroke-linecap="round" stroke-linejoin="round"><polyline points="20 6 9 17 4 12"/></svg>
            <span class="message-time-inline">{{ formattedTime }}</span>
          </span>
          <!-- audio 元素绝对定位隐藏，仅用于驱动播放事件和时间更新 -->
          <audio ref="audioRef" :src="mediaUrl" preload="metadata" playsinline
            @timeupdate="onVoiceTimeUpdate" @ended="onVoiceEnded" @loadedmetadata="onVoiceLoaded" @error="onVoiceError" />
        </div>

        <!-- ====== 视频消息（msgType=4） ====== -->
        <!-- 视频气泡：video 元素 + 中央播放按钮遮罩 + 全屏按钮 + 底部时长覆盖层 -->
        <!-- 未播放时显示中央播放按钮遮罩，播放后遮罩消失，露出 video 原生控制 -->
        <div v-else-if="msgType === 4" class="message-bubble bubble-video">
          <video v-if="mediaUrl" ref="videoElRef" :src="mediaUrl" class="bubble-video-el"
            preload="metadata" playsinline
            @loadedmetadata="onVideoMeta" @play="videoPlaying = true" @pause="videoPlaying = false" @ended="videoPlaying = false"
            @click.stop="toggleVideoPlay" />
          <!-- 中央播放按钮：仅在未播放时显示，点击后 video 开始播放并隐藏遮罩 -->
          <div v-if="!videoPlaying" class="video-overlay-center" @click.stop="toggleVideoPlay">
            <div class="video-play-btn-lg">
              <svg width="26" height="26" viewBox="0 0 24 24" fill="white"><polygon points="6 3 20 12 6 21 6 3"/></svg>
            </div>
          </div>
          <!-- 右上角全屏按钮：触发父组件的 play-video 事件，弹出独立全屏播放器 -->
          <button class="video-fullscreen-btn" @click.stop="emit('play-video', mediaUrl)">
            <svg width="15" height="15" viewBox="0 0 24 24" fill="none" stroke="white" stroke-width="2"><polyline points="15 3 21 3 21 9"/><polyline points="9 21 3 21 3 15"/><line x1="21" y1="3" x2="14" y2="10"/><line x1="3" y1="21" x2="10" y2="14"/></svg>
          </button>
          <!-- 底部信息栏：视频时长 + 消息发送时间 -->
          <div class="bubble-video-footer">
            <span class="video-duration">{{ videoDurLabel }}</span>
            <span class="message-time-inline img-time">{{ formattedTime }}</span>
          </div>
        </div>
      </div>
    </div>

    <!-- ====== 自己头像（右侧） ====== -->
    <!-- 自己发送的消息，头像显示在右侧 -->
    <div v-if="isSelf" class="message-avatar">
      <div v-if="!consecutive" class="avatar" :style="{ background: avatarColor }">{{ selfInitial }}</div>
    </div>
  </div>
</template>

<script setup lang="ts">
/**
 * MessageBubble - 消息气泡渲染组件（script 逻辑层）
 *
 * 职责边界：
 *   - 纯展示组件：接收一条 ChatMessage + 上下文信息（isSelf, consecutive, replyContent 等），输出对应 UI
 *   - 语音播放状态完全由组件内部管理，不依赖全局 store
 *   - 视频播放状态在内联 video 元素和父组件全屏播放器之间分离：内联 video 管气泡内播放，全屏按钮通知父组件
 *
 * 设计决策：
 *   - 使用 computed 解析 mediaData（JSON.parse(msg.content)），因为多媒体消息的 content 字段存储的是 JSON 字符串
 *   - 图片使用 loading="lazy" 延迟加载，减少页面初始渲染压力
 *   - 文件下载通过动态创建 <a> 标签触发，无需引入第三方下载库
 *   - @提及 渲染使用字符串替换插入 <span>，经 v-html 渲染，后端已做 HTML 转义保护
 */
import { computed, ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import type { ChatMessage, MediaContent } from '@/types'

const props = defineProps<{
  msg: ChatMessage
  isSelf: boolean
  consecutive: boolean
  showSender: boolean
  senderName: string
  senderColor: string
  avatarColor: string
  selfInitial: string
  isRecalled?: boolean
  replyContent?: { senderName: string; text: string } | null
}>()

const emit = defineEmits<{
  contextmenu: [event: MouseEvent, msg: ChatMessage]
  'preview-image': [url: string]
  'play-video': [url: string]
  reply: [msg: ChatMessage]
}>()

/** 头像首字母：取发送者名字的首字符大写，兜底使用 '?' */
const initial = computed(() => (props.senderName || '?').charAt(0).toUpperCase())

/** 回复引用预览文本：超过 40 字符截断并加省略号，防止引用块过长 */
const replyPreviewText = computed(() => {
  if (!props.replyContent?.text) return ''
  const t = props.replyContent.text
  return t.length > 40 ? t.slice(0, 40) + '...' : t
})

const msgType = computed(() => props.msg.msgType ?? 0)

// ====== 邀请卡片逻辑 ======
import { joinByInviteLink, getInviteLinkInfo } from '@/api/group'
import type { InviteLinkInfo } from '@/types'
const router = useRouter()

/** 从消息内容中解析邀请链接 token */
function parseInviteUrl(content: string): { token: string; groupName: string; memberCount: number } | null {
  const match = content.match(/\/join\/([a-zA-Z0-9]+)(?:\?|$)/)
  if (!match) return null
  const token = match[1]
  let groupName = '群聊'
  let memberCount = 0
  try {
    const url = new URL(content)
    groupName = url.searchParams.get('name') || groupName
    memberCount = parseInt(url.searchParams.get('count') || '0', 10) || 0
  } catch {}
  return { token, groupName, memberCount }
}

/** 本地持久化已加入 token（兼容旧逻辑） */
const joinedTokens = new Set<string>()
function isTokenJoined(token: string): boolean {
  if (joinedTokens.has(token)) return true
  try { return localStorage.getItem(`im_joined_${token}`) === '1' } catch { return false }
}
function markTokenJoined(token: string): void {
  joinedTokens.add(token)
  try { localStorage.setItem(`im_joined_${token}`, '1') } catch {}
}

const isInviteCard = computed(() => {
  return msgType.value === 0 && !!parseInviteUrl(props.msg.content)
})

const inviteInfo = computed(() => {
  return parseInviteUrl(props.msg.content) || { token: '', groupName: '未知群聊', memberCount: 0 }
})

/** 后端查询到的邀请链接详情 */
const inviteDetail = ref<InviteLinkInfo | null>(null)
const inviteState = ref<'join' | 'member' | 'joined' | 'success' | 'error'>('join')
const inviteLoading = ref(false)
const inviteError = ref('')

/** 从后端加载邀请链接详情，判断过期/撤销/已加入状态 */
async function loadInviteDetail(token: string): Promise<void> {
  try {
    const res = await getInviteLinkInfo(token)
    inviteDetail.value = res.data.data
    if (inviteDetail.value!.revoked) {
      inviteState.value = 'error'
      inviteError.value = '链接已撤销'
    } else if (inviteDetail.value!.expired) {
      inviteState.value = 'error'
      inviteError.value = '链接已过期'
    } else if (inviteDetail.value!.isMember) {
      inviteState.value = isTokenJoined(token) ? 'joined' : 'member'
    } else {
      inviteState.value = isTokenJoined(token) ? 'joined' : 'join'
    }
  } catch {
    // 后端查询失败时回退到本地状态判断
    inviteState.value = isTokenJoined(token) ? 'joined' : 'join'
  }
}

/** 消息变化时重置并重新查询卡片状态 */
watch(() => props.msg.msgId, () => {
  const token = inviteInfo.value.token
  inviteLoading.value = false
  inviteError.value = ''
  inviteDetail.value = null
  if (token) loadInviteDetail(token)
}, { immediate: true })

/** 格式化过期时间 */
function formatExpireTime(isoStr: string): string {
  try {
    return new Date(isoStr).toLocaleDateString('zh-CN', { month: '2-digit', day: '2-digit', hour: '2-digit', minute: '2-digit' })
  } catch { return isoStr }
}

async function handleInviteJoin(): Promise<void> {
  if (!inviteInfo.value.token || inviteLoading.value) return
  inviteLoading.value = true
  try {
    await joinByInviteLink(inviteInfo.value.token)
    markTokenJoined(inviteInfo.value.token)
    inviteState.value = 'success'
    setTimeout(() => router.push('/chat'), 1200)
  } catch (err: any) {
    const msg = err?.response?.data?.message || err?.message || ''
    if (msg.includes('已是') || msg.includes('已在') || msg.includes('already')) {
      markTokenJoined(inviteInfo.value.token)
      inviteState.value = 'joined'
    } else if (msg.includes('过期') || msg.includes('expired')) {
      inviteState.value = 'error'
      inviteError.value = '链接已过期'
    } else if (msg.includes('撤销') || msg.includes('revoked')) {
      inviteState.value = 'error'
      inviteError.value = '链接已撤销'
    } else {
      inviteState.value = 'error'
      inviteError.value = msg || '加入失败'
    }
  } finally {
    inviteLoading.value = false
  }
}

/**
 * 多媒体内容解析
 * 消息的 content 字段对非文本类型是 JSON 字符串：{ url, fileName, fileSize, duration }
 * 对文本消息返回 null，模板中通过 v-if 的 msgType 索引提前分流，不会调用此 computed
 */
const mediaData = computed<MediaContent | null>(() => {
  if (msgType.value === 0) return null
  try { return JSON.parse(props.msg.content) } catch { return null }
})

const mediaUrl = computed(() => mediaData.value?.url ?? '')
const mediaFileName = computed(() => mediaData.value?.fileName ?? '文件')
const mediaFileSize = computed(() => mediaData.value?.fileSize ?? 0)
const mediaDuration = computed(() => mediaData.value?.duration ?? 0)

/** 文件扩展名提取：取最后一个 '.' 后的内容转大写，最多 4 字符，用于文件类型图标文字 */
const fileExt = computed(() => {
  const n = mediaFileName.value
  if (!n.includes('.')) return 'FILE'
  return n.substring(n.lastIndexOf('.') + 1).toUpperCase().slice(0, 4)
})

/** 文件类型配色映射：不同文件类型用不同颜色区分，提高视觉辨识度 */
const FILE_COLORS: Record<string, string> = {
  PDF: '#EE7E6D', DOC: '#65AADD', DOCX: '#65AADD',
  XLS: '#6EC9CB', XLSX: '#6EC9CB', PPT: '#E17076', PPTX: '#E17076',
  ZIP: '#A695E7', RAR: '#A695E7',
}
const fileIconColor = computed(() => FILE_COLORS[fileExt.value] ?? '#A695E7')

/** 判断消息是否处于"发送中"状态：仅当是自己的消息且 status === 'sending' 时显示时钟图标 */
const isSending = computed(() => props.isSelf && props.msg.status === 'sending')

function emitReply(): void { emit('reply', props.msg) }
function handleCopy(): void {
  // 仅文本消息支持复制，通过 Clipboard API 写入
  if (msgType.value === 0) navigator.clipboard.writeText(props.msg.content)
}

/**
 * 渲染内容：将 @username 格式替换为带高亮 CSS 类名的 <span>
 * 为什么不使用更复杂的状态机解析：IM 场景中 @提及 的格式固定为 @xxx，正则替换足够
 */
const renderContent = computed(() => {
  return props.msg.content.replace(/@(\S+)/g, '<span class="mention-highlight">@$1</span>')
})

/** 格式化文件大小：B -> KB -> MB 三级递进，保留 1 位小数 */
function formatFileSize(bytes: number): string {
  if (bytes < 1024) return bytes + ' B'
  if (bytes < 1048576) return (bytes / 1024).toFixed(1) + ' KB'
  return (bytes / 1048576).toFixed(1) + ' MB'
}

/**
 * 格式化消息时间为 HH:MM
 * 使用 zh-CN locale 确保 AM/PM 格式一致
 */
const formattedTime = computed(() => {
  const ts = parseMsgTime(props.msg)
  if (isNaN(ts)) return ''
  return new Date(ts).toLocaleTimeString('zh-CN', { hour: '2-digit', minute: '2-digit' })
})

/**
 * 解析消息时间戳
 * 兼容多种后端返回格式：
 *   - timestamp: 数字（毫秒）或字符串数字
 *   - createdAt: ISO 字符串、或 [y,m,d,h,min,sec] 数组格式（Java LocalDateTime 序列化）
 */
function parseMsgTime(msg: ChatMessage): number {
  if (msg.timestamp) {
    const ts = typeof msg.timestamp === 'string' ? parseInt(msg.timestamp, 10) : msg.timestamp
    if (!isNaN(ts)) return ts
  }
  if (msg.createdAt) {
    if (typeof msg.createdAt === 'string') {
      const p = Date.parse(msg.createdAt)
      if (!isNaN(p)) return p
    }
    if (Array.isArray(msg.createdAt)) {
      const [y, mo, d, h = 0, min = 0, sec = 0] = msg.createdAt as number[]
      return new Date(y, mo - 1, d, h, min, sec).getTime()
    }
  }
  return NaN
}

// ====== 文件下载 ======
/** 通过动态创建 <a> 标签触发浏览器下载，避免打开新窗口或触发 CORS 问题 */
function downloadFile(): void {
  if (!mediaUrl.value) return
  const a = document.createElement('a')
  a.href = mediaUrl.value; a.download = mediaFileName.value
  a.style.display = 'none'; document.body.appendChild(a)
  a.click(); document.body.removeChild(a)
}

// ====== 语音播放控制 ======
const audioRef = ref<HTMLAudioElement>()
const voicePlaying = ref(false)
const voiceCurrentTime = ref(0)
const voiceLoadedDuration = ref(0)
/** 14 条预设波形高度，循环分配到 28 根波形条，模拟自然语音波形的不规则感 */
const waveHeights = [8, 14, 20, 12, 26, 10, 18, 6, 22, 8, 16, 4, 14, 10]

/**
 * 已播放的波形条数：根据 currentTime/duration 比例映射到 0~28
 * 播放结束后 voiceCurrentTime 重置为 0，波形条也归零
 */
const voicePlayedBars = computed(() => {
  if (!voicePlaying.value && voiceCurrentTime.value === 0) return 0
  const total = voiceLoadedDuration.value || mediaDuration.value || 1
  return Math.round((voiceCurrentTime.value / total) * 28)
})

function toggleVoicePlay(): void {
  const el = audioRef.value; if (!el) return
  // 播放失败时静默恢复状态，不弹出错误提示打断用户体验
  if (voicePlaying.value) { el.pause(); voicePlaying.value = false }
  else { el.play().catch(() => { voicePlaying.value = false }); voicePlaying.value = true }
}
function onVoiceTimeUpdate(): void { if (audioRef.value) voiceCurrentTime.value = audioRef.value.currentTime }
function onVoiceEnded(): void { voicePlaying.value = false; voiceCurrentTime.value = 0 }
function onVoiceLoaded(): void { if (audioRef.value && isFinite(audioRef.value.duration)) voiceLoadedDuration.value = audioRef.value.duration }
function onVoiceError(): void { voicePlaying.value = false }
/** 语音时长取整显示，如 15.7s -> 16" */
function formatVoiceTime(s: number): number { return Math.round(s) }

// ====== 视频播放控制 ======
const videoPlaying = ref(false)
const videoElRef = ref<HTMLVideoElement>()
const videoDurSec = ref(0)

function toggleVideoPlay(): void {
  const el = videoElRef.value; if (!el) return
  el.paused ? el.play() : el.pause()
}
function onVideoMeta(): void { if (videoElRef.value && isFinite(videoElRef.value.duration)) videoDurSec.value = Math.round(videoElRef.value.duration) }
/** 视频时长格式化为 M:SS，优先使用 HTMLVideoElement 的 duration，兜底使用 metaData 中的 duration */
const videoDurLabel = computed(() => {
  const d = videoDurSec.value || mediaDuration.value; if (!d) return '0:00'
  const m = Math.floor(d / 60), s = Math.floor(d % 60)
  return `${m}:${s.toString().padStart(2, '0')}`
})
</script>

<style scoped>
/* ====== 消息行 ====== */
/* 消息行是气泡 + 头像的水平布局容器，自己发送的行用 flex-direction: row-reverse 实现右对齐 */
.message-row { display: flex; align-items: flex-end; gap: 8px; margin-bottom: 2px; }
.message-row:not(.message-consecutive) { margin-top: 10px; }
.message-row.message-self { flex-direction: row-reverse; }

/* ====== 头像区域 ====== */
/* Telegram 风格：33px 圆形头像，首字符 + 彩色背景 */
.message-avatar { width: 33px; flex-shrink: 0; }
.avatar {
  width: 33px; height: 33px; border-radius: 50%;
  display: flex; align-items: center; justify-content: center;
  color: #fff; font-size: 13px; font-weight: 600; user-select: none;
}

.message-body { max-width: 72%; min-width: 0; }

/* ====== 发送者名称 ====== */
/* 群聊中显示在气泡上方，颜色由父组件根据 senderId 哈希分配，同一用户颜色一致 */
.message-sender {
  font-size: 12px; font-weight: 500; margin-bottom: 2px; padding-left: 4px;
}

/* 气泡外层容器：为悬浮操作栏提供相对定位参考 */
.message-bubble-wrap { display: inline-flex; position: relative; max-width: 100%; }

/* ====== 悬浮操作栏 ====== */
/* 默认 opacity:0 + translateY(4px)，hover 时滑入，pointer-events: none 防止遮挡下方元素 */
.msg-hover-actions {
  position: absolute; top: -34px; right: -4px; z-index: 5;
  display: flex; gap: 1px; background: var(--bg-menu); border-radius: 8px;
  box-shadow: 0 2px 12px rgba(0,0,0,0.12); padding: 3px;
  opacity: 0; pointer-events: none; transform: translateY(4px);
  transition: opacity 0.15s, transform 0.15s;
}
.message-row.message-self .msg-hover-actions { right: auto; left: -4px; }
.message-bubble-wrap:hover .msg-hover-actions { opacity: 1; pointer-events: auto; transform: translateY(0); }
.msg-action-btn {
  display: flex; align-items: center; justify-content: center;
  width: 30px; height: 30px; border: none; background: transparent;
  border-radius: 6px; color: var(--text-secondary); cursor: pointer;
  transition: all 0.12s;
}
.msg-action-btn:hover { background: var(--bg-hover); color: var(--accent); }

/* ====== 消息气泡通用样式 ====== */
.message-bubble {
  display: inline-flex; flex-wrap: wrap; align-items: flex-end; gap: 6px;
  padding: 5px 9px 4px; border-radius: 10px;
  background: var(--bg-bubble-other); word-break: break-word; line-height: 1.42;
  position: relative;
}
/* 连续消息气泡圆角策略：第一条保留"尾巴"尖角（border-top-left-radius=10px），后续收平 */
.message-row:not(.message-self) .message-bubble { border-top-left-radius: 2px; }
.message-row:not(.message-self):not(.message-consecutive) .message-bubble { border-top-left-radius: 10px; }
.message-row.message-self .message-bubble { background: var(--bg-bubble-self); border-top-right-radius: 2px; }
.message-row.message-self:not(.message-consecutive) .message-bubble { border-top-right-radius: 10px; }

.message-text { font-size: 15px; line-height: 1.42; }
.mention-highlight { color: var(--accent); font-weight: 500; }

/* ====== 消息元信息（时间 + 状态图标） ====== */
.message-meta { display: inline-flex; align-items: center; gap: 3px; flex-shrink: 0; margin-left: 6px; align-self: flex-end; }
.message-time-inline { font-size: 11px; color: var(--text-tertiary); white-space: nowrap; }
.message-row.message-self .message-time-inline { color: var(--text-time-self); }

/* 消息状态图标动画 */
.msg-status-icon.sending { animation: clockSpin 1.2s linear infinite; color: var(--text-tertiary); }
.msg-status-icon.check { color: var(--accent); }
@keyframes clockSpin { to { transform: rotate(360deg); } }

/* 已编辑标记 */
.edited-tag { font-size: 11px; color: var(--text-tertiary); margin-right: 2px; }

/* ====== 系统消息（Telegram 风格居中灰色文字） ====== */
.system-message {
  text-align: center;
  padding: 6px 16px;
  font-size: 13px;
  color: var(--text-tertiary);
  user-select: none;
}

/* ====== 邀请卡片（嵌入消息气泡，Telegram Desktop 风格） ====== */
.invite-card-bubble {
  padding: 6px 8px 4px !important;
}
.invite-card {
  display: flex;
  flex-direction: column;
  gap: 8px;
  min-width: 220px;
}
.invite-card-header {
  display: flex;
  align-items: center;
  gap: 10px;
}
.invite-card-icon {
  width: 40px;
  height: 40px;
  border-radius: 50%;
  background: var(--accent);
  color: #fff;
  display: flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
}
.invite-card-body { flex: 1; min-width: 0; }
.invite-card-title { font-size: 14px; font-weight: 600; color: var(--text-primary); line-height: 1.3; }
.invite-card-meta { font-size: 12px; color: var(--text-secondary); margin-top: 1px; }

.invite-card-footer {
  display: flex;
  align-items: center;
  gap: 8px;
  padding-top: 2px;
}
.invite-join-btn {
  padding: 6px 18px;
  border: none;
  border-radius: 8px;
  background: var(--accent);
  color: #fff;
  font-size: 13px;
  font-weight: 500;
  cursor: pointer;
  font-family: inherit;
  white-space: nowrap;
  transition: opacity 0.15s;
}
.invite-join-btn:hover:not(:disabled) { opacity: 0.85; }
.invite-join-btn:disabled { opacity: 0.5; cursor: not-allowed; }

.invite-card-status {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  font-size: 13px;
  font-weight: 500;
}
.invite-card-status.joined { color: var(--accent-green); }
.invite-card-status.expired { color: var(--text-secondary); }
.invite-card-status.revoked { color: var(--text-danger); }

.invite-card-expire {
  font-size: 11px;
  color: var(--text-tertiary);
}
.invite-card-error {
  font-size: 12px;
  color: var(--text-danger);
}

/* ====== 撤回提示 ====== */
.recall-hint { text-align: center; font-size: 13px; color: var(--text-secondary); font-style: italic; padding: 6px 0; }

/* ====== 回复引用样式 ====== */
.reply-quote {
  display: flex; gap: 8px; margin-bottom: 4px; padding: 5px 8px;
  border-radius: 6px; background: var(--bg-reply-quote); cursor: pointer;
  transition: background 0.12s;
}
.reply-quote:hover { background: rgba(0,0,0,0.06); }
.message-row.message-self .reply-quote { background: var(--bg-reply-quote-self); }
.message-row.message-self .reply-quote:hover { background: rgba(0,0,0,0.08); }
.reply-quote-line { width: 2px; border-radius: 1px; background: var(--accent); flex-shrink: 0; }
.reply-quote-body { display: flex; flex-direction: column; gap: 1px; min-width: 0; }
.reply-quote-name { font-size: 12px; font-weight: 600; color: var(--accent); }
.reply-quote-text { font-size: 12px; color: var(--text-secondary); white-space: nowrap; overflow: hidden; text-overflow: ellipsis; }

/* ====== 图片气泡 ====== */
.bubble-image { padding: 0 !important; overflow: hidden; cursor: pointer; border-radius: 8px !important; }
.bubble-image-img { display: block; max-width: 280px; max-height: 280px; object-fit: cover; }
.bubble-image-overlay { position: absolute; bottom: 5px; right: 6px; background: rgba(0,0,0,0.5); border-radius: 8px; padding: 2px 7px; }
.img-time { color: rgba(255,255,255,0.85) !important; }

/* ====== 文件气泡 ====== */
.bubble-file { display: flex; align-items: center; gap: 10px; cursor: pointer; }
.file-icon { width: 42px; height: 42px; border-radius: 50%; display: flex; align-items: center; justify-content: center; color: #fff; font-size: 11px; font-weight: 600; flex-shrink: 0; }
.file-info { flex: 1; min-width: 0; }
.file-name { font-size: 14px; font-weight: 500; white-space: nowrap; overflow: hidden; text-overflow: ellipsis; }
.file-size { font-size: 12px; color: var(--text-secondary); margin-top: 1px; }
.file-download-icon { flex-shrink: 0; color: var(--text-secondary); }

/* ====== 语音气泡 ====== */
.bubble-voice { display: flex; align-items: center; gap: 8px; cursor: pointer; }
.bubble-voice audio { position: absolute; width: 0; height: 0; opacity: 0; pointer-events: none; }
.voice-play-btn { width: 34px; height: 34px; border-radius: 50%; background: var(--accent); display: flex; align-items: center; justify-content: center; flex-shrink: 0; }
.message-row.message-self .voice-play-btn { background: var(--accent-green); }
.voice-waveform { display: flex; align-items: center; gap: 1.5px; height: 26px; }
.wave-bar { width: 2px; background: var(--voice-wave-unplayed); border-radius: 1px; transition: background 0.1s; }
.wave-bar.played { background: var(--voice-wave-played); }
.voice-duration { font-size: 12px; color: var(--text-secondary); flex-shrink: 0; min-width: 16px; text-align: right; }

/* ====== 视频气泡 ====== */
.bubble-video { padding: 0 !important; overflow: hidden; border-radius: 8px !important; background: #000; min-width: 200px; }
.bubble-video-el { display: block; max-width: 320px; max-height: 320px; object-fit: contain; cursor: pointer; }
.video-overlay-center { position: absolute; top: 50%; left: 50%; transform: translate(-50%, -50%); cursor: pointer; }
.video-play-btn-lg { width: 48px; height: 48px; border-radius: 50%; background: rgba(0,0,0,0.45); display: flex; align-items: center; justify-content: center; }
.video-play-btn-lg svg { margin-left: 2px; }
.video-fullscreen-btn { position: absolute; top: 5px; right: 5px; background: rgba(0,0,0,0.4); border: none; border-radius: 50%; width: 28px; height: 28px; display: flex; align-items: center; justify-content: center; cursor: pointer; opacity: 0.7; transition: opacity 0.12s; z-index: 2; }
.video-fullscreen-btn:hover { opacity: 1; }
.bubble-video-footer { position: absolute; bottom: 0; left: 0; right: 0; padding: 5px 7px; display: flex; align-items: center; justify-content: space-between; background: linear-gradient(transparent, rgba(0,0,0,0.5)); pointer-events: none; }
.video-duration { font-size: 12px; color: rgba(255,255,255,0.9); }

/* ====== 转发标记 ====== */
.forward-tag { display: flex; align-items: center; gap: 4px; font-size: 12px; color: var(--text-secondary); margin-bottom: 4px; padding: 2px 0; }
.forward-tag svg { flex-shrink: 0; }
</style>
