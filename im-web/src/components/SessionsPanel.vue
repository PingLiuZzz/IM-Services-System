<template>
  <div class="sessions-panel">
    <PanelHeader title="活跃会话" :show-back="true" @close="emit('close')" @back="emit('close')" />

    <div class="sessions-content">
      <!-- 空状态 -->
      <div v-if="sessions.length === 0" class="empty-state">
        <div class="empty-icon">
          <svg width="56" height="56" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="0.8" opacity="0.18">
            <rect x="2" y="3" width="20" height="14" rx="2"/><line x1="8" y1="21" x2="16" y2="21"/><line x1="12" y1="17" x2="12" y2="21"/>
          </svg>
        </div>
        <p class="empty-text">暂无其他活跃设备</p>
        <p class="empty-hint">当你从其他设备登录到此账号时，它们会出现在这里。</p>
      </div>

      <template v-else>
        <!-- 顶部说明 -->
        <div class="sessions-intro">
          这些设备已登录你的 IM 账号。点击可查看详细信息。
        </div>

        <!-- ===== 当前设备区 ===== -->
        <div v-if="currentSession" class="session-group">
          <div class="group-label">当前设备</div>
          <SessionCard
            :session="currentSession"
            :expanded="expandedId === currentSession.id"
            @toggle="toggleExpand(currentSession.id)"
          />
        </div>

        <!-- ===== 其他设备区 ===== -->
        <div v-if="otherSessions.length > 0" class="session-group">
          <div class="group-label">
            其他设备
            <span class="group-count">{{ otherSessions.length }}</span>
          </div>
          <SessionCard
            v-for="session in otherSessions"
            :key="session.id"
            :session="session"
            :expanded="expandedId === session.id"
            @toggle="toggleExpand(session.id)"
            @terminate="handleTerminate(session)"
          />
        </div>

        <!-- 底部：终止所有其他会话（Telegram Desktop 红色链接） -->
        <div v-if="otherSessions.length > 1" class="session-footer">
          <button class="terminate-all-link" @click="showConfirmAll">终止所有其他会话</button>
        </div>
      </template>
    </div>

    <!-- 确认对话框 — 仅"终止所有其他会话"时触发（单会话终止无确认，与 Telegram 一致） -->
    <Teleport to="body">
      <transition name="confirm-fade">
        <div v-if="confirmVisible" class="confirm-overlay" @click.self="confirmVisible = false">
          <div class="confirm-dialog">
            <p class="confirm-text">确定要终止所有其他设备上的会话吗？</p>
            <p class="confirm-sub">你将保持登录状态，但其他设备将被强制退出。</p>
            <div class="confirm-actions">
              <button class="confirm-btn cancel" @click="confirmVisible = false">取消</button>
              <button class="confirm-btn danger" @click="executeTerminateAll">终止</button>
            </div>
          </div>
        </div>
      </transition>
    </Teleport>
  </div>
</template>

<script setup lang="ts">
import { ref, computed, onMounted } from 'vue'
import { useMessage } from 'naive-ui'
import { getUserSessions, terminateSession, terminateOtherSessions } from '@/api/user'
import type { UserSession } from '@/types'
import PanelHeader from './PanelHeader.vue'
import SessionCard from './SessionCard.vue'

const emit = defineEmits<{ close: [] }>()

const message = useMessage()
const sessions = ref<UserSession[]>([])
const expandedId = ref<string | null>(null)
const confirmVisible = ref(false)

const currentSession = computed(() => sessions.value.find(s => s.isCurrent) ?? null)
const otherSessions = computed(() => sessions.value.filter(s => !s.isCurrent))

async function loadSessions(): Promise<void> {
  try {
    const res = await getUserSessions()
    const data = res.data.data
    if (Array.isArray(data)) sessions.value = data
  } catch { /* 拦截器已处理 */ }
}

function toggleExpand(id: string): void {
  expandedId.value = expandedId.value === id ? null : id
}

/** 单会话终止 — 无确认弹窗，与 Telegram Desktop 一致 */
async function handleTerminate(session: UserSession): Promise<void> {
  try {
    await terminateSession(session.id)
    message.success('设备会话已终止')
    await loadSessions()
  } catch { /* 拦截器已处理 */ }
}

