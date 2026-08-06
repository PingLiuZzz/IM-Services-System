<template>
  <div class="friend-list-container">
    <!-- 顶部操作按钮 -->
    <div class="friend-actions">
      <button class="action-btn primary" @click="showAddDialog = true">
        <svg width="14" height="14" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><line x1="12" y1="5" x2="12" y2="19" /><line x1="5" y1="12" x2="19" y2="12" /></svg>
        添加好友
      </button>
    </div>

    <!-- 滚动列表区 -->
    <div class="friend-list-scroll">
      <!-- 好友请求区域（置顶显示） -->
      <template v-if="friendStore.pendingRequests.length > 0">
        <div class="group-header" :class="{ active: showRequests }" @click="showRequests = !showRequests">
          <span class="group-label">好友请求</span>
          <span class="group-badge">{{ friendStore.pendingRequests.length }}</span>
          <svg class="group-arrow" :class="{ expanded: showRequests }" width="14" height="14" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><polyline points="6 9 12 15 18 9" /></svg>
        </div>
        <transition name="slide-collapse">
          <div v-if="showRequests" class="requests-list">
            <div v-for="req in friendStore.pendingRequests" :key="req.id" class="request-item" @click="emit('viewRequestProfile', { fromUserId: String(req.fromUserId), requestId: String(req.id) })">
              <div class="item-avatar" :style="{ background: getAvatarColor(req.fromUserId) }">
                {{ req.fromNickname.charAt(0).toUpperCase() }}
              </div>
              <div class="request-content">
                <div class="request-name">{{ req.fromNickname }}</div>
                <div class="request-message">{{ req.message || '请求添加你为好友' }}</div>
                <div class="request-actions" @click.stop>
                  <button class="req-btn accept" @click="friendStore.acceptRequest(req.id)">
                    <svg width="14" height="14" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.5"><polyline points="20 6 9 17 4 12" /></svg>
                    同意
                  </button>
                  <button class="req-btn reject" @click="friendStore.rejectRequest(req.id)">
                    <svg width="14" height="14" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.5"><line x1="18" y1="6" x2="6" y2="18" /><line x1="6" y1="6" x2="18" y2="18" /></svg>
                  </button>
                </div>
              </div>
            </div>
          </div>
        </transition>
      </template>

      <!-- 在线好友 -->
      <template v-if="onlineFriendList.length > 0">
        <div class="group-header">
          <span class="group-label online">在线</span>
          <span class="group-count">{{ onlineFriendList.length }}</span>
        </div>
        <div
          v-for="friend in onlineFriendList"
          :key="'online-' + friend.friendId"
          class="friend-item"
          @click="emit('openProfile', friend)"
        >
          <div class="item-avatar-wrap">
            <div class="item-avatar" :style="{ background: getAvatarColor(friend.friendId) }">
              {{ friend.nickname.charAt(0).toUpperCase() }}
            </div>
            <span class="online-dot"></span>
          </div>
          <div class="friend-info">
            <span class="friend-name">{{ friend.remark || friend.nickname }}</span>
            <span v-if="friend.bio" class="friend-status">{{ friend.bio }}</span>
          </div>
          <button class="friend-delete-btn" title="删除好友" @click.stop="handleDeleteFriend(friend)">
            <svg width="14" height="14" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><line x1="18" y1="6" x2="6" y2="18" /><line x1="6" y1="6" x2="18" y2="18" /></svg>
          </button>
        </div>
      </template>

      <!-- 按字母分组 -->
      <div v-if="groupedFriends.length === 0 && onlineFriendList.length === 0" class="friend-empty">
        <svg width="48" height="48" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="0.8" opacity="0.3">
          <path d="M20 21v-2a4 4 0 0 0-4-4H8a4 4 0 0 0-4 4v2" /><circle cx="12" cy="7" r="4" />
        </svg>
        <span>暂无好友</span>
      </div>
      <template v-for="group in groupedFriends" :key="group.letter">
        <div class="group-header">
          <span class="group-label">{{ group.letter }}</span>
        </div>
        <div
          v-for="friend in group.friends"
          :key="friend.friendId"
          class="friend-item"
          @click="emit('openProfile', friend)"
        >
          <div class="item-avatar-wrap">
            <div class="item-avatar" :style="{ background: getAvatarColor(friend.friendId) }">
              {{ friend.nickname.charAt(0).toUpperCase() }}
            </div>
            <span v-if="friend.online" class="online-dot"></span>
          </div>
          <div class="friend-info">
            <span class="friend-name">{{ friend.remark || friend.nickname }}</span>
            <span v-if="friend.bio" class="friend-status">{{ friend.bio }}</span>
          </div>
          <button class="friend-delete-btn" title="删除好友" @click.stop="handleDeleteFriend(friend)">
            <svg width="14" height="14" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><line x1="18" y1="6" x2="6" y2="18" /><line x1="6" y1="6" x2="18" y2="18" /></svg>
          </button>
        </div>
      </template>
    </div>

    <!-- 添加好友对话框（Telegram 风格） -->
    <Teleport to="body">
      <Transition name="tg-dialog">
        <div v-if="showAddDialog" class="tg-overlay" @click.self="showAddDialog = false">
          <div class="tg-modal">
            <div class="tg-modal-header">
              <span class="tg-modal-title">添加好友</span>
              <button class="tg-modal-close" @click="showAddDialog = false">
                <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><line x1="18" y1="6" x2="6" y2="18"/><line x1="6" y1="6" x2="18" y2="18"/></svg>
              </button>
            </div>
            <div class="tg-modal-body">
              <div class="add-search-row">
                <svg class="add-search-icon" width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><circle cx="11" cy="11" r="7"/><line x1="16.5" y1="16.5" x2="21" y2="21"/></svg>
                <input
                  v-model="addSearchKeyword"
                  class="add-search-input"
                  placeholder="输入用户名或昵称搜索"
                  @keyup.enter="handleSearch"
                />
                <button class="add-search-btn" :disabled="searching" @click="handleSearch">
                  {{ searching ? '搜索中...' : '搜索' }}
                </button>
              </div>
              <div v-if="searchResults.length > 0" class="search-results">
                <div v-for="user in searchResults" :key="user.id" class="search-result-item">
                  <div class="result-avatar" :style="{ background: getAvatarColor(user.id) }">
                    {{ (user.nickname || '').charAt(0).toUpperCase() || '?' }}
                  </div>
                  <div class="result-info">
                    <div class="result-name">{{ user.nickname }}</div>
                    <div class="result-username">@{{ user.username }}</div>
                  </div>
                  <button class="add-btn" :disabled="sendingTo === user.id" @click="handleSendRequest(user.id)">
                    {{ sendingTo === user.id ? '发送中...' : '添加' }}
                  </button>
                </div>
              </div>
              <div v-else-if="searched" class="no-results">未找到用户</div>
            </div>
          </div>
        </div>
      </Transition>
    </Teleport>
  </div>
