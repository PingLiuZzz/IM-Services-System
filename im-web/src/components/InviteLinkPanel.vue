<template>
  <div class="invite-panel">
    <PanelHeader title="邀请链接" :show-back="true" @close="emit('close')" @back="emit('close')" />
    <div class="invite-content">
      <button class="create-btn" @click="showCreateForm = !showCreateForm">
        <svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><line x1="12" y1="5" x2="12" y2="19" /><line x1="5" y1="12" x2="19" y2="12" /></svg>
        {{ showCreateForm ? '收起' : '创建新链接' }}
      </button>

      <!-- 创建链接表单（Telegram 风格折叠面板） -->
      <div v-if="showCreateForm" class="create-form">
        <div class="form-row">
          <label>链接名称</label>
          <input v-model="newLinkName" type="text" placeholder="可选" class="form-input" />
        </div>
        <div class="form-row">
          <label>过期时间</label>
          <div class="expire-options">
            <button
              v-for="opt in EXPIRE_OPTIONS"
              :key="opt.value"
              :class="['expire-opt', { active: newLinkExpire === opt.value }]"
              @click="newLinkExpire = opt.value"
            >{{ opt.label }}</button>
          </div>
        </div>
        <div class="form-row">
          <label>使用次数限制</label>
          <div class="uses-options">
            <button
              v-for="opt in USES_OPTIONS"
              :key="opt.value"
              :class="['expire-opt', { active: newLinkMaxUses === opt.value }]"
              @click="newLinkMaxUses = opt.value"
            >{{ opt.label }}</button>
          </div>
        </div>
        <button class="form-submit-btn" @click="handleCreate">创建</button>
      </div>

      <div v-if="links.length === 0 && !showCreateForm" class="empty">暂无邀请链接</div>

      <!-- 活跃链接 -->
      <div v-for="link in activeLinks" :key="link.id" class="link-card">
        <div class="link-top">
          <div class="link-name">{{ link.name || '邀请链接' }}</div>
          <button class="revoke-btn" @click="handleRevoke(link.token)">撤销</button>
        </div>
        <div class="link-url" @click="copyLink(link.token)">
          {{ baseUrl }}/join/{{ link.token }}
          <svg width="14" height="14" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><rect x="9" y="9" width="13" height="13" rx="2" /><path d="M5 15H4a2 2 0 0 1-2-2V4a2 2 0 0 1 2-2h9a2 2 0 0 1 2 2v1"/></svg>
        </div>
        <div class="link-meta">
          <span v-if="link.expireAt" class="meta-expire">{{ formatDate(link.expireAt) }} 到期</span>
          <span v-else class="meta-permanent">永久有效</span>
          <span v-if="link.maxUses" class="meta-uses"> · {{ link.usedCount }}/{{ link.maxUses }} 次</span>
          <span v-else class="meta-uses"> · 已用 {{ link.usedCount }} 次</span>
        </div>
      </div>

      <!-- 已失效链接（Telegram Desktop 风格：可折叠展开） -->
      <template v-if="expiredLinks.length > 0">
        <div class="section-toggle" @click="showExpired = !showExpired">
          <svg class="toggle-arrow" :class="{ expanded: showExpired }" width="14" height="14" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><polyline points="6 9 12 15 18 9"/></svg>
          <span class="section-label">已失效的链接</span>
          <span class="section-count">{{ expiredLinks.length }}</span>
        </div>
        <template v-if="showExpired">
          <div v-for="link in expiredLinks" :key="link.id" class="link-card link-card--expired">
            <div class="link-top">
              <div class="link-name">{{ link.name || '邀请链接' }}</div>
              <span class="status-badge" :class="link.revoked ? 'status-revoked' : 'status-expired'">
                {{ link.revoked ? '已撤销' : '已过期' }}
              </span>
            </div>
            <div class="link-url link-url--disabled">
              {{ baseUrl }}/join/{{ link.token }}
            </div>
            <div class="link-meta">
              <span v-if="link.revoked" class="meta-revoked-text">该链接已被群管理员撤销</span>
              <span v-else-if="link.expireAt" class="meta-expired-text">已于 {{ formatDate(link.expireAt) }} 过期</span>
              <span v-if="link.maxUses" class="meta-uses"> · {{ link.usedCount }}/{{ link.maxUses }} 次</span>
            </div>
          </div>
        </template>
      </template>
    </div>
  </div>
