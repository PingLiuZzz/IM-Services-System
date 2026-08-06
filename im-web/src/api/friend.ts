import request from './request'
import type { ApiResult, FriendRequest, FriendInfo, CommonGroup } from '@/types'

/** 搜索用户 */
export function searchUsers(keyword: string, limit = 20) {
  return request.get<ApiResult<unknown[]>>('/friend/search', {
    params: { keyword, limit },
  })
}

/** 发送好友请求 */
export function sendFriendRequest(data: { toUserId: string; message: string }) {
  return request.post<ApiResult<void>>('/friend/request', data)
}

/** 获取待处理的好友请求 */
export function getPendingRequests() {
  return request.get<ApiResult<FriendRequest[]>>('/friend/request/pending')
}

/** 同意好友请求 */
export function acceptFriendRequest(requestId: string) {
  return request.post<ApiResult<void>>(`/friend/request/${requestId}/accept`)
}

/** 拒绝好友请求 */
export function rejectFriendRequest(requestId: string) {
  return request.post<ApiResult<void>>(`/friend/request/${requestId}/reject`)
}

/** 获取好友列表 */
export function getFriendList() {
  return request.get<ApiResult<FriendInfo[]>>('/friend/list')
}

/** 删除好友 */
export function deleteFriend(friendId: string) {
  return request.delete<ApiResult<void>>(`/friend/${friendId}`)
}

/** 获取在线好友列表 */
export function getOnlineFriends() {
  return request.get<ApiResult<FriendInfo[]>>('/friend/online')
}

/** 获取与某用户的共同群聊 */
export function getCommonGroups(userId: string) {
  return request.get<ApiResult<CommonGroup[]>>(`/friend/common-groups/${userId}`)
}
