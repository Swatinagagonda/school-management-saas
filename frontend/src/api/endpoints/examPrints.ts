import { apiClient } from '../client'
import type { AdmitCardsPrint, ExamPrintSettings, ExamTimetablePrint, MarksheetsPrint, TabulationPrint } from '../types'

/* The exam printouts (STEP 2F-a). */

export async function fetchExamPrintSettings(): Promise<ExamPrintSettings> {
  const { data } = await apiClient.get<ExamPrintSettings>('/exam-prints/settings')
  return data
}

export async function updateExamPrintSettings(settings: ExamPrintSettings): Promise<ExamPrintSettings> {
  const { data } = await apiClient.put<ExamPrintSettings>('/exam-prints/settings', settings)
  return data
}

export async function fetchExamTimetable(examId: string, classId?: string): Promise<ExamTimetablePrint> {
  const { data } = await apiClient.get<ExamTimetablePrint>(`/exam-prints/exams/${examId}/timetable`, {
    params: classId ? { classId } : undefined,
  })
  return data
}

export async function fetchAdmitCards(examId: string, scope: { classId?: string; sectionId?: string }): Promise<AdmitCardsPrint> {
  const params: Record<string, string> = {}
  if (scope.classId) params.classId = scope.classId
  if (scope.sectionId) params.sectionId = scope.sectionId
  const { data } = await apiClient.get<AdmitCardsPrint>(`/exam-prints/exams/${examId}/admit-cards`, { params })
  return data
}

export async function fetchMarksheets(examId: string, sectionId: string, studentId?: string): Promise<MarksheetsPrint> {
  const { data } = await apiClient.get<MarksheetsPrint>(`/exam-prints/exams/${examId}/marksheets`, {
    params: { sectionId, ...(studentId ? { studentId } : {}) },
  })
  return data
}

export async function fetchTabulation(examId: string, sectionId: string): Promise<TabulationPrint> {
  const { data } = await apiClient.get<TabulationPrint>(`/exam-prints/exams/${examId}/tabulation`, {
    params: { sectionId },
  })
  return data
}
