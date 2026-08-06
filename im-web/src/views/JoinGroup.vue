<template>
  <div class="join-page">
    <div class="join-card">
      <!-- Telegram 风格：群头像/图标 -->
      <div class="join-icon">
        <svg width="64" height="64" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.2">
          <path d="M17 21v-2a4 4 0 0 0-4-4H5a4 4 0 0 0-4 4v2"/><circle cx="9" cy="7" r="4"/>
          <path d="M23 21v-2a4 4 0 0 0-3-3.87"/><path d="M16 3.13a4 4 0 0 1 0 7.75"/>
        </svg>
      </div>

      <h1 class="join-title">{{ groupName }}</h1>
      <p v-if="groupMemberCount > 0" class="join-desc">{{ groupMemberCount }} 名成员</p>

      <!-- 链接过期提示 -->
      <div v-if="state === 'expired'" class="join-result expired">
        <svg width="40" height="40" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.5">
          <circle cx="12" cy="12" r="10"/><polyline points="12 6 12 12 16 14"/>
        </svg>
        <span>邀请链接已过期</span>
        <p class="join-hint">请联系群主获取新的邀请链接</p>
        <button class="join-btn secondary" @click="goToChat">返回首页</button>
      </div>

      <!-- 链接已撤销 -->
      <div v-else-if="state === 'revoked'" class="join-result revoked">
        <svg width="40" height="40" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.5">
          <circle cx="12" cy="12" r="10"/><line x1="15" y1="9" x2="9" y2="15"/><line x1="9" y1="9" x2="15" y2="15"/>
        </svg>
        <span>邀请链接已被撤销</span>
        <p class="join-hint">该链接已失效，请联系群主</p>
        <button class="join-btn secondary" @click="goToChat">返回首页</button>
      </div>

      <!-- 已是成员 -->
      <div v-else-if="state === 'member'" class="join-result info">
        <svg width="40" height="40" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.5">
          <path d="M22 11.08V12a10 10 0 1 1-5.93-9.14"/><polyline points="22 4 12 14.01 9 11.01"/>
        </svg>
        <span>你已经是该群的成员</span>
        <button class="join-btn" @click="goToChat">进入群聊</button>
      </div>

      <!-- 可以加入 -->
      <template v-else-if="state === 'ready'">
        <div v-if="expireLabel" class="join-expire-hint">{{ expireLabel }}</div>
        <button class="join-btn" :disabled="loading" @click="handleJoin">
          {{ loading ? '加入中...' : '加入群聊' }}
        </button>
      </template>

      <!-- 加入成功 -->
      <div v-else-if="state === 'success'" class="join-result success">
        <svg width="40" height="40" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.5">
          <path d="M22 11.08V12a10 10 0 1 1-5.93-9.14"/><polyline points="22 4 12 14.01 9 11.01"/>
        </svg>
        <span>已成功加入群聊</span>
        <button class="join-btn" @click="goToChat">进入群聊</button>
      </div>

      <!-- 其他错误 -->
      <div v-else-if="state === 'error'" class="join-result error">
        <svg width="40" height="40" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.5">
          <circle cx="12" cy="12" r="10"/><line x1="15" y1="9" x2="9" y2="15"/><line x1="9" y1="9" x2="15" y2="15"/>
        </svg>
        <span>{{ errorMsg }}</span>
        <button class="join-btn secondary" @click="goToChat">返回首页</button>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { ref, computed, onMounted } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { joinByInviteLink, getInviteLinkInfo } from '@/api/group'
import type { InviteLinkInfo } from '@/types'

const route = useRoute()
const router = useRouter()

const token = String(route.params.token ?? '')
const state = ref<'ready' | 'loading' | 'success' | 'member' | 'expired' | 'revoked' | 'error'>('ready')
const loading = ref(false)
const errorMsg = ref('')

const linkDetail = ref<InviteLinkInfo | null>(null)
const groupName = ref('邀请加入群聊')
const groupMemberCount = ref(0)

const expireLabel = computed(() => {
  if (!linkDetail.value?.expireAt) return ''
  try {
    const d = new Date(linkDetail.value.expireAt)
    return `链接有效期至 ${d.toLocaleDateString('zh-CN', { month: '2-digit', day: '2-digit', hour: '2-digit', minute: '2-digit' })}`
  } catch { return '' }
})

