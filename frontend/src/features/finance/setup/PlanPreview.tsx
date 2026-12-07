import { useQuery } from '@tanstack/react-query'
import { fetchPlanSettings } from '@/api/endpoints/finance'
import type { FeeStructureResponse } from '@/api/types'
import { formatMoney } from '../money'
import { paiseToAmount, splitPaise } from './planSplit'

/**
 * What a yearly class fee list costs on each allowed plan (owner, 2026-12-07): "Monthly: 10 × ₹4,150.00, last
 * ₹4,150.07 · Two terms: ₹20,750.03 + ₹20,750.04 · Yearly: ₹41,500.07". One-time fees are left out: billed once.
 */
export function PlanPreview({ structure }: { structure: FeeStructureResponse }) {
  const plans = useQuery({ queryKey: ['fees', 'plans', 'settings'], queryFn: fetchPlanSettings })
  if (!plans.data) return null
  const split = structure.items.filter((i) => i.frequency !== 'ONE_TIME')
  const yearPaise = split.reduce((sum, i) => sum + splitPaise(i.amount, 1)[0]!, 0)
  const year = paiseToAmount(yearPaise)
  const parts: string[] = []
  if (plans.data.allowed.includes('MONTHLY')) {
    const n = plans.data.billingMonths
    const m = splitPaise(year, n)
    parts.push(`Monthly: ${n} × ${formatMoney(paiseToAmount(m[0]!))}${m[n - 1] !== m[0] ? `, last ${formatMoney(paiseToAmount(m[n - 1]!))}` : ''}`)
  }
  if (plans.data.allowed.includes('TWO_TERMS')) {
    const t = splitPaise(year, 2)
    parts.push(`Two terms: ${formatMoney(paiseToAmount(t[0]!))} + ${formatMoney(paiseToAmount(t[1]!))}`)
  }
  if (plans.data.allowed.includes('YEARLY')) parts.push(`Yearly: ${formatMoney(year)}`)
  return <p className="mt-1 text-xs text-ink-600" aria-label="Plans">{parts.join(' · ')}</p>
}
