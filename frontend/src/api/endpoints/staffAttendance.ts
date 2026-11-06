import { apiClient } from '../client'
import type {
  CheckinSettings,
  CheckinSettingsRequest,
  MarkStaffDayRequest,
  ScanRequest,
  ScanResult,
  StaffDayBoard,
  StaffMonth,
} from '../types'

/** One month of staff attendance, with each person's percentage ("2026-11"). */
export async function fetchStaffMonth(month: string): Promise<StaffMonth> {
  const { data } = await apiClient.get<StaffMonth>('/staff-attendance/month', { params: { month } })
  return data
}

/** One scanned ID card. Every outcome, including a refusal, is an ordinary answer. */
export async function scanCard(payload: ScanRequest): Promise<ScanResult> {
  const { data } = await apiClient.post<ScanResult>('/staff-attendance/scan', payload)
  return data
}

/** Every active staff member and their day; today when no date is given. */
export async function fetchStaffDay(date?: string): Promise<StaffDayBoard> {
  const { data } = await apiClient.get<StaffDayBoard>('/staff-attendance/day', { params: date ? { date } : {} })
  return data
}

export async function markStaffDay(payload: MarkStaffDayRequest): Promise<StaffDayBoard> {
  const { data } = await apiClient.put<StaffDayBoard>('/staff-attendance/day', payload)
  return data
}

export async function fetchCheckinSettings(): Promise<CheckinSettings> {
  const { data } = await apiClient.get<CheckinSettings>('/staff-attendance/settings')
  return data
}

export async function updateCheckinSettings(payload: CheckinSettingsRequest): Promise<CheckinSettings> {
  const { data } = await apiClient.put<CheckinSettings>('/staff-attendance/settings', payload)
  return data
}
