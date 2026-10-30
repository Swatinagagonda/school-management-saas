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

export async function uploadSchoolLogo(file: File): Promise<School> {
  const form = new FormData()
  form.append('file', file)
  // Explicit: the client's JSON default would otherwise serialise the form
  // as JSON. The browser adds the multipart boundary itself.
  const { data } = await apiClient.post<School>('/settings/school/logo', form, {
    headers: { 'Content-Type': 'multipart/form-data' },
  })
  return data
}

export async function removeSchoolLogo(): Promise<School> {
  const { data } = await apiClient.delete<School>('/settings/school/logo')
  return data
}

/** The principal's signature, printed on student ID cards. */
export async function uploadSchoolSignature(file: File): Promise<School> {
  const form = new FormData()
  form.append('file', file)
  const { data } = await apiClient.post<School>('/settings/school/signature', form, {
    headers: { 'Content-Type': 'multipart/form-data' },
  })
  return data
}

export async function removeSchoolSignature(): Promise<School> {
  const { data } = await apiClient.delete<School>('/settings/school/signature')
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

/** Its name and dates. Refused if that would leave days with marked registers outside it. */
export async function updateSession(id: string, payload: AcademicSessionRequest): Promise<AcademicSession> {
  const { data } = await apiClient.put<AcademicSession>(`/academics/sessions/${id}`, payload)
  return data
}

export async function setCurrentSession(id: string): Promise<AcademicSession> {
  const { data } = await apiClient.post<AcademicSession>(`/academics/sessions/${id}/set-current`)
  return data
}
