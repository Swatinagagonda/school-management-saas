import { apiClient } from '@/api/client'
import type {
  AskLeaveRequest,
  LeaveDetail,
  LeavePreview,
  LeaveStatus,
  LeaveSummary,
  LeaveType,
  MyLeave,
} from '@/api/types'

// Your own leave ---------------------------------------------------------------

export async function fetchMyLeave(): Promise<MyLeave> {
  const { data } = await apiClient.get<MyLeave>('/leave/mine')
  return data
}

/** The working days some dates would be, and what would stop the request. Nothing is saved. */
export async function previewLeave(payload: {
  leaveType?: LeaveType
  fromDate: string
  toDate: string
  halfDay: boolean
}): Promise<LeavePreview> {
  const { data } = await apiClient.post<LeavePreview>('/leave/preview', payload)
  return data
}

export async function askLeave(payload: AskLeaveRequest): Promise<LeaveDetail> {
  const { data } = await apiClient.post<LeaveDetail>('/leave', payload)
  return data
}

/** Withdraws a waiting request, or calls off approved leave not yet taken. */
export async function cancelLeave(id: string): Promise<LeaveDetail> {
  const { data } = await apiClient.post<LeaveDetail>(`/leave/${id}/cancel`)
  return data
}

// Deciding ---------------------------------------------------------------------

/** Staff requests of a status, waiting ones by default. Rows only: never the reason. */
export async function fetchLeaveRequests(status?: LeaveStatus): Promise<LeaveSummary[]> {
  const { data } = await apiClient.get<LeaveSummary[]>('/leave/requests', { params: status ? { status } : {} })
  return data
}

/** A request with its reason. */
export async function fetchLeaveRequest(id: string): Promise<LeaveDetail> {
  const { data } = await apiClient.get<LeaveDetail>(`/leave/requests/${id}`)
  return data
}

export async function approveLeave(id: string): Promise<LeaveDetail> {
  const { data } = await apiClient.post<LeaveDetail>(`/leave/requests/${id}/approve`)
  return data
}

export async function rejectLeave(id: string, reason: string): Promise<LeaveDetail> {
  const { data } = await apiClient.post<LeaveDetail>(`/leave/requests/${id}/reject`, { reason })
  return data
}
