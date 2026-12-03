import { apiClient } from '../client'
import type {
  AiSettings,
  AiSettingsUpdate,
  AiStatus,
  PrincipalAnswer,
  PrincipalQuestionId,
  PrincipalQuestionOption,
  StudyHelpKind,
  TeacherDraft,
  TeacherDraftRequest,
} from '../types'

/* AI for the Teacher, Principal and Student portals (2026-11-28). The school's key stays on the server. */

/** Whether the AI buttons show for this school, and how many requests are left this month. */
export async function fetchAiStatus(): Promise<AiStatus> {
  const { data } = await apiClient.get<AiStatus>('/ai/status')
  return data
}

export async function fetchAiSettings(): Promise<AiSettings> {
  const { data } = await apiClient.get<AiSettings>('/settings/ai')
  return data
}

export async function updateAiSettings(update: AiSettingsUpdate): Promise<AiSettings> {
  const { data } = await apiClient.put<AiSettings>('/settings/ai', update)
  return data
}

/** A teacher's draft from only the class, subject and topic. Saves nothing. */
export async function draftForTeacher(request: TeacherDraftRequest): Promise<TeacherDraft> {
  const { data } = await apiClient.post<TeacherDraft>('/ai/teacher/draft', request)
  return data
}

/** Today's summary for the principal: the server's numbers, phrased by the AI. No names are sent. */
export async function fetchPrincipalSummary(): Promise<PrincipalAnswer> {
  const { data } = await apiClient.post<PrincipalAnswer>('/ai/principal/summary')
  return data
}

export async function fetchPrincipalQuestions(): Promise<PrincipalQuestionOption[]> {
  const { data } = await apiClient.get<PrincipalQuestionOption[]>('/ai/principal/questions')
  return data
}

export async function askPrincipalQuestion(question: PrincipalQuestionId): Promise<PrincipalAnswer> {
  const { data } = await apiClient.post<PrincipalAnswer>('/ai/principal/ask', { question })
  return data
}

/** The student study helper: only the typed question is sent. Nothing is kept, so there is no chat history. */
export async function askStudyHelper(kind: StudyHelpKind, question: string): Promise<{ text: string }> {
  const { data } = await apiClient.post<{ text: string }>('/ai/student/help', { kind, question })
  return data
}
