<template>
  <div class="group-perm-panel">
    <PanelHeader title="权限设置" :show-back="true" @close="emit('close')" />

    <div v-if="loading" class="perm-loading">
      <n-spin size="medium" />
    </div>

    <div v-else class="perm-content">
      <!-- Telegram 风格：管理员权限区 -->
      <div class="perm-section">
        <div class="section-header">
          <div class="section-icon admin-icon">
            <svg width="16" height="16" viewBox="0 0 24 24" fill="currentColor"><path d="M12 1L3 5v6c0 5.55 3.84 10.74 9 12 5.16-1.26 9-6.45 9-12V5l-9-4z"/></svg>
          </div>
          <div>
            <div class="section-title">管理员权限</div>
            <div class="section-subtitle">控制管理员可以执行的操作</div>
          </div>
        </div>
        <div class="perm-list">
          <div class="perm-item" v-for="item in adminPermItems" :key="'admin-' + item.key">
            <div class="perm-info">
              <span class="perm-label">{{ item.label }}</span>
              <span class="perm-desc">{{ PERM_DESC[item.key] }}</span>
            </div>
            <label class="tg-toggle">
              <input
                type="checkbox"
                :checked="item.value === 1"
                :disabled="savingKey === 'admin-' + item.key"
                @change="handleToggle('admin', item.key, ($event.target as HTMLInputElement).checked)"
              />
              <span class="tg-slider"></span>
            </label>
          </div>
        </div>
      </div>

      <!-- Telegram 风格：普通成员权限区 -->
      <div class="perm-section">
        <div class="section-header">
          <div class="section-icon member-icon">
            <svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.5">
              <path d="M17 21v-2a4 4 0 0 0-4-4H5a4 4 0 0 0-4 4v2"/><circle cx="9" cy="7" r="4"/>
            </svg>
          </div>
          <div>
            <div class="section-title">普通成员权限</div>
            <div class="section-subtitle">控制普通成员可以执行的操作</div>
          </div>
        </div>
        <div class="perm-list">
          <div class="perm-item" v-for="item in memberPermItems" :key="'member-' + item.key">
            <div class="perm-info">
              <span class="perm-label">{{ item.label }}</span>
              <span class="perm-desc">{{ PERM_DESC[item.key] }}</span>
            </div>
            <label class="tg-toggle">
              <input
                type="checkbox"
                :checked="item.value === 1"
                :disabled="savingKey === 'member-' + item.key"
                @change="handleToggle('member', item.key, ($event.target as HTMLInputElement).checked)"
              />
              <span class="tg-slider"></span>
            </label>
          </div>
        </div>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { ref, computed, onMounted, watch } from 'vue'
import { NSpin, useMessage } from 'naive-ui'
import { getGroupPermissions, updateGroupPermission } from '@/api/group'
import type { GroupPermission } from '@/types'
import PanelHeader from './PanelHeader.vue'

const message = useMessage()

const PERM_LABELS: Record<string, string> = {
  sendMedia: '发送图片/文件',
  sendSticker: '发送贴纸',
  mentionAll: '@所有人',
  pinMessage: '置顶消息',
  changeInfo: '修改群信息',
  inviteUser: '邀请用户',
  kickUser: '踢出用户',
  muteUser: '禁言用户',
}

const PERM_DESC: Record<string, string> = {
  sendMedia: '允许发送图片、视频和文件',
  sendSticker: '允许发送贴纸和 GIF',
  mentionAll: '允许 @所有人',
  pinMessage: '允许置顶消息',
  changeInfo: '允许修改群名称、头像和公告',
  inviteUser: '允许邀请新成员加入',
  kickUser: '允许移除其他成员',
  muteUser: '允许禁言其他成员',
}

const MEMBER_PERM_KEYS = ['sendMedia', 'sendSticker', 'mentionAll', 'pinMessage', 'changeInfo', 'inviteUser'] as const

const props = defineProps<{
  roomId?: string
  panelIndex?: number
}>()

const emit = defineEmits<{
  close: []
  push: [type: string, props?: Record<string, unknown>]
}>()

const loading = ref(false)
const adminPerm = ref<GroupPermission | null>(null)
const memberPerm = ref<GroupPermission | null>(null)

function toPermItems(perm: GroupPermission | null, keys: readonly string[]) {
  if (!perm) return []
  return keys.map((key) => ({
    key,
    label: PERM_LABELS[key],
    value: perm[key as keyof GroupPermission] as number,
  }))
}

const adminPermItems = computed(() => toPermItems(adminPerm.value, Object.keys(PERM_LABELS)))
const memberPermItems = computed(() => toPermItems(memberPerm.value, MEMBER_PERM_KEYS))

