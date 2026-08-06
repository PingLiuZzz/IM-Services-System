import request from './request'
import type { ApiResult } from '@/types'

export function getRoomNotifySetting(roomId: string) {
  return request.get<ApiResult<number>>(`/room/${roomId}/notify`)
}

export function setRoomNotifySetting(roomId: string, notifyType: number) {
  return request.put<ApiResult<void>>(`/room/${roomId}/notify`, notifyType)
}
