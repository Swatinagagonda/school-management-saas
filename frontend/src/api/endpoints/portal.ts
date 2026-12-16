import { apiClient } from '../client'
import type {
  AttendanceSummaryResponse,
  Homework,
  HomeworkDueNext,
  InvoiceSummary,
  PortalChild,
  PortalDashboard,
  PortalExam,
  PortalNotice,
  PortalPayment,
  PortalProfile,
  StudentResultResponse,
  TimetableGridResponse,
} from '../types'

/**
 * Whose records a portal screen shows.
 *
 * A parent names a child; a student names nobody. The `me` scope has no id
 * field at all, so there is no way for a student screen to put another
 * student's id into a request -- the server derives the student from the
 * token. A child id is only ever one the server listed for this parent, and
 * the server re-checks it on every request anyway.
 */
export type PortalScope = { kind: 'child'; childId: string } | { kind: 'me' }

export const meScope: PortalScope = { kind: 'me' }

export function childScope(childId: string): PortalScope {
  return { kind: 'child', childId }
}

function base(scope: PortalScope): string {
  return scope.kind === 'me' ? '/portal/me' : `/portal/children/${encodeURIComponent(scope.childId)}`
}

/** Stable query-key prefix for a scope, so a parent's children never share a cache entry. */
export function scopeKey(scope: PortalScope): string[] {
  return scope.kind === 'me' ? ['portal', 'me'] : ['portal', 'child', scope.childId]
}

/* ------------------------------------------------------------------ shared */

export async function fetchPortalDashboard(): Promise<PortalDashboard> {
  const { data } = await apiClient.get<PortalDashboard>('/portal/dashboard')
  return data
}

export async function fetchPortalNotices(): Promise<PortalNotice[]> {
  const { data } = await apiClient.get<PortalNotice[]>('/portal/notices')
  return data
}

/* ------------------------------------------------------------------ parent */

export async function fetchChildren(): Promise<PortalChild[]> {
  const { data } = await apiClient.get<PortalChild[]>('/portal/children')
  return data
}

/* --------------------------------------------------- either, by scope */

export async function fetchProfile(scope: PortalScope): Promise<PortalProfile> {
  const { data } = await apiClient.get<PortalProfile>(base(scope))
  return data
}

/** Omit both dates for "this session so far", the server's default. */
export async function fetchAttendance(
  scope: PortalScope,
  from?: string,
  to?: string,
): Promise<AttendanceSummaryResponse> {
  const { data } = await apiClient.get<AttendanceSummaryResponse>(`${base(scope)}/attendance`, {
    params: { from: from || undefined, to: to || undefined },
  })
  return data
}

export async function fetchResults(scope: PortalScope): Promise<PortalExam[]> {
  const { data } = await apiClient.get<PortalExam[]>(`${base(scope)}/results`)
  return data
}

export async function fetchResult(scope: PortalScope, examId: string): Promise<StudentResultResponse> {
  const { data } = await apiClient.get<StudentResultResponse>(
    `${base(scope)}/results/${encodeURIComponent(examId)}`,
  )
  return data
}

/** One child's progress this year: their own attendance and marks only; no rank, no class average (P5). */
export interface PortalProgress {
  attendance?: string | null
  minimum: string
  belowMinimum: boolean
  exams: {
    examId: string
    examName: string
    startDate: string
    percentage?: string | null
    subjects: { subjectName: string; marks?: string | null; maxMarks?: string | null; absent: boolean; passed?: boolean | null }[]
  }[]
}

export async function fetchProgress(scope: PortalScope): Promise<PortalProgress> {
  const { data } = await apiClient.get<PortalProgress>(`${base(scope)}/progress`)
  return data
}

export async function fetchTimetable(scope: PortalScope): Promise<TimetableGridResponse> {
  const { data } = await apiClient.get<TimetableGridResponse>(`${base(scope)}/timetable`)
  return data
}

/** Homework set for the child's own section this year, soonest due first. */
export async function fetchHomework(scope: PortalScope): Promise<Homework[]> {
  const { data } = await apiClient.get<Homework[]>(`${base(scope)}/homework`)
  return data
}

/** Homework due on the next school day, for each child (or the student's own); children with none left out. */
export async function fetchHomeworkDueNext(): Promise<HomeworkDueNext> {
  const { data } = await apiClient.get<HomeworkDueNext>('/portal/homework/due-next')
  return data
}

/** An attachment's address in this scope; open it with openHomeworkFile. */
export function homeworkFilePath(scope: PortalScope, fileId: string): string {
  return `${base(scope)}/homework/files/${encodeURIComponent(fileId)}`
}

/* ------------------------------------------------ parent fees (D1) */

/** Parents only: the server also requires portal:fees. */
export async function fetchChildInvoices(childId: string): Promise<InvoiceSummary[]> {
  const { data } = await apiClient.get<InvoiceSummary[]>(
    `/portal/children/${encodeURIComponent(childId)}/invoices`,
  )
  return data
}

/** Parents only: the server also requires portal:fees. */
export async function fetchChildPayments(childId: string): Promise<PortalPayment[]> {
  const { data } = await apiClient.get<PortalPayment[]>(
    `/portal/children/${encodeURIComponent(childId)}/payments`,
  )
  return data
}
