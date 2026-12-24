import { apiClient } from '@/api/client'
import type { Gender, PageResponse, StaffType } from '@/api/types'
import { filenameFrom } from '@/api/endpoints/reports'

/** Where a candidate stands (owner, 2026-12-15, step H1). Joined only by the joining step. */
export type HiringStage =
  | 'APPLIED' | 'SHORTLISTED' | 'INTERVIEW' | 'SELECTED' | 'OFFER_SENT' | 'JOINED' | 'REJECTED' | 'WITHDRAWN'

export const STAGE_ORDER: HiringStage[] = [
  'APPLIED', 'SHORTLISTED', 'INTERVIEW', 'SELECTED', 'OFFER_SENT', 'JOINED', 'REJECTED', 'WITHDRAWN',
]

export const STAGE_LABELS: Record<HiringStage, string> = {
  APPLIED: 'Applied',
  SHORTLISTED: 'Shortlisted',
  INTERVIEW: 'Interview',
  SELECTED: 'Selected',
  OFFER_SENT: 'Offer sent',
  JOINED: 'Joined',
  REJECTED: 'Rejected',
  WITHDRAWN: 'Withdrawn',
}

export type RoundResult = 'PASSED' | 'FAILED' | 'ON_HOLD'

export const RESULT_LABELS: Record<RoundResult, string> = { PASSED: 'Passed', FAILED: 'Failed', ON_HOLD: 'On hold' }

export interface Candidate {
  id: string
  firstName: string
  lastName: string
  fullName: string
  phone: string
  email?: string | null
  appliedFor: string
  staffType: StaffType
  appliedOn: string
  stage: HiringStage
  stageOn: string
  nextStages: HiringStage[]
  campusId?: string | null
  campusName?: string | null
  notes?: string | null
  version: number
  /** Only for those with hiring:pay; the server never sends it to anyone else. */
  offeredPay?: number | string | null
  /** The staff record made when they joined (H3). */
  staffId?: string | null
  staffNumber?: string | null
  /** V88: optional details, the resume (if any), where they came from, and DPDP consent. */
  qualification?: string | null
  experienceYears?: number | null
  resume?: { fileName: string; contentType: string; size: number } | null
  source?: CandidateSource
  consentAt?: string | null
  consentHow?: ConsentHow | null
  consentNotice?: string | null
  /** V89: agreed to be kept on file for future openings, and since when. */
  keepOnFile?: boolean
  keepOnFileAt?: string | null
}

export type CandidateSource = 'OFFICE' | 'APPLY_LINK'

/** How a candidate agreed to the school's notice (DPDP Act, 2023). APPLY_LINK only by the apply link itself. */
export type ConsentHow = 'APPLY_LINK' | 'ON_PAPER' | 'BY_EMAIL' | 'IN_PERSON' | 'BY_PHONE'

export const CONSENT_LABELS: Record<ConsentHow, string> = {
  APPLY_LINK: 'On the apply link',
  ON_PAPER: 'Signed on paper',
  BY_EMAIL: 'By email',
  IN_PERSON: 'In person',
  BY_PHONE: 'On the phone',
}

/** The school's notice to candidates (DPDP Act), with the school's name and contact filled in. */
export interface HiringNotice { version: string; title: string; points: string[]; agreement: string }

export type LetterKind = 'OFFER' | 'JOINING' | 'EXPERIENCE'

export const LETTER_LABELS: Record<LetterKind, string> = {
  OFFER: 'Offer letter',
  JOINING: 'Joining letter',
  EXPERIENCE: 'Experience certificate',
}

/** A letter as listed: never the pay; canOpen says whether this person may open it. */
export interface Letter {
  id: string
  kind: LetterKind
  serial: string
  issuedOn: string
  issuedBy: string
  joiningOn?: string | null
  canOpen: boolean
}

export interface Round {
  id: string
  roundName: string
  interviewer: string
  heldOn: string
  result: RoundResult
  notes?: string | null
}

export interface CandidateDetail { candidate: Candidate; rounds: Round[]; letters: Letter[] }

export interface CandidateRequest {
  firstName: string
  lastName: string
  phone: string
  email?: string
  appliedFor: string
  staffType: StaffType
  appliedOn: string
  campusId?: string
  notes?: string
  /** The version seen, for a change; 409 if someone changed the candidate since. */
  version?: number
  qualification?: string
  experienceYears?: number
  /** Needed for a new candidate; never changed afterwards. */
  consentHow?: ConsentHow
  /** Optional: kept on file for future openings; can be withdrawn. */
  keepOnFile?: boolean
}

