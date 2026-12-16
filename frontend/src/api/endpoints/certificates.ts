import { apiClient } from '@/api/client'
import type { PageResponse } from '@/api/types'
import { filenameFrom, saveBlob } from '@/api/endpoints/reports'

/** The awards (owner, 2026-12-13). 100% Attendance comes in step C3, from the attendance records. */
export type CertificateKind =
  | 'ATTENDANCE_100' | 'STUDENT_OF_CLASS' | 'ACADEMIC_EXCELLENCE' | 'MOST_IMPROVED' | 'GOOD_CITIZENSHIP' | 'CUSTOM'

export const KIND_LABELS: Record<CertificateKind, string> = {
  ATTENDANCE_100: '100% Attendance',
  STUDENT_OF_CLASS: 'Student of the Class',
  ACADEMIC_EXCELLENCE: 'Academic Excellence',
  MOST_IMPROVED: 'Most Improved Student',
  GOOD_CITIZENSHIP: 'Good Citizenship',
  CUSTOM: 'Your own award',
}

/** The longest custom award name, so "Certificate of …" always fits on one line; the server keeps the same limit. */
export const MAX_AWARD_NAME = 40
/** The one short line saying what a certificate is for. */
export const MAX_LINE = 100

/**
 * The certificate's title, the same rule as the printed one (owner, 2026-12-15): "Certificate of" and the award's
 * name, with Student of the Class as a "Certificate of Honour".
 */
export function certificateTitle(kind: CertificateKind, awardName: string): string {
  return kind === 'STUDENT_OF_CLASS' ? 'Certificate of Honour: Student of the Class' : `Certificate of ${awardName}`
}

export interface Certificate {
  id: string
  studentId: string
  studentName: string
  className?: string | null
  kind: CertificateKind
  title: string
  reason?: string | null
  periodFrom?: string | null
  periodTo?: string | null
  serial: string
  issuedOn: string
  issuedBy: string
  cancelled: boolean
  cancelledOn?: string | null
  cancelledBy?: string | null
  cancelReason?: string | null
}

export interface Award {
  studentId: string
  kind: CertificateKind
  title?: string
  reason?: string
  periodFrom?: string
  periodTo?: string
  /** When Academic Excellence or Most Improved was taken from the exam results: the exams, so the issue checks again. */
  examIds?: string[]
}

/** A published exam the class sat this school year (step C4). */
export interface ExamOption { id: string; name: string; startDate: string; endDate: string; weightage: string }

/** Where a student stands in a suggestion from exam results; only SUGGESTED can be ticked. */
export type SuggestionStanding = 'SUGGESTED' | 'NOT_SUGGESTED' | 'INCOMPLETE' | 'ALREADY_HAS'

export interface SuggestionRow {
  studentId: string
  studentName: string
  admissionNumber: string
  percentage?: string | null
  rank?: number | null
  before?: string | null
  rise?: string | null
  standing: SuggestionStanding
  line?: string | null
}

export interface Suggestions { className: string; exams: ExamOption[]; from: string; to: string; students: SuggestionRow[] }

/** Where a student stands for 100% Attendance in a period (step C3); only FULL can be ticked. */
export type AttendanceStanding = 'FULL' | 'NOT_FULL' | 'JOINED_LATER' | 'LEFT_EARLIER' | 'NEEDS_REVIEW' | 'ALREADY_HAS'

export interface AttendanceRow {
  studentId: string
  studentName: string
  admissionNumber: string
  standing: AttendanceStanding
  attended: number
  absent: number
  halfDays: number
  excused: number
  notOnRegister: number
}

export interface AttendanceCheck {
  sectionId: string
  className: string
  from: string
  to: string
  schoolDays: number
  markedDays: number
  fewMarked: boolean
  students: AttendanceRow[]
}

export interface CertificateFilters {
  q?: string
  kind?: CertificateKind | ''
  from?: string
  to?: string
  withCancelled?: boolean
  page?: number
  size?: number
}

const BASE = '/certificates'

export async function fetchCertificates(f: CertificateFilters): Promise<PageResponse<Certificate>> {
  const params: Record<string, string | number | boolean> = { page: f.page ?? 0, size: f.size ?? 25 }
  if (f.q?.trim()) params.q = f.q.trim()
  if (f.kind) params.kind = f.kind
  if (f.from) params.from = f.from
  if (f.to) params.to = f.to
  if (f.withCancelled) params.withCancelled = true
  const { data } = await apiClient.get<PageResponse<Certificate>>(BASE, { params })
  return data
}

/** Issues what the office confirmed, all or none. */
export async function issueCertificates(awards: Award[]): Promise<Certificate[]> {
  const { data } = await apiClient.post<Certificate[]>(BASE, { awards })
  return data
}

export async function cancelCertificate(id: string, reason: string): Promise<Certificate> {
  const { data } = await apiClient.post<Certificate>(`${BASE}/${encodeURIComponent(id)}/cancel`, { reason })
  return data
}

/** The certificates as printed, one page each, saved straight away: a reprint is the same certificate. */
/** A certificate PDF and the name to save it under. */
export interface CertificateFile { blob: Blob; fileName: string }

/** The certificates as one PDF (one page each), to view, print or save. */
export async function fetchCertificatesPdf(ids: string[]): Promise<CertificateFile> {
  const path = ids.length === 1 ? `${BASE}/${encodeURIComponent(ids[0]!)}/pdf` : `${BASE}/pdf`
  const response = await apiClient.get<Blob>(path, {
    responseType: 'blob',
    timeout: 60_000,
    params: ids.length === 1 ? undefined : { ids: ids.join(',') },
  })
  const fallback = ids.length === 1 ? 'Certificate.pdf' : `Certificates-${ids.length}.pdf`
  const disposition: unknown = response.headers['content-disposition']
  const fileName = typeof disposition === 'string' && disposition.includes('filename=')
    ? filenameFrom(disposition, fallback) : fallback
  return { blob: new Blob([response.data], { type: 'application/pdf' }), fileName }
}

export async function downloadCertificates(ids: string[]): Promise<void> {
  const file = await fetchCertificatesPdf(ids)
  saveBlob(file.blob, file.fileName)
}

/** 100% Attendance for a class and period, from the attendance records. Read only: nothing is ticked or issued. */
export async function fetchAttendanceCheck(sectionId: string, from: string, to: string): Promise<AttendanceCheck> {
  const { data } = await apiClient.get<AttendanceCheck>(`${BASE}/attendance-check`, { params: { sectionId, from, to } })
  return data
}

/** The published exams a class sat this school year. */
export async function fetchCertificateExams(sectionId: string): Promise<ExamOption[]> {
  const { data } = await apiClient.get<ExamOption[]>(`${BASE}/exams`, { params: { sectionId } })
  return data
}

/** First in class on one published exam, or several combined by weightage. Read only. */
export async function fetchToppers(sectionId: string, examIds: string[]): Promise<Suggestions> {
  const { data } = await apiClient.get<Suggestions>(`${BASE}/toppers`, { params: { sectionId, examIds: examIds.join(',') } })
  return data
}

/** The biggest rise in percentage from one published exam to another. Read only. */
export async function fetchMostImproved(sectionId: string, firstExamId: string, secondExamId: string): Promise<Suggestions> {
  const { data } = await apiClient.get<Suggestions>(`${BASE}/most-improved`, { params: { sectionId, firstExamId, secondExamId } })
  return data
}
