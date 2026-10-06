import { apiClient } from '../client'
import type {
  MessageEntry,
  MessagingSettings,
  MessagingSummary,
  OutboxStatus,
  PageResponse,
  ParentAlert,
  StudentDetail,
} from '../types'

/* Parent alerts by SMS and WhatsApp (STEP 2G-a). */

export async function fetchMessagingSettings(): Promise<MessagingSettings> {
  const { data } = await apiClient.get<MessagingSettings>('/messaging/settings')
  return data
}

export async function updateMessagingSettings(settings: MessagingSettings): Promise<MessagingSettings> {
  const { data } = await apiClient.put<MessagingSettings>('/messaging/settings', settings)
  return data
}

export interface MessageFilters {
  status?: OutboxStatus
  alert?: ParentAlert
  from?: string
  to?: string
}

export async function fetchMessages(page: number, size: number, filters: MessageFilters): Promise<PageResponse<MessageEntry>> {
  const { data } = await apiClient.get<PageResponse<MessageEntry>>('/messaging/messages', {
    params: { page, size, ...filters },
  })
  return data
}

export async function fetchMessagingSummary(): Promise<MessagingSummary> {
  const { data } = await apiClient.get<MessagingSummary>('/messaging/summary')
  return data
}

export async function sendMessageAgain(id: string): Promise<MessageEntry> {
  const { data } = await apiClient.post<MessageEntry>(`/messaging/messages/${id}/send-again`)
  return data
}

/** A parent's choices, recorded by the office. */
export async function setGuardianAlerts(
  studentId: string,
  guardianId: string,
  choices: { alertsOptOut: boolean; whatsappAgreed: boolean },
): Promise<StudentDetail> {
  const { data } = await apiClient.put<StudentDetail>(`/students/${studentId}/guardians/${guardianId}/alerts`, choices)
  return data
}
