<template>
  <aside class="profile-panel" @click.stop>
      <PanelHeader :title="isGroup ? '群信息' : '用户信息'" :show-close="true" @close="close" />

      <!-- 私聊：好友详细资料 -->
      <template v-if="!isGroup">
        <div class="profile-hero">
          <div class="profile-avatar" :style="{ background: avatarColor }">{{ initial }}</div>
          <div class="profile-name">{{ friendInfo?.remark || friendInfo?.nickname || '' }}</div>
          <div class="profile-status" :class="{ online: userProfile?.online ?? friendInfo?.online }">
            <template v-if="userProfile?.online ?? friendInfo?.online">在线</template>
            <template v-else-if="userProfile?.lastSeenAt">最后在线 {{ formatLastSeen(userProfile.lastSeenAt) }}</template>
            <template v-else>离线</template>
          </div>
        </div>

        <div class="profile-details">
          <!-- 个人简介 -->
          <div v-if="userProfile?.bio" class="detail-item">
            <span class="detail-label">简介</span>
            <span class="detail-value">{{ userProfile.bio }}</span>
          </div>

          <!-- 手机号 -->
          <div v-if="userProfile?.phone" class="detail-item">
            <span class="detail-label">手机号</span>
            <span class="detail-value">{{ userProfile.phone }}</span>
          </div>

          <!-- 用户名 -->
          <div class="detail-item">
            <span class="detail-label">用户名</span>
            <span class="detail-value">@{{ userProfile?.username || friendInfo?.friendId }}</span>
          </div>

          <!-- 共同群聊数量 -->
          <div v-if="userProfile?.commonGroupCount != null && userProfile.commonGroupCount > 0" class="detail-item">
            <span class="detail-label">共同群聊</span>
            <span class="detail-value">{{ userProfile.commonGroupCount }} 个</span>
          </div>
        </div>

        <!-- 操作按钮 -->
        <div class="profile-actions">
          <n-button v-if="userProfile?.isFriend" block secondary type="error" @click="handleDeleteFriend">删除好友</n-button>
        </div>
      </template>

      <!-- 群聊：群信息+成员 -->
      <template v-if="isGroup">
        <div class="profile-hero">
          <div class="profile-avatar" :style="{ background: avatarColor }">{{ groupInitial }}</div>
          <div class="profile-name">{{ groupInfo?.name }}</div>
          <div class="profile-status">{{ members.length }} 名成员</div>
        </div>

        <!-- 群公告（可编辑） -->
        <div class="profile-details">
          <div class="detail-item" style="position:relative;">
            <span class="detail-label">群公告</span>
            <template v-if="editingAnnouncement">
              <textarea
                v-model="announcementText"
                class="announcement-input"
                placeholder="输入群公告..."
                rows="3"
              ></textarea>
              <div class="announcement-actions">
                <button class="ann-btn ann-save" @click="saveAnnouncement">保存</button>
                <button class="ann-btn ann-cancel" @click="editingAnnouncement = false">取消</button>
              </div>
            </template>
            <template v-else>
              <span class="detail-value">{{ groupInfo?.announcement || '暂无公告' }}</span>
              <button v-if="canManageGroup" class="edit-btn" @click="startEditAnnouncement">
                <svg width="14" height="14" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><path d="M11 4H4a2 2 0 0 0-2 2v14a2 2 0 0 0 2 2h14a2 2 0 0 0 2-2v-7"/><path d="M18.5 2.5a2.121 2.121 0 0 1 3 3L12 15l-4 1 1-4 9.5-9.5z"/></svg>
              </button>
            </template>
          </div>
          <div v-if="groupInfo?.maxMembers" class="detail-item">
            <span class="detail-label">最大人数</span>
            <span class="detail-value">{{ groupInfo.maxMembers }}</span>
          </div>
          <div v-if="groupInfo?.createdAt" class="detail-item">
            <span class="detail-label">创建时间</span>
            <span class="detail-value">{{ formatDate(groupInfo.createdAt) }}</span>
          </div>
        </div>

        <!-- 群操作按钮 -->
        <div v-if="canManageGroup" class="group-actions">
          <button class="group-action-btn" @click="showAddMemberDialog = true">
            <svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><line x1="12" y1="5" x2="12" y2="19" /><line x1="5" y1="12" x2="19" y2="12" /></svg>
            添加成员
          </button>
          <button class="group-action-btn" @click="showInviteLinks = true">
            <svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><path d="M10 13a5 5 0 0 0 7.54.54l3-3a5 5 0 0 0-7.07-7.07l-1.72 1.71"/><path d="M14 11a5 5 0 0 0-7.54-.54l-3 3a5 5 0 0 0 7.07 7.07l1.71-1.71"/></svg>
            邀请链接
          </button>
          <button v-if="isOwner" class="group-action-btn" @click="emit('push', 'GroupPermission', { roomId: conversation?.id })">
            <svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><path d="M12 22s8-4 8-10V5l-8-3-8 3v7c0 6 8 10 8 10z"/></svg>
            权限设置
          </button>
          <button class="group-action-btn danger" @click="handleLeaveGroup">
            <svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><path d="M9 21H5a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2h4"/><polyline points="16 17 21 12 16 7"/><line x1="21" y1="12" x2="9" y2="12"/></svg>
            {{ isOwner ? '解散群聊' : '退出群聊' }}
          </button>
        </div>

        <div class="members-section">
          <!-- 群主 -->
          <template v-if="owners.length > 0">
            <div class="members-header">
              <span class="members-title">群主 ({{ owners.length }})</span>
            </div>
            <div v-for="member in owners" :key="'owner_'+member.userId" class="member-item" @click="emit('push', 'UserProfile', { userId: member.userId, currentUserId })">
              <div class="member-avatar" :style="{ background: getAvatarColor(member.userId) }">
                {{ member.nickname.charAt(0).toUpperCase() }}
              </div>
              <div class="member-main">
                <div class="member-info">
                  <span class="member-name">{{ member.nickname }}</span>
                  <span class="member-role owner">
                    <svg width="12" height="12" viewBox="0 0 24 24" fill="currentColor"><path d="M2 20h20v-4H2v4zm2-3h2v2H4v-2zM2 4l5 4 5-6 5 6 5-4v12H2V4z"/></svg>
                    群主
                  </span>
                </div>
              </div>
            </div>
          </template>
          <!-- 管理员 -->
          <template v-if="admins.length > 0">
            <div class="members-header">
              <span class="members-title">管理员 ({{ admins.length }})</span>
            </div>
            <div v-for="member in admins" :key="'admin_'+member.userId" class="member-item" @click="emit('push', 'UserProfile', { userId: member.userId, currentUserId })">
              <div class="member-avatar" :style="{ background: getAvatarColor(member.userId) }">
                {{ member.nickname.charAt(0).toUpperCase() }}
              </div>
              <div class="member-main">
                <div class="member-info">
                  <span class="member-name">{{ member.nickname }}</span>
                  <span class="member-role admin">
                    <svg width="11" height="11" viewBox="0 0 24 24" fill="currentColor"><path d="M12 1L3 5v6c0 5.55 3.84 10.74 9 12 5.16-1.26 9-6.45 9-12V5l-9-4z"/></svg>
                    管理员
                  </span>
                  <span v-if="canManageGroup && member.muted" class="member-role muted">
                    <svg width="11" height="11" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.5"><path d="M11 5L6 9H2v6h4l5 4V5z"/><line x1="23" y1="9" x2="17" y2="15"/><line x1="17" y1="9" x2="23" y2="15"/></svg>
                    禁言
                  </span>
                </div>
              </div>
              <div v-if="canManageGroup && member.userId !== currentUserId" class="member-actions">
                <button v-if="isOwner" class="member-action-btn" :title="member.role === 1 ? '取消管理员' : '设为管理员'" @click.stop="toggleAdmin(member)">
                  <svg v-if="member.role === 1" width="14" height="14" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><path d="M12 22s8-4 8-10V5l-8-3-8 3v7c0 6 8 10 8 10z"/></svg>
                </button>
                <button v-if="isOwner" class="member-action-btn transfer" title="转让群主" @click.stop="handleTransferOwner(member)">
                  <svg width="14" height="14" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><polyline points="17 1 21 5 17 9"/><path d="M3 11V9a4 4 0 0 1 4-4h14"/><polyline points="7 23 3 19 7 15"/><path d="M21 13v2a4 4 0 0 1-4 4H3"/></svg>
                </button>
                <button class="member-action-btn" :title="member.muted ? '取消禁言' : '禁言'" @click.stop="toggleMute(member)">
                  <svg v-if="!member.muted" width="14" height="14" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><path d="M11 5L6 9H2v6h4l5 4V5z"/><line x1="23" y1="9" x2="17" y2="15"/><line x1="17" y1="9" x2="23" y2="15"/></svg>
                  <svg v-else width="14" height="14" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><path d="M11 5L6 9H2v6h4l5 4V5z"/></svg>
                </button>
                <button class="member-action-btn danger" title="移出群聊" @click.stop="handleRemoveMember(member)">
                  <svg width="14" height="14" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><line x1="18" y1="6" x2="6" y2="18" /><line x1="6" y1="6" x2="18" y2="18" /></svg>
                </button>
              </div>
            </div>
          </template>
          <!-- 普通成员 -->
          <template v-if="normalMembers.length > 0">
            <div class="members-header">
              <span class="members-title">成员 ({{ normalMembers.length }})</span>
            </div>
            <div v-for="member in normalMembers" :key="'member_'+member.userId" class="member-item" @click="emit('push', 'UserProfile', { userId: member.userId, currentUserId })">
              <div class="member-avatar" :style="{ background: getAvatarColor(member.userId) }">
                {{ member.nickname.charAt(0).toUpperCase() }}
              </div>
              <div class="member-main">
                <div class="member-info">
                  <span class="member-name">{{ member.nickname }}</span>
                  <span v-if="canManageGroup && member.muted" class="member-role muted">
                    <svg width="11" height="11" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.5"><path d="M11 5L6 9H2v6h4l5 4V5z"/><line x1="23" y1="9" x2="17" y2="15"/><line x1="17" y1="9" x2="23" y2="15"/></svg>
                    禁言
                  </span>
                </div>
              </div>
              <div v-if="canManageGroup && member.userId !== currentUserId" class="member-actions">
                <button v-if="isOwner" class="member-action-btn" title="设为管理员" @click.stop="toggleAdmin(member)">
                  <svg width="14" height="14" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><path d="M12 22s8-4 8-10V5l-8-3-8 3v7c0 6 8 10 8 10z" stroke-dasharray="4 2"/></svg>
                </button>
                <button class="member-action-btn" :title="member.muted ? '取消禁言' : '禁言'" @click.stop="toggleMute(member)">
                  <svg v-if="!member.muted" width="14" height="14" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><path d="M11 5L6 9H2v6h4l5 4V5z"/><line x1="23" y1="9" x2="17" y2="15"/><line x1="17" y1="9" x2="23" y2="15"/></svg>
                  <svg v-else width="14" height="14" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><path d="M11 5L6 9H2v6h4l5 4V5z"/></svg>
                </button>
                <button class="member-action-btn danger" title="移出群聊" @click.stop="handleRemoveMember(member)">
                  <svg width="14" height="14" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><line x1="18" y1="6" x2="6" y2="18" /><line x1="6" y1="6" x2="18" y2="18" /></svg>
                </button>
                <button v-if="isOwner" class="member-action-btn transfer" title="转让群主" @click.stop="handleTransferOwner(member)">
                  <svg width="14" height="14" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><polyline points="17 1 21 5 17 9"/><path d="M3 11V9a4 4 0 0 1 4-4h14"/><polyline points="7 23 3 19 7 15"/><path d="M21 13v2a4 4 0 0 1-4 4H3"/></svg>
                </button>
              </div>
            </div>
          </template>
        </div>

        <!-- 添加成员对话框（Telegram 风格） -->
        <Teleport to="body">
          <Transition name="tg-dialog">
            <div v-if="showAddMemberDialog" class="tg-overlay" @click.self="showAddMemberDialog = false">
              <div class="tg-modal tg-modal-sm">
                <div class="tg-modal-header">
                  <span class="tg-modal-title">添加群成员</span>
                  <button class="tg-modal-close" @click="showAddMemberDialog = false">
                    <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><line x1="18" y1="6" x2="6" y2="18"/><line x1="6" y1="6" x2="18" y2="18"/></svg>
                  </button>
                </div>
                <div class="tg-modal-body">
                  <div v-if="availableFriends.length > 0" class="am-list">
                    <div v-for="friend in availableFriends" :key="friend.friendId" class="am-item">
                      <div class="am-avatar" :style="{ background: getAvatarColor(friend.friendId) }">
                        {{ friend.nickname.charAt(0).toUpperCase() }}
                      </div>
                      <span class="am-name">{{ friend.remark || friend.nickname }}</span>
                      <button
                        class="am-btn"
                        :disabled="addingMemberId === friend.friendId"
                        @click="handleAddMember(friend)"
                      >
                        {{ addingMemberId === friend.friendId ? '添加中...' : '添加' }}
                      </button>
                    </div>
                  </div>
                  <div v-else class="am-empty">暂无可添加的好友</div>
                </div>
              </div>
            </div>
          </Transition>
        </Teleport>
      </template>

      <!-- 邀请链接面板 -->
      <InviteLinkPanel v-if="showInviteLinks && isGroup && groupInfo" :group-id="groupInfo.id" :group-name="groupInfo.name" :member-count="groupInfo.memberCount" @close="showInviteLinks = false" />
    </aside>
