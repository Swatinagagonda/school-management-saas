import { apiClient } from '../client'
import type {
  ApproveLoanRequest,
  CreateLoanRequest,
  GenerateSalaryResult,
  LoanReceiptPrint,
  LoanRepaymentRequest,
  LoanRepaymentResponse,
  PaySlipRequest,
  PayrollSettings,
  SalaryMonth,
  SalarySlip,
  SalarySlipSheet,
  SlipLineRequest,
  StaffLoan,
  StaffLoanDetail,
  StaffLoanStatus,
} from '../types'

export async function fetchPayrollSettings(): Promise<PayrollSettings> {
  const { data } = await apiClient.get<PayrollSettings>('/payroll/settings')
  return data
}

export async function updatePayrollSettings(payload: PayrollSettings): Promise<PayrollSettings> {
  const { data } = await apiClient.put<PayrollSettings>('/payroll/settings', payload)
  return data
}

/** Every slip for a month ("2026-10"), with totals. */
export async function fetchSalaryMonth(period: string): Promise<SalaryMonth> {
  const { data } = await apiClient.get<SalaryMonth>(`/payroll/months/${period}`)
  return data
}

/** Drafts for everyone on the payroll; drafts already there are worked out again. */
export async function generateSalaries(period: string): Promise<GenerateSalaryResult> {
  const { data } = await apiClient.post<GenerateSalaryResult>('/payroll/generate', { period })
  return data
}

export async function issueAllSlips(period: string): Promise<SalaryMonth> {
  const { data } = await apiClient.post<SalaryMonth>('/payroll/issue-all', { period })
  return data
}

export async function addSlipLine(slipId: string, payload: SlipLineRequest): Promise<SalarySlip> {
  const { data } = await apiClient.post<SalarySlip>(`/payroll/slips/${slipId}/lines`, payload)
  return data
}

export async function removeSlipLine(slipId: string, lineId: string): Promise<SalarySlip> {
  const { data } = await apiClient.delete<SalarySlip>(`/payroll/slips/${slipId}/lines/${lineId}`)
  return data
}

export async function issueSlip(slipId: string): Promise<SalarySlip> {
  const { data } = await apiClient.post<SalarySlip>(`/payroll/slips/${slipId}/issue`)
  return data
}

export async function paySlip(slipId: string, payload: PaySlipRequest): Promise<SalarySlip> {
  const { data } = await apiClient.post<SalarySlip>(`/payroll/slips/${slipId}/pay`, payload)
  return data
}

export async function cancelSlip(slipId: string, reason: string): Promise<SalarySlip> {
  const { data } = await apiClient.post<SalarySlip>(`/payroll/slips/${slipId}/cancel`, { reason })
  return data
}

export async function deleteDraftSlip(slipId: string): Promise<void> {
  await apiClient.delete(`/payroll/slips/${slipId}`)
}

export async function fetchSlipPrint(slipId: string): Promise<SalarySlipSheet> {
  const { data } = await apiClient.get<SalarySlipSheet>(`/payroll/slips/${slipId}/print`)
  return data
}

export async function fetchMonthPrint(period: string): Promise<SalarySlipSheet> {
  const { data } = await apiClient.get<SalarySlipSheet>(`/payroll/months/${period}/print`)
  return data
}

/** Not this month: the loan is not deducted from this draft slip. */
export async function skipSlipLoan(slipId: string, loanId: string): Promise<SalarySlip> {
  const { data } = await apiClient.post<SalarySlip>(`/payroll/slips/${slipId}/loans/${loanId}/skip`)
  return data
}

export async function unskipSlipLoan(slipId: string, loanId: string): Promise<SalarySlip> {
  const { data } = await apiClient.delete<SalarySlip>(`/payroll/slips/${slipId}/loans/${loanId}/skip`)
  return data
}

// Staff loans ----------------------------------------------------------------

export async function fetchLoans(status?: StaffLoanStatus): Promise<StaffLoan[]> {
  const { data } = await apiClient.get<StaffLoan[]>('/payroll/loans', { params: status ? { status } : {} })
  return data
}

export async function fetchLoan(id: string): Promise<StaffLoanDetail> {
  const { data } = await apiClient.get<StaffLoanDetail>(`/payroll/loans/${id}`)
  return data
}

export async function requestLoan(payload: CreateLoanRequest): Promise<StaffLoan> {
  const { data } = await apiClient.post<StaffLoan>('/payroll/loans', payload)
  return data
}

export async function approveLoan(id: string, payload: ApproveLoanRequest): Promise<StaffLoan> {
  const { data } = await apiClient.post<StaffLoan>(`/payroll/loans/${id}/approve`, payload)
  return data
}

export async function rejectLoan(id: string, reason: string): Promise<StaffLoan> {
  const { data } = await apiClient.post<StaffLoan>(`/payroll/loans/${id}/reject`, { reason })
  return data
}

export async function cancelLoan(id: string, reason: string): Promise<StaffLoan> {
  const { data } = await apiClient.post<StaffLoan>(`/payroll/loans/${id}/cancel`, { reason })
  return data
}

/** Records a repayment by hand; the answer carries its receipt number. */
export async function repayLoan(id: string, payload: LoanRepaymentRequest): Promise<LoanRepaymentResponse> {
  const { data } = await apiClient.post<LoanRepaymentResponse>(`/payroll/loans/${id}/repayments`, payload)
  return data
}

export async function fetchLoanReceipt(repaymentId: string): Promise<LoanReceiptPrint> {
  const { data } = await apiClient.get<LoanReceiptPrint>(`/payroll/loans/repayments/${repaymentId}/receipt`)
  return data
}
