<template>
  <transition name="slide">
    <aside v-if="visible" class="search-panel" @click.stop>
      <div class="search-panel-header">
        <span class="search-panel-title">搜索消息</span>
        <button class="panel-close" @click="emit('close')">
          <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><line x1="18" y1="6" x2="6" y2="18" /><line x1="6" y1="6" x2="18" y2="18" /></svg>
        </button>
      </div>

      <div class="search-input-wrap">
        <svg class="search-icon" width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><circle cx="11" cy="11" r="8" /><line x1="21" y1="21" x2="16.65" y2="16.65" /></svg>
        <input
          ref="searchInputRef"
          v-model="keyword"
          type="text"
          class="search-input"
          placeholder="搜索消息内容..."
          @keyup.enter="handleSearch"
          @input="onInputChange"
        />
        <button v-if="keyword" class="clear-btn" @click="clearSearch">
          <svg width="14" height="14" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><line x1="18" y1="6" x2="6" y2="18" /><line x1="6" y1="6" x2="18" y2="18" /></svg>
        </button>
      </div>

      <!-- 搜索结果 -->
      <div class="search-results">
        <div v-if="searching" class="search-loading">
          <svg class="spinner" width="20" height="20" viewBox="0 0 24 24" fill="none">
            <circle cx="12" cy="12" r="10" stroke="currentColor" stroke-width="3" stroke-linecap="round" opacity="0.25" />
            <path d="M12 2a10 10 0 0 1 10 10" stroke="currentColor" stroke-width="3" stroke-linecap="round" />
          </svg>
          <span>搜索中...</span>
        </div>

        <div v-else-if="searched && results.length === 0" class="search-empty">
          未找到相关消息
        </div>

        <div v-else-if="results.length > 0" class="result-list">
          <div
            v-for="msg in results"
            :key="msg.id ?? msg.msgId"
            class="result-item"
            @click="emit('jumpTo', msg)"
          >
            <div class="result-avatar" :style="{ background: getAvatarColor(msg.senderId) }">
              {{ getSenderInitial(msg) }}
            </div>
            <div class="result-content">
              <div class="result-sender">{{ getSenderName(msg) }}</div>
              <div class="result-text" v-html="highlightKeyword(msg.content)"></div>
              <div class="result-time">{{ formatTime(msg) }}</div>
            </div>
          </div>
        </div>

        <!-- 搜索历史 -->
        <div v-else-if="searchHistory.length > 0" class="search-history">
          <div class="history-header">
            <span class="history-title">搜索历史</span>
            <button class="history-clear" @click="clearHistory">清除</button>
          </div>
          <div
            v-for="item in searchHistory"
            :key="item"
            class="history-item"
            @click="keyword = item; handleSearch()"
          >
            <svg width="14" height="14" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" style="opacity:0.4;flex-shrink:0"><circle cx="12" cy="12" r="10" /><polyline points="12 6 12 12 16 14" /></svg>
            <span>{{ item }}</span>
          </div>
        </div>
      </div>
    </aside>
  </transition>
</template>

<script setup lang="ts">
import { ref, nextTick, watch, onUnmounted } from 'vue'
import { searchMessages } from '@/api/chat'
import { naiveMessage } from '@/composables/useNaiveDiscrete'
import type { ChatMessage } from '@/types'

const props = defineProps<{
  visible: boolean
  roomId?: string
  senderNames: Map<string, string>
  myUserId: string
  myNickname: string
}>()

const emit = defineEmits<{
  close: []
  jumpTo: [msg: ChatMessage]
}>()

const AVATAR_COLORS = ['#E17076','#7BC862','#EE7E6D','#6EC9CB','#65AADD','#A695E7','#EE7EAE','#6EC9CB','#FAA774','#7BC862']

const searchInputRef = ref<HTMLInputElement>()
const keyword = ref('')
const results = ref<ChatMessage[]>([])
const searching = ref(false)
const searched = ref(false)
const searchHistory = ref<string[]>(() => {
  try { return JSON.parse(localStorage.getItem('im_search_history') ?? '[]') } catch { return [] }
})

