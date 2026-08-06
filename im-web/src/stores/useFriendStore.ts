/**
 * 好友关系状态管理 (useFriendStore)
 *
 * 【核心职责】
 * 管理当前用户的好友列表、待处理好友请求、在线好友列表三块状态。
 *
 * 【数据流】
 * 登录 → fetchFriends() 拉取好友列表 → WebSocket 连接后 fetchOnlineFriends() 拉取在线好友
 *   → WebSocket USER_ONLINE/USER_OFFLINE 事件 → updateFriendOnlineStatus() 增量更新在线状态
 *
 * 【为什么 friends 和 onlineFriends 分开】
 *   - friends：全量好友列表，用于显示通讯录和会话列表中的对方名称
 *   - onlineFriends：在线好友子集，用于"在线好友"面板独立展示
 *   两者数据源不同（全量列表 vs 在线筛选），合并到一个数组会增加判断复杂度。
 *
 * 【为什么在线状态用 updateFriendOnlineStatus 增量更新而非重新 fetchFriends】
 *   在线状态变更频繁（好友上下线），全量拉取会产生不必要的网络开销。
 *   通过 WebSocket 事件增量更新单个好友的 online 字段，做到 O(1) 更新。
 */
import { defineStore } from 'pinia'
import { ref } from 'vue'
import type { FriendInfo, FriendRequest } from '@/types'
import {
  getFriendList,
  getPendingRequests,
  sendFriendRequest as apiSendRequest,
  acceptFriendRequest as apiAcceptRequest,
  rejectFriendRequest as apiRejectRequest,
  deleteFriend as apiDeleteFriend,
  getOnlineFriends as apiGetOnlineFriends,
} from '@/api/friend'

export const useFriendStore = defineStore('friend', () => {
  const friends = ref<FriendInfo[]>([])
  const pendingRequests = ref<FriendRequest[]>([])
  const loading = ref(false)

  /**
   * 拉取全量好友列表
   * 【触发时机】登录成功后、接受好友请求后
   * 【失败策略】catch 后设为空数组而非保留旧数据 —— 网络错误时旧数据可能已过期，
   *   宁可空也不展示错误的好友列表。
   */
  async function fetchFriends() {
    try {
      const res = await getFriendList()
      friends.value = res.data.data
    } catch {
      friends.value = []
    }
  }

  /**
   * 拉取待处理的好友请求
   * 【触发时机】登录成功后、收到 WebSocket FRIEND_REQUEST 事件后
   */
  async function fetchPendingRequests() {
    try {
      const res = await getPendingRequests()
      pendingRequests.value = res.data.data
    } catch {
      pendingRequests.value = []
    }
  }

  async function sendRequest(toUserId: string, message: string) {
    await apiSendRequest({ toUserId, message })
  }

  /**
   * 接受好友请求
   * 【为什么先移除请求再重新拉取好友列表】接受后该请求不再处于 pending 状态，
   *   且好友列表新增了一个条目。两步操作保证前端状态与服务端同步。
   */
  async function acceptRequest(requestId: string) {
    await apiAcceptRequest(requestId)
    pendingRequests.value = pendingRequests.value.filter(r => r.id !== requestId)
    await fetchFriends()
  }

  /**
   * 拒绝好友请求
   * 【为什么只从本地移除而不重新拉取】拒绝不影响好友列表，无需额外的网络请求。
   */
  async function rejectRequest(requestId: string) {
    await apiRejectRequest(requestId)
    pendingRequests.value = pendingRequests.value.filter(r => r.id !== requestId)
  }

  /**
   * 删除好友
   * 【为什么乐观移除】先调 API 删除，成功后从本地列表移除。
   *   如果 API 失败，抛出异常由调用方处理，本地列表保持不变。
   */
  async function removeFriend(friendId: string) {
    await apiDeleteFriend(friendId)
    friends.value = friends.value.filter(f => f.friendId !== friendId)
  }

  /**
   * 增量更新好友在线状态
   * 【为什么不在 find 不到时发起网络请求】此方法由 WebSocket 事件驱动，
   *   事件来源是服务端推送，数据可信。如果本地列表找不到说明好友列表尚未加载完成，
   *   此时忽略单次更新，等 fetchFriends 完成后会批量拉取最新状态。
   */
  function updateFriendOnlineStatus(userId: string, online: boolean) {
    const friend = friends.value.find(f => f.friendId === userId)
    if (friend) {
      friend.online = online
    }
  }

  /** 好友资料变更时同步更新本地缓存 */
  function updateFriendProfile(userId: string, nickname: string, avatar: string) {
    const friend = friends.value.find(f => f.friendId === userId)
    if (friend) {
      if (nickname) friend.nickname = nickname
      if (avatar) friend.avatar = avatar
    }
  }

  /**
   * 在线好友列表（独立于全量好友列表）
   * 【为什么需要单独的在线列表】"在线好友"面板只展示当前在线的好友，
   *   数据来源是服务端的在线筛选结果，与全量 friends 列表的数据结构和用途不同。
   */
  const onlineFriends = ref<FriendInfo[]>([])

  async function fetchOnlineFriends() {
    try {
      const res = await apiGetOnlineFriends()
      onlineFriends.value = res.data.data
    } catch {
      onlineFriends.value = []
    }
  }

  return {
    friends,
    pendingRequests,
    loading,
    onlineFriends,
    fetchFriends,
    fetchPendingRequests,
    fetchOnlineFriends,
    sendRequest,
    acceptRequest,
    rejectRequest,
    removeFriend,
    updateFriendOnlineStatus,
    updateFriendProfile,
  }
})
