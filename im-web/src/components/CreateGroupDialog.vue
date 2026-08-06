<template>
  <Teleport to="body">
    <Transition name="tg-dialog">
      <div v-if="visible" class="tg-overlay" @click.self="visible = false">
        <div class="tg-modal">
          <div class="tg-modal-header">
            <span class="tg-modal-title">创建群聊</span>
            <button class="tg-modal-close" @click="visible = false">
              <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><line x1="18" y1="6" x2="6" y2="18"/><line x1="6" y1="6" x2="18" y2="18"/></svg>
            </button>
          </div>
          <div class="tg-modal-body">
            <label class="cg-label">群名称</label>
            <input
              v-model="groupName"
              class="cg-input"
              placeholder="输入群聊名称"
              maxlength="30"
              @keyup.enter="handleCreate"
            />
            <label class="cg-label">选择成员</label>
            <div class="cg-member-list">
              <div
                v-for="friend in friendStore.friends"
                :key="friend.friendId"
                :class="['cg-member-item', { selected: selectedMembers.includes(friend.friendId) }]"
                @click="toggleMember(friend.friendId)"
              >
                <div class="cg-member-avatar" :style="{ background: getAvatarColor(friend.friendId) }">
                  {{ friend.nickname.charAt(0).toUpperCase() }}
                </div>
                <span class="cg-member-name">{{ friend.nickname }}</span>
                <svg v-if="selectedMembers.includes(friend.friendId)" class="cg-member-check" width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="3"><polyline points="20 6 9 17 4 12"/></svg>
              </div>
              <div v-if="friendStore.friends.length === 0" class="cg-no-friends">暂无好友，请先添加好友</div>
            </div>
            <div class="cg-actions">
              <button class="cg-btn cg-btn-cancel" @click="visible = false">取消</button>
              <button
                class="cg-btn cg-btn-create"
                :disabled="!groupName.trim() || creating"
                @click="handleCreate"
              >
                {{ creating ? '创建中...' : '创建' }}
              </button>
            </div>
          </div>
        </div>
      </div>
    </Transition>
  </Teleport>
</template>

<script setup lang="ts">
import { ref, watch } from 'vue'
import { naiveMessage } from '@/composables/useNaiveDiscrete'
import { useFriendStore } from '@/stores/useFriendStore'
import { useChatStore } from '@/stores/useChatStore'
import { createGroup } from '@/api/group'

const friendStore = useFriendStore()
const chatStore = useChatStore()

const visible = defineModel<boolean>('visible', { default: false })
const emit = defineEmits<{ close: [] }>()

const groupName = ref('')
const selectedMembers = ref<string[]>([])
const creating = ref(false)

// 关闭时重置表单
watch(visible, (val) => {
  if (!val) {
    groupName.value = ''
    selectedMembers.value = []
  }
})

const AVATAR_COLORS = ['#E17076', '#7BC862', '#EE7E6D', '#6EC9CB', '#65AADD', '#A695E7', '#EE7EAE', '#6EC9CB', '#FAA774', '#7BC862']

function getAvatarColor(id: string | number): string {
  return AVATAR_COLORS[Math.abs(typeof id === 'string' ? parseInt(id, 10) || 0 : id) % AVATAR_COLORS.length]
}

function toggleMember(friendId: string) {
  const idx = selectedMembers.value.indexOf(friendId)
  if (idx >= 0) {
    selectedMembers.value.splice(idx, 1)
  } else {
    selectedMembers.value.push(friendId)
  }
}

async function handleCreate() {
  if (!groupName.value.trim()) return
  creating.value = true
  try {
    const res = await createGroup({ name: groupName.value.trim(), memberIds: selectedMembers.value })
    naiveMessage.success('群聊创建成功')
    visible.value = false
    emit('close')
    await chatStore.fetchRooms()
    const newRoom = res.data.data
    if (newRoom?.id) {
      await chatStore.selectRoom(String(newRoom.id))
    }
  } catch {
    // 错误已被拦截器处理
  } finally {
    creating.value = false
    groupName.value = ''
    selectedMembers.value = []
  }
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
  width: 400px; max-width: 90vw; max-height: 80vh;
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

/* ===== 表单 ===== */
.cg-label {
  display: block; font-size: 12px; color: var(--text-secondary);
  margin: 12px 0 6px;
}
.cg-input {
  width: 100%; box-sizing: border-box; padding: 10px 12px;
  border: 1px solid var(--border-color); border-radius: 10px;
  font-size: 14px; color: var(--text-primary); background: var(--bg-input);
  outline: none; font-family: inherit;
}
.cg-input:focus { border-color: var(--accent); }
.cg-input::placeholder { color: var(--text-tertiary); }

/* ===== 成员列表 ===== */
.cg-member-list {
  max-height: 200px; overflow-y: auto;
  border: 1px solid var(--border-color); border-radius: 10px; padding: 4px 0;
}
.cg-member-item {
  display: flex; align-items: center; gap: 10px;
  padding: 8px 12px; cursor: pointer; transition: background 0.1s;
}
.cg-member-item:hover { background: var(--bg-hover); }
.cg-member-item.selected { background: var(--bg-hover); }
.cg-member-avatar {
  width: 34px; height: 34px; border-radius: 50%;
  display: flex; align-items: center; justify-content: center;
  color: #fff; font-size: 14px; font-weight: 600; flex-shrink: 0;
}
.cg-member-name { flex: 1; font-size: 14px; color: var(--text-primary); }
.cg-member-check { color: var(--accent); flex-shrink: 0; }
.cg-no-friends { text-align: center; padding: 20px 0; color: var(--text-secondary); font-size: 14px; }

/* ===== 按钮 ===== */
.cg-actions { display: flex; gap: 12px; margin-top: 16px; }
.cg-btn {
  flex: 1; height: 40px; border: none; border-radius: 10px;
  font-size: 14px; font-weight: 600; cursor: pointer; font-family: inherit;
  transition: opacity 0.15s, background 0.15s;
}
.cg-btn-cancel { background: var(--bg-btn-secondary, #f0f0f0); color: var(--text-primary); }
.cg-btn-cancel:hover { background: var(--bg-btn-secondary-hover, #e2e2e2); }
.cg-btn-create { background: var(--accent); color: #fff; }
.cg-btn-create:hover:not(:disabled) { opacity: 0.88; }
.cg-btn-create:disabled { opacity: 0.5; cursor: not-allowed; }
</style>
