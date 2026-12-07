import { apiClient } from '../client'
import type {
  EndingSoon,
  PageResponse,
  PaymentPage,
  PaymentPreview,
  PlatformPaymentRow,
  PlatformPlan,
  PlatformPlanUpdate,
  PlatformSchoolDetail,
  PlatformSchoolRow,
  PlatformSettings,
  RecordSubscriptionPayment,
  SchoolTotal,
  SubscriptionPhase,
} from '../types'
import { saveBlob } from './reports'

/* Super Admin (2026-11-07). Every call needs a platform account; the server checks. */

export interface SchoolFilters {
  search?: string
  status?: SubscriptionPhase | ''
  hideTest: boolean
}

export async function fetchPlatformSchools(f: SchoolFilters, page: number, size: number): Promise<PageResponse<PlatformSchoolRow>> {
  const params: Record<string, string | number | boolean> = { hideTest: f.hideTest, page, size }
  if (f.search?.trim()) params.search = f.search.trim()
  if (f.status) params.status = f.status
  const { data } = await apiClient.get<PageResponse<PlatformSchoolRow>>('/platform/schools', { params })
  return data
}

export async function fetchEndingSoon(): Promise<EndingSoon[]> {
  const { data } = await apiClient.get<EndingSoon[]>('/platform/schools/ending-soon')
  return data
}

export async function fetchPlatformSchool(id: string): Promise<PlatformSchoolDetail> {
  const { data } = await apiClient.get<PlatformSchoolDetail>(`/platform/schools/${id}`)
  return data
}

export async function previewTrial(id: string, days: number): Promise<{ currentEnd: string | null; newEnd: string }> {
  const { data } = await apiClient.get<{ currentEnd: string | null; newEnd: string }>(`/platform/schools/${id}/trial-preview`, { params: { days } })
  return data
}

export async function extendTrial(id: string, days: number): Promise<PlatformSchoolDetail> {
  const { data } = await apiClient.post<PlatformSchoolDetail>(`/platform/schools/${id}/trial`, { days })
  return data
}

export async function changeSchoolPlan(id: string, planCode: string): Promise<PlatformSchoolDetail> {
  const { data } = await apiClient.post<PlatformSchoolDetail>(`/platform/schools/${id}/plan`, { planCode })
  return data
}

export async function suspendSchool(id: string, reason: string): Promise<PlatformSchoolDetail> {
  const { data } = await apiClient.post<PlatformSchoolDetail>(`/platform/schools/${id}/suspend`, { reason })
  return data
}

export async function reactivateSchool(id: string): Promise<PlatformSchoolDetail> {
  const { data } = await apiClient.post<PlatformSchoolDetail>(`/platform/schools/${id}/reactivate`)
  return data
}

export async function saveSchoolNotes(id: string, notes: string): Promise<PlatformSchoolDetail> {
  const { data } = await apiClient.put<PlatformSchoolDetail>(`/platform/schools/${id}/notes`, { notes })
  return data
}

export async function markTestSchool(id: string, test: boolean): Promise<PlatformSchoolDetail> {
  const { data } = await apiClient.put<PlatformSchoolDetail>(`/platform/schools/${id}/test`, { test })
  return data
}

// ---- Payments

export interface PaymentFilters {
  school?: string
  from?: string
  to?: string
}

function paymentParams(f: PaymentFilters): Record<string, string> {
  const params: Record<string, string> = {}
  if (f.school?.trim()) params.school = f.school.trim()
  if (f.from) params.from = f.from
  if (f.to) params.to = f.to
  return params
}

export async function fetchPayments(f: PaymentFilters, page: number, size: number): Promise<PaymentPage> {
  const { data } = await apiClient.get<PaymentPage>('/platform/payments', { params: { ...paymentParams(f), page, size } })
  return data
}

export async function fetchPaymentsBySchool(f: PaymentFilters): Promise<SchoolTotal[]> {
  const { data } = await apiClient.get<SchoolTotal[]>('/platform/payments/by-school', { params: paymentParams(f) })
  return data
}

export async function downloadPaymentsCsv(f: PaymentFilters): Promise<void> {
  const { data } = await apiClient.get<Blob>('/platform/payments.csv', { params: paymentParams(f), responseType: 'blob' })
  saveBlob(data, `Payments-${new Date().toISOString().slice(0, 10)}.csv`)
}

