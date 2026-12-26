import { useQuery } from '@tanstack/react-query'
import { CheckCircle2, Circle } from 'lucide-react'
import { Link } from 'react-router-dom'
import { fetchClasses } from '@/api/endpoints/academics'
import { fetchFeeHeads, fetchFeeSettings, fetchFeeStructures, fetchFirstMonthCheck, fetchPlanSettings } from '@/api/endpoints/finance'
import { Alert } from '@/components/ui/Alert'
import { useAuth } from '@/features/auth/AuthProvider'
import { showMonth } from '@/lib/dates'
import { formatMoneyShort } from '../money'

export type SetupTab = 'heads' | 'structures' | 'plans' | 'concessions' | 'late'

/**
 * Fee setup's guide (owner, 2026-12-07): the steps in the order a new school does them, each with what is done so
 * far. Since 2026-12-07 (owner: "make it one line") the steps are the page's tabs too: one row, not two. Payment
 * plans, discounts and the late fee are optional. Below, a warning when the year's one-time and annual items (an
 * admission fee) were never billed because the first month was skipped.
 */
export function FeeSetupGuide({ current, onOpen, showDiscounts }: {
  current: SetupTab
  onOpen: (tab: SetupTab) => void
  showDiscounts: boolean
}) {
  const { can } = useAuth()
  const heads = useQuery({ queryKey: ['fees', 'heads'], queryFn: fetchFeeHeads })
  const structures = useQuery({ queryKey: ['fees', 'structures'], queryFn: fetchFeeStructures })
  const classes = useQuery({ queryKey: ['academics', 'classes'], queryFn: fetchClasses, enabled: can('academics:read') })
  const settings = useQuery({ queryKey: ['fees', 'settings'], queryFn: fetchFeeSettings })
  const check = useQuery({ queryKey: ['fees', 'first-month-check'], queryFn: fetchFirstMonthCheck })
  const plans = useQuery({ queryKey: ['fees', 'plans', 'settings'], queryFn: fetchPlanSettings })
  const yearly = (structures.data ?? []).some((s) => s.active && s.amountsYearly)
  const PLAN_NAMES: Record<string, string> = { MONTHLY: 'Monthly', TWO_TERMS: 'Two terms', YEARLY: 'Yearly' }

  const headCount = heads.data?.length ?? 0
  const withFees = new Set((structures.data ?? []).filter((s) => s.active).map((s) => s.classId)).size
  const classCount = classes.data?.length
  const late = settings.data
  const lateLine = !late || late.lateFeeMode === 'NONE'
    ? 'No late fee (optional)'
    : late.lateFeeMode === 'PER_DAY'
      ? `${formatMoneyShort(late.lateFeeAmount)} a day, after ${late.lateFeeGraceDays} grace days`
      : `${formatMoneyShort(late.lateFeeAmount)} once, after ${late.lateFeeGraceDays} grace days`

  const steps: { tab: SetupTab; label: string; status: string; done: boolean }[] = [
    { tab: 'heads', label: 'Fee heads', status: headCount ? `${headCount} fee heads` : 'None yet', done: headCount > 0 },
    {
      tab: 'structures', label: 'Class fees',
      status: classCount ? `${withFees} of ${classCount} classes` : withFees ? `${withFees} classes` : 'None yet',
      done: withFees > 0 && (classCount === undefined || withFees >= classCount),
    },
    {
      tab: 'plans', label: 'Payment plans',
      status: yearly && plans.data ? `Default: ${PLAN_NAMES[plans.data.defaultPlan] ?? plans.data.defaultPlan}` : 'Optional, for yearly fees',
      // A tick only for what is set (owner, 2026-12-26): optional steps not used show an empty circle.
      done: yearly && !!plans.data,
    },
    ...(showDiscounts ? [{ tab: 'concessions' as const, label: 'Discounts', status: 'Optional, per student', done: false }] : []),
    { tab: 'late', label: 'Late fee and bank', status: lateLine, done: !!late && late.lateFeeMode !== 'NONE' },
  ]

  const c = check.data
  const missedYearly = c && c.hasYearlyItems && c.firstMonthPassed && !c.firstMonthBilled

  return (
    <div className="mb-5 space-y-3">
      <div role="tablist" aria-label="Fee setup sections" className="grid gap-2 sm:grid-cols-3 lg:grid-cols-5">
        {steps.map((step, index) => (
          <div key={step.tab} className="contents">
            <button
              type="button"
              role="tab"
              aria-selected={current === step.tab}
              aria-label={step.label}
              aria-describedby={`fee-step-${step.tab}`}
              onClick={() => onOpen(step.tab)}
              className={`flex w-full items-start gap-3 rounded-xl border px-3 py-2.5 text-left transition-colors ${
                current === step.tab ? 'border-brand-500 bg-brand-50' : 'border-ink-200 bg-white hover:bg-ink-50'
              }`}
            >
              {step.done
                ? <CheckCircle2 className="mt-0.5 size-5 shrink-0 text-success-600" aria-hidden="true" />
                : <Circle className="mt-0.5 size-5 shrink-0 text-ink-400" aria-hidden="true" />}
              <span className="min-w-0">
                <span className="block text-sm font-semibold text-ink-900">{index + 1}. {step.label}</span>
                <span id={`fee-step-${step.tab}`} className="block text-xs text-ink-600">{step.status}</span>
              </span>
            </button>
          </div>
        ))}
      </div>
      {missedYearly && (
        <Alert tone="warning" title="Once-a-year fees were not billed">
          The admission fee and other once-a-year fees go on the first month&apos;s bills ({showMonth(c.firstMonth)}).
          {' '}{showMonth(c.firstMonth)} was not billed, so nobody was charged them. Make {showMonth(c.firstMonth)}&apos;s
          bills on <Link className="font-medium underline" to="/fees/invoices">Fee bills</Link>; a new student gets them
          at admission.
        </Alert>
      )}
    </div>
  )
}