</template>

<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { useMessage, NButton } from 'naive-ui'
import { getUserProfile } from '@/api/user'
import { useFriendStore } from '@/stores/useFriendStore'
import { showConfirm } from '@/composables/useConfirm'
import { addGroupMember, removeGroupMember, setGroupAdmin, transferOwner, muteMember, updateGroupInfo, leaveGroup, dissolveGroup } from '@/api/group'
import type { UserProfile, FriendInfo, GroupMember, Conversation } from '@/types'
import PanelHeader from './PanelHeader.vue'
import InviteLinkPanel from './InviteLinkPanel.vue'

const props = defineProps<{
  conversation: Conversation | undefined
  friendInfo: FriendInfo | undefined
  members: GroupMember[]
  currentUserId: string
  panelIndex?: number
}>()

const emit = defineEmits<{
  close: []
  refresh: []
  push: [type: string, props?: Record<string, unknown>]
  friendDeleted: [userId: string]
}>()

const message = useMessage()
const friendStore = useFriendStore()

/** 群成员搜索关键词 */
const memberQuery = ref('')

/** 好友详细资料（从 API 获取，包含 bio、phone、共同群聊数等） */
const userProfile = ref<UserProfile | null>(null)
const deleteFriendLoading = ref(false)

const AVATAR_COLORS = ['#E17076','#7BC862','#EE7E6D','#6EC9CB','#65AADD','#A695E7','#EE7EAE','#6EC9CB','#FAA774','#7BC862']

