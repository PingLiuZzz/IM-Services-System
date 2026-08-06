<template>
  <!--
    ChatInput - 聊天输入组件
    角色定位：IM 系统的核心交互入口，负责文本输入、录音、附件触发和回复引用展示。
    设计思路：
      - 回复预览条和录音栏采用条件渲染，与正常输入模式互斥，避免 UI 拥挤
      - 录音使用 MediaRecorder API，采集完成后通过 voice 事件向上传递 Blob + 时长
      - 附件和表情按钮只负责抛出 toggle 事件，菜单的显隐由父组件 Chat.vue 统一管理
      - send/voice 按钮的显示互斥：有文字时显示发送按钮，无文字时显示麦克风按钮
  -->
  <div class="chat-input-area">
    <!-- ====== 回复预览条 ====== -->
    <!-- 当用户点击某条消息的"回复"按钮时显示，展示被引用消息的发送者和内容摘要 -->
    <div v-if="replyMsg" class="reply-bar">
      <div class="reply-bar-line"></div>
      <div class="reply-bar-content">
        <span class="reply-bar-name">{{ replySenderName }}</span>
        <span class="reply-bar-text">{{ replyPreview }}</span>
      </div>
      <!-- 取消回复：通知父组件清空 replyToMsg 引用 -->
      <button class="reply-bar-close" @click="emit('cancelReply')">
        <svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><line x1="18" y1="6" x2="6" y2="18" /><line x1="6" y1="6" x2="18" y2="18" /></svg>
      </button>
    </div>

    <!-- ====== 录音模式 ====== -->
    <!-- 录音模式下隐藏文本输入框，用独立的录音控制条替代，减少视觉干扰 -->
    <template v-if="isRecording">
      <div class="recording-bar">
        <!-- 左侧：录音脉冲指示灯 + 计时器 + 波形动画 -->
        <div class="rec-left">
          <!-- 红色脉冲圆点，模拟 Telegram 风格的录音指示 -->
          <div class="rec-dot"></div>
          <!-- 使用 tabular-nums 字体保证数字宽度固定，避免计时器产生布局抖动 -->
          <span class="rec-timer">{{ formatDuration(recElapsed) }}</span>
          <!-- CSS 动画驱动的假波形条，无需 JS 操作 DOM，性能优于实时音频分析 -->
          <div class="rec-waveform">
            <span v-for="i in 20" :key="i" class="wave-bar" :style="{ animationDelay: (i * 0.05) + 's' }"></span>
          </div>
        </div>
        <!-- 右侧操作按钮 -->
        <div class="rec-right">
          <button class="rec-btn rec-cancel-btn" title="取消" @click="handleCancelRecord">
            <svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><line x1="18" y1="6" x2="6" y2="18" /><line x1="6" y1="6" x2="18" y2="18" /></svg>
          </button>
          <button class="rec-btn rec-send-btn" title="发送语音" @click="handleSendRecord">
            <svg width="20" height="20" viewBox="0 0 24 24" fill="#2AABEE"><path d="M2.01 21L23 12 2.01 3 2 10l15 2-15 2z" /></svg>
          </button>
        </div>
      </div>
    </template>

    <!-- ====== 正常输入模式 ====== -->
    <template v-else>
      <!-- 附件按钮：点击后父组件弹出图片/视频/文件选择菜单 -->
      <button class="btn-icon btn-input-action" title="附件" @click.stop="emit('toggleAttach')">
        <svg width="22" height="22" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.5"><path d="M21.44 11.05l-9.19 9.19a6 6 0 01-8.49-8.49l9.19-9.19a4 4 0 015.66 5.66l-9.2 9.19a2 2 0 01-2.83-2.83l8.49-8.48"/></svg>
      </button>
      <!-- 表情按钮：点击后父组件弹出表情选择器 -->
      <button class="btn-icon btn-input-action" title="表情" @click.stop="emit('toggleEmoji')">
        <svg width="22" height="22" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.5"><circle cx="12" cy="12" r="10" /><path d="M8 14s1.5 2 4 2 4-2 4-2" /></svg>
      </button>
      <!-- 文本输入框：使用 textarea 而非 input 以支持多行，rows="1" 保证初始单行高度 -->
      <div class="input-field-wrap">
        <textarea ref="textareaRef" v-model="inputText" class="chat-textarea" placeholder="写消息..." rows="1" @keydown="emit('keydown', $event)" @input="emit('input', $event)"></textarea>
      </div>
      <!-- 有文本时显示发送按钮，无文本时显示麦克风按钮（二选一，互斥渲染） -->
      <button v-if="inputText.trim()" class="btn-send" :disabled="!connected" @click="emit('send')">
        <svg width="20" height="20" viewBox="0 0 24 24" fill="#2AABEE"><path d="M2.01 21L23 12 2.01 3 2 10l15 2-15 2z" /></svg>
      </button>
      <button v-else class="btn-send btn-voice" :disabled="!connected" @click="handleStartRecord">
        <svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.5"><path d="M12 1a3 3 0 00-3 3v8a3 3 0 006 0V4a3 3 0 00-3-3z"/><path d="M19 10v2a7 7 0 01-14 0v-2"/><line x1="12" y1="19" x2="12" y2="23"/></svg>
      </button>
    </template>
  </div>