watch(() => props.visible, (val) => {
  if (val) {
    // 每次打开搜索面板时重置搜索状态
    keyword.value = ''
    results.value = []
    searched.value = false
    nextTick(() => { searchInputRef.value?.focus() })
  }
})

// 切换聊天框时重置搜索内容
watch(() => props.roomId, () => {
  keyword.value = ''
  results.value = []
  searched.value = false
})

// 组件卸载时清理定时器
onUnmounted(() => {
  if (debounceTimer) {
    clearTimeout(debounceTimer)
    debounceTimer = null
  }
})

function getAvatarColor(id: string | number): string {
  return AVATAR_COLORS[Math.abs(Number(id)) % AVATAR_COLORS.length]
}

function getSenderName(msg: ChatMessage): string {
  if (String(msg.senderId) === props.myUserId) return props.myNickname || '我'
  return props.senderNames.get(String(msg.senderId)) ?? `用户${msg.senderId}`
}

function getSenderInitial(msg: ChatMessage): string {
  const name = getSenderName(msg)
  return name.charAt(0).toUpperCase()
}

function formatTime(msg: ChatMessage): string {
  const ts = msg.timestamp ?? (msg.createdAt ? new Date(msg.createdAt).getTime() : NaN)
  if (isNaN(ts)) return ''
  const date = new Date(ts)
  const now = new Date()
  const time = date.toLocaleTimeString('zh-CN', { hour: '2-digit', minute: '2-digit' })
  if (date.toDateString() === now.toDateString()) return `今天 ${time}`
  return `${date.getMonth() + 1}/${date.getDate()} ${time}`
}

function highlightKeyword(text: string): string {
  if (!keyword.value.trim()) return escapeHtml(text)
  const escaped = escapeRegExp(keyword.value.trim())
  const regex = new RegExp(`(${escaped})`, 'gi')
  return escapeHtml(text).replace(regex, '<mark>$1</mark>')
}