const isGroup = computed(() => props.conversation?.roomType === 1)
const groupInfo = computed(() => props.conversation)
const avatarColor = computed(() => {
  if (isGroup.value) return AVATAR_COLORS[Math.abs(parseInt(props.conversation?.id ?? '0', 10)) % AVATAR_COLORS.length]
  return AVATAR_COLORS[Math.abs(parseInt(props.friendInfo?.friendId ?? '0', 10)) % AVATAR_COLORS.length]
})
const initial = computed(() => (props.friendInfo?.nickname ?? '?').charAt(0).toUpperCase())
const groupInitial = computed(() => (props.conversation?.name ?? '?').charAt(0).toUpperCase())

// 权限判断
const currentMemberInfo = computed(() => props.members.find(m => String(m.userId) === String(props.currentUserId)))
const isOwner = computed(() => currentMemberInfo.value?.role === 2)
const isAdmin = computed(() => currentMemberInfo.value?.role === 1)
const canManageGroup = computed(() => isOwner.value || isAdmin.value)

/** 成员列表：按关键词过滤 */
const filteredMembers = computed(() => {
  if (!memberQuery.value.trim()) return props.members
  const q = memberQuery.value.trim().toLowerCase()
  return props.members.filter(m => m.nickname.toLowerCase().includes(q))
})