</template>

<script setup lang="ts">
import { ref, computed, onMounted, watch } from 'vue'
import { useMessage } from 'naive-ui'
import { useFriendStore } from '@/stores/useFriendStore'
import { showConfirm } from '@/composables/useConfirm'
import { searchUsers } from '@/api/friend'
import type { FriendInfo } from '@/types'

const props = defineProps<{ searchQuery?: string }>()
const emit = defineEmits<{
  openPrivateChat: [friend: FriendInfo]
  openProfile: [friend: FriendInfo]
  viewRequestProfile: [request: { fromUserId: string; requestId: string }]
  friendDeleted: [friendId: string]
}>()

const friendStore = useFriendStore()
const message = useMessage()

const showAddDialog = ref(false)
watch(showAddDialog, (val) => {
  if (!val) {
    addSearchKeyword.value = ''
    searchResults.value = []
    searched.value = false
  }
})
const showRequests = ref(true)
const addSearchKeyword = ref('')
const searchResults = ref<{ id: string; nickname: string; username: string }[]>([])
const searched = ref(false)
const searching = ref(false)
const sendingTo = ref<string | null>(null)

const AVATAR_COLORS = ['#E17076','#7BC862','#EE7E6D','#6EC9CB','#65AADD','#A695E7','#EE7EAE','#6EC9CB','#FAA774','#7BC862']

function getAvatarColor(id: string | number): string {
  return AVATAR_COLORS[Math.abs(typeof id === 'string' ? parseInt(id, 10) || 0 : id) % AVATAR_COLORS.length]
}

onMounted(async () => {
  await friendStore.fetchOnlineFriends()
})

const onlineFriendList = computed(() => friendStore.onlineFriends)

/** 中文按拼音首字母分组（简化版） */
function getPinyinInitial(char: string): string {
  const map: Record<string, string> = {
    '阿':'A','爱':'A','安':'A','岚':'A',
    '半':'B','帮':'B','宝':'B','本':'B','博':'B',
    '卓':'C','崔':'C','陈':'C','成':'C','程':'C','春':'C',
    '杰':'J','建':'J','江':'J','强':'Q','张':'Z','赵':'Z',
    '王':'W','李':'L','刘':'L','林':'L','马':'M','明':'M',
    '南':'N','宁':'N','平':'P','彭':'P','沈':'S','宋':'S',
    '唐':'T','天':'T','万':'W','吴':'W','进':'J','星':'X',
    '达':'D','东':'D','方':'F','高':'G','郝':'H','贺':'H',
  }
  return map[char] || char.toUpperCase()
}

interface FriendGroup { letter: string; friends: FriendInfo[] }