export interface RoundRequest { roundName: string; interviewer: string; heldOn: string; result: RoundResult; notes?: string }

export interface StageCounts {
  byStage: Record<HiringStage, number>
  open: number
  /** Open applications the 12-month rule removes within 30 days (DPDP). */
  removingSoon?: number
  /** A3: how many came through the apply link, in every stage. */
  fromApplyLink?: number
}

const BASE = '/hiring'

export async function fetchCandidates(f: { q?: string; stage?: HiringStage; source?: CandidateSource; page?: number; size?: number }): Promise<PageResponse<Candidate>> {
  const params: Record<string, string | number> = { page: f.page ?? 0, size: f.size ?? 20 }
  if (f.q?.trim()) params.q = f.q.trim()
  if (f.stage) params.stage = f.stage
  if (f.source) params.source = f.source
  const { data } = await apiClient.get<PageResponse<Candidate>>(`${BASE}/candidates`, { params })
  return data
}

export async function fetchStageCounts(): Promise<StageCounts> {
  const { data } = await apiClient.get<StageCounts>(`${BASE}/candidates/counts`)
  return data
}

export async function fetchCandidate(id: string): Promise<CandidateDetail> {
  const { data } = await apiClient.get<CandidateDetail>(`${BASE}/candidates/${encodeURIComponent(id)}`)
  return data
}

export async function addCandidate(body: CandidateRequest): Promise<CandidateDetail> {
  const { data } = await apiClient.post<CandidateDetail>(`${BASE}/candidates`, body)
  return data
}

export async function updateCandidate(id: string, body: CandidateRequest): Promise<CandidateDetail> {
  const { data } = await apiClient.put<CandidateDetail>(`${BASE}/candidates/${encodeURIComponent(id)}`, body)
  return data
}

export async function changeStage(id: string, stage: HiringStage, version: number): Promise<CandidateDetail> {
  const { data } = await apiClient.post<CandidateDetail>(`${BASE}/candidates/${encodeURIComponent(id)}/stage`, { stage, version })
  return data
}

export async function deleteCandidate(id: string): Promise<void> {
  await apiClient.delete(`${BASE}/candidates/${encodeURIComponent(id)}`)
}

export async function addRound(candidateId: string, body: RoundRequest): Promise<CandidateDetail> {
  const { data } = await apiClient.post<CandidateDetail>(`${BASE}/candidates/${encodeURIComponent(candidateId)}/rounds`, body)
  return data
}

export async function updateRound(id: string, body: RoundRequest): Promise<CandidateDetail> {
  const { data } = await apiClient.put<CandidateDetail>(`${BASE}/rounds/${encodeURIComponent(id)}`, body)
  return data
}

export async function deleteRound(id: string): Promise<CandidateDetail> {
  const { data } = await apiClient.delete<CandidateDetail>(`${BASE}/rounds/${encodeURIComponent(id)}`)
  return data
}

/** The pay offered, a month (hiring:pay only). */
export async function setOfferedPay(id: string, offeredPay: number, version: number): Promise<CandidateDetail> {
  const { data } = await apiClient.put<CandidateDetail>(`${BASE}/candidates/${encodeURIComponent(id)}/pay`, { offeredPay, version })
  return data
}

export interface OfferRequest {
  joiningOn: string
  reportingTo?: string
  probation?: string
  workingHours?: string
  note?: string
  version: number
}

/** Issue an offer letter (hiring:pay only); the candidate moves to Offer sent. */
export async function issueOffer(id: string, body: OfferRequest): Promise<CandidateDetail> {
  const { data } = await apiClient.post<CandidateDetail>(`${BASE}/candidates/${encodeURIComponent(id)}/offer`, body)
  return data
}

/** A letter PDF and the name to save it under. */
export interface LetterFile { blob: Blob; fileName: string }

/** A hiring letter as it was issued. */
export async function fetchLetterPdf(id: string): Promise<LetterFile> {
  const response = await apiClient.get<Blob>(`${BASE}/letters/${encodeURIComponent(id)}/pdf`, { responseType: 'blob', timeout: 60_000 })
  const disposition: unknown = response.headers['content-disposition']
  const fileName = typeof disposition === 'string' && disposition.includes('filename=') ? filenameFrom(disposition, 'Letter') : 'Letter.pdf'
  return { blob: new Blob([response.data], { type: 'application/pdf' }), fileName }
}

/** The staff form for a joining candidate, filled from the candidate and their offer (H3). */
export interface JoinForm {
  firstName: string
  lastName: string
  phone: string
  email?: string | null
  designation: string
  staffType: StaffType
  campusId?: string | null
  joiningDate: string
  /** Only for someone who may see the pay and set salaries. */
  basicSalary?: number | string | null
  version: number
}

