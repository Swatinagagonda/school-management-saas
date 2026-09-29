import type { LateFeeMode, PaymentMethod } from '@/api/types'
import { formatMoney } from '../money'

/** "2026-04-06" -> "06/04/2026", the way a receipt in India writes a date. */
export function printDate(value: string | null | undefined): string {
  if (!value) return ''
  const [year, month, day] = value.slice(0, 10).split('-')
  return `${day}/${month}/${year}`
}

/** "2026-04-16" -> "2026-04-15": the last day before a date. */
export function dayBefore(value: string): string {
  const date = new Date(`${value}T00:00:00`)
  date.setDate(date.getDate() - 1)
  const pad = (n: number) => String(n).padStart(2, '0')
  return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())}`
}

/** "2026-09" -> "September 2026". */
export function monthLabel(period: string): string {
  const [year, month] = period.split('-').map(Number)
  if (!year || !month) return period
  return new Date(year, month - 1, 1).toLocaleDateString('en-IN', { month: 'long', year: 'numeric' })
}

const METHOD_LABELS: Record<PaymentMethod, string> = {
  CASH: 'Cash',
  CHEQUE: 'Cheque',
  BANK_TRANSFER: 'Bank transfer',
  CARD: 'Card',
  ONLINE: 'Online / UPI',
  WALLET: 'Wallet',
}

export function methodLabel(method: string): string {
  return METHOD_LABELS[method as PaymentMethod] ?? method
}

export interface LateFeeTermsLike {
  mode: LateFeeMode
  amount: string
  graceDays: number
  max?: string | null
}

/** The school's late-fee rule as one plain sentence; null when there is none. */
export function describeLateFee(terms: LateFeeTermsLike | null | undefined): string | null {
  if (!terms || terms.mode === 'NONE') return null
  const days = `${terms.graceDays} day${terms.graceDays === 1 ? '' : 's'}`
  if (terms.mode === 'FIXED') {
    return terms.graceDays === 0
      ? `A late fee of ${formatMoney(terms.amount)} is added if paid after the due date.`
      : `A late fee of ${formatMoney(terms.amount)} is added if paid more than ${days} after the due date.`
  }
  const cap = terms.max ? `, up to ${formatMoney(terms.max)} in all` : ''
  return terms.graceDays === 0
    ? `A late fee of ${formatMoney(terms.amount)} a day is added for each day after the due date${cap}.`
    : `A late fee of ${formatMoney(terms.amount)} a day is added for each day after the first ${days} past the due date${cap}.`
}
