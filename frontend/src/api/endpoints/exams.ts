import { apiClient } from '../client'
import type {
  StudentExamResult,
  ClassResultResponse,
  ExamRequest,
  ExamResponse,
  ExamScheduleRequest,
  ExamScheduleResponse,
  ExamStatus,
  GradeBandRequest,
  GradeBandResponse,
  GradingPreset,
  MarkCorrectionEntry,
  MarkCorrectionOutcome,
  MarkCorrectionRequest,
  MarksSheetResponse,
  PaperToMark,
  SaveMarksRequest,
  SaveMarksResponse,
  StudentResultResponse,
} from '../types'

/* -------------------------------------------------------------------- exams */

export async function fetchExams(): Promise<ExamResponse[]> {
  const { data } = await apiClient.get<ExamResponse[]>('/exams')
  return data
}

export async function fetchExam(id: string): Promise<ExamResponse> {
  const { data } = await apiClient.get<ExamResponse>(`/exams/${id}`)
  return data
}

export async function createExam(payload: ExamRequest): Promise<ExamResponse> {
  const { data } = await apiClient.post<ExamResponse>('/exams', payload)
  return data
}

export async function updateExam(id: string, payload: ExamRequest): Promise<ExamResponse> {
  const { data } = await apiClient.put<ExamResponse>(`/exams/${id}`, payload)
  return data
}

export async function changeExamStatus(
  id: string,
  status: ExamStatus,
): Promise<ExamResponse> {
  const { data } = await apiClient.patch<ExamResponse>(`/exams/${id}/status`, { status })
  return data
}

/** One-way: marks become read-only and results become visible to families. */
export async function publishExam(id: string): Promise<ExamResponse> {
  const { data } = await apiClient.post<ExamResponse>(`/exams/${id}/publish`)
  return data
}

export async function deleteExam(id: string): Promise<void> {
  await apiClient.delete(`/exams/${id}`)
}

/* ------------------------------------------------------------------- papers */

export async function fetchExamSchedules(examId: string): Promise<ExamScheduleResponse[]> {
  const { data } = await apiClient.get<ExamScheduleResponse[]>(`/exams/${examId}/schedules`)
  return data
}

export async function addExamSchedule(
  examId: string,
  payload: ExamScheduleRequest,
): Promise<ExamScheduleResponse> {
  const { data } = await apiClient.post<ExamScheduleResponse>(
    `/exams/${examId}/schedules`,
    payload,
  )
  return data
}

export async function deleteExamSchedule(scheduleId: string): Promise<void> {
  await apiClient.delete(`/exams/schedules/${scheduleId}`)
}

/* -------------------------------------------------------------- grade bands */

export async function fetchGradeBands(): Promise<GradeBandResponse[]> {
  const { data } = await apiClient.get<GradeBandResponse[]>('/exams/grade-bands')
  return data
}

export async function createGradeBand(
  payload: GradeBandRequest,
): Promise<GradeBandResponse> {
  const { data } = await apiClient.post<GradeBandResponse>('/exams/grade-bands', payload)
  return data
}

export async function updateGradeBand(
  id: string,
  payload: GradeBandRequest,
): Promise<GradeBandResponse> {
  const { data } = await apiClient.put<GradeBandResponse>(`/exams/grade-bands/${id}`, payload)
  return data
}

export async function deleteGradeBand(id: string): Promise<void> {
  await apiClient.delete(`/exams/grade-bands/${id}`)
}

/** Ready-made scales (CBSE, Karnataka State Board), with their bands. */
export async function fetchGradingPresets(): Promise<GradingPreset[]> {
  const { data } = await apiClient.get<GradingPreset[]>('/exams/grade-bands/presets')
  return data
}

/** Replaces the school's whole scale with a preset; returns the new bands. */
export async function applyGradingPreset(code: string): Promise<GradeBandResponse[]> {
  const { data } = await apiClient.post<GradeBandResponse[]>(`/exams/grade-bands/presets/${code}`)
  return data
}

/* -------------------------------------------------------- marks and results */

export async function fetchMarksSheet(
  scheduleId: string,
  sectionId: string,
): Promise<MarksSheetResponse> {
  const { data } = await apiClient.get<MarksSheetResponse>('/results/marks-sheet', {
    params: { scheduleId, sectionId },
  })
  return data
}

export async function saveMarks(
  sectionId: string,
  payload: SaveMarksRequest,
): Promise<SaveMarksResponse> {
  const { data } = await apiClient.post<SaveMarksResponse>('/results/marks', payload, {
    params: { sectionId },
  })
  return data
}

/** Correct one mark on a published exam, with a reason (marks:correct). */
export async function correctMark(request: MarkCorrectionRequest): Promise<MarkCorrectionOutcome> {
  const { data } = await apiClient.post<MarkCorrectionOutcome>('/results/corrections', request)
  return data
}

/** Every correction made to an exam after publication, oldest first. */
export async function fetchCorrections(examId: string): Promise<MarkCorrectionEntry[]> {
  const { data } = await apiClient.get<MarkCorrectionEntry[]>(`/results/exams/${examId}/corrections`)
  return data
}

export async function fetchClassResults(
  examId: string,
  sectionId: string,
): Promise<ClassResultResponse> {
  const { data } = await apiClient.get<ClassResultResponse>(
    `/results/exams/${examId}/sections/${sectionId}`,
  )
  return data
}

/** Every published exam a student sat, in every school year, newest first. */
export async function fetchStudentHistory(studentId: string): Promise<StudentExamResult[]> {
  const { data } = await apiClient.get<StudentExamResult[]>(`/results/students/${studentId}`)
  return data
}

export async function fetchStudentResult(
  examId: string,
  studentId: string,
): Promise<StudentResultResponse> {
  const { data } = await apiClient.get<StudentResultResponse>(
    `/results/exams/${examId}/students/${studentId}`,
  )
  return data
}

/** The signed-in teacher's own papers still taking marks, with how many students have a mark. */
export async function fetchMyPapers(): Promise<PaperToMark[]> {
  const { data } = await apiClient.get<PaperToMark[]>('/results/my-papers')
  return data
}
