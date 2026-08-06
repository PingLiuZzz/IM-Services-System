import request from './request'
import type { ApiResult, UserInfo, LoginRequest, RegisterRequest } from '@/types'

export function login(data: LoginRequest) {
  return request.post<ApiResult<UserInfo>>('/auth/login', data)
}

export function register(data: RegisterRequest) {
  return request.post<ApiResult<UserInfo>>('/auth/register', data)
}