</template>

<script setup lang="ts">
/**
 * ChatInput - 聊天输入组件（script 逻辑层）
 *
 * 职责边界：
 *   - 管理文本输入框的内容和高度
 *   - 管理录音的完整生命周期：申请权限 -> 采集 -> 计时 -> 取消/发送
 *   - 通过 defineExpose 暴露 getText/setText/focus 等方法供父组件 Chat.vue 调用
 *   - 所有业务逻辑（发送消息、附件上传、表情插入）由父组件 Chat.vue 处理
 *
 * 设计决策：
 *   - 录音使用 MediaRecorder API 而非 Web Audio API，因为只需采集 PCM/WebM 流文件，不需要实时频谱分析
 *   - 组件卸载时（onUnmounted）自动终止录音并释放 MediaStream，防止麦克风指示灯残留
 *   - 录音未达 1 秒不发送，避免误触产生无意义的超短语音
 */
import { ref, computed, onUnmounted } from 'vue'
import { naiveMessage } from '@/composables/useNaiveDiscrete'
import type { ChatMessage } from '@/types'

const props = defineProps<{
  connected: boolean
  replyMsg: ChatMessage | null
  replySenderName?: string
}>()

const emit = defineEmits<{
  send: []
  voice: [blob: Blob, duration: number]
  keydown: [event: KeyboardEvent]
  input: [event: Event]
  toggleAttach: []
  toggleEmoji: []
  cancelReply: []
}>()

/**
 * 回复预览文本：将引用消息内容截断到 50 字符以内
 * 使用 computed 而非内联表达式，避免模板过长且便于后续扩展（如多媒体消息的预览格式化）
 */
const replyPreview = computed(() => {
  if (!props.replyMsg) return ''
  const text = props.replyMsg.content
  return text.length > 50 ? text.slice(0, 50) + '...' : text
})

const textareaRef = ref<HTMLTextAreaElement>()
const inputText = ref('')

// ====== 录音引擎 ======
// WebRTC 标准规定的采样频率为 44.1kHz，以 16-bit 线性 PCM 编码的音频不会被压缩
/**
 * 录音状态管理
 * 设计说明：
 *   - isRecording 用 ref 而非 computed，因为录音状态完全由组件内部驱动
 *   - chunks 在开始录音时清空，在 ondataavailable 中累积，在 send/cancel 后清空
 *   - currentStream 保存对 MediaStream 的引用，用于 finishRecord 时统一关闭所有轨道
 */
const isRecording = ref(false)
const recElapsed = ref(0)
let mediaRecorder: MediaRecorder | null = null
let chunks: Blob[] = []
let recTimer: ReturnType<typeof setInterval> | null = null
let recStartTime = 0
let currentStream: MediaStream | null = null

/**
 * 开始录音
 * 交互流程：用户点击麦克风按钮 -> 请求麦克风权限 -> 创建 MediaRecorder -> 开始采集
 * 如果用户拒绝麦克风权限或浏览器不支持，捕获异常并给出友好提示
 */
