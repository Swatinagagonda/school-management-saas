import { apiClient } from '../client'
import type {
  ChannelStatusResponse,
  NotificationResponse,
  PageResponse,
  UnreadCountResponse,
} from '../types'

/**
 * The caller's own inbox.
 *
 * No id parameter anywhere: the server resolves the recipient from the token,
 * so there is no endpoint here that could be pointed at somebody else.
 */
export async function fetchNotifications(
  unreadOnly = false,
  page = 0,
  size = 20,
): Promise<PageResponse<NotificationResponse>> {
  const { data } = await apiClient.get<PageResponse<NotificationResponse>>('/notifications', {
    params: { unreadOnly, page, size },
  })
  return data
}

/** The badge. Deliberately its own endpoint -- it is polled, the inbox is not. */
export async function fetchUnreadCount(): Promise<UnreadCountResponse> {
  const { data } = await apiClient.get<UnreadCountResponse>('/notifications/unread-count')
  return data
}

export async function markNotificationRead(id: string): Promise<NotificationResponse> {
  const { data } = await apiClient.patch<NotificationResponse>(`/notifications/${id}/read`)
  return data
}

export async function markAllNotificationsRead(): Promise<UnreadCountResponse> {
  const { data } = await apiClient.post<UnreadCountResponse>('/notifications/read-all')
  return data
}

/**
 * Which channels actually deliver.
 *
 * Fetched rather than assumed, so the "in-app only" banner disappears by
 * itself when an email adapter is registered -- and, more importantly, cannot
 * keep appearing because somebody forgot to remove a hard-coded string.
 */
export async function fetchChannelStatus(): Promise<ChannelStatusResponse> {
  const { data } = await apiClient.get<ChannelStatusResponse>('/notifications/channels')
  return data
}
