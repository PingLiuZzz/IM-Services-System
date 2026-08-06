import request from './request'
import type { ApiResult, ChatRoom, ChatMessage } from '@/types'

export function getPublicRooms() {
  return request.get<ApiResult<ChatRoom[]>>('/chatroom/public')
}

export function getUserRooms(userId: string) {
  return request.get<ApiResult<ChatRoom[]>>(`/chatroom/user/${userId}`)
}

/** 标记房间已读 */
export function markRoomAsRead(roomId: string, lastReadMsgId: string) {
  return request.post<ApiResult<void>>(`/chatroom/${roomId}/read`, { lastReadMsgId })
}

export function joinRoom(roomId: string, userId: string) {
  return request.post<ApiResult<void>>(`/chatroom/${roomId}/join`, null, {
    params: { userId },
  })
}

export function getHistory(roomId: string, lastMsgId?: string, limit = 50) {
  return request.get<ApiResult<ChatMessage[]>>(`/message/history/${roomId}`, {
    params: { lastMsgId, limit },
  })
}

/** 获取或创建私聊房间 */
export function getOrCreatePrivateRoom(friendId: string) {
  return request.post<ApiResult<ChatRoom>>('/chatroom/private', { friendId })
}

/** 获取私聊历史消息 */
export function getPrivateHistory(friendId: string, lastMsgId?: string, limit = 50) {
  return request.get<ApiResult<ChatMessage[]>>('/message/private/history', {
    params: { friendId, lastMsgId, limit },
  })
}

/** 搜索消息 */
export function searchMessages(keyword: string, roomId?: string, limit = 50) {
  return request.get<ApiResult<ChatMessage[]>>('/message/search', {
    params: { keyword, roomId, limit },
  })
}

/** 围绕指定消息加载上下文（搜索跳转定位用） */
export function getMessagesAround(roomId: string, msgId: string, before = 25, after = 25) {
  return request.get<ApiResult<ChatMessage[]>>(`/message/around/${roomId}/${msgId}`, {
    params: { before, after },
  })
}

/** 离开聊天室（逻辑删除） */
export function leaveRoom(roomId: string) {
  return request.post<ApiResult<void>>(`/chatroom/${roomId}/leave`)
}

/** 归档会话（隐藏但不退出） */
export function archiveRoom(roomId: string) {
  return request.post<ApiResult<void>>(`/chatroom/${roomId}/hide`)
}

/** 取消归档（恢复显示） */
export function unarchiveRoom(roomId: string) {
  return request.post<ApiResult<void>>(`/chatroom/${roomId}/unhide`)
}

/** 获取已归档的会话列表 */
export function getArchivedRooms() {
  return request.get<ApiResult<ChatRoom[]>>('/chatroom/archived')
}

/** 编辑消息 */
export function editMessage(msgId: string, content: string) {
  return request.put<ApiResult<ChatMessage>>(`/message/edit/${msgId}`, { content })
}

/** 转发消息 */
export function forwardMessage(msgId: string, targetRoomIds: string[]) {
  return request.post<ApiResult<void>>('/message/forward', { msgId, targetRoomIds })
}

/** 置顶消息 */
export function pinMessage(msgId: string) {
  return request.post<ApiResult<void>>(`/message/pin/${msgId}`)
}

/** 取消置顶 */
export function unpinMessage(roomId: string) {
  return request.delete<ApiResult<void>>(`/message/pin/${roomId}`)
}

/** 获取置顶消息 */
export function getPinnedMessage(roomId: string) {
  return request.get<ApiResult<ChatMessage>>(`/message/pinned/${roomId}`)
}
