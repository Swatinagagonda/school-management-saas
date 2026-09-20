import { apiClient } from '../client'
import type {
  AttendanceRosterResponse,
  AttendanceSettingsRequest,
  AttendanceSettingsResponse,
  AttendanceSummaryResponse,
  HolidayRequest,
  HolidayResponse,
  MarkAttendanceRequest,
  MarkAttendanceResponse,
  PendingSectionResponse,
  RegisterResponse,
} from '../types'

/* ------------------------------------------------------------------ marking */

export async function fetchRoster(
  sectionId: string,
  date: string,
): Promise<AttendanceRosterResponse> {
  const { data } = await apiClient.get<AttendanceRosterResponse>('/attendance/roster', {
    params: { sectionId, date },
  })
  return data
}

export async function markAttendance(
  payload: MarkAttendanceRequest,
): Promise<MarkAttendanceResponse> {
  const { data } = await apiClient.post<MarkAttendanceResponse>('/attendance/mark', payload)
  return data
}

/* ----------------------------------------------------------------- register */

export async function fetchRegister(
  sectionId: string,
  from: string,
  to: string,
): Promise<RegisterResponse> {
  const { data } = await apiClient.get<RegisterResponse>('/attendance/register', {
    params: { sectionId, from, to },
  })
  return data
}

export async function fetchStudentSummary(
  studentId: string,
  from: string,
  to: string,
): Promise<AttendanceSummaryResponse> {
  const { data } = await apiClient.get<AttendanceSummaryResponse>(
    `/attendance/summary/${studentId}`,
    { params: { from, to } },
  )
  return data
}

export async function fetchSectionStatus(date: string): Promise<PendingSectionResponse[]> {
  const { data } = await apiClient.get<PendingSectionResponse[]>('/attendance/sections', {
    params: { date },
  })
  return data
}

/* ----------------------------------------------------------------- calendar */

export async function fetchAttendanceSettings(): Promise<AttendanceSettingsResponse> {
  const { data } = await apiClient.get<AttendanceSettingsResponse>('/attendance/settings')
  return data
}

export async function updateAttendanceSettings(
  payload: AttendanceSettingsRequest,
): Promise<AttendanceSettingsResponse> {
  const { data } = await apiClient.put<AttendanceSettingsResponse>('/attendance/settings', payload)
  return data
}

export async function fetchHolidays(from: string, to: string): Promise<HolidayResponse[]> {
  const { data } = await apiClient.get<HolidayResponse[]>('/attendance/holidays', {
    params: { from, to },
  })
  return data
}

export async function createHoliday(payload: HolidayRequest): Promise<HolidayResponse> {
  const { data } = await apiClient.post<HolidayResponse>('/attendance/holidays', payload)
  return data
}

export async function deleteHoliday(id: string): Promise<void> {
  await apiClient.delete(`/attendance/holidays/${id}`)
}