async function handleStartRecord(): Promise<void> {
  try {
    const stream = await navigator.mediaDevices.getUserMedia({ audio: true })
    currentStream = stream
    mediaRecorder = new MediaRecorder(stream)
    chunks = []
    mediaRecorder.ondataavailable = (e) => { if (e.data.size > 0) chunks.push(e.data) }
    mediaRecorder.start()
    recStartTime = Date.now()
    recElapsed.value = 0
    isRecording.value = true
    // 每 500ms 更新一次计时器显示，500ms 间隔是精度和性能的平衡点
    recTimer = setInterval(() => {
      recElapsed.value = Math.round((Date.now() - recStartTime) / 1000)
    }, 500)
  } catch {
    naiveMessage.warning('无法访问麦克风，请检查浏览器权限')
  }
}

function handleSendRecord(): void {
  finishRecord(true)
}

function handleCancelRecord(): void {
  finishRecord(false)
}

/**
 * 结束录音（发送或取消）
 * 注意事项：
 *   - MediaRecorder 的 stop() 是异步的，数据在 onstop 回调中才完全可用
 *   - 取消时直接清空 chunks，不发 voice 事件
 *   - 最短录音时长 1 秒，防止误触
 */
function finishRecord(send: boolean): void {
  if (recTimer) { clearInterval(recTimer); recTimer = null }
  isRecording.value = false

  if (!mediaRecorder || mediaRecorder.state !== 'recording') return

  const stream = currentStream
  if (send) {
    const duration = Math.round((Date.now() - recStartTime) / 1000)
    // 不足 1 秒或未采集到任何数据，当作误触处理，静默放弃
    if (duration < 1 || chunks.length === 0) {
      mediaRecorder.stop()
      if (stream) stream.getTracks().forEach(t => t.stop())
      return
    }
    const recordedChunks = [...chunks]
    mediaRecorder.onstop = () => {
      if (stream) stream.getTracks().forEach(t => t.stop())
      const blob = new Blob(recordedChunks, { type: 'audio/webm' })
      emit('voice', blob, duration)
    }
    mediaRecorder.stop()
  } else {
    chunks = []
    mediaRecorder.onstop = () => {
      if (stream) stream.getTracks().forEach(t => t.stop())
    }
    mediaRecorder.stop()
  }
  currentStream = null
}

/** 格式化秒数为 M:SS 格式，用于录音计时器显示 */
function formatDuration(seconds: number): string {
  const m = Math.floor(seconds / 60)
  const s = seconds % 60
  return `${m}:${s.toString().padStart(2, '0')}`
}

/** 组件卸载时强制清理录音资源，防止 MediaStream 泄漏导致浏览器麦克风指示灯不灭 */
onUnmounted(() => { finishRecord(false) })

// ====== 公共方法（通过 defineExpose 暴露给父组件） ======
// 这些方法让父组件 Chat.vue 可以在发送后清空输入框、在表情插入后设置光标位置
function focus() { textareaRef.value?.focus() }
function getText() { return inputText.value }
function setText(text: string) { inputText.value = text }
function resetHeight() { if (textareaRef.value) textareaRef.value.style.height = 'auto' }

defineExpose({ textareaRef, inputText, focus, getText, setText, resetHeight })
</script>

<style scoped>
.chat-input-area {
  display: flex; align-items: flex-end; flex-wrap: wrap;
  background: var(--bg-primary); border-top: 1px solid var(--border-color);
  padding: 6px 8px; position: relative; gap: 2px;
}

/* ====== 回复预览条 ====== */
.reply-bar {
  display: flex; align-items: center; gap: 10px;
  width: 100%; padding: 8px 16px;
  background: var(--bg-secondary); border-bottom: 1px solid var(--border-light);
  position: relative;
}
.reply-bar-line {
  position: absolute; left: 16px; top: 6px; bottom: 6px;
  width: 2px; border-radius: 1px; background: var(--accent);
}
.reply-bar-content {
  flex: 1; min-width: 0; display: flex; flex-direction: column; gap: 2px; padding-left: 8px;
}
.reply-bar-name { font-size: 13px; font-weight: 600; color: var(--accent); }
.reply-bar-text { font-size: 13px; color: var(--text-secondary); white-space: nowrap; overflow: hidden; text-overflow: ellipsis; }
.reply-bar-close {
  display: flex; align-items: center; justify-content: center;
  width: 28px; height: 28px; border: none; background: transparent;
  border-radius: 50%; color: var(--text-secondary); cursor: pointer;
  flex-shrink: 0; transition: background 0.12s;
}
.reply-bar-close:hover { background: var(--bg-hover); color: var(--text-primary); }