</template>

<script setup lang="ts">
import { ref, onMounted, computed } from 'vue'
import { useMessage } from 'naive-ui'
import { getInviteLinks, createInviteLink, revokeInviteLink } from '@/api/group'
import type { InviteLink } from '@/types'
import PanelHeader from './PanelHeader.vue'

const EXPIRE_OPTIONS = [
  { label: '1小时', value: 1 },
  { label: '1天', value: 24 },
  { label: '7天', value: 168 },
  { label: '永久', value: 0 },
] as const

const USES_OPTIONS = [
  { label: '1次', value: 1 },
  { label: '10次', value: 10 },
  { label: '100次', value: 100 },
  { label: '不限', value: 0 },
] as const

const props = defineProps<{
  groupId: string
  groupName?: string
  memberCount?: number
}>()

const emit = defineEmits<{ close: [] }>()

const message = useMessage()
const links = ref<InviteLink[]>([])
const baseUrl = computed(() => `${window.location.protocol}//${window.location.host}`)

const showCreateForm = ref(false)
const showExpired = ref(false)
const newLinkName = ref('')
const newLinkExpire = ref(24)
const newLinkMaxUses = ref(0)

/** 活跃链接：未过期且未撤销 */
const activeLinks = computed(() =>
  links.value.filter(l => !l.revoked && !l.expired)
)

/** 已失效链接：已过期或已撤销 */
const expiredLinks = computed(() =>
  links.value.filter(l => l.revoked || l.expired)
)

async function loadLinks(): Promise<void> {
  try {
    const res = await getInviteLinks(props.groupId)
    links.value = res.data.data
  } catch { /* 拦截器已处理 */ }
}

/** 根据选择的小时数计算过期时间，返回 yyyy-MM-ddTHH:mm:ss 格式 */
function calcExpireAt(hours: number): string | undefined {
  if (hours === 0) return undefined
  const d = new Date()
  d.setHours(d.getHours() + hours)
  const pad = (n: number) => String(n).padStart(2, '0')
  return `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}T${pad(d.getHours())}:${pad(d.getMinutes())}:${pad(d.getSeconds())}`
}

async function handleCreate(): Promise<void> {
  try {
    await createInviteLink(props.groupId, {
      name: newLinkName.value || '新链接',
      expireAt: calcExpireAt(newLinkExpire.value),
      maxUses: newLinkMaxUses.value || undefined,
    })
    message.success('邀请链接已创建')
    showCreateForm.value = false
    newLinkName.value = ''
    newLinkExpire.value = 24
    newLinkMaxUses.value = 0
    await loadLinks()
  } catch { /* 拦截器已处理 */ }
}

async function handleRevoke(token: string): Promise<void> {
  try {
    await revokeInviteLink(token)
    message.success('链接已撤销')
    await loadLinks()
  } catch { /* 拦截器已处理 */ }
}

function copyLink(token: string): void {
  const name = encodeURIComponent(props.groupName || '')
  const count = props.memberCount ?? 0
  const url = `${baseUrl.value}/join/${token}?name=${name}&count=${count}`
  navigator.clipboard.writeText(url).catch(() => {})
  message.success('链接已复制')
}

function formatDate(isoStr: string): string {
  try {
    return new Date(isoStr).toLocaleDateString('zh-CN', { month: '2-digit', day: '2-digit', hour: '2-digit', minute: '2-digit' })
  } catch { return isoStr }
}

onMounted(loadLinks)
</script>

<style scoped>
.invite-panel {
  width: 360px; height: 100%;
  background: var(--bg-primary);
  display: flex; flex-direction: column;
  flex-shrink: 0;
}
.invite-content { flex: 1; overflow-y: auto; padding: 16px; }

.create-btn {
  display: flex; align-items: center; gap: 6px;
  width: 100%; padding: 10px; border: 1px dashed var(--border-color);
  border-radius: 8px; background: transparent; color: var(--accent);
  font-size: 14px; font-family: inherit; cursor: pointer;
  transition: all 0.15s; justify-content: center;
}
.create-btn:hover { background: var(--bg-hover); border-color: var(--accent); }

