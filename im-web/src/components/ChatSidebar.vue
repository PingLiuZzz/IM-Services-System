<template>
  <!--
    ChatSidebar - 左侧边栏组件
    角色定位：IM 系统的导航中枢，负责会话列表和通讯录的切换、搜索过滤、菜单入口管理。

    布局结构（自上而下）：
      1. 顶部栏：汉堡菜单按钮 + 搜索框 + 下拉菜单弹出层
      2. Tab 切换："全部聊天" | "通讯录"（带滑动下划线指示器）
      3. 内容区域：根据 tab 切换显示 ConversationList 或 FriendList
      4. 底部：设置按钮

    设计要点：
      - 搜索通过 searchQuery 传递到子组件（ConversationList/FriendList），由子组件自行过滤
      - 菜单弹出层使用 Portal 式的 fixed overlay + absolute dropdown，而非 Teleport，保持与侧边栏的视觉关联
      - Tab 指示器通过 getBoundingClientRect 实时计算位置，而非 CSS transition 绑定固定宽度，适配动态内容
      - 宽度使用 clamp(300px, 25vw, 420px) 实现响应式，最小 300px 防止内容挤压过窄
  -->
  <aside class="middle-panel">
    <!-- 搜索框 -->
    <div class="panel-search">
      <div class="search-box" :class="{ focused: searchFocused }">
        <svg class="search-icon" width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><circle cx="11" cy="11" r="7" /><line x1="16.5" y1="16.5" x2="21" y2="21" /></svg>
        <input
          v-model="searchQuery"
          type="text"
          class="search-input"
          placeholder="搜索"
          @focus="searchFocused = true"
          @blur="handleSearchBlur"
          @input="handleSearchInput"
        />
        <button v-if="searchQuery" class="search-clear" @click="clearSearch">
          <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><line x1="18" y1="6" x2="6" y2="18" /><line x1="6" y1="6" x2="18" y2="18" /></svg>
        </button>
      </div>
    </div>

    <!-- 列表内容区域 -->
    <ConversationList
      v-if="mode === 'chat'"
      :search-query="searchQuery"
      @select="(id: string) => emit('selectRoom', id)"
    />
    <FriendList
      v-else
      :search-query="searchQuery"
      @open-private-chat="(f: FriendInfo) => emit('openPrivateChat', f)"
      @open-profile="(f: FriendInfo) => emit('openProfile', f)"
      @view-request-profile="(d: { fromUserId: string; requestId: string }) => emit('viewRequestProfile', d)"
      @friend-deleted="(friendId: string) => emit('friendDeleted', friendId)"
    />
  </aside>
</template>

<script setup lang="ts">
import { ref } from 'vue'
import type { FriendInfo } from '@/types'
import ConversationList from './ConversationList.vue'
import FriendList from './FriendList.vue'

defineProps<{
  mode: 'chat' | 'contacts'
}>()

const emit = defineEmits<{
  selectRoom: [roomId: string]
  openPrivateChat: [friend: FriendInfo]
  openProfile: [friend: FriendInfo]
  viewRequestProfile: [data: { fromUserId: string; requestId: string }]
  friendDeleted: [friendId: string]
}>()

const searchQuery = ref('')
const searchFocused = ref(false)

function clearSearch() {
  searchQuery.value = ''
}

function handleSearchBlur() {
  searchFocused.value = false
  if (!searchQuery.value) return
}

function handleSearchInput() {}
</script>

<style scoped>
.middle-panel {
  width: clamp(280px, 22vw, 380px);
  min-width: 280px;
  background: var(--bg-sidebar);
  display: flex;
  flex-direction: column;
  position: relative;
  user-select: none;
  border-right: 1px solid var(--border-color);
}

.panel-search { padding: 10px 12px; }

.search-box {
  position: relative;
  display: flex;
  align-items: center;
  background: var(--bg-input);
  border-radius: 18px;
  height: 40px;
  transition: background 0.2s, box-shadow 0.2s;
}
.search-box.focused {
  background: var(--bg-input-focus);
  box-shadow: inset 0 0 0 2px var(--accent);
}
.search-icon {
  position: absolute;
  left: 12px;
  color: var(--text-secondary);
  pointer-events: none;
  transition: color 0.2s;
}
.search-box.focused .search-icon { color: var(--accent); }
.search-input {
  width: 100%;
  height: 100%;
  border: none;
  background: transparent;
  padding: 0 36px 0 40px;
  font-size: 14px;
  color: var(--text-primary);
  outline: none;
  font-family: inherit;
}
.search-input::placeholder { color: var(--text-secondary); }
.search-clear {
  position: absolute;
  right: 4px;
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
  transition: background 0.15s;
}
.search-clear:hover { background: var(--bg-hover); }
</style>