const groupedFriends = computed<FriendGroup[]>(() => {
  const keyword = (props.searchQuery || '').trim().toLowerCase()
  let list = friendStore.friends
  if (keyword) {
    list = list.filter(f =>
      f.nickname.toLowerCase().includes(keyword) ||
      f.remark.toLowerCase().includes(keyword)
    )
  }
  const groupMap = new Map<string, FriendInfo[]>()
  for (const f of list) {
    const displayName = f.remark || f.nickname
    const firstChar = displayName.charAt(0)
    const letter = /[a-zA-Z]/.test(firstChar) ? firstChar.toUpperCase() : getPinyinInitial(firstChar)
    if (!groupMap.has(letter)) groupMap.set(letter, [])
    groupMap.get(letter)!.push(f)
  }
  const result: FriendGroup[] = []
  const sortedKeys = Array.from(groupMap.keys()).sort()
  for (const key of sortedKeys) {
    const friends = groupMap.get(key)!
    friends.sort((a, b) => (b.online ? 1 : 0) - (a.online ? 1 : 0))
    result.push({ letter: key, friends })
  }
  return result
})

async function handleSearch() {
  if (!addSearchKeyword.value.trim()) return
  searching.value = true
  searched.value = false
  try {
    const res = await searchUsers(addSearchKeyword.value.trim())
    searchResults.value = res.data.data as unknown as typeof searchResults.value
    searched.value = true
  } catch {
    searchResults.value = []
    searched.value = true
  } finally {
    searching.value = false
  }
}

async function handleSendRequest(toUserId: string) {
  sendingTo.value = toUserId
  try {
    await friendStore.sendRequest(toUserId, '')
    message.success('好友请求已发送')
  } catch { /* 已被拦截器处理 */ } finally {
    sendingTo.value = null
  }
}

async function handleDeleteFriend(friend: FriendInfo): Promise<void> {
  const ok = await showConfirm({
    content: `删除好友「${friend.remark || friend.nickname}」？`,
    description: '你们的聊天记录和会话将会保留。',
    confirmText: '删除',
    danger: true,
  })
  if (!ok) return
  try {
    await friendStore.removeFriend(friend.friendId)
    message.success('好友已删除')
    emit('friendDeleted', friend.friendId)
  } catch { /* 已被拦截器处理 */ }
}
</script>

<style scoped>
.friend-list-container {
  flex: 1;
  display: flex;
  flex-direction: column;
  overflow: hidden;
}

