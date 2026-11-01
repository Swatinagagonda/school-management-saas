import type { BadgeTone } from '@/components/ui/Badge'
import type { InvoiceStatus, PaymentStatus, StudentStatus } from '@/api/types'
import { dayMonth } from '@/lib/dates'

/** "2026-04-06" or an ISO instant -> "6 Apr 2026". Empty for nothing. */
export function formatDate(value: string | null | undefined): string {
  if (!value) return ''
  // A bare date is parsed as local midnight, not UTC, so it never shows as
  // the previous day west of Greenwich.
  const date = /^\d{4}-\d{2}-\d{2}$/.test(value) ? new Date(`${value}T00:00:00`) : new Date(value)
  // The same month names as the office ("Sep", never "Sept").
  return Number.isNaN(date.getTime()) ? value : dayMonth(date, { year: true })
}

/** "PARTIALLY_PAID" -> "Partially paid". For enum values shown as text. */
export function humanize(value: string | null | undefined): string {
  if (!value) return ''
  const text = value.toLowerCase().replaceAll('_', ' ')
  return text.charAt(0).toUpperCase() + text.slice(1)
}

/** The same colours as the office's invoice list, so a parent and the office see one status alike. */
export function invoiceTone(status: InvoiceStatus): BadgeTone {
  switch (status) {
    case 'PAID':
      return 'success'
    case 'PARTIALLY_PAID':
      return 'warning'
    case 'OVERDUE':
      return 'danger'
    case 'VOID':
    case 'DRAFT':
      return 'neutral'
    default:
      return 'info'
  }
}

export function paymentTone(status: PaymentStatus): BadgeTone {
  return status === 'COMPLETED' ? 'success' : status === 'REVERSED' ? 'neutral' : 'warning'
}

export function studentStatusTone(status: StudentStatus): BadgeTone {
  return status === 'ACTIVE' ? 'success' : 'neutral'
}
