import { apiClient } from '../client'
import type { AiHelpAnswer, AiNoticeDraft, AiNoticeRequest, AiRemarkSuggestion, AiSettingsUpdate, AiStatus, AiUsageEntry, PageResponse } from '../types'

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

/** A notice draft from a few words, or a translation of the form. Fills the form only; nothing is saved. */
export async function draftNotice(request: AiNoticeRequest): Promise<AiNoticeDraft> {
  const { data } = await apiClient.post<AiNoticeDraft>('/ai/notice', request)
  return data
}

/** A remark suggestion from the student's marks only; the name is put back by the server. Nothing is saved. */
export async function suggestRemark(examId: string, studentId: string): Promise<AiRemarkSuggestion> {
  const { data } = await apiClient.post<AiRemarkSuggestion>('/ai/remarks', { examId, studentId })
  return data
}

/** An answer from the app's own guide only. */
export async function askHelp(question: string): Promise<AiHelpAnswer> {
  const { data } = await apiClient.post<AiHelpAnswer>('/ai/help', { question })
  return data
}
