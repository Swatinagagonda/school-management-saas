import type { ConcessionType, FeeFrequency, FeeHeadType } from '@/api/types'

export const HEAD_TYPE_LABELS: Record<FeeHeadType, { label: string; hint: string }> = {
  RECURRING: { label: 'Recurring', hint: 'Billed on a schedule, e.g. tuition every month' },
  ONE_TIME: { label: 'One time', hint: 'Billed once, e.g. admission fee' },
  OPTIONAL: { label: 'Optional', hint: 'Only for the students on its list, e.g. transport (tap "students" to choose them)' },
}

export const FREQUENCY_LABELS: Record<FeeFrequency, string> = {
  MONTHLY: 'Every month',
  QUARTERLY: 'Every quarter',
  ANNUAL: 'Once a year',
  ONE_TIME: 'Once',
}

export const CONCESSION_LABELS: Record<ConcessionType, string> = {
  PERCENTAGE: 'Percentage off',
  FIXED: 'Fixed amount off',
}

/** Up to ten digits and two decimals, the NUMERIC(12,2) the server stores. */
export const AMOUNT_PATTERN = /^\d{1,10}(\.\d{1,2})?$/

export function isAmount(value: string): boolean {
  return AMOUNT_PATTERN.test(value.trim())
}