.btn-input-action { flex-shrink: 0; }
.btn-icon {
  display: flex; align-items: center; justify-content: center;
  width: 40px; height: 40px; border: none; background: transparent;
  border-radius: 50%; color: var(--text-secondary); cursor: pointer;
  transition: all 0.12s; flex-shrink: 0;
}
.btn-icon:hover { background: var(--bg-secondary); color: var(--text-primary); }

.input-field-wrap { flex: 1; min-width: 0; padding: 0 2px; }
.chat-textarea {
  display: block; width: 100%; resize: none; border: none;
  border-radius: 22px; padding: 9px 16px; font-size: 15px;
  font-family: inherit; line-height: 1.42; color: var(--text-primary);
  background: var(--bg-input); outline: none;
  max-height: 120px; overflow-y: auto; box-sizing: border-box;
  transition: background 0.15s, box-shadow 0.15s;
}
.chat-textarea::placeholder { color: var(--text-secondary); }
.chat-textarea:focus { background: var(--bg-input-focus); box-shadow: 0 0 0 1px var(--accent); }

.btn-send {
  display: flex; align-items: center; justify-content: center;
  width: 42px; height: 42px; border: none; background: transparent;
  border-radius: 50%; color: var(--text-secondary); cursor: pointer;
  flex-shrink: 0; transition: all 0.12s;
}
.btn-send:hover:not(:disabled) { background: var(--bg-secondary); }
.btn-send:disabled { opacity: 0.35; cursor: not-allowed; }
.btn-voice { color: var(--text-secondary); }
.btn-voice:hover:not(:disabled) { color: var(--accent); background: rgba(42,171,238,0.08); }

/* ====== 录音模式工具栏 ====== */
.recording-bar {
  display: flex; align-items: center; justify-content: space-between;
  flex: 1; gap: 12px;
}
.rec-left {
  display: flex; align-items: center; gap: 10px; flex: 1; min-width: 0;
}
.rec-dot {
  width: 10px; height: 10px; border-radius: 50%; background: var(--text-danger);
  animation: recPulse 1s ease-in-out infinite; flex-shrink: 0;
}
@keyframes recPulse { 0%, 100% { opacity: 1; transform: scale(1); } 50% { opacity: 0.4; transform: scale(0.85); } }

.rec-timer {
  font-size: 15px; font-weight: 600; color: var(--text-danger); flex-shrink: 0;
  font-variant-numeric: tabular-nums; min-width: 32px;
}

.rec-waveform {
  display: flex; align-items: center; gap: 2px; flex: 1; min-width: 0; overflow: hidden;
}
.wave-bar {
  width: 3px; height: 16px; border-radius: 2px; background: var(--accent);
  animation: waveAnim 0.8s ease-in-out infinite alternate;
}
@keyframes waveAnim {
  0% { transform: scaleY(0.3); opacity: 0.4; }
  100% { transform: scaleY(1); opacity: 1; }
}

.rec-right {
  display: flex; align-items: center; gap: 4px; flex-shrink: 0;
}
.rec-btn {
  display: flex; align-items: center; justify-content: center;
  width: 40px; height: 40px; border: none; border-radius: 50%;
  cursor: pointer; transition: all 0.15s;
}
.rec-cancel-btn {
  background: transparent; color: var(--text-secondary);
}
.rec-cancel-btn:hover { background: rgba(245,108,108,0.12); color: var(--text-danger); }
.rec-send-btn {
  background: rgba(42,171,238,0.12);
}
.rec-send-btn:hover { background: rgba(42,171,238,0.25); }
</style>
