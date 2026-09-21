import { apiClient } from '../client'
import type {
  NoticeRequest,
  NoticeResponse,
  NoticeStatus,
  PageResponse,
  PublishNoticeResponse,
} from '../types'

/* ------------------------------------------------------------------ board */

/**
 * Notices that are live right now, pinned first.
 *
 * Behind `notice:read`, and the only notice endpoint read-only staff can
 * reach. Drafts, expired and scheduled notices are filtered on the server, so
 * they never arrive here to be accidentally rendered.
 */
export async function fetchNoticeBoard(): Promise<NoticeResponse[]> {
  const { data } = await apiClient.get<NoticeResponse[]>('/notices/board')
  return data
}

/* ----------------------------------------------------------- management */

export async function fetchNotices(
  status?: NoticeStatus,
  page = 0,
  size = 20,
): Promise<PageResponse<NoticeResponse>> {
  const { data } = await apiClient.get<PageResponse<NoticeResponse>>('/notices', {
    params: { status, page, size },
  })
  return data
}

export async function fetchNotice(id: string): Promise<NoticeResponse> {
  const { data } = await apiClient.get<NoticeResponse>(`/notices/${id}`)
  return data
}

export async function createNotice(payload: NoticeRequest): Promise<NoticeResponse> {
  const { data } = await apiClient.post<NoticeResponse>('/notices', payload)
  return data
}

export async function updateNotice(
  id: string,
  payload: NoticeRequest,
): Promise<NoticeResponse> {
  const { data } = await apiClient.put<NoticeResponse>(`/notices/${id}`, payload)
  return data
}

/**
 * One-way. Returns what the fan-out achieved, not just success.
 *
 * The caller must show `deliveryNote`: publishing to parents currently
 * succeeds and reaches nobody, and that is the thing a school needs to be
 * told at the moment it happens.
 */
export async function publishNotice(id: string): Promise<PublishNoticeResponse> {
  const { data } = await apiClient.post<PublishNoticeResponse>(`/notices/${id}/publish`)
  return data
}

export async function archiveNotice(id: string): Promise<NoticeResponse> {
  const { data } = await apiClient.post<NoticeResponse>(`/notices/${id}/archive`)
  return data
}

/** Drafts only. A published notice must be archived instead. */
export async function deleteNotice(id: string): Promise<void> {
  await apiClient.delete(`/notices/${id}`)
}
