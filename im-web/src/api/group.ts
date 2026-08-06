import request from './request'
import type { ApiResult, GroupMember, GroupPermission, InviteLink, InviteLinkInfo, ChatRoom } from '@/types'

/** 创建群聊 */
export function createGroup(data: { name: string; memberIds: string[]; avatar?: string }) {
  return request.post<ApiResult<unknown>>('/group', data)
}

/** 解散群聊 */
export function dissolveGroup(groupId: string) {
  return request.delete<ApiResult<void>>(`/group/${groupId}`)
}

/** 添加群成员 */
export function addGroupMember(groupId: string, userId: string) {
  return request.post<ApiResult<void>>(`/group/${groupId}/member`, { userId })
}

/** 移除群成员 */
export function removeGroupMember(groupId: string, userId: string) {
  return request.delete<ApiResult<void>>(`/group/${groupId}/member/${userId}`)
}

/** 退出群聊 */
export function leaveGroup(groupId: string) {
  return request.post<ApiResult<void>>(`/group/${groupId}/leave`)
}

/** 设置管理员 */
export function setGroupAdmin(groupId: string, userId: string, isAdmin: boolean) {
  return request.put<ApiResult<void>>(`/group/${groupId}/admin`, { userId, isAdmin })
}

/** 获取群成员列表 */
export function getGroupMembers(groupId: string) {
  return request.get<ApiResult<GroupMember[]>>(`/group/${groupId}/members`)
}

/** 更新群信息 */
export function updateGroupInfo(
  groupId: string,
  data: { name?: string; avatar?: string; announcement?: string },
) {
  return request.put<ApiResult<void>>(`/group/${groupId}`, data)
}

/** 转让群主 */
export function transferOwner(groupId: string, newOwnerId: string) {
  return request.post<ApiResult<void>>(`/group/${groupId}/transfer`, { newOwnerId })
}

/** 禁言/取消禁言 */
export function muteMember(groupId: string, userId: string, mute: boolean) {
  return request.post<ApiResult<void>>(`/group/${groupId}/mute`, { userId, mute })
}

/** 获取群权限配置 */
export function getGroupPermissions(groupId: string) {
  return request.get<ApiResult<GroupPermission[]>>(`/group/${groupId}/permissions`)
}

/** 修改群权限配置 */
export function updateGroupPermission(groupId: string, data: { role: number; sendMedia?: number; sendSticker?: number; mentionAll?: number; pinMessage?: number; changeInfo?: number; inviteUser?: number; kickUser?: number; muteUser?: number }) {
  return request.put<ApiResult<void>>(`/group/${groupId}/permissions`, data)
}

/** 创建邀请链接 */
export function createInviteLink(groupId: string, data: { name?: string; expireAt?: string; maxUses?: number }) {
  return request.post<ApiResult<InviteLink>>(`/group/${groupId}/invite-link`, data)
}

/** 获取群所有邀请链接 */
export function getInviteLinks(groupId: string) {
  return request.get<ApiResult<InviteLink[]>>(`/group/${groupId}/invite-links`)
}

/** 撤销邀请链接 */
export function revokeInviteLink(token: string) {
  return request.delete<ApiResult<void>>(`/group/invite-link/${token}`)
}

/** 通过邀请链接加入群 */
export function joinByInviteLink(token: string) {
  return request.post<ApiResult<ChatRoom>>(`/group/join/${token}`)
}

/** 查询邀请链接详情（卡片渲染用） */
export function getInviteLinkInfo(token: string) {
  return request.get<ApiResult<InviteLinkInfo>>(`/group/invite-link/${token}/info`)
}
