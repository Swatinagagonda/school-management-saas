import type { PlanFeatureCode, SubscriptionPhase } from '@/api/types'
import type { BadgeTone } from '@/components/ui/Badge'
import { formatMoney } from '@/features/finance/money'

export const PHASE_LABELS: Record<SubscriptionPhase, string> = {
  TRIAL: 'Trial',
  ACTIVE: 'Active',
  EXPIRED: 'Expired',
  READ_ONLY: 'Read-only',
  SUSPENDED: 'Suspended',
}

export const PHASE_TONES: Record<SubscriptionPhase, BadgeTone> = {
  TRIAL: 'info',
  ACTIVE: 'success',
  EXPIRED: 'warning',
  READ_ONLY: 'danger',
  SUSPENDED: 'neutral',
}

export const FEATURE_LABELS: Record<PlanFeatureCode, string> = {
  ONLINE_PAYMENTS: 'Online fee payments',
  PARENT_PORTAL: 'Parent and student portal',
  AI: 'AI for teachers, principal and students',
}

export const PERIODS = [1, 3, 6, 12, 24] as const

/** Platform money is always rupees. */
export function rupees(amount: string | null | undefined): string {
  return formatMoney(amount, 'INR')
}

export function day(iso: string | null | undefined): string {
  if (!iso) return '—'
  return new Date(`${iso.slice(0, 10)}T00:00:00`).toLocaleDateString('en-IN', { day: 'numeric', month: 'short', year: 'numeric' })
}

export function whenTime(iso: string | null | undefined): string {
  if (!iso) return 'Never'
  return new Date(iso).toLocaleString('en-IN', { dateStyle: 'medium', timeStyle: 'short' })
}

export function months(n: number): string {
  return n === 1 ? '1 month' : `${n} months`
}

/** "in 5 days", "today", "3 days ago". */
export function daysWords(days: number | null | undefined): string {
  if (days == null) return ''
  if (days === 0) return 'today'
  if (days > 0) return days === 1 ? 'in 1 day' : `in ${days} days`
  return days === -1 ? '1 day ago' : `${-days} days ago`
}
