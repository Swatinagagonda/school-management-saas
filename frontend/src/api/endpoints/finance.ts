import { apiClient } from '../client'
import type {
  CollectionSummary,
  ConcessionRequest,
  ConcessionResponse,
  DefaulterReport,
  ExpenseRequest,
  ExpenseResponse,
  FeeHeadRequest,
  FeeHeadResponse,
  FeeStructureRequest,
  FeeStructureResponse,
  GenerateInvoicesRequest,
  GenerateInvoicesResponse,
  InvoiceResponse,
  InvoiceStatus,
  InvoiceSummary,
  PageResponse,
  PaymentResponse,
  RecordPaymentRequest,
} from '../types'

/* ---------------------------------------------------------------- fee heads */

export async function fetchFeeHeads(): Promise<FeeHeadResponse[]> {
  const { data } = await apiClient.get<FeeHeadResponse[]>('/fees/heads')
  return data
}

export async function createFeeHead(payload: FeeHeadRequest): Promise<FeeHeadResponse> {
  const { data } = await apiClient.post<FeeHeadResponse>('/fees/heads', payload)
  return data
}

export async function updateFeeHead(
  id: string,
  payload: FeeHeadRequest,
): Promise<FeeHeadResponse> {
  const { data } = await apiClient.put<FeeHeadResponse>(`/fees/heads/${id}`, payload)
  return data
}

export async function deleteFeeHead(id: string): Promise<void> {
  await apiClient.delete(`/fees/heads/${id}`)
}

/* --------------------------------------------------------------- structures */

export async function fetchFeeStructures(): Promise<FeeStructureResponse[]> {
  const { data } = await apiClient.get<FeeStructureResponse[]>('/fees/structures')
  return data
}

export async function createFeeStructure(
  payload: FeeStructureRequest,
): Promise<FeeStructureResponse> {
  const { data } = await apiClient.post<FeeStructureResponse>('/fees/structures', payload)
  return data
}

export async function updateFeeStructure(
  id: string,
  payload: FeeStructureRequest,
): Promise<FeeStructureResponse> {
  const { data } = await apiClient.put<FeeStructureResponse>(`/fees/structures/${id}`, payload)
  return data
}

export async function deactivateFeeStructure(id: string): Promise<void> {
  await apiClient.delete(`/fees/structures/${id}`)
}

/* -------------------------------------------------------------- concessions */

export async function fetchConcessions(studentId: string): Promise<ConcessionResponse[]> {
  const { data } = await apiClient.get<ConcessionResponse[]>(
    `/fees/concessions/students/${studentId}`,
  )
  return data
}

export async function grantConcession(
  payload: ConcessionRequest,
): Promise<ConcessionResponse> {
  const { data } = await apiClient.post<ConcessionResponse>('/fees/concessions', payload)
  return data
}

export async function revokeConcession(id: string): Promise<void> {
  await apiClient.delete(`/fees/concessions/${id}`)
}

/* ----------------------------------------------------------------- invoices */

export async function generateInvoices(
  payload: GenerateInvoicesRequest,
): Promise<GenerateInvoicesResponse> {
  const { data } = await apiClient.post<GenerateInvoicesResponse>(
    '/fees/invoices/generate',
    payload,
  )
  return data
}

/** Campus → Class → Section, as every list filters. Blank means "all". */
export interface ScopeFilter {
  campusId?: string
  classId?: string
  sectionId?: string
}

/** Drops blank values, so the server never sees an empty id. */
function scopeParams(scope: ScopeFilter = {}): Record<string, string> {
  const params: Record<string, string> = {}
  if (scope.campusId) params.campusId = scope.campusId
  if (scope.classId) params.classId = scope.classId
  if (scope.sectionId) params.sectionId = scope.sectionId
  return params
}

export async function fetchInvoices(
  page = 0,
  size = 20,
  filters: ScopeFilter & { status?: InvoiceStatus } = {},
): Promise<PageResponse<InvoiceSummary>> {
  const params: Record<string, string | number> = { ...scopeParams(filters), page, size }
  if (filters.status) params.status = filters.status
  const { data } = await apiClient.get<PageResponse<InvoiceSummary>>('/fees/invoices', { params })
  return data
}

export async function fetchInvoice(id: string): Promise<InvoiceResponse> {
  const { data } = await apiClient.get<InvoiceResponse>(`/fees/invoices/${id}`)
  return data
}

export async function fetchStudentInvoices(studentId: string): Promise<InvoiceSummary[]> {
  const { data } = await apiClient.get<InvoiceSummary[]>(
    `/fees/invoices/students/${studentId}`,
  )
  return data
}

export async function voidInvoice(id: string, reason: string): Promise<InvoiceResponse> {
  const { data } = await apiClient.post<InvoiceResponse>(`/fees/invoices/${id}/void`, { reason })
  return data
}

/* ----------------------------------------------------------------- payments */

export async function recordPayment(
  payload: RecordPaymentRequest,
): Promise<PaymentResponse> {
  const { data } = await apiClient.post<PaymentResponse>('/finance/payments', payload)
  return data
}

export async function reversePayment(id: string, reason: string): Promise<PaymentResponse> {
  const { data } = await apiClient.post<PaymentResponse>(`/finance/payments/${id}/reverse`, {
    reason,
  })
  return data
}

export async function fetchPayments(
  page = 0,
  size = 20,
  filters: ScopeFilter & { from?: string; to?: string } = {},
): Promise<PageResponse<PaymentResponse>> {
  const params: Record<string, string | number> = { ...scopeParams(filters), page, size }
  if (filters.from) params.from = filters.from
  if (filters.to) params.to = filters.to
  const { data } = await apiClient.get<PageResponse<PaymentResponse>>('/finance/payments', { params })
  return data
}

export async function fetchPayment(id: string): Promise<PaymentResponse> {
  const { data } = await apiClient.get<PaymentResponse>(`/finance/payments/${id}`)
  return data
}

export async function fetchStudentPayments(studentId: string): Promise<PaymentResponse[]> {
  const { data } = await apiClient.get<PaymentResponse[]>(
    `/finance/payments/students/${studentId}`,
  )
  return data
}

/* ----------------------------------------------------------------- expenses */

export async function fetchExpenses(
  page = 0,
  size = 20,
): Promise<PageResponse<ExpenseResponse>> {
  const { data } = await apiClient.get<PageResponse<ExpenseResponse>>('/finance/expenses', {
    params: { page, size },
  })
  return data
}

export async function recordExpense(payload: ExpenseRequest): Promise<ExpenseResponse> {
  const { data } = await apiClient.post<ExpenseResponse>('/finance/expenses', payload)
  return data
}

export async function deleteExpense(id: string): Promise<void> {
  await apiClient.delete(`/finance/expenses/${id}`)
}

/* ------------------------------------------------------------------ reports */

export async function fetchDefaulters(asOf?: string, scope: ScopeFilter = {}): Promise<DefaulterReport> {
  const params: Record<string, string> = scopeParams(scope)
  if (asOf) params.asOf = asOf
  const { data } = await apiClient.get<DefaulterReport>('/finance/defaulters', { params })
  return data
}

export async function fetchCollectionSummary(
  from: string,
  to: string,
): Promise<CollectionSummary> {
  const { data } = await apiClient.get<CollectionSummary>('/finance/summary', {
    params: { from, to },
  })
  return data
}
