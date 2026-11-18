import { apiClient } from '../client'
import type {
  PeriodSlotRequest,
  PeriodSlotResponse,
  TimetableEntryRequest,
  TimetableEntryResponse,
  TimetableGridResponse,
} from '../types'

/* ------------------------------------------------------------ bell schedule */

export async function fetchPeriodSlots(): Promise<PeriodSlotResponse[]> {
  const { data } = await apiClient.get<PeriodSlotResponse[]>('/timetable/period-slots')
  return data
}

export async function createPeriodSlot(
  payload: PeriodSlotRequest,
): Promise<PeriodSlotResponse> {
  const { data } = await apiClient.post<PeriodSlotResponse>('/timetable/period-slots', payload)
  return data
}

export async function updatePeriodSlot(
  id: string,
  payload: PeriodSlotRequest,
): Promise<PeriodSlotResponse> {
  const { data } = await apiClient.put<PeriodSlotResponse>(
    `/timetable/period-slots/${id}`,
    payload,
  )
  return data
}

/** Refused with 422 while lessons are scheduled in the slot. */
export async function deletePeriodSlot(id: string): Promise<void> {
  await apiClient.delete(`/timetable/period-slots/${id}`)
}

/* -------------------------------------------------------------------- grids */

export async function fetchSectionTimetable(
  sectionId: string,
): Promise<TimetableGridResponse> {
  const { data } = await apiClient.get<TimetableGridResponse>('/timetable', {
    params: { sectionId },
  })
  return data
}

/** The signed-in teacher's own week this school year, found by the server from the account (2026-11-18). */
export async function fetchMyTimetable(): Promise<TimetableGridResponse> {
  const { data } = await apiClient.get<TimetableGridResponse>('/timetable/mine')
  return data
}

export async function fetchTeacherTimetable(
  staffId: string,
): Promise<TimetableGridResponse> {
  const { data } = await apiClient.get<TimetableGridResponse>(`/timetable/teacher/${staffId}`)
  return data
}

/* ------------------------------------------------------------------ entries */

/**
 * Schedules a lesson.
 *
 * Returns 409 DUPLICATE_RESOURCE naming the clash when the teacher or the
 * section is already booked in that slot (TTB-3). The caller should show the
 * server's message verbatim -- it names who is where, which is the only part
 * that makes it actionable.
 */
export async function createTimetableEntry(
  payload: TimetableEntryRequest,
): Promise<TimetableEntryResponse> {
  const { data } = await apiClient.post<TimetableEntryResponse>('/timetable/entries', payload)
  return data
}

export async function updateTimetableEntry(
  id: string,
  payload: TimetableEntryRequest,
): Promise<TimetableEntryResponse> {
  const { data } = await apiClient.put<TimetableEntryResponse>(
    `/timetable/entries/${id}`,
    payload,
  )
  return data
}

export async function deleteTimetableEntry(id: string): Promise<void> {
  await apiClient.delete(`/timetable/entries/${id}`)
}
