import { apiClient } from '@/api/client'
import type {
  AskLeaveRequest,
  LeaveDetail,
  LeavePreview,
  LeaveStatus,
  LeaveSummary,
  LeaveType,
  MyLeave,
  StudentLeaveBoard,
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

// Student leave: whoever decides --------------------------------------------------

/** The requests the caller decides (waiting by default) and the classes they teach. Rows only. */
export async function fetchStudentLeaveBoard(status?: LeaveStatus): Promise<StudentLeaveBoard> {
  const { data } = await apiClient.get<StudentLeaveBoard>('/leave/students', { params: status ? { status } : {} })
  return data
}

export async function fetchStudentLeave(id: string): Promise<LeaveDetail> {
  const { data } = await apiClient.get<LeaveDetail>(`/leave/students/${id}`)
  return data
}

export async function approveStudentLeave(id: string): Promise<LeaveDetail> {
  const { data } = await apiClient.post<LeaveDetail>(`/leave/students/${id}/approve`)
  return data
}

export async function rejectStudentLeave(id: string, reason: string): Promise<LeaveDetail> {
  const { data } = await apiClient.post<LeaveDetail>(`/leave/students/${id}/reject`, { reason })
  return data
}

// Student leave: the parent, in the portal ----------------------------------------

export async function fetchChildLeave(childId: string): Promise<LeaveDetail[]> {
  const { data } = await apiClient.get<LeaveDetail[]>(`/portal/children/${childId}/leave`)
  return data
}

export async function previewChildLeave(childId: string, payload: {
  leaveType?: LeaveType
  fromDate: string
  toDate: string
}): Promise<LeavePreview> {
  const { data } = await apiClient.post<LeavePreview>(`/portal/children/${childId}/leave/preview`, { ...payload, halfDay: false })
  return data
}

export async function askChildLeave(childId: string, payload: { leaveType: LeaveType; fromDate: string; toDate: string; reason: string }): Promise<LeaveDetail> {
  const { data } = await apiClient.post<LeaveDetail>(`/portal/children/${childId}/leave`, { ...payload, halfDay: false })
  return data
}

export async function cancelChildLeave(childId: string, leaveId: string): Promise<LeaveDetail> {
  const { data } = await apiClient.post<LeaveDetail>(`/portal/children/${childId}/leave/${leaveId}/cancel`)
  return data
}

/** "Principal away" (owner, 2026-12-07): while every principal is away, the office decides leave. */
export interface PrincipalAwayStatus {
  away: boolean
  until: string | null
  canChange: boolean
  principalHasStaffRecord: boolean
}

export async function fetchPrincipalAway(): Promise<PrincipalAwayStatus> {
  const { data } = await apiClient.get<PrincipalAwayStatus>('/leave/principal-away')
  return data
}

export async function markPrincipalAway(until: string): Promise<PrincipalAwayStatus> {
  const { data } = await apiClient.post<PrincipalAwayStatus>('/leave/principal-away', { until })
  return data
}

export async function principalBack(): Promise<PrincipalAwayStatus> {
  const { data } = await apiClient.delete<PrincipalAwayStatus>('/leave/principal-away')
  return data
}