export interface JoiningStaff {
  firstName: string
  lastName: string
  gender: Gender
  phone: string
  designation: string
  staffType: StaffType
  joiningDate: string
  dateOfBirth?: string
  campusId?: string
  email?: string
  address?: string
  qualification?: string
  experienceYears?: number
  basicSalary?: number
}

export async function fetchJoinForm(id: string): Promise<JoinForm> {
  const { data } = await apiClient.get<JoinForm>(`${BASE}/candidates/${encodeURIComponent(id)}/join-form`)
  return data
}

/** The candidate joins: their staff record is made and they are Joined, in one step, once only. */
export async function joinCandidate(id: string, staff: JoiningStaff, version: number): Promise<CandidateDetail> {
  const { data } = await apiClient.post<CandidateDetail>(`${BASE}/candidates/${encodeURIComponent(id)}/join`, { staff, version })
  return data
}

/** A staff member's hiring letters, newest first (H4). */
export async function fetchStaffLetters(staffId: string): Promise<Letter[]> {
  const { data } = await apiClient.get<Letter[]>(`${BASE}/staff/${encodeURIComponent(staffId)}/letters`)
  return data
}

export interface JoiningLetterRequest { reportingTo?: string; workingHours?: string; note?: string }

/** Issue a joining letter for a staff member working here now; returns their letters. */
export async function issueJoiningLetter(staffId: string, body: JoiningLetterRequest): Promise<Letter[]> {
  const { data } = await apiClient.post<Letter[]>(`${BASE}/staff/${encodeURIComponent(staffId)}/joining-letter`, body)
  return data
}

/** Issue an experience certificate from the staff record (H5); returns their letters. */
export async function issueExperienceCertificate(staffId: string, note?: string): Promise<Letter[]> {
  const { data } = await apiClient.post<Letter[]>(`${BASE}/staff/${encodeURIComponent(staffId)}/experience-certificate`, { note })
  return data
}

// ── The interview question bank (owner, 2026-12-16, V87, step Q1) ─────────

export interface Question { id: string; post: string; question: string; marks: number | string; answerKey?: string | null; version: number }
export interface QuestionPost { post: string; questions: number }
export interface QuestionRequest { post: string; question: string; marks: number; answerKey?: string; version?: number }

/** Posts with questions, and posts candidates applied for, A to Z. */
export async function fetchQuestionPosts(): Promise<QuestionPost[]> {
  const { data } = await apiClient.get<QuestionPost[]>(`${BASE}/questions/posts`)
  return data
}

export async function fetchQuestions(post: string): Promise<Question[]> {
  const { data } = await apiClient.get<Question[]>(`${BASE}/questions`, { params: { post } })
  return data
}

export async function addQuestion(body: QuestionRequest): Promise<Question> {
  const { data } = await apiClient.post<Question>(`${BASE}/questions`, body)
  return data
}

export async function updateQuestion(id: string, body: QuestionRequest): Promise<Question> {
  const { data } = await apiClient.put<Question>(`${BASE}/questions/${encodeURIComponent(id)}`, body)
  return data
}

export async function deleteQuestion(id: string, version: number): Promise<void> {
  await apiClient.delete(`${BASE}/questions/${encodeURIComponent(id)}`, { params: { version } })
}

// ── Resume and the notice (owner, 2026-12-16, V88) ─────────────────────────

export async function fetchHiringNotice(): Promise<HiringNotice> {
  const { data } = await apiClient.get<HiringNotice>(`${BASE}/notice`)
  return data
}

/** Add or replace the resume: a PDF or Word (.docx) file, up to 5 MB. */
export async function uploadResume(id: string, file: File): Promise<CandidateDetail> {
  const form = new FormData()
  form.append('file', file, file.name)
  const { data } = await apiClient.put<CandidateDetail>(`${BASE}/candidates/${encodeURIComponent(id)}/resume`, form, {
    headers: { 'Content-Type': 'multipart/form-data' },
    timeout: 120_000,
  })
  return data
}

export async function removeResume(id: string): Promise<CandidateDetail> {
  const { data } = await apiClient.delete<CandidateDetail>(`${BASE}/candidates/${encodeURIComponent(id)}/resume`)
  return data
}

export async function fetchResume(id: string): Promise<LetterFile & { contentType: string }> {
  const response = await apiClient.get<Blob>(`${BASE}/candidates/${encodeURIComponent(id)}/resume`, { responseType: 'blob', timeout: 60_000 })
  const disposition: unknown = response.headers['content-disposition']
  const contentType = String(response.headers['content-type'] ?? 'application/pdf').split(';')[0]!
  const fileName = typeof disposition === 'string' && disposition.includes('filename=') ? filenameFrom(disposition, 'Resume') : 'Resume'
  return { blob: new Blob([response.data], { type: contentType }), fileName, contentType }
}

