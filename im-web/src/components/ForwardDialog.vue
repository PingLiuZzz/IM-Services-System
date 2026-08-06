<template>
  <Teleport to="body">
    <Transition name="tg-dialog">
      <div v-if="visible" class="tg-overlay" @click.self="close">
        <div class="tg-modal">
          <div class="tg-modal-header">
            <span class="tg-modal-title">转发消息给...</span>
            <button class="tg-modal-close" @click="close">
              <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><line x1="18" y1="6" x2="6" y2="18"/><line x1="6" y1="6" x2="18" y2="18"/></svg>
            </button>
          </div>
          <div class="tg-modal-body">
            <div class="fw-search-row">
              <svg class="fw-search-icon" width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><circle cx="11" cy="11" r="7"/><line x1="16.5" y1="16.5" x2="21" y2="21"/></svg>
              <input v-model="query" type="text" class="fw-search-input" placeholder="搜索联系人或群聊..." />
            </div>
            <div class="fw-list">
              <div
                v-for="item in filteredItems"
                :key="item.id"
                class="fw-item"
                :class="{ selected: selectedIds.has(item.id) }"
                @click="toggleSelect(item.id)"
              >
                <div class="fw-item-avatar" :style="{ background: getAvatarColor(item.id) }">
                  {{ item.name.charAt(0).toUpperCase() }}
                </div>
                <div class="fw-item-info">
                  <span class="fw-item-name">{{ item.name }}</span>
                  <span class="fw-item-type">{{ item.roomType === 1 ? '群聊' : '私聊' }}</span>
                </div>
                <div class="fw-item-check" :class="{ checked: selectedIds.has(item.id) }">
                  <svg v-if="selectedIds.has(item.id)" width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="3"><polyline points="20 6 9 17 4 12"/></svg>
                </div>
              </div>
              <div v-if="filteredItems.length === 0" class="fw-empty">暂无会话</div>
            </div>
            <div class="fw-actions">
              <button class="fw-btn fw-btn-cancel" @click="close">取消</button>
              <button class="fw-btn fw-btn-send" :disabled="selectedIds.size === 0 || sending" @click="handleForward">
                {{ sending ? '转发中...' : `转发 (${selectedIds.size})` }}
              </button>
            </div>
          </div>
        </div>
      </div>
    </Transition>
  </Teleport>
</template>

<script setup lang="ts">
import { ref, computed, onMounted } from 'vue'
import { useChatStore } from '@/stores/useChatStore'
import { useFriendStore } from '@/stores/useFriendStore'
import { forwardMessage } from '@/api/chat'
import { useMessage } from 'naive-ui'

const props = defineProps<{
  msgId: string
  contentPreview?: string
}>()

const emit = defineEmits<{ close: []; forwarded: [] }>()

const message = useMessage()
const chatStore = useChatStore()
const friendStore = useFriendStore()
const visible = ref(false)
const query = ref('')
const selectedIds = ref<Set<string>>(new Set())
const sending = ref(false)

const AVATAR_COLORS = ['#E17076','#7BC862','#EE7E6D','#6EC9CB','#65AADD','#A695E7','#EE7EAE','#6EC9CB','#FAA774','#7BC862']

interface ForwardTarget {
  id: string
  name: string
  roomType: number
}

const friendNameMap = computed(() => {
  const map: Record<string, string> = {}
  for (const f of friendStore.friends) {
    map[String(f.friendId)] = f.remark || f.nickname
  }
  return map
})

const items = computed<ForwardTarget[]>(() =>
  chatStore.conversations
    .filter(c => c.roomType === 1 || c.roomType === 2)
    .map(c => {
      let displayName = c.name
      if (c.roomType === 2 && c.friendId) {
        displayName = friendNameMap.value[String(c.friendId)] || c.cachedName || c.name
      }
      return { id: c.id, name: displayName, roomType: c.roomType }
    })
)

onMounted(() => {
  // 触发入场动画
  requestAnimationFrame(() => { visible.value = true })
  if (friendStore.friends.length === 0) {
    friendStore.fetchFriends()
  }
})

const filteredItems = computed(() => {
  if (!query.value.trim()) return items.value
  const q = query.value.trim().toLowerCase()
  return items.value.filter(i => i.name.toLowerCase().includes(q))
})

function toggleSelect(id: string): void {
  const next = new Set(selectedIds.value)
  if (next.has(id)) next.delete(id)
  else next.add(id)
  selectedIds.value = next
}

async function handleForward(): Promise<void> {
  if (selectedIds.value.size === 0) return
  sending.value = true
  try {
    await forwardMessage(props.msgId, Array.from(selectedIds.value))
    const preview = `你: ${props.contentPreview || '转发了消息'}`
    const now = Date.now()
    for (const roomId of selectedIds.value) {
      chatStore.updateConversationLastMessage(roomId, preview, now)
    }
    message.success('消息已转发')
    emit('forwarded')
    close()
  } catch {
    /* 拦截器已处理 */
  } finally {
    sending.value = false
  }
}

