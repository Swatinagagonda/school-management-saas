import { apiClient } from '../client'
import type {
  Homework,
  HomeworkAlertSettings,
  HomeworkLists,
  HomeworkPayload,
  HomeworkPostOption,
  HomeworkSummary,
} from '../types'

/* Homework for staff (owner, 2026-11-06). The portal's own calls are in portal.ts. */

export async function fetchHomeworkLists(): Promise<HomeworkLists> {
  const { data } = await apiClient.get<HomeworkLists>('/homework')
  return data
}

export async function fetchHomeworkOptions(): Promise<HomeworkPostOption[]> {
  const { data } = await apiClient.get<HomeworkPostOption[]>('/homework/options')
  return data
}

/** The next day the school works after `from` (today if not given), skipping holidays. */
export async function fetchNextSchoolDay(from?: string): Promise<string> {
  const { data } = await apiClient.get<string>('/homework/next-school-day', { params: from ? { from } : undefined })
  return data
}

export async function postHomework(payload: HomeworkPayload): Promise<Homework> {
  const { data } = await apiClient.post<Homework>('/homework', payload)
  return data
}

export async function updateHomework(id: string, payload: HomeworkPayload): Promise<Homework> {
  const { data } = await apiClient.put<Homework>(`/homework/${id}`, payload)
  return data
}

export async function repeatHomework(id: string, dueOn: string): Promise<Homework> {
  const { data } = await apiClient.post<Homework>(`/homework/${id}/repeat`, { dueOn })
  return data
}

/** Urgent: sent to families at once, and left out of the evening message. */
export async function sendHomeworkNow(id: string): Promise<Homework> {
  const { data } = await apiClient.post<Homework>(`/homework/${id}/send-now`)
  return data
}

export async function fetchHomeworkSummary(): Promise<HomeworkSummary> {
  const { data } = await apiClient.get<HomeworkSummary>('/homework/summary')
  return data
}

export async function fetchHomeworkAlertSettings(): Promise<HomeworkAlertSettings> {
  const { data } = await apiClient.get<HomeworkAlertSettings>('/messaging/settings/homework')
  return data
}

export async function saveHomeworkAlertSettings(settings: HomeworkAlertSettings): Promise<HomeworkAlertSettings> {
  const { data } = await apiClient.put<HomeworkAlertSettings>('/messaging/settings/homework', settings)
  return data
}

export async function deleteHomework(id: string): Promise<void> {
  await apiClient.delete(`/homework/${id}`)
}

export async function uploadHomeworkFile(id: string, file: Blob, fileName: string): Promise<Homework> {
  const form = new FormData()
  form.append('file', file, fileName)
  const { data } = await apiClient.post<Homework>(`/homework/${id}/files`, form, {
    headers: { 'Content-Type': 'multipart/form-data' },
    // A 5 MB photo on a slow phone connection.
    timeout: 120_000,
  })
  return data
}

export async function removeHomeworkFile(fileId: string): Promise<Homework> {
  const { data } = await apiClient.delete<Homework>(`/homework/files/${fileId}`)
  return data
}

/** An attachment's address for staff; open it with openHomeworkFile. */
export function staffHomeworkFilePath(fileId: string): string {
  return `/homework/files/${fileId}`
}

/**
 * Opens an attachment in a new tab. The file needs the sign-in token, so it is fetched first and shown from
 * the browser's memory. The tab is opened before the wait, or a phone's pop-up blocker would stop it.
 */
export async function openHomeworkFile(path: string, fileName: string): Promise<void> {
  const tab = window.open('', '_blank')
  try {
    const { data } = await apiClient.get<Blob>(path, { responseType: 'blob', timeout: 60_000 })
    const url = URL.createObjectURL(data)
    if (tab) {
      tab.location.href = url
    } else {
      const link = document.createElement('a')
      link.href = url
      link.download = fileName
      document.body.appendChild(link)
      link.click()
      document.body.removeChild(link)
    }
    // Long enough for the tab to load it.
    window.setTimeout(() => URL.revokeObjectURL(url), 60_000)
  } catch (error) {
    tab?.close()
    throw error
  }
}