async function loadPermissions() {
  if (!props.roomId) return
  loading.value = true
  try {
    const res = await getGroupPermissions(props.roomId)
    const list = res.data.data
    adminPerm.value = list.find((item) => item.role === 1) ?? null
    memberPerm.value = list.find((item) => item.role === 0) ?? null
  } catch (err) {
    console.error('加载权限失败:', err)
  } finally {
    loading.value = false
  }
}

/** 修复：使用 role+key 组合作为唯一标识，避免管理员/普通成员同名 key 冲突 */
const savingKey = ref<string | null>(null)

async function handleToggle(roleType: 'admin' | 'member', key: string, checked: boolean) {
  if (!props.roomId) return
  const saveId = roleType + '-' + key
  if (savingKey.value) return
  const role = roleType === 'admin' ? 1 : 0
  const label = PERM_LABELS[key] || key
  const prevValue = checked ? 0 : 1

  savingKey.value = saveId
  try {
    await updateGroupPermission(props.roomId, { role, [key]: checked ? 1 : 0 })
    const permRef = roleType === 'admin' ? adminPerm : memberPerm
    if (permRef.value) {
      permRef.value[key as keyof GroupPermission] = checked ? 1 : 0
    }
    message.success(checked ? `已开启「${label}」` : `已关闭「${label}」`)
  } catch (err: any) {
    const permRef = roleType === 'admin' ? adminPerm : memberPerm
    if (permRef.value) {
      permRef.value[key as keyof GroupPermission] = prevValue
    }
    const msg = err?.response?.data?.message || err?.message || '更新失败'
    message.error(msg)
  } finally {
    savingKey.value = null
  }
}

onMounted(() => {
  if (props.roomId) loadPermissions()
})

watch(() => props.roomId, (newVal) => {
  if (newVal) loadPermissions()
})
</script>

<style scoped>
.group-perm-panel {
  display: flex;
  flex-direction: column;
  height: 100%;
}
.perm-loading {
  display: flex;
  align-items: center;
  justify-content: center;
  padding: 40px 0;
  flex: 1;
}
.perm-content {
  flex: 1;
  overflow-y: auto;
  padding: 0 16px 16px;
}
.perm-section {
  margin-bottom: 24px;
}
.section-header {
  display: flex;
  align-items: center;
  gap: 10px;
  margin-bottom: 12px;
  padding-bottom: 12px;
  border-bottom: 1px solid var(--border-light);
}
.section-icon {
  width: 34px;
  height: 34px;
  border-radius: 50%;
  display: flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
}
.admin-icon {
  background: rgba(231, 112, 118, 0.15);
  color: #E17076;
}
.member-icon {
  background: rgba(101, 170, 221, 0.15);
  color: #65AADD;
}
.section-title {
  font-size: 14px;
  font-weight: 600;
  color: var(--text-primary);
  line-height: 1.3;
}
.section-subtitle {
  font-size: 12px;
  color: var(--text-tertiary);
  line-height: 1.3;
  margin-top: 1px;
}
.perm-list {
  display: flex;
  flex-direction: column;
}
.perm-item {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 10px 0;
  border-bottom: 1px solid var(--border-light);
}
.perm-item:last-child {
  border-bottom: none;
}
.perm-info {
  display: flex;
  flex-direction: column;
  gap: 2px;
  flex: 1;
  min-width: 0;
  padding-right: 16px;
}
.perm-label {
  font-size: 14px;
  color: var(--text-primary);
  line-height: 1.4;
}
.perm-desc {
  font-size: 12px;
  color: var(--text-tertiary);
  line-height: 1.3;
}

/* Telegram 风格 Toggle */
.tg-toggle {
  position: relative;
  display: inline-block;
  width: 40px;
  height: 22px;
  flex-shrink: 0;
}
.tg-toggle input {
  opacity: 0;
  width: 0;
  height: 0;
}
.tg-slider {
  position: absolute;
  cursor: pointer;
  top: 0; left: 0; right: 0; bottom: 0;
  background-color: var(--text-tertiary);
  border-radius: 22px;
  transition: background-color 0.2s ease;
}
.tg-slider::before {
  position: absolute;
  content: '';
  height: 18px;
  width: 18px;
  left: 2px;
  bottom: 2px;
  background-color: #fff;
  border-radius: 50%;
  box-shadow: 0 1px 3px rgba(0, 0, 0, 0.15);
  transition: transform 0.2s cubic-bezier(0.175, 0.885, 0.32, 1.275);
}
.tg-toggle input:checked + .tg-slider {
  background-color: var(--accent);
}
.tg-toggle input:checked + .tg-slider::before {
  transform: translateX(18px);
}
.tg-toggle input:disabled + .tg-slider {
  opacity: 0.5;
  cursor: not-allowed;
}
</style>
