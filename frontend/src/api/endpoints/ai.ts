import { apiClient } from '../client'
import type { AiSettingsUpdate, AiStatus, AiUsageEntry, PageResponse } from '../types'

/* AI assistant, phase 1 (2026-11-07). The key and the provider live on the server only. */

/** Whether the AI buttons show for this school, and how many requests are left this month. */
export async function fetchAiStatus(): Promise<AiStatus> {
  const { data } = await apiClient.get<AiStatus>('/ai/status')
  return data
}

export async function fetchAiSettings(): Promise<AiStatus> {
  const { data } = await apiClient.get<AiStatus>('/settings/ai')
  return data
}

export async function updateAiSettings(update: AiSettingsUpdate): Promise<AiStatus> {
  const { data } = await apiClient.put<AiStatus>('/settings/ai', update)
  return data
}

/** The AI log, newest first. It never holds the text that was sent or received. */
export async function fetchAiUsage(page: number, size: number): Promise<PageResponse<AiUsageEntry>> {
  const { data } = await apiClient.get<PageResponse<AiUsageEntry>>('/settings/ai/usage', { params: { page, size } })
  return data
}
