import type { DayBasis, SalarySlip, SalarySlipStatus, StaffLoanStatus } from '@/api/types'
import type { BadgeTone } from '@/components/ui/Badge'

export const SLIP_STATUS_LABELS: Record<SalarySlipStatus, string> = {
  DRAFT: 'Draft',
  ISSUED: 'Issued',
  PAID: 'Paid',
  CANCELLED: 'Cancelled',
}

export const SLIP_STATUS_TONES: Record<SalarySlipStatus, BadgeTone> = {
  DRAFT: 'warning',
  ISSUED: 'info',
  PAID: 'success',
  CANCELLED: 'neutral',
}

export const DAY_BASIS_LABELS: Record<DayBasis, string> = {
  CALENDAR_DAYS: 'Days in the month (30 or 31)',
  WORKING_DAYS: "The school's working days that month",
}

/** "2 days", "0.5 day", "1 day". */
export function days(value: number | string): string {
  const n = Number(value)
  return `${value} day${n === 1 || n === 0.5 ? '' : 's'}`
}

/** One line for the list: "P 24 · Late 2 · A 1". Only counts that are not zero, except present. */
export function attendanceLine(slip: SalarySlip): string {
  const parts = [`Present ${slip.presentDays + slip.lateDays}`]
  if (slip.lateDays) parts.push(`late ${slip.lateDays}`)
  if (slip.halfDays) parts.push(`half day ${slip.halfDays}`)
  if (slip.absentDays) parts.push(`absent ${slip.absentDays}`)
  if (slip.leaveDays) parts.push(`leave ${slip.leaveDays}`)
  if (slip.unmarkedDays) parts.push(`not marked ${slip.unmarkedDays}`)
  return parts.join(' · ')
}

/** How the attendance cut was worked out, in words. */
export function cutExplanation(slip: SalarySlip): string {
  if (Number(slip.cutDays) === 0) return 'No days cut'
  const per = slip.dayBasis === 'CALENDAR_DAYS' ? `${slip.basisDays} days in the month` : `${slip.basisDays} working days`
  return `${days(slip.cutDays)} of pay, at basic ÷ ${per}`
}

export const LOAN_STATUS_LABELS: Record<StaffLoanStatus, string> = {
  REQUESTED: 'Waiting for approval',
  APPROVED: 'Being repaid',
  CLOSED: 'Repaid',
  REJECTED: 'Rejected',
  CANCELLED: 'Withdrawn',
}

export const LOAN_STATUS_TONES: Record<StaffLoanStatus, BadgeTone> = {
  REQUESTED: 'warning',
  APPROVED: 'info',
  CLOSED: 'success',
  REJECTED: 'neutral',
  CANCELLED: 'neutral',
}
