import { apiClient } from '../client'
import type { SystemInfo } from '../types'

/** GET /api/v1/system/info */
export async function fetchSystemInfo(): Promise<SystemInfo> {
  const { data } = await apiClient.get<SystemInfo>('/system/info')
  return data
}
