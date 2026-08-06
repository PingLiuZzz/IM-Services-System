import request from './request'
import type { ApiResult, UserProfile, UserSession } from '@/types'

export function getUserProfile(userId: string) {
  return request.get<ApiResult<UserProfile>>(`/user/profile/${userId}`)
}

export function updateProfile(data: { nickname?: string; bio?: string; avatar?: string }) {
  return request.put<ApiResult<void>>('/user/profile', data)
}

export function updatePrivacy(data: { whoCanAddMe?: number; whoCanSeePhone?: number; whoCanSeeLastSeen?: number }) {
  return request.put<ApiResult<void>>('/user/privacy', data)
}

export function updateNotifySetting(data: { notifySound?: number; notifyPreview?: number; notifyDesktop?: number; notifyCall?: number }) {
  return request.put<ApiResult<void>>('/user/notify', data)
}

export function getNotifySettings() {
  return request.get<ApiResult<Record<string, number>>>('/user/notify/settings')
}

export function changePassword(data: { oldPassword: string; newPassword: string }) {
  return request.put<ApiResult<void>>('/user/password', data)
}

export function updateProfileExtended(data: { nickname?: string; bio?: string; avatar?: string; phone?: string; email?: string; gender?: number; birthday?: string }) {
  return request.put<ApiResult<void>>('/user/profile', data)
}

export function getPrivacySettings() {
  return request.get<ApiResult<Record<string, number>>>('/user/privacy/settings')
}

/** 获取所有活跃设备会话 */
export function getUserSessions() {
  return request.get<ApiResult<UserSession[]>>('/user/sessions')
}

/** 获取当前会话 ID */
export function getCurrentSessionId() {
  return request.get<ApiResult<string>>('/user/sessions/current')
}

/** 终止指定设备会话 */
export function terminateSession(sessionId: string) {
  return request.delete<ApiResult<void>>(`/user/sessions/${sessionId}`)
}

/** 终止除当前会话外的所有其他设备会话 */
export function terminateOtherSessions() {
  return request.delete<ApiResult<number>>('/user/sessions/others')
}