function escapeHtml(str: string): string {
  return str
    .replace(/&/g, '&amp;')
    .replace(/</g, '&lt;')
    .replace(/>/g, '&gt;')
    .replace(/"/g, '&quot;')
    .replace(/'/g, '&#x27;')
}

function escapeRegExp(str: string): string {
  return str.replace(/[.*+?^${}()|[\]\\]/g, '\\$&')
}

let debounceTimer: ReturnType<typeof setTimeout> | null = null

function onInputChange(): void {
  if (debounceTimer) clearTimeout(debounceTimer)
  if (!keyword.value.trim()) {
    results.value = []
    searched.value = false
    return
  }
  debounceTimer = setTimeout(() => { handleSearch() }, 500)
}

async function handleSearch(): Promise<void> {
  const kw = keyword.value.trim()
  if (!kw) return
  searching.value = true
  searched.value = false
  try {
    const res = await searchMessages(kw, props.roomId)
    const list = res.data?.data
    if (Array.isArray(list)) {
      results.value = list
    } else {
      // 响应格式异常（可能是拦截器已解包）
      console.warn('[MessageSearch] 非预期的响应结构:', res.data)
      results.value = Array.isArray(res.data) ? res.data : []
    }
    searched.value = true
    try { addToHistory(kw) } catch { /* localStorage 写入失败不影响搜索结果 */ }
  } catch (err) {
    console.error('[MessageSearch] 搜索请求失败:', err)
    naiveMessage.error('搜索失败，请重试')
    results.value = []
    searched.value = true
  } finally {
    searching.value = false
  }
}

function addToHistory(kw: string): void {
  const history = searchHistory.value.filter(h => h !== kw)
  history.unshift(kw)
  searchHistory.value = history.slice(0, 10)
  localStorage.setItem('im_search_history', JSON.stringify(searchHistory.value))
}

function clearSearch(): void {
  keyword.value = ''
  results.value = []
  searched.value = false
  searchInputRef.value?.focus()
}

function clearHistory(): void {
  searchHistory.value = []
  localStorage.removeItem('im_search_history')
}
</script>

<style scoped>
.search-panel {
  width: 360px;
  height: 100%;
  background: var(--bg-primary);
  display: flex;
  flex-direction: column;
  border-left: 1px solid var(--border-color);
  flex-shrink: 0;
}

.slide-enter-active,
.slide-leave-active {
  transition: width 0.25s ease, opacity 0.25s ease;
  overflow: hidden;
}
.slide-enter-from,
.slide-leave-to {
  width: 0;
  opacity: 0;
}

.search-panel-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 14px 16px;
  border-bottom: 1px solid var(--border-color);
}
.search-panel-title {
  font-size: 15px;
  font-weight: 600;
}
.panel-close {
  display: flex;
  align-items: center;
  justify-content: center;
  width: 32px;
  height: 32px;
  border: none;
  background: transparent;
  border-radius: 50%;
  color: var(--text-secondary);
  cursor: pointer;
}
.panel-close:hover {
  background: var(--bg-secondary);
}

.search-input-wrap {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 12px 16px;
  border-bottom: 1px solid var(--border-light);
  position: relative;
}
.search-icon {
  position: absolute;
  left: 28px;
  color: var(--text-secondary);
  pointer-events: none;
}
.search-input {
  flex: 1;
  height: 36px;
  border: none;
  border-radius: 18px;
  background: var(--bg-input);
  padding: 0 32px 0 34px;
  font-size: 14px;
  color: var(--text-primary);
  outline: none;
  font-family: inherit;
}
.search-input::placeholder { color: var(--text-secondary); }
.search-input:focus { background: var(--bg-input-focus); box-shadow: 0 0 0 2px var(--input-focus-ring); }
.clear-btn {
  position: absolute;
  right: 28px;
  display: flex;
  align-items: center;
  justify-content: center;
  border: none;
  background: transparent;
  color: var(--text-secondary);
  cursor: pointer;
  padding: 4px;
  border-radius: 50%;
}
.clear-btn:hover { background: var(--bg-secondary); }

.search-results {
  flex: 1;
  overflow-y: auto;
}

.search-loading {
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 8px;
  padding: 40px 0;
  color: var(--text-secondary);
  font-size: 14px;
}
.spinner { animation: spin 0.8s linear infinite; }
@keyframes spin { from { transform: rotate(0deg); } to { transform: rotate(360deg); } }

.search-empty {
  text-align: center;
  padding: 40px 0;
  color: var(--text-secondary);
  font-size: 14px;
}

.result-list { padding: 4px 0; }
.result-item {
  display: flex;
  align-items: flex-start;
  gap: 10px;
  padding: 10px 16px;
  cursor: pointer;
  transition: background 0.12s;
}
.result-item:hover { background: var(--bg-hover); }
.result-avatar {
  width: 36px;
  height: 36px;
  border-radius: 50%;
  display: flex;
  align-items: center;
  justify-content: center;
  color: #fff;
  font-size: 14px;
  font-weight: 600;
  flex-shrink: 0;
}
.result-content { flex: 1; min-width: 0; }
.result-sender {
  font-size: 13px;
  font-weight: 500;
  color: var(--text-primary);
}
.result-text {
  font-size: 14px;
  color: var(--text-primary);
  margin-top: 2px;
  line-height: 1.4;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.result-text :deep(mark) {
  background: rgba(42, 171, 238, 0.25);
  color: var(--accent);
  padding: 0 2px;
  border-radius: 2px;
}
.result-time {
  font-size: 12px;
  color: var(--text-tertiary);
  margin-top: 2px;
}

/* 搜索历史 */
.search-history { padding: 8px 0; }
.history-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 6px 16px;
}
.history-title {
  font-size: 13px;
  font-weight: 600;
  color: var(--text-secondary);
}
.history-clear {
  border: none;
  background: none;
  color: var(--text-secondary);
  font-size: 12px;
  cursor: pointer;
}
.history-clear:hover { color: var(--accent); }
.history-item {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 8px 16px;
  cursor: pointer;
  font-size: 14px;
  color: var(--text-primary);
  transition: background 0.12s;
}
.history-item:hover { background: var(--bg-hover); }
</style>
