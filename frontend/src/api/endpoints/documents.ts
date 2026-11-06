import { apiClient } from '../client'
import type { DocumentType, StudentDocument } from '../types'

/* The school's list (Settings › Documents). */

export async function fetchDocumentTypes(): Promise<DocumentType[]> {
  const { data } = await apiClient.get<DocumentType[]>('/document-types')
  return data
}

export async function addDocumentType(name: string): Promise<DocumentType> {
  const { data } = await apiClient.post<DocumentType>('/document-types', { name })
  return data
}

export async function renameDocumentType(id: string, name: string): Promise<DocumentType> {
  const { data } = await apiClient.put<DocumentType>(`/document-types/${id}`, { name })
  return data
}

export async function removeDocumentType(id: string): Promise<void> {
  await apiClient.delete(`/document-types/${id}`)
}

export async function reorderDocumentTypes(ids: string[]): Promise<DocumentType[]> {
  const { data } = await apiClient.put<DocumentType[]>('/document-types/order', { ids })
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