/** 按角色分区：群主、管理员、普通成员 */
const owners = computed(() => filteredMembers.value.filter(m => m.role === 2))
const admins = computed(() => filteredMembers.value.filter(m => m.role === 1))
const normalMembers = computed(() => filteredMembers.value.filter(m => m.role === 0))

// 群公告编辑
const editingAnnouncement = ref(false)
const announcementText = ref('')

function startEditAnnouncement(): void {
  announcementText.value = groupInfo.value?.announcement ?? ''
  editingAnnouncement.value = true
}

async function saveAnnouncement(): Promise<void> {
  if (!groupInfo.value) return
  try {
    await updateGroupInfo(groupInfo.value.id, { announcement: announcementText.value })
    groupInfo.value.announcement = announcementText.value
    editingAnnouncement.value = false
    message.success('群公告已更新')
    emit('refresh')
  } catch { /* 拦截器已处理 */ }
}

// 添加成员
const showAddMemberDialog = ref(false)
const showInviteLinks = ref(false)
const addingMemberId = ref<string | null>(null)
const availableFriends = computed(() => {
  const memberIds = new Set(props.members.map(m => String(m.userId)))
  return friendStore.friends.filter(f => !memberIds.has(String(f.friendId)))
})

async function handleAddMember(friend: FriendInfo): Promise<void> {
  if (!groupInfo.value) return
  addingMemberId.value = friend.friendId
  try {
    await addGroupMember(groupInfo.value.id, friend.friendId)
    message.success(`已添加 ${friend.nickname}`)
    showAddMemberDialog.value = false
    emit('refresh')
  } catch { /* 拦截器已处理 */ } finally {
    addingMemberId.value = null
  }
}