/* 顶部操作区 */
.friend-actions {
  display: flex;
  gap: 8px;
  padding: 8px 12px;
}
.action-btn {
  display: flex;
  align-items: center;
  gap: 4px;
  padding: 6px 14px;
  border: none;
  border-radius: 8px;
  font-size: 13px;
  font-weight: 500;
  cursor: pointer;
  transition: background 0.15s;
}
.action-btn.primary { background: var(--accent); color: #fff; }
.action-btn.primary:hover { background: var(--accent-hover); }

/* 滚动列表 */
.friend-list-scroll { flex: 1; overflow-y: auto; }
.friend-list-scroll::-webkit-scrollbar { width: 6px; }
.friend-list-scroll::-webkit-scrollbar-thumb { background: var(--scrollbar-thumb); border-radius: 3px; }

.friend-empty {
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 10px;
  padding: 60px 0;
  color: var(--text-secondary);
  font-size: 14px;
}

/* 分组标题（Telegram 风格） */
.group-header {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 8px 16px 4px;
  cursor: default;
  user-select: none;
}
.group-header.active { cursor: pointer; }
.group-header.active:hover { background: var(--bg-hover); }
.group-label {
  font-size: 14px;
  font-weight: 600;
  color: var(--accent);
}
.group-label.online { color: var(--accent-green); }
.group-badge {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  min-width: 20px;
  height: 20px;
  padding: 0 6px;
  border-radius: 10px;
  background: var(--accent);
  color: #fff;
  font-size: 12px;
  font-weight: 600;
}
.group-count {
  font-size: 12px;
  color: var(--text-tertiary);
}
.group-arrow {
  margin-left: auto;
  color: var(--text-tertiary);
  transition: transform 0.2s;
}
.group-arrow.expanded { transform: rotate(180deg); }

/* 请求展开/收起动画 */
.slide-collapse-enter-active,
.slide-collapse-leave-active {
  transition: max-height 0.25s ease, opacity 0.2s;
  max-height: 600px;
  overflow: hidden;
}
.slide-collapse-enter-from,
.slide-collapse-leave-to {
  max-height: 0;
  opacity: 0;
}

/* 好友请求 */
.requests-list { overflow: hidden; }
.request-item {
  display: flex;
  gap: 12px;
  padding: 10px 12px;
  cursor: pointer;
  transition: background 0.1s;
}
.request-item:hover { background: var(--bg-hover); }
.request-content { flex: 1; min-width: 0; }
.request-name { font-size: 14px; font-weight: 500; }
.request-message { font-size: 12px; color: var(--text-secondary); margin-top: 2px; }
.request-actions { display: flex; gap: 6px; margin-top: 8px; }
.req-btn {
  display: flex;
  align-items: center;
  gap: 4px;
  padding: 4px 12px;
  border: none;
  border-radius: 6px;
  font-size: 12px;
  font-weight: 500;
  cursor: pointer;
  transition: background 0.15s;
}
.req-btn.accept { background: var(--accent); color: #fff; }
.req-btn.accept:hover { background: var(--accent-hover); }
.req-btn.reject { background: var(--bg-input); color: var(--text-secondary); }
.req-btn.reject:hover { background: var(--bg-hover); }

/* 好友行（Telegram 风格） */
.friend-item {
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 8px 12px;
  cursor: pointer;
  transition: background 0.1s;
}
.friend-item:hover { background: var(--bg-hover); }

.friend-delete-btn {
  display: flex;
  align-items: center;
  justify-content: center;
  width: 28px;
  height: 28px;
  border: none;
  background: transparent;
  border-radius: 6px;
  color: var(--text-tertiary);
  cursor: pointer;
  opacity: 0;
  transition: opacity 0.15s, background 0.12s, color 0.12s;
  flex-shrink: 0;
}
.friend-item:hover .friend-delete-btn {
  opacity: 1;
}
.friend-delete-btn:hover {
  background: rgba(245, 108, 108, 0.12);
  color: var(--text-danger);
}

.item-avatar-wrap { position: relative; flex-shrink: 0; }
.item-avatar {
  width: 46px;
  height: 46px;
  border-radius: 50%;
  display: flex;
  align-items: center;
  justify-content: center;
  color: #fff;
  font-size: 18px;
  font-weight: 600;
}
.online-dot {
  position: absolute;
  bottom: 1px;
  right: 1px;
  width: 14px;
  height: 14px;
  border-radius: 50%;
  background: #4DCD5E;
  border: 2px solid var(--bg-sidebar);
}

.friend-info {
  flex: 1;
  min-width: 0;
  display: flex;
  flex-direction: column;
  gap: 1px;
}
.friend-name {
  font-size: 15px;
  font-weight: 500;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}
.friend-status {
  font-size: 13px;
  color: var(--text-secondary);
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

/* ===== Telegram 风格弹窗通用 ===== */
.tg-overlay {
  position: fixed; inset: 0; z-index: 10000;
  display: flex; align-items: center; justify-content: center;
  background: rgba(0, 0, 0, 0.4);
}
.tg-modal {
  width: 380px; max-width: 90vw; max-height: 80vh;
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

/* ===== 添加好友搜索 ===== */
.add-search-row {
  display: flex; align-items: center; gap: 0;
  border: 1px solid var(--border-color); border-radius: 10px;
  overflow: hidden; transition: border-color 0.15s;
}
.add-search-row:focus-within { border-color: var(--accent); }
.add-search-icon {
  margin: 0 10px; color: var(--text-secondary); flex-shrink: 0;
}
.add-search-input {
  flex: 1; border: none; background: transparent; padding: 9px 0;
  font-size: 14px; color: var(--text-primary); outline: none; font-family: inherit;
}
.add-search-input::placeholder { color: var(--text-tertiary); }
.add-search-btn {
  padding: 8px 16px; border: none; background: transparent;
  color: var(--accent); font-size: 13px; font-weight: 500;
  cursor: pointer; font-family: inherit; white-space: nowrap;
  border-left: 1px solid var(--border-color);
}
.add-search-btn:hover:not(:disabled) { background: var(--bg-hover); }
.add-search-btn:disabled { color: var(--text-secondary); cursor: not-allowed; }
.search-results { margin-top: 8px; }
.search-result-item {
  display: flex; align-items: center; gap: 10px; padding: 8px 0;
}
.result-avatar {
  width: 36px; height: 36px; border-radius: 50%;
  display: flex; align-items: center; justify-content: center;
  color: #fff; font-size: 14px; font-weight: 600; flex-shrink: 0;
}
.result-info { flex: 1; }
.result-name { font-size: 14px; font-weight: 500; color: var(--text-primary); }
.result-username { font-size: 12px; color: var(--text-secondary); }
.add-btn {
  padding: 5px 16px; border: none; border-radius: 8px;
  background: var(--accent); color: #fff; font-size: 13px;
  font-weight: 500; cursor: pointer; font-family: inherit;
}
.add-btn:hover:not(:disabled) { opacity: 0.88; }
.add-btn:disabled { opacity: 0.5; cursor: not-allowed; }
.no-results {
  text-align: center; padding: 24px 0; color: var(--text-secondary); font-size: 14px;
}
</style>
