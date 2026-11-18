import { apiClient } from '../client'
import type {
  GenerateSalaryResult,
  PaySlipRequest,
  PayrollSettings,
  SalaryMonth,
  SalarySlip,
  SalarySlipSheet,
  SlipLineRequest,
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

/** The signed-in staff member's own issued and paid slips, newest first (2026-11-18). */
export async function fetchMySalarySlips(): Promise<SalarySlip[]> {
  const { data } = await apiClient.get<SalarySlip[]>('/me/salary-slips')
  return data
}

/** One of the signed-in staff member's own slips, to print. */
export async function fetchMySlipPrint(slipId: string): Promise<SalarySlipSheet> {
  const { data } = await apiClient.get<SalarySlipSheet>(`/me/salary-slips/${slipId}/print`)
  return data
}

export async function fetchMonthPrint(period: string): Promise<SalarySlipSheet> {
  const { data } = await apiClient.get<SalarySlipSheet>(`/payroll/months/${period}/print`)
  return data
}
