import request from './request'
import type { ApiResult } from '@/types'

export interface FileUploadResult {
  url: string
  fileName: string
  fileSize: number
}

export function uploadFile(file: File, type: 'image' | 'file' | 'voice' | 'video' = 'file') {
  const formData = new FormData()
  formData.append('file', file)
  formData.append('type', type)
  return request.post<ApiResult<FileUploadResult>>('/file/upload', formData, {
    headers: { 'Content-Type': 'multipart/form-data' },
  })
}