function getAvatarColor(id: string): string {
  return AVATAR_COLORS[Math.abs(parseInt(id, 10) || 0) % AVATAR_COLORS.length]
}

function close(): void {
  visible.value = false
  // 等待离场动画完成后再通知父组件卸载
  setTimeout(() => emit('close'), 150)
}
</script>

<style scoped>
/* ===== Telegram 弹窗 ===== */
.tg-overlay {
  position: fixed; inset: 0; z-index: 10000;
  display: flex; align-items: center; justify-content: center;
  background: rgba(0, 0, 0, 0.4);
}
.tg-modal {
  width: 380px; max-width: 90vw; max-height: 70vh;
  background: var(--bg-dialog); border-radius: 14px;
  box-shadow: var(--shadow-lg);
  border: 1px solid var(--border-color);
  display: flex; flex-direction: column; overflow: hidden;
}
.tg-modal-header {
  display: flex; align-items: center; justify-content: space-between;
  padding: 14px 20px 10px; flex-shrink: 0;
}
.tg-modal-title { font-size: 16px; font-weight: 600; color: var(--text-primary); }
.tg-modal-close {
  display: flex; align-items: center; justify-content: center;
  width: 30px; height: 30px; border: none; background: transparent;
  border-radius: 8px; color: var(--text-secondary); cursor: pointer;
}
.tg-modal-close:hover { background: var(--bg-hover); }
.tg-modal-body { padding: 0 20px 16px; overflow-y: auto; flex: 1; }

/* 动画 */
.tg-dialog-enter-active { transition: opacity 0.15s ease; }
.tg-dialog-leave-active { transition: opacity 0.12s ease; }
.tg-dialog-enter-from, .tg-dialog-leave-to { opacity: 0; }
.tg-dialog-enter-active .tg-modal { animation: tg-pop-in 0.18s cubic-bezier(0.175, 0.885, 0.32, 1.275); }
.tg-dialog-leave-active .tg-modal { animation: tg-pop-out 0.1s ease; }

@keyframes tg-pop-in { from { transform: scale(0.88); opacity: 0; } to { transform: scale(1); opacity: 1; } }
@keyframes tg-pop-out { from { transform: scale(1); opacity: 1; } to { transform: scale(0.92); opacity: 0; } }

/* ===== 搜索 ===== */
.fw-search-row {
  display: flex; align-items: center; gap: 0;
  border: 1px solid var(--border-color); border-radius: 10px;
  overflow: hidden; margin-bottom: 4px;
  transition: border-color 0.15s;
}
.fw-search-row:focus-within { border-color: var(--accent); }
.fw-search-icon { margin: 0 10px; color: var(--text-secondary); flex-shrink: 0; }
.fw-search-input {
  flex: 1; border: none; background: transparent; padding: 9px 0;
  font-size: 14px; color: var(--text-primary); outline: none; font-family: inherit;
}
.fw-search-input::placeholder { color: var(--text-tertiary); }

/* ===== 列表 ===== */
.fw-list { max-height: 300px; overflow-y: auto; }
.fw-item {
  display: flex; align-items: center; gap: 10px;
  padding: 8px 4px; cursor: pointer;
  border-radius: 8px; transition: background 0.1s;
}
.fw-item:hover { background: var(--bg-hover); }
.fw-item.selected { background: var(--bg-hover); }
.fw-item-avatar {
  width: 38px; height: 38px; border-radius: 50%;
  display: flex; align-items: center; justify-content: center;
  color: #fff; font-size: 15px; font-weight: 600; flex-shrink: 0;
}
.fw-item-info { flex: 1; min-width: 0; }
.fw-item-name { font-size: 14px; color: var(--text-primary); display: block; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.fw-item-type { font-size: 12px; color: var(--text-secondary); }
.fw-item-check {
  width: 22px; height: 22px; border: 2px solid var(--border-color);
  border-radius: 50%; display: flex; align-items: center; justify-content: center;
  flex-shrink: 0; transition: all 0.15s;
}
.fw-item-check.checked { border-color: var(--accent); background: var(--accent); color: #fff; }
.fw-empty { text-align: center; padding: 24px; color: var(--text-secondary); font-size: 14px; }

/* ===== 按钮 ===== */
.fw-actions { display: flex; gap: 12px; margin-top: 12px; }
.fw-btn {
  flex: 1; height: 40px; border: none; border-radius: 10px;
  font-size: 14px; font-weight: 600; cursor: pointer; font-family: inherit;
  transition: opacity 0.15s, background 0.15s;
}
.fw-btn-cancel { background: var(--bg-btn-secondary, #f0f0f0); color: var(--text-primary); }
.fw-btn-cancel:hover { background: var(--bg-btn-secondary-hover, #e2e2e2); }
.fw-btn-send { background: var(--accent); color: #fff; }
.fw-btn-send:hover:not(:disabled) { opacity: 0.88; }
.fw-btn-send:disabled { opacity: 0.5; cursor: not-allowed; }
</style>