// 移除成员
async function handleRemoveMember(member: GroupMember): Promise<void> {
  if (!groupInfo.value) return
  const ok = await showConfirm({
    content: `将「${member.nickname}」移出群聊？`,
    description: '该成员将无法再查看群聊消息。',
    confirmText: '移出',
    danger: true,
  })
  if (!ok) return
  try {
    await removeGroupMember(groupInfo.value.id, member.userId)
    message.success(`已移出 ${member.nickname}`)
    emit('refresh')
  } catch { /* 拦截器已处理 */ }
}

// 设置/取消管理员
async function toggleAdmin(member: GroupMember): Promise<void> {
  if (!groupInfo.value) return
  // 在 await 前缓存旧值，防止 WebSocket 推送在 await 期间修改响应式数据导致通知文案反
  const wasAdmin = member.role === 1
  try {
    await setGroupAdmin(groupInfo.value.id, member.userId, !wasAdmin)
    message.success(wasAdmin ? `已取消 ${member.nickname} 的管理员` : `已将 ${member.nickname} 设为管理员`)
    emit('refresh')
  } catch { /* 拦截器已处理 */ }
}

// 禁言/取消禁言
async function toggleMute(member: GroupMember): Promise<void> {
  if (!groupInfo.value) return
  // 在 await 前缓存旧值，防止 WebSocket 推送在 await 期间修改响应式数据导致通知文案反
  const wasMuted = member.muted
  try {
    await muteMember(groupInfo.value.id, member.userId, !wasMuted)
    message.success(wasMuted ? `已取消 ${member.nickname} 的禁言` : `已禁言 ${member.nickname}`)
    emit('refresh')
  } catch { /* 拦截器已处理 */ }
}

