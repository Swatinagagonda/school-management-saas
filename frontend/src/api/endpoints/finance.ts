import { apiClient } from '../client'
import type {
  BillingMonth,
  CollectionSummary,
  ConcessionRequest,
  DailyCollectionSheet,
  DayCash,
  FeeSettings,
  FeeSettingsRequest,
  FirstBillPreview,
  ReceiptPrint,
  VoucherSheet,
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

/** Admission step Fees (owner, 2026-12-07): what the new student's first bill holds, or the bill already made. */
export async function fetchFirstBill(studentId: string): Promise<FirstBillPreview> {
  const { data } = await apiClient.get<FirstBillPreview>(`/fees/invoices/students/${studentId}/first-bill`)
  return data
}

/** Makes the new student's first bill from the class's fee list; the server refuses a second one. */
export async function makeFirstBill(studentId: string): Promise<InvoiceResponse> {
  const { data } = await apiClient.post<InvoiceResponse>(`/fees/invoices/students/${studentId}/first-bill`)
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

/** Last month and this month: fees due in the fee setup, and whether bills were made. */
export async function fetchBillingCheck(): Promise<BillingMonth[]> {
  const { data } = await apiClient.get<BillingMonth[]>('/fees/invoices/billing-check')
  return data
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

export async function waiveFine(id: string, reason: string): Promise<InvoiceResponse> {
  const { data } = await apiClient.post<InvoiceResponse>(`/fees/invoices/${id}/waive-fine`, { reason })
  return data
}

/** Applies the late-fee rule and marks past-due invoices overdue; returns how many turned overdue. */
export async function refreshOverdue(): Promise<number> {
  const { data } = await apiClient.post<number>('/fees/invoices/refresh-overdue')
  return data
}

export async function fetchVoucher(invoiceId: string): Promise<VoucherSheet> {
  const { data } = await apiClient.get<VoucherSheet>(`/fees/invoices/${invoiceId}/voucher`)
  return data
}

export async function fetchVouchers(billingPeriod: string, scope: ScopeFilter = {}): Promise<VoucherSheet> {
  const { data } = await apiClient.get<VoucherSheet>('/fees/vouchers', {
    params: { ...scopeParams(scope), billingPeriod },
  })
  return data
}

/* ------------------------------------------------------------- fee settings */

export async function fetchFeeSettings(): Promise<FeeSettings> {
  const { data } = await apiClient.get<FeeSettings>('/fees/settings')
  return data
}

export async function updateFeeSettings(payload: FeeSettingsRequest): Promise<FeeSettings> {
  const { data } = await apiClient.put<FeeSettings>('/fees/settings', payload)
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

export async function fetchReceiptPrint(paymentId: string): Promise<ReceiptPrint> {
  const { data } = await apiClient.get<ReceiptPrint>(`/finance/payments/${paymentId}/receipt`)
  return data
}

export async function fetchDailyCollections(date?: string, scope: ScopeFilter = {}): Promise<DailyCollectionSheet> {
  const params: Record<string, string> = scopeParams(scope)
  if (date) params.date = date
  const { data } = await apiClient.get<DailyCollectionSheet>('/finance/collections/daily', { params })
  return data
}

/** One day's expenses and each person's cash to hand over. */
export async function fetchDayCash(date?: string, campusId?: string): Promise<DayCash> {
  const params: Record<string, string> = {}
  if (date) params.date = date
  if (campusId) params.campusId = campusId
  const { data } = await apiClient.get<DayCash>('/finance/collections/daily/cash', { params })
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