export async function previewPayment(schoolId: string, planCode: string, periodMonths: number): Promise<PaymentPreview> {
  const { data } = await apiClient.get<PaymentPreview>('/platform/payments/preview', { params: { schoolId, planCode, periodMonths } })
  return data
}

export async function recordPayment(request: RecordSubscriptionPayment): Promise<PlatformPaymentRow> {
  const { data } = await apiClient.post<PlatformPaymentRow>('/platform/payments', request)
  return data
}

// ---- Plans and settings

export async function fetchPlatformPlans(): Promise<PlatformPlan[]> {
  const { data } = await apiClient.get<PlatformPlan[]>('/platform/plans')
  return data
}

export async function updatePlatformPlan(code: string, update: PlatformPlanUpdate): Promise<PlatformPlan> {
  const { data } = await apiClient.put<PlatformPlan>(`/platform/plans/${code}`, update)
  return data
}

export async function fetchPlatformSettings(): Promise<PlatformSettings> {
  const { data } = await apiClient.get<PlatformSettings>('/platform/settings')
  return data
}

export async function updatePlatformSettings(update: PlatformSettings): Promise<PlatformSettings> {
  const { data } = await apiClient.put<PlatformSettings>('/platform/settings', update)
  return data
}

// ---- The demo school (2026-11-09)

export interface DemoHistoryEntry {
  id: number
  kind: 'REBUILD' | 'CLEANUP'
  status: 'RUNNING' | 'DONE' | 'FAILED' | 'REFUSED'
  startedBy: 'NIGHTLY' | 'BY_HAND' | 'TEST'
  doneBy: string | null
  startedAt: string
  finishedAt: string | null
  demoId: string | null
  deletedCount: number | null
  detail: string | null
}

export interface DemoStatus {
  liveDemoId: string | null
  liveReadyAt: string | null
  running: boolean
  nightlyOn: boolean
  history: DemoHistoryEntry[]
}

export async function fetchDemoStatus(): Promise<DemoStatus> {
  const { data } = await apiClient.get<DemoStatus>('/platform/demo')
  return data
}

export async function startDemoRebuild(): Promise<string> {
  const { data } = await apiClient.post<{ message: string }>('/platform/demo/rebuild')
  return data.message
}

/* ------------------------------------------------ principals (owner, 2026-12-07) */

/** A principal's sign-in: name and phone for their staff record, the email and a password they change at first sign-in. */
export interface NewPrincipal {
  firstName: string
  lastName: string
  gender: 'MALE' | 'FEMALE' | 'OTHER'
  phone: string
  email: string
  password: string
}

export interface PrincipalView {
  id: string
  name: string
  email: string
  canSignIn: boolean
  mustChangePassword: boolean
}

export interface AddedSchool {
  schoolId: string
  schoolName: string
  schoolCode: string
  principal: PrincipalView
}

/** Adds a school with its principal; the principal then fills in the school and adds admins and staff. */
export async function addSchool(schoolName: string, principal: NewPrincipal): Promise<AddedSchool> {
  const { data } = await apiClient.post<AddedSchool>('/platform/schools', { schoolName, principal })
  return data
}

export async function fetchPrincipals(schoolId: string): Promise<PrincipalView[]> {
  const { data } = await apiClient.get<PrincipalView[]>(`/platform/schools/${schoolId}/principals`)
  return data
}

export async function addPrincipal(schoolId: string, principal: NewPrincipal): Promise<PrincipalView> {
  const { data } = await apiClient.post<PrincipalView>(`/platform/schools/${schoolId}/principals`, principal)
  return data
}

export async function resetPrincipalPassword(schoolId: string, principalId: string, temporaryPassword: string): Promise<PrincipalView> {
  const { data } = await apiClient.post<PrincipalView>(`/platform/schools/${schoolId}/principals/${principalId}/password`, { temporaryPassword })
  return data
}

export async function setPrincipalSignIn(schoolId: string, principalId: string, on: boolean): Promise<PrincipalView> {
  const { data } = await apiClient.put<PrincipalView>(`/platform/schools/${schoolId}/principals/${principalId}/sign-in`, { on })
  return data
}