// 转让群主
async function handleTransferOwner(member: GroupMember): Promise<void> {
  if (!groupInfo.value) return
  const ok = await showConfirm({
    content: `将群主转让给「${member.nickname}」？`,
    description: '转让后你将失去群主权限，此操作不可撤销。',
    confirmText: '转让',
  })
  if (!ok) return
  try {
    await transferOwner(groupInfo.value!.id, member.userId)
    message.success(`已将群主转让给 ${member.nickname}`)
    emit('refresh')
  } catch { /* 拦截器已处理 */ }
}

// 退出/解散群聊
async function handleLeaveGroup(): Promise<void> {
  if (!groupInfo.value) return
  if (isOwner.value) {
    const ok = await showConfirm({
      content: '解散该群聊？',
      description: '所有成员将被移出，此操作不可撤销。',
      confirmText: '解散',
      danger: true,
    })
    if (!ok) return
    try {
      await dissolveGroup(groupInfo.value!.id)
      message.success('群聊已解散')
      emit('refresh')
      emit('close')
    } catch { /* 拦截器已处理 */ }
  } else {
    const ok = await showConfirm({
      content: '退出该群聊？',
      description: '退出后你将不再接收此群聊的消息。',
      confirmText: '退出',
      danger: true,
    })
    if (!ok) return
    try {
      await leaveGroup(groupInfo.value!.id)
      message.success('已退出群聊')
      emit('refresh')
      emit('close')
    } catch { /* 拦截器已处理 */ }
  }
}

/** 监听会话/好友变化：私聊时获取用户详细资料 */
watch(() => [props.conversation, props.friendInfo], async () => {
  if (!isGroup.value && props.friendInfo?.friendId) {
    try {
      const res = await getUserProfile(props.friendInfo.friendId)
      userProfile.value = res.data.data
    } catch {
      userProfile.value = null
    }
  } else {
    userProfile.value = null
    editingAnnouncement.value = false
    memberQuery.value = ''
  }
}, { immediate: true })

/** 格式化最后在线时间为可读文本 */
function formatLastSeen(isoStr: string): string {
  try {
    const date = new Date(isoStr)
    const now = new Date()
    const diffMs = now.getTime() - date.getTime()
    const diffMin = Math.floor(diffMs / 60000)

    if (diffMin < 1) return '刚刚'
    if (diffMin < 60) return `${diffMin} 分钟前`

    const diffHour = Math.floor(diffMin / 60)
    if (diffHour < 24) return `${diffHour} 小时前`

    const diffDay = Math.floor(diffHour / 24)
    if (diffDay < 7) return `${diffDay} 天前`

    return date.toLocaleDateString()
  } catch {
    return isoStr
  }
}

function getAvatarColor(id: string): string {
  return AVATAR_COLORS[Math.abs(parseInt(id, 10) || 0) % AVATAR_COLORS.length]
}

function formatDate(isoStr: string): string {
  try {
    const date = new Date(isoStr)
    if (isNaN(date.getTime())) return isoStr
    return date.toLocaleDateString('zh-CN', { year: 'numeric', month: '2-digit', day: '2-digit' })
  } catch {
    return isoStr
  }
}

function close() { emit('close') }

async function handleDeleteFriend(): Promise<void> {
  const targetId = userProfile.value?.userId || props.friendInfo?.friendId
  if (!targetId || deleteFriendLoading.value) return
  const name = userProfile.value?.nickname || props.friendInfo?.nickname || ''
  const ok = await showConfirm({
    content: `删除好友「${name}」？`,
    description: '你们的聊天记录和会话将会保留。',
    confirmText: '删除',
    danger: true,
  })
  if (!ok) return
  deleteFriendLoading.value = true
  try {
    await friendStore.removeFriend(targetId!)
    message.success('好友已删除')
    emit('friendDeleted', targetId!)
    emit('close')
  } catch { /* 拦截器已处理 */ } finally {
    deleteFriendLoading.value = false
  }
}
</script>

<style scoped>
.profile-panel {
  width: 360px;
  height: 100%;
  background: var(--bg-primary);
  display: flex;
  flex-direction: column;
  flex-shrink: 0;
}

