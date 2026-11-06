import { apiClient } from '../client'
import type {
  PromotionPlanRequest,
  PromotionPlanResult,
  PromotionRequest,
  PromotionResult,
  ClassRequest,
  ClassSetupStatus,
  ClassSubjectRequest,
  ClassSubjectResponse,
  EnrollmentRequest,
  EnrollmentResponse,
  EnrollmentStatus,
  SchoolClassResponse,
  SectionRequest,
  SectionResponse,
  SubjectRequest,
  SubjectResponse,
  TeacherAssignmentRequest,
  TeacherAssignmentResponse,
  TransferRequest,
} from '../types'

/* ------------------------------------------------------------------ classes */

export async function fetchClassSetup(): Promise<ClassSetupStatus> {
  const { data } = await apiClient.get<ClassSetupStatus>('/academics/setup-status')
  return data
}

export async function fetchClasses(): Promise<SchoolClassResponse[]> {
  const { data } = await apiClient.get<SchoolClassResponse[]>('/academics/classes')
  return data
}

export async function createClass(payload: ClassRequest): Promise<SchoolClassResponse> {
  const { data } = await apiClient.post<SchoolClassResponse>('/academics/classes', payload)
  return data
}

export async function updateClass(
  id: string,
  payload: ClassRequest,
): Promise<SchoolClassResponse> {
  const { data } = await apiClient.put<SchoolClassResponse>(`/academics/classes/${id}`, payload)
  return data
}

export async function deleteClass(id: string): Promise<void> {
  await apiClient.delete(`/academics/classes/${id}`)
}

/* ----------------------------------------------------------------- sections */

export async function fetchSections(): Promise<SectionResponse[]> {
  const { data } = await apiClient.get<SectionResponse[]>('/academics/sections')
  return data
}

export async function createSection(
  classId: string,
  payload: SectionRequest,
): Promise<SectionResponse> {
  const { data } = await apiClient.post<SectionResponse>(
    `/academics/classes/${classId}/sections`,
    payload,
  )
  return data
}

export async function updateSection(
  id: string,
  payload: SectionRequest,
): Promise<SectionResponse> {
  const { data } = await apiClient.put<SectionResponse>(`/academics/sections/${id}`, payload)
  return data
}

export async function deleteSection(id: string): Promise<void> {
  await apiClient.delete(`/academics/sections/${id}`)
}

/* ----------------------------------------------------------------- subjects */

export async function fetchSubjects(): Promise<SubjectResponse[]> {
  const { data } = await apiClient.get<SubjectResponse[]>('/academics/subjects')
  return data
}

export async function createSubject(payload: SubjectRequest): Promise<SubjectResponse> {
  const { data } = await apiClient.post<SubjectResponse>('/academics/subjects', payload)
  return data
}

export async function updateSubject(
  id: string,
  payload: SubjectRequest,
): Promise<SubjectResponse> {
  const { data } = await apiClient.put<SubjectResponse>(`/academics/subjects/${id}`, payload)
  return data
}

export async function deleteSubject(id: string): Promise<void> {
  await apiClient.delete(`/academics/subjects/${id}`)
}

/* --------------------------------------------------------------- curriculum */

export async function fetchCurriculum(classId: string): Promise<ClassSubjectResponse[]> {
  const { data } = await apiClient.get<ClassSubjectResponse[]>(
    `/academics/classes/${classId}/subjects`,
  )
  return data
}

export async function addSubjectToClass(
  classId: string,
  payload: ClassSubjectRequest,
): Promise<ClassSubjectResponse> {
  const { data } = await apiClient.post<ClassSubjectResponse>(
    `/academics/classes/${classId}/subjects`,
    payload,
  )
  return data
}

export async function removeSubjectFromClass(classId: string, subjectId: string): Promise<void> {
  await apiClient.delete(`/academics/classes/${classId}/subjects/${subjectId}`)
}

/* -------------------------------------------------------------- enrolments */

export async function enrolStudent(payload: EnrollmentRequest): Promise<EnrollmentResponse> {
  const { data } = await apiClient.post<EnrollmentResponse>('/enrollments', payload)
  return data
}

export async function transferEnrollment(
  id: string,
  payload: TransferRequest,
): Promise<EnrollmentResponse> {
  const { data } = await apiClient.post<EnrollmentResponse>(`/enrollments/${id}/transfer`, payload)
  return data
}

export async function changeEnrollmentStatus(
  id: string,
  status: EnrollmentStatus,
): Promise<EnrollmentResponse> {
  const { data } = await apiClient.patch<EnrollmentResponse>(`/enrollments/${id}/status`, { status })
  return data
}

export async function fetchRoster(sectionId: string): Promise<EnrollmentResponse[]> {
  const { data } = await apiClient.get<EnrollmentResponse[]>(`/enrollments/sections/${sectionId}`)
  return data
}

export async function fetchEnrollmentHistory(studentId: string): Promise<EnrollmentResponse[]> {
  const { data } = await apiClient.get<EnrollmentResponse[]>(`/enrollments/students/${studentId}`)
  return data
}

/* ------------------------------------------------------ teacher assignments */

export async function assignTeacher(
  payload: TeacherAssignmentRequest,
): Promise<TeacherAssignmentResponse> {
  const { data } = await apiClient.post<TeacherAssignmentResponse>('/teacher-assignments', payload)
  return data
}

export async function unassignTeacher(id: string): Promise<void> {
  await apiClient.delete(`/teacher-assignments/${id}`)
}

export async function fetchSectionAssignments(
  sectionId: string,
): Promise<TeacherAssignmentResponse[]> {
  const { data } = await apiClient.get<TeacherAssignmentResponse[]>(
    `/teacher-assignments/sections/${sectionId}`,
  )
  return data
}

/** Moves the chosen students of a section into next session's section. */
/** Promotes a section with one choice per student: move up, keep in the class, or passed out. */
export async function promoteWithChoices(payload: PromotionPlanRequest): Promise<PromotionPlanResult> {
  const { data } = await apiClient.post<PromotionPlanResult>('/enrollments/promote/plan', payload)
  return data
}

export async function promoteStudents(payload: PromotionRequest): Promise<PromotionResult> {
  const { data } = await apiClient.post<PromotionResult>('/enrollments/promote', payload)
  return data
}