/* 创建链接表单 */
.create-form {
  margin-top: 12px; padding: 12px;
  background: var(--bg-secondary); border-radius: 10px;
  display: flex; flex-direction: column; gap: 14px;
}
.form-row { display: flex; flex-direction: column; gap: 6px; }
.form-row > label {
  font-size: 12px; font-weight: 500; color: var(--text-secondary);
}
.form-input {
  padding: 8px 10px; border: 1px solid var(--border-color);
  border-radius: 6px; font-size: 13px; background: var(--bg-primary);
  color: var(--text-primary); outline: none; font-family: inherit;
  transition: border-color 0.15s;
}
.form-input:focus { border-color: var(--accent); }

.expire-options, .uses-options {
  display: flex; gap: 6px; flex-wrap: wrap;
}
.expire-opt {
  padding: 5px 12px; border: 1px solid var(--border-color);
  border-radius: 6px; background: transparent; color: var(--text-primary);
  font-size: 12px; font-family: inherit; cursor: pointer;
  transition: all 0.15s;
}
.expire-opt:hover { border-color: var(--accent); color: var(--accent); }
.expire-opt.active {
  background: var(--accent); color: #fff; border-color: var(--accent);
}

.form-submit-btn {
  padding: 8px 0; border: none; border-radius: 8px;
  background: var(--accent); color: #fff; font-size: 13px;
  font-weight: 500; cursor: pointer; font-family: inherit;
  transition: opacity 0.15s;
}
.form-submit-btn:hover { opacity: 0.85; }

.empty { text-align: center; padding: 24px; color: var(--text-secondary); font-size: 14px; }

/* 链接卡片 */
.link-card {
  padding: 12px; border: 1px solid var(--border-light);
  border-radius: 10px; margin-top: 12px;
}
.link-card--expired {
  opacity: 0.55;
  background: var(--bg-secondary);
}
.link-top {
  display: flex; align-items: center; justify-content: space-between;
  margin-bottom: 6px;
}
.link-name { font-size: 14px; font-weight: 600; }
.link-url {
  display: flex; align-items: center; gap: 6px;
  font-size: 12px; color: var(--accent); cursor: pointer;
  word-break: break-all; margin-bottom: 6px;
}
.link-url:hover { text-decoration: underline; }
.link-url--disabled {
  color: var(--text-tertiary);
  cursor: default;
  text-decoration: none;
}
.link-url--disabled:hover { text-decoration: none; }
.link-meta { font-size: 12px; color: var(--text-secondary); }
.meta-expire { color: var(--text-secondary); }
.meta-permanent { color: var(--accent-green); font-weight: 500; }
.meta-uses { color: var(--text-tertiary); }

.revoke-btn {
  padding: 4px 10px; border: none; border-radius: 4px;
  background: transparent; color: var(--text-danger); font-size: 12px;
  font-family: inherit; cursor: pointer; transition: background 0.15s;
}
.revoke-btn:hover { background: rgba(245, 108, 108, 0.1); }

/* 失效链接分区（Telegram Desktop 风格可折叠） */
.section-toggle {
  display: flex;
  align-items: center;
  gap: 6px;
  margin-top: 20px;
  padding: 8px 0;
  cursor: pointer;
  user-select: none;
}
.section-toggle:hover .section-label {
  color: var(--accent);
}
.toggle-arrow {
  transition: transform 0.2s;
  color: var(--text-secondary);
  flex-shrink: 0;
}
.toggle-arrow.expanded {
  transform: rotate(180deg);
}
.section-label {
  font-size: 12px;
  font-weight: 500;
  color: var(--text-secondary);
  letter-spacing: 0.5px;
  transition: color 0.15s;
}
.section-count {
  font-size: 11px;
  color: var(--text-tertiary);
  background: var(--bg-secondary);
  padding: 1px 6px;
  border-radius: 8px;
  margin-left: 2px;
}

/* 状态标签（Telegram Desktop 风格） */
.status-badge {
  display: inline-flex;
  align-items: center;
  padding: 2px 8px;
  border-radius: 4px;
  font-size: 11px;
  font-weight: 500;
  line-height: 1.4;
}
.status-expired {
  background: rgba(144, 147, 153, 0.12);
  color: var(--text-secondary);
}
.status-revoked {
  background: rgba(245, 108, 108, 0.1);
  color: var(--text-danger);
}
.meta-revoked-text { color: var(--text-danger); }
.meta-expired-text { color: var(--text-secondary); }
</style>