.profile-hero {
  padding: 24px 16px;
  text-align: center;
  border-bottom: 1px solid var(--border-light);
}
.profile-avatar {
  width: 80px;
  height: 80px;
  border-radius: 50%;
  display: flex;
  align-items: center;
  justify-content: center;
  color: #fff;
  font-size: 28px;
  font-weight: 600;
  margin: 0 auto;
}
.profile-name {
  margin-top: 10px;
  font-size: 17px;
  font-weight: 600;
}
.profile-status {
  font-size: 13px;
  color: var(--text-secondary);
  margin-top: 4px;
}
.profile-status.online {
  color: var(--accent-green);
}

.profile-details {
  padding: 12px 16px;
  border-bottom: 1px solid var(--border-light);
}
.detail-item {
  padding: 8px 0;
}
.detail-label {
  font-size: 12px;
  color: var(--text-secondary);
  display: block;
  margin-bottom: 2px;
}
.detail-value {
  font-size: 14px;
  color: var(--text-primary);
}

.members-section {
  flex: 1;
  overflow-y: auto;
  padding: 8px 0;
}
.members-header {
  padding: 8px 16px;
}
.members-title {
  font-size: 13px;
  font-weight: 600;
  color: var(--accent);
}
.members-search {
  position: relative;
  padding: 0 16px 8px;
}
.search-icon {
  position: absolute;
  left: 28px;
  top: 50%;
  transform: translateY(calc(-50% - 4px));
  color: var(--text-tertiary);
  pointer-events: none;
}
.members-search-input {
  width: 100%;
  box-sizing: border-box;
  padding: 6px 8px 6px 30px;
  border: 1px solid var(--border-color);
  border-radius: 6px;
  background: var(--bg-input);
  color: var(--text-primary);
  font-size: 13px;
  font-family: inherit;
  outline: none;
  transition: border-color 0.15s;
}
.members-search-input:focus { border-color: var(--accent); }
.members-search-input::placeholder { color: var(--text-tertiary); }
.member-item {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 6px 16px;
  position: relative;
}
.member-item:hover {
  background: var(--bg-hover);
  border-radius: 6px;
}
.member-avatar {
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
/* 中间主区域：昵称 + 标识，独占 avatar 之外的全部宽度 */
.member-main {
  flex: 1;
  min-width: 0;
  overflow: hidden;
}
.member-info {
  display: flex;
  align-items: center;
  gap: 6px;
  overflow: hidden;
}
.member-name {
  font-size: 14px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.member-role {
  display: inline-flex;
  align-items: center;
  gap: 3px;
  font-size: 11px;
  padding: 1px 6px;
  border-radius: 10px;
  white-space: nowrap;
  flex-shrink: 0;
  line-height: 16px;
}
.member-role.owner { color: #e8a650; background: rgba(232, 166, 80, 0.12); }
.member-role.admin { color: #6ab2f2; background: rgba(106, 178, 242, 0.12); }
.member-role.muted { color: #e07575; background: rgba(224, 117, 117, 0.12); }

/* 群操作按钮 */
.group-actions {
  display: flex;
  gap: 8px;
  padding: 10px 16px;
  border-bottom: 1px solid var(--border-light);
}
.group-action-btn {
  display: flex;
  align-items: center;
  gap: 6px;
  padding: 6px 12px;
  border: 1px solid var(--border-color);
  border-radius: 6px;
  background: transparent;
  color: var(--text-primary);
  font-size: 13px;
  cursor: pointer;
  transition: all 0.15s;
  font-family: inherit;
}
.group-action-btn:hover { background: var(--bg-hover); }
.group-action-btn.danger { color: var(--text-danger); border-color: var(--text-danger); }
.group-action-btn.danger:hover { background: rgba(245, 108, 108, 0.1); }

/* 成员操作按钮：绝对定位脱离文档流，hover 整行时叠加浮现 */
.member-actions {
  position: absolute;
  right: 8px;
  top: 50%;
  transform: translateY(-50%);
  display: flex;
  gap: 2px;
  opacity: 0;
  pointer-events: none;
  transition: opacity 0.15s;
  background: var(--bg-primary);
  border-radius: 6px;
  padding: 0 2px;
}
.member-item:hover .member-actions {
  opacity: 1;
  pointer-events: auto;
}
.member-action-btn {
  display: flex;
  align-items: center;
  justify-content: center;
  width: 28px;
  height: 28px;
  border: none;
  background: transparent;
  border-radius: 6px;
  color: var(--text-secondary);
  cursor: pointer;
  transition: all 0.12s;
}
.member-action-btn:hover { background: var(--bg-hover); color: var(--text-primary); }
.member-action-btn.danger:hover { color: var(--text-danger); }
.member-action-btn.transfer:hover { color: #FAA774; }

/* 群公告编辑 */
.announcement-input {
  width: 100%;
  border: 1px solid var(--border-color);
  border-radius: 6px;
  padding: 8px;
  font-size: 14px;
  font-family: inherit;
  color: var(--text-primary);
  background: var(--bg-input);
  outline: none;
  resize: vertical;
  margin-top: 4px;
}
.announcement-input:focus { border-color: var(--accent); }
.announcement-actions {
  display: flex;
  gap: 8px;
  margin-top: 8px;
}
.ann-btn {
  padding: 4px 12px;
  border: none;
  border-radius: 4px;
  font-size: 12px;
  font-family: inherit;
  cursor: pointer;
  transition: background 0.15s;
}
.ann-save { background: var(--accent); color: #fff; }
.ann-save:hover { background: var(--accent-hover); }
.ann-cancel { background: var(--bg-secondary); color: var(--text-secondary); }
.ann-cancel:hover { background: var(--border-light); }
.edit-btn {
  position: absolute;
  right: 0;
  top: 0;
  display: flex;
  align-items: center;
  justify-content: center;
  width: 28px;
  height: 28px;
  border: none;
  background: transparent;
  border-radius: 6px;
  color: var(--text-secondary);
  cursor: pointer;
}
.edit-btn:hover { background: var(--bg-hover); color: var(--accent); }

/* ===== Telegram 弹窗 ===== */
.tg-overlay {
  position: fixed; inset: 0; z-index: 10000;
  display: flex; align-items: center; justify-content: center;
  background: rgba(0, 0, 0, 0.4);
}
.tg-modal {
  width: 380px; max-width: 90vw;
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
.tg-modal-body { padding: 0 20px 16px; overflow-y: auto; }

/* 动画 */
.tg-dialog-enter-active { transition: opacity 0.15s ease; }
.tg-dialog-leave-active { transition: opacity 0.12s ease; }
.tg-dialog-enter-from, .tg-dialog-leave-to { opacity: 0; }
.tg-dialog-enter-active .tg-modal { animation: tg-pop-in 0.18s cubic-bezier(0.175, 0.885, 0.32, 1.275); }
.tg-dialog-leave-active .tg-modal { animation: tg-pop-out 0.1s ease; }

@keyframes tg-pop-in { from { transform: scale(0.88); opacity: 0; } to { transform: scale(1); opacity: 1; } }
@keyframes tg-pop-out { from { transform: scale(1); opacity: 1; } to { transform: scale(0.92); opacity: 0; } }

/* ===== 添加成员列表 ===== */
.am-list { padding: 4px 0; }
.am-item {
  display: flex; align-items: center; gap: 10px; padding: 8px 0;
}
.am-avatar {
  width: 38px; height: 38px; border-radius: 50%;
  display: flex; align-items: center; justify-content: center;
  color: #fff; font-size: 15px; font-weight: 600; flex-shrink: 0;
}
.am-name { flex: 1; font-size: 14px; color: var(--text-primary); }
.am-btn {
  padding: 5px 14px; border: none; border-radius: 8px;
  background: var(--accent); color: #fff; font-size: 13px;
  font-weight: 500; cursor: pointer; font-family: inherit;
}
.am-btn:hover:not(:disabled) { opacity: 0.88; }
.am-btn:disabled { opacity: 0.5; cursor: not-allowed; }
.am-empty { text-align: center; padding: 24px 0; color: var(--text-secondary); font-size: 14px; }

.profile-actions {
  padding: 12px 16px;
  border-top: 1px solid var(--border-light);
}
</style>
