import { apiClient } from '../client'
import type {
  AcademicSession,
  AcademicSessionRequest,
  Campus,
  CampusRequest,
  Dashboard,
  School,
  UpdateSchoolRequest,
} from '../types'

/* Dashboard ---------------------------------------------------------------- */

export async function fetchDashboard(): Promise<Dashboard> {
  const { data } = await apiClient.get<Dashboard>('/dashboard/admin')
  return data
}

/* School profile ----------------------------------------------------------- */

export async function fetchSchool(): Promise<School> {
  const { data } = await apiClient.get<School>('/settings/school')
  return data
}

export async function updateSchool(payload: UpdateSchoolRequest): Promise<School> {
  const { data } = await apiClient.put<School>('/settings/school', payload)
  return data
}

/* Campuses ----------------------------------------------------------------- */

export async function fetchCampuses(): Promise<Campus[]> {
  const { data } = await apiClient.get<Campus[]>('/campuses')
  return data
}

export async function createCampus(payload: CampusRequest): Promise<Campus> {
  const { data } = await apiClient.post<Campus>('/campuses', payload)
  return data
}

export async function updateCampus(id: string, payload: CampusRequest): Promise<Campus> {
  const { data } = await apiClient.put<Campus>(`/campuses/${id}`, payload)
  return data
}

export async function deactivateCampus(id: string): Promise<void> {
  await apiClient.delete(`/campuses/${id}`)
}

/* Academic sessions -------------------------------------------------------- */

export async function fetchSessions(): Promise<AcademicSession[]> {
  const { data } = await apiClient.get<AcademicSession[]>('/academics/sessions')
  return data
}

export async function createSession(payload: AcademicSessionRequest): Promise<AcademicSession> {
  const { data } = await apiClient.post<AcademicSession>('/academics/sessions', payload)
  return data
}

export async function setCurrentSession(id: string): Promise<AcademicSession> {
  const { data } = await apiClient.post<AcademicSession>(`/academics/sessions/${id}/set-current`)
  return data
}