/** What the resume picker accepts, checked again by the server from the file itself. */
export const RESUME_ACCEPT = '.pdf,.docx,application/pdf,application/vnd.openxmlformats-officedocument.wordprocessingml.document'
export const RESUME_MAX_BYTES = 5 * 1024 * 1024

// ── The apply link (owner, 2026-12-16, step A2) ────────────────────────────

export interface ApplyLinkSettings { enabled: boolean; link?: string | null; openPosts: string[]; version: number }

export async function fetchApplyLink(): Promise<ApplyLinkSettings> {
  const { data } = await apiClient.get<ApplyLinkSettings>(`${BASE}/apply-link`)
  return data
}

export async function saveApplyLink(body: { enabled: boolean; openPosts: string[]; version?: number }): Promise<ApplyLinkSettings> {
  const { data } = await apiClient.put<ApplyLinkSettings>(`${BASE}/apply-link`, body)
  return data
}

/** A new link: the old one stops working at once. */
export async function renewApplyLink(version: number): Promise<ApplyLinkSettings> {
  const { data } = await apiClient.post<ApplyLinkSettings>(`${BASE}/apply-link/renew`, null, { params: { version } })
  return data
}

/** The public apply page (no sign-in): the school, its open posts and its notice. */
export interface ApplyPage { schoolName: string; hasLogo: boolean; openPosts: string[]; notice: HiringNotice }

export async function fetchApplyPage(code: string): Promise<ApplyPage> {
  const { data } = await apiClient.get<ApplyPage>(`/public/apply/${encodeURIComponent(code)}`)
  return data
}

export function applyLogoUrl(code: string): string {
  return `/api/v1/public/apply/${encodeURIComponent(code)}/logo`
}

export interface ApplyForm {
  firstName: string
  lastName: string
  phone: string
  email?: string
  post: string
  staffType: StaffType
  qualification?: string
  experienceYears?: number
  agreed: boolean
  keepOnFile: boolean
  /** The hidden spam trap: always empty from a person. */
  website: string
  resume?: File | null
}

export async function sendApplication(code: string, form: ApplyForm): Promise<{ message: string }> {
  const body = new FormData()
  for (const [key, value] of Object.entries(form)) {
    if (key === 'resume' || value === undefined || value === null || value === '') continue
    body.append(key, String(value))
  }
  if (form.resume) body.append('resume', form.resume, form.resume.name)
  const { data } = await apiClient.post<{ message: string }>(`/public/apply/${encodeURIComponent(code)}`, body, {
    headers: { 'Content-Type': 'multipart/form-data' },
    timeout: 120_000,
  })
  return data
}

// ── Uploaded question papers (owner, 2026-12-17, V90) ──────────────────────

export interface QuestionPaper {
  id: string; post: string; title: string; fileName: string; contentType: string; size: number; uploadedAt: string; version: number
}

export async function fetchQuestionPapers(post: string): Promise<QuestionPaper[]> {
  const { data } = await apiClient.get<QuestionPaper[]>(`${BASE}/question-papers`, { params: { post } })
  return data
}

export async function uploadQuestionPaper(post: string, title: string, file: File): Promise<QuestionPaper> {
  const body = new FormData()
  body.append('post', post)
  body.append('title', title)
  body.append('file', file, file.name)
  const { data } = await apiClient.post<QuestionPaper>(`${BASE}/question-papers`, body, {
    headers: { 'Content-Type': 'multipart/form-data' },
    timeout: 180_000,
  })
  return data
}

export async function deleteQuestionPaper(id: string, version: number): Promise<void> {
  await apiClient.delete(`${BASE}/question-papers/${encodeURIComponent(id)}`, { params: { version } })
}

export async function fetchQuestionPaperFile(id: string, fileName: string, contentType: string): Promise<{ blob: Blob; fileName: string; contentType: string }> {
  const response = await apiClient.get<Blob>(`${BASE}/question-papers/${encodeURIComponent(id)}/file`, { responseType: 'blob', timeout: 120_000 })
  return { blob: new Blob([response.data], { type: contentType }), fileName, contentType }
}

export const PAPER_ACCEPT = '.pdf,.docx,.jpg,.jpeg,.png,application/pdf,application/vnd.openxmlformats-officedocument.wordprocessingml.document,image/jpeg,image/png'
export const PAPER_MAX_BYTES = 10 * 1024 * 1024
