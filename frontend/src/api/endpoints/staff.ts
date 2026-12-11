import { apiClient } from '../client'
import type {
  StaffCardCheck,
  StaffCardStatus,
  GrantableRole,
  GrantableRoleOption,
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
export async function uploadStaffPhoto(staffId: string, file: File): Promise<StaffDetail> {
  const form = new FormData()
  form.append('file', file)
  // Explicit: the client's JSON default would otherwise serialise the form.
  const { data } = await apiClient.post<StaffDetail>(`/staff/${staffId}/photo`, form, {
    headers: { 'Content-Type': 'multipart/form-data' },
  })
  return data
}

/** The principal's own photo (owner, 2026-12-11): their own staff record, no id needed. */
export async function uploadMyPhoto(file: File): Promise<void> {
  const form = new FormData()
  form.append('file', file)
  await apiClient.post('/me/photo', form, { headers: { 'Content-Type': 'multipart/form-data' } })
}

export async function removeMyPhoto(): Promise<void> {
  await apiClient.delete('/me/photo')
}

export async function removeStaffPhoto(staffId: string): Promise<StaffDetail> {
  const { data } = await apiClient.delete<StaffDetail>(`/staff/${staffId}/photo`)
  return data
}

/** Whether the staff member's ID card works. */
export async function fetchStaffCard(staffId: string): Promise<StaffCardStatus> {
  const { data } = await apiClient.get<StaffCardStatus>(`/staff/${staffId}/card`)
  return data
}

/** The card fails the verify page and cannot check in until switched on again. */
export async function switchOffStaffCard(staffId: string, reason: string): Promise<StaffCardStatus> {
  const { data } = await apiClient.post<StaffCardStatus>(`/staff/${staffId}/card/switch-off`, { reason: reason || null })
  return data
}

export async function switchOnStaffCard(staffId: string): Promise<StaffCardStatus> {
  const { data } = await apiClient.post<StaffCardStatus>(`/staff/${staffId}/card/switch-on`)
  return data
}

/** A new card for a lost or stolen one: a new code, so the old card stops working at once. */
export async function reissueStaffCard(staffId: string): Promise<StaffCardStatus> {
  const { data } = await apiClient.post<StaffCardStatus>(`/staff/${staffId}/card/reissue`)
  return data
}

/** The verify page: the scanned code goes in the request body, never in an address. */
export async function checkStaffCard(code: string): Promise<StaffCardCheck> {
  const { data } = await apiClient.post<StaffCardCheck>('/staff-cards/check', { code })
  return data
}

export async function resetStaffPassword(id: string, temporaryPassword: string): Promise<void> {
  await apiClient.post(`/staff/${id}/reset-password`, { temporaryPassword })
}

/** The roles a staff sign-in may be given; the server's allow-list, in its order. */
export async function fetchGrantableRoles(): Promise<GrantableRoleOption[]> {
  const { data } = await apiClient.get<GrantableRoleOption[]>('/staff/grantable-roles')
  return data
}

/** School admins only. The person is signed out everywhere afterwards. */
export async function changeStaffLoginRole(id: string, roleCode: GrantableRole): Promise<StaffDetail> {
  const { data } = await apiClient.put<StaffDetail>(`/staff/${id}/login-role`, { roleCode })
  return data
}