async function loadLinkDetail(): Promise<void> {
  if (!token) return
  try {
    const res = await getInviteLinkInfo(token)
    linkDetail.value = res.data.data
    groupName.value = linkDetail.value!.groupName || '邀请加入群聊'
    groupMemberCount.value = linkDetail.value!.memberCount ?? 0

    if (linkDetail.value!.revoked) {
      state.value = 'revoked'
    } else if (linkDetail.value!.expired) {
      state.value = 'expired'
    } else if (linkDetail.value!.isMember) {
      state.value = 'member'
    } else {
      state.value = 'ready'
    }
  } catch {
    state.value = 'ready'
  }
}

async function handleJoin(): Promise<void> {
  if (!token) return
  loading.value = true
  try {
    await joinByInviteLink(token)
    state.value = 'success'
    setTimeout(() => router.push('/chat'), 1200)
  } catch (err: any) {
    const msg = err?.response?.data?.message || err?.message || ''
    if (msg.includes('已是') || msg.includes('已在') || msg.includes('already')) {
      state.value = 'member'
    } else if (msg.includes('过期') || msg.includes('expired')) {
      state.value = 'expired'
    } else if (msg.includes('撤销') || msg.includes('revoked')) {
      state.value = 'revoked'
    } else {
      state.value = 'error'
      errorMsg.value = msg || '链接无效或已过期'
    }
  } finally {
    loading.value = false
  }
}

function goToChat(): void {
  router.push('/chat')
}

onMounted(() => {
  if (!token) {
    state.value = 'error'
    errorMsg.value = '无效的邀请链接'
  } else {
    loadLinkDetail()
  }
})
</script>

<style scoped>
.join-page {
  display: flex;
  align-items: center;
  justify-content: center;
  min-height: 100vh;
  background: var(--bg-chat);
  font-family: -apple-system, BlinkMacSystemFont, 'Segoe UI', 'PingFang SC', 'Microsoft YaHei', sans-serif;
}

.join-card {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 14px;
  padding: 44px 40px;
  background: var(--bg-primary);
  border-radius: 16px;
  box-shadow: var(--shadow-md);
  max-width: 380px;
  width: 90vw;
  text-align: center;
}

.join-icon {
  width: 88px;
  height: 88px;
  border-radius: 50%;
  background: var(--accent);
  color: #fff;
  display: flex;
  align-items: center;
  justify-content: center;
  margin-bottom: 4px;
}

.join-title {
  font-size: 19px;
  font-weight: 600;
  color: var(--text-primary);
  margin: 0;
  line-height: 1.3;
}

.join-desc {
  font-size: 13px;
  color: var(--text-secondary);
  margin: 0;
}

.join-expire-hint {
  font-size: 12px;
  color: var(--text-tertiary);
  margin: 0;
}

.join-hint {
  font-size: 13px;
  color: var(--text-secondary);
  margin: 4px 0 0 0;
}

.join-btn {
  padding: 11px 44px;
  border: none;
  border-radius: 10px;
  background: var(--accent);
  color: #fff;
  font-size: 14px;
  font-weight: 500;
  cursor: pointer;
  font-family: inherit;
  transition: opacity 0.15s;
  margin-top: 4px;
}

.join-btn:hover:not(:disabled) { opacity: 0.85; }
.join-btn:disabled { opacity: 0.5; cursor: not-allowed; }
.join-btn.secondary { background: var(--bg-secondary); color: var(--text-primary); }

.join-result {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 10px;
  font-size: 14px;
  color: var(--text-primary);
  padding: 4px 0;
}

.join-result.success svg { color: var(--accent-green); }
.join-result.success span { color: var(--accent-green); font-weight: 500; }
.join-result.error svg { color: var(--text-danger); }
.join-result.error span { color: var(--text-danger); }
.join-result.info svg { color: var(--accent-green); }
.join-result.info span { color: var(--accent); font-weight: 500; }
.join-result.expired svg { color: var(--text-secondary); }
.join-result.expired span { color: var(--text-secondary); font-weight: 500; }
.join-result.revoked svg { color: var(--text-danger); }
.join-result.revoked span { color: var(--text-danger); font-weight: 500; }
</style>
