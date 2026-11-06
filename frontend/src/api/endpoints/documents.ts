import { apiClient } from '../client'
import type { DocumentType, StudentDocument } from '../types'

/* The school's lists (Settings › Documents): the students' and, since 2026-11-07, the staff's. */

export type DocumentAudience = 'STUDENT' | 'STAFF'

export async function fetchDocumentTypes(audience: DocumentAudience = 'STUDENT'): Promise<DocumentType[]> {
  const { data } = await apiClient.get<DocumentType[]>('/document-types', { params: { audience } })
  return data
}

export async function addDocumentType(name: string, audience: DocumentAudience = 'STUDENT'): Promise<DocumentType> {
  const { data } = await apiClient.post<DocumentType>('/document-types', { name }, { params: { audience } })
  return data
}

export async function renameDocumentType(id: string, name: string): Promise<DocumentType> {
  const { data } = await apiClient.put<DocumentType>(`/document-types/${id}`, { name })
  return data
}

export async function removeDocumentType(id: string): Promise<void> {
  await apiClient.delete(`/document-types/${id}`)
}

export async function reorderDocumentTypes(ids: string[], audience: DocumentAudience = 'STUDENT'): Promise<DocumentType[]> {
  const { data } = await apiClient.put<DocumentType[]>('/document-types/order', { ids }, { params: { audience } })
  return data
}

/* One staff member's documents (owner, 2026-11-07): the admin and principal only. */

export async function fetchStaffDocuments(staffId: string): Promise<StudentDocument[]> {
  const { data } = await apiClient.get<StudentDocument[]>(`/staff/${staffId}/documents`)
  return data
}

export async function receiveStaffDocument(
  staffId: string,
  typeId: string,
  payload: { receivedOn?: string; original: boolean },
): Promise<StudentDocument[]> {
  const { data } = await apiClient.post<StudentDocument[]>(`/staff/${staffId}/documents/${typeId}/receive`, payload)
  return data
}

export async function returnStaffDocument(staffId: string, typeId: string, returnedOn?: string): Promise<StudentDocument[]> {
  const { data } = await apiClient.post<StudentDocument[]>(`/staff/${staffId}/documents/${typeId}/return`, { returnedOn })
  return data
}

/* One student's documents. */

export async function fetchStudentDocuments(studentId: string): Promise<StudentDocument[]> {
  const { data } = await apiClient.get<StudentDocument[]>(`/students/${studentId}/documents`)
  return data
}

export async function receiveDocument(
  studentId: string,
  typeId: string,
  payload: { receivedOn?: string; original: boolean },
): Promise<StudentDocument[]> {
  const { data } = await apiClient.post<StudentDocument[]>(`/students/${studentId}/documents/${typeId}/receive`, payload)
  return data
}

export async function returnDocument(studentId: string, typeId: string, returnedOn?: string): Promise<StudentDocument[]> {
  const { data } = await apiClient.post<StudentDocument[]>(`/students/${studentId}/documents/${typeId}/return`, { returnedOn })
  return data
}
