import { apiClient } from '@/api/client'

/* Admin access (2026-11-30): the principal chooses which features each school admin may use. */

export type AdminFeatureId = 'ADMISSIONS' | 'STAFF' | 'EXAMS' | 'REPORTS' | 'SETTINGS' | 'ID_CARDS' | 'AI'
export type FeesLevelId = 'NONE' | 'VIEW' | 'COLLECT' | 'SETUP'

/** One school admin account and what is switched on for it. */
export interface AdminAccessAdmin {
  id: string
  name: string
  email: string
  active: boolean
  features: AdminFeatureId[]
  feesLevel: FeesLevelId
  /** Everything is switched on. */
  everything: boolean
}

export interface AdminAccessPage {
  admins: AdminAccessAdmin[]
  switches: { id: AdminFeatureId; label: string; description: string }[]
  feesLevels: { id: FeesLevelId; label: string; description: string }[]
}

export async function fetchAdminAccess(): Promise<AdminAccessPage> {
  const { data } = await apiClient.get<AdminAccessPage>('/admin-access')
  return data
}

export async function saveAdminAccess(adminId: string, features: AdminFeatureId[], fees: FeesLevelId): Promise<AdminAccessAdmin> {
  const { data } = await apiClient.put<AdminAccessAdmin>(`/admin-access/${encodeURIComponent(adminId)}`, { features, fees })
  return data
}

/** The same, from the Super Admin's side: one school's admins (the fallback for a school with no principal). */
export async function fetchPlatformAdminAccess(schoolId: string): Promise<AdminAccessPage> {
  const { data } = await apiClient.get<AdminAccessPage>(`/platform/schools/${encodeURIComponent(schoolId)}/admin-access`)
  return data
}

export async function savePlatformAdminAccess(schoolId: string, adminId: string, features: AdminFeatureId[], fees: FeesLevelId): Promise<AdminAccessAdmin> {
  const { data } = await apiClient.put<AdminAccessAdmin>(
    `/platform/schools/${encodeURIComponent(schoolId)}/admin-access/${encodeURIComponent(adminId)}`, { features, fees })
  return data
}
