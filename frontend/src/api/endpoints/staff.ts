import { apiClient } from '../client'
import type {
  PageResponse,
  StaffDetail,
  StaffFilters,
  StaffRequest,
  StaffSummary,
  UpdateStaffStatus,
} from '../types'

export async function fetchStaff(filters: StaffFilters): Promise<PageResponse<StaffSummary>> {
  // Undefined values are dropped rather than sent as the string "undefined",
  // which the backend would try to parse as an enum and reject.
  const params: Record<string, string | number> = {}
  if (filters.search) params.search = filters.search
  if (filters.type) params.type = filters.type
  if (filters.status) params.status = filters.status
  if (filters.gender) params.gender = filters.gender
  if (filters.campusId) params.campusId = filters.campusId
  params.page = filters.page ?? 0
  params.size = filters.size ?? 20
  params.sort = filters.sort ?? 'lastName,asc'

  const { data } = await apiClient.get<PageResponse<StaffSummary>>('/staff', { params })
  return data
}

export async function fetchStaffMember(id: string): Promise<StaffDetail> {
  const { data } = await apiClient.get<StaffDetail>(`/staff/${id}`)
  return data
}

/** Active teaching staff, for the class and subject pickers in Phase 8. */
export async function fetchTeachers(): Promise<StaffSummary[]> {
  const { data } = await apiClient.get<StaffSummary[]>('/staff/teachers')
  return data
}

export async function hireStaff(payload: StaffRequest): Promise<StaffDetail> {
  const { data } = await apiClient.post<StaffDetail>('/staff', payload)
  return data
}

export async function updateStaff(id: string, payload: StaffRequest): Promise<StaffDetail> {
  const { data } = await apiClient.put<StaffDetail>(`/staff/${id}`, payload)
  return data
}

export async function changeStaffStatus(
  id: string,
  payload: UpdateStaffStatus,
): Promise<StaffDetail> {
  const { data } = await apiClient.patch<StaffDetail>(`/staff/${id}/status`, payload)
  return data
}

export async function archiveStaff(id: string): Promise<void> {
  await apiClient.delete(`/staff/${id}`)
}

/** A temporary password for a staff member's login, to be replaced at their next sign-in. */
export async function resetStaffPassword(id: string, temporaryPassword: string): Promise<void> {
  await apiClient.post(`/staff/${id}/reset-password`, { temporaryPassword })
}