function showConfirmAll(): void {
  confirmVisible.value = true
}

async function executeTerminateAll(): Promise<void> {
  confirmVisible.value = false
  try {
    const res = await terminateOtherSessions()
    message.success(`已终止 ${res.data.data ?? 0} 个其他会话`)
    await loadSessions()
  } catch { /* 拦截器已处理 */ }
}

onMounted(loadSessions)
</script>

<style scoped>
.sessions-panel {
  width: 380px; height: 100%;
  background: var(--bg-primary);
  display: flex; flex-direction: column;
  flex-shrink: 0;
}

.sessions-content {
  flex: 1; overflow-y: auto; padding: 0;
}
.sessions-content::-webkit-scrollbar { width: 4px; }
.sessions-content::-webkit-scrollbar-thumb { background: var(--scrollbar-thumb); border-radius: 2px; }

/* 顶部说明 */
.sessions-intro {
  padding: 16px 20px 4px;
  font-size: 12px; color: var(--text-tertiary); line-height: 1.5;
}

/* 空状态 */
.empty-state {
  display: flex; flex-direction: column; align-items: center; justify-content: center;
  padding: 64px 32px; text-align: center;
}
.empty-icon { margin-bottom: 14px; color: var(--text-secondary); }
.empty-text { font-size: 15px; font-weight: 500; color: var(--text-primary); margin: 0 0 6px; }
.empty-hint { font-size: 13px; color: var(--text-tertiary); margin: 0; max-width: 240px; line-height: 1.5; }

/* 分组标签 — Telegram Desktop 灰色小写风格 */
.session-group { padding: 0; }
.group-label {
  padding: 16px 20px 6px;
  font-size: 12px; font-weight: 600;
  color: var(--text-tertiary); letter-spacing: 0.3px;
}
.group-count {
  display: inline-block;
  min-width: 18px; height: 18px; line-height: 18px; text-align: center;
  border-radius: 9px; margin-left: 6px;
  background: var(--bg-secondary); color: var(--text-secondary);
  font-size: 11px; font-weight: 500;
}

/* 底部 */
.session-footer {
  padding: 20px 20px 32px;
  display: flex; justify-content: flex-start;
}
.terminate-all-link {
  border: none; background: transparent;
  color: var(--text-danger); font-size: 14px; font-weight: 500;
  cursor: pointer; font-family: inherit; padding: 6px 0;
  transition: opacity 0.15s;
}
.terminate-all-link:hover { opacity: 0.8; }

/* ===== 确认对话框 ===== */
.confirm-overlay {
  position: fixed; inset: 0; z-index: 5000;
  background: rgba(0, 0, 0, 0.4);
  display: flex; align-items: center; justify-content: center;
}
.confirm-dialog {
  background: var(--bg-dialog); border-radius: 12px;
  padding: 24px; min-width: 320px; max-width: 380px;
  box-shadow: 0 8px 32px rgba(0, 0, 0, 0.18);
}
.confirm-text {
  font-size: 15px; font-weight: 500; color: var(--text-primary);
  margin: 0 0 8px; line-height: 1.5;
}
.confirm-sub {
  font-size: 13px; color: var(--text-secondary); margin: 0 0 20px; line-height: 1.5;
}
.confirm-actions { display: flex; justify-content: flex-end; gap: 10px; }
.confirm-btn {
  padding: 8px 24px; border: none; border-radius: 8px;
  font-size: 13px; font-weight: 600; cursor: pointer; font-family: inherit;
  transition: all 0.15s;
}
.confirm-btn.cancel { background: var(--bg-btn-secondary); color: var(--text-primary); }
.confirm-btn.cancel:hover { background: var(--bg-btn-secondary-hover); }
.confirm-btn.danger { background: var(--text-danger); color: #fff; }
.confirm-btn.danger:hover { opacity: 0.9; }

.confirm-fade-enter-active,
.confirm-fade-leave-active { transition: opacity 0.2s ease; }
.confirm-fade-enter-from,
.confirm-fade-leave-to { opacity: 0; }
</style>
