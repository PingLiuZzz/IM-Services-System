import request from './request'
import type { ApiResult, GlobalSearchResult } from '@/types'

/** 全局搜索 */
export function globalSearch(keyword: string, limit = 5) {
  return request.get<ApiResult<GlobalSearchResult>>('/search/global', {
    params: { keyword, limit },
  })
}
