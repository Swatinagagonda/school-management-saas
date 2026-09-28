import { apiClient } from '../client'
import type {
  CreateParentAccountRequest,
  CreateStudentAccountRequest,
  PortalAccountsResponse,
  PortalAccountView,
} from '../types'

/*
 * The school's administration of portal logins. Every call needs
 * portal:manage; the server decides roles and school, so no request here
 * carries either.
 */

export async function fetchPortalAccounts(studentId: string): Promise<PortalAccountsResponse> {
  const { data } = await apiClient.get<PortalAccountsResponse>(`/portal-accounts/students/${studentId}`)
  return data
}

export async function createGuardianAccount(
  guardianId: string,
  payload: CreateParentAccountRequest,
): Promise<PortalAccountView> {
  const { data } = await apiClient.post<PortalAccountView>(`/portal-accounts/guardians/${guardianId}`, payload)
  return data
}

export async function createStudentAccount(
  studentId: string,
  payload: CreateStudentAccountRequest,
): Promise<PortalAccountView> {
  const { data } = await apiClient.post<PortalAccountView>(`/portal-accounts/students/${studentId}`, payload)
  return data
}

export async function setPortalAccess(
  studentId: string,
  guardianId: string,
  portalAccess: boolean,
): Promise<PortalAccountsResponse> {
  const { data } = await apiClient.put<PortalAccountsResponse>(
    `/portal-accounts/links/${studentId}/${guardianId}`,
    { portalAccess },
  )
  return data
}

export type PortalOwner = { kind: 'guardian'; id: string } | { kind: 'student'; id: string }

export async function revokePortalAccount(owner: PortalOwner): Promise<PortalAccountView> {
  const { data } = await apiClient.post<PortalAccountView>(`/portal-accounts/${owner.kind}s/${owner.id}/revoke`)
  return data
}

export async function reinstatePortalAccount(owner: PortalOwner): Promise<PortalAccountView> {
  const { data } = await apiClient.post<PortalAccountView>(`/portal-accounts/${owner.kind}s/${owner.id}/reinstate`)
  return data
}

/** A temporary password the owner must replace at their next sign-in. */
export async function resetPortalPassword(owner: PortalOwner, temporaryPassword: string): Promise<void> {
  await apiClient.post(`/portal-accounts/${owner.kind}s/${owner.id}/reset-password`, { temporaryPassword })
}
