import { apiClient } from '../client'
import type {
  AdmissionFormPrint,
  GuardianMatch,
  GuardianRequest,
  PageResponse,
  StudentDetail,
  StudentFilters,
  StudentRequest,
  StudentSummary,
  UpdateStudentStatus,
} from '../types'

export async function fetchStudents(
  filters: StudentFilters,
): Promise<PageResponse<StudentSummary>> {
  // Undefined values are dropped rather than sent as "undefined" strings,
  // which the backend would try to parse as an enum and reject.
  const params: Record<string, string | number> = {}
  if (filters.search) params.search = filters.search
  if (filters.status) params.status = filters.status
  if (filters.gender) params.gender = filters.gender
  if (filters.campusId) params.campusId = filters.campusId
  if (filters.classId) params.classId = filters.classId
  if (filters.sectionId) params.sectionId = filters.sectionId
  if (filters.unplaced) params.unplaced = 'true'
  if (filters.former) params.former = 'true'
  if (filters.leftFrom) params.leftFrom = filters.leftFrom
  if (filters.leftTo) params.leftTo = filters.leftTo
  params.page = filters.page ?? 0
  params.size = filters.size ?? 20
  params.sort = filters.sort ?? 'lastName,asc'

  const { data } = await apiClient.get<PageResponse<StudentSummary>>('/students', { params })
  return data
}

export async function fetchStudent(id: string): Promise<StudentDetail> {
  const { data } = await apiClient.get<StudentDetail>(`/students/${id}`)
  return data
}

/** With enquiryId, the same admission also marks that enquiry admitted. */
export async function admitStudent(payload: StudentRequest, enquiryId?: string): Promise<StudentDetail> {
  const { data } = await apiClient.post<StudentDetail>('/students', payload, {
    params: enquiryId ? { enquiryId } : {},
  })
  return data
}

export async function updateStudent(
  id: string,
  payload: StudentRequest,
): Promise<StudentDetail> {
  const { data } = await apiClient.put<StudentDetail>(`/students/${id}`, payload)
  return data
}

export async function changeStudentStatus(
  id: string,
  payload: UpdateStudentStatus,
): Promise<StudentDetail> {
  const { data } = await apiClient.patch<StudentDetail>(`/students/${id}/status`, payload)
  return data
}

export async function archiveStudent(id: string): Promise<void> {
  await apiClient.delete(`/students/${id}`)
}

export async function addGuardian(
  studentId: string,
  payload: GuardianRequest,
): Promise<StudentDetail> {
  const { data } = await apiClient.post<StudentDetail>(`/students/${studentId}/guardians`, payload)
  return data
}

export async function removeGuardian(
  studentId: string,
  guardianId: string,
): Promise<StudentDetail> {
  const { data } = await apiClient.delete<StudentDetail>(
    `/students/${studentId}/guardians/${guardianId}`,
  )
  return data
}

/** Parents already on file with this phone number, for linking a sibling. */
export async function findGuardianMatches(phone: string): Promise<GuardianMatch[]> {
  const { data } = await apiClient.get<GuardianMatch[]>('/students/guardian-matches', { params: { phone } })
  return data
}

export async function uploadStudentPhoto(studentId: string, file: File): Promise<StudentDetail> {
  const form = new FormData()
  form.append('file', file)
  // Explicit: the client's JSON default would otherwise serialise the form.
  const { data } = await apiClient.post<StudentDetail>(`/students/${studentId}/photo`, form, {
    headers: { 'Content-Type': 'multipart/form-data' },
  })
  return data
}

export async function removeStudentPhoto(studentId: string): Promise<StudentDetail> {
  const { data } = await apiClient.delete<StudentDetail>(`/students/${studentId}/photo`)
  return data
}

/** Everything the printed admission form shows, with the school's header. */
export async function fetchAdmissionForm(studentId: string): Promise<AdmissionFormPrint> {
  const { data } = await apiClient.get<AdmissionFormPrint>(`/students/${studentId}/admission-form`)
  return data
}
