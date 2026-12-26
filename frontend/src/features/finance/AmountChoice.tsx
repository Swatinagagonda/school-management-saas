import type { ReactNode } from 'react'
import type { FeePlan, PayAheadPreview, StudentFeeSummary } from '@/api/types'
import { fieldStyles } from '@/components/ui/fieldStyles'
import { showMonth } from '@/lib/dates'
import { formatMoney } from './money'

export type AmountKind = 'due' | 'month' | 'term' | 'year' | 'other'

/** What the bill due now is called, by the family's plan (owner, 2026-12-26). */
function dueLabel(summary: StudentFeeSummary): string {
  if (!summary.yearly) return 'Fees due now'
  const plan: FeePlan = summary.plan ?? summary.defaultPlan
  return plan === 'TWO_TERMS' ? "This term's fees" : plan === 'YEARLY' ? "The year's fees" : "This month's fees"
}

function span(preview: PayAheadPreview | undefined): string | null {
  if (!preview?.fromMonth || !preview.toMonth) return null
  return preview.fromMonth === preview.toMonth
    ? `includes ${showMonth(preview.fromMonth)}`
    : `includes ${showMonth(preview.fromMonth)} to ${showMonth(preview.toMonth)}`
}

function Choice({ id, checked, onSelect, title, detail, amount, children }: {
  id: string
  checked: boolean
  onSelect: () => void
  title: string
  detail?: string | null
  amount?: string | null
  children?: ReactNode
}) {
  return (
    <label
      htmlFor={id}
      className={`flex cursor-pointer items-start gap-3 rounded-lg border px-3 py-2.5 transition-colors ${
        checked ? 'border-brand-500 bg-brand-50/60' : 'border-ink-200 bg-white hover:bg-ink-50'
      }`}
    >
      <input id={id} type="radio" name="amount-kind" className="mt-1" checked={checked} onChange={onSelect} />
      <span className="min-w-0 flex-1">
        <span className="flex items-baseline justify-between gap-3">
          <span className="text-sm font-medium text-ink-900">{title}</span>
          {amount && <span className="text-sm font-semibold tabular-nums text-ink-950">{amount}</span>}
        </span>
        {detail && <span className="mt-0.5 block text-xs text-ink-500">{detail}</span>}
        {children}
      </span>
    </label>
  )
}

/**
 * "Amount to pay" (owner, 2026-12-26): the accountant asks the parent how much they are paying and picks one: the
 * fees due now, to the end of the term, the full school year, or another amount. Paying ahead (term, year, or more
 * than is due) is for those who may make bills; the server makes those bills only when the payment is recorded.
 */
export function AmountChoice({ summary, canAhead, kind, onKind, other, onOther, monthPreview, termPreview, yearPreview, otherPreview }: {
  summary: StudentFeeSummary
  canAhead: boolean
  kind: AmountKind
  onKind: (kind: AmountKind) => void
  other: string
  onOther: (value: string) => void
  monthPreview?: PayAheadPreview
  termPreview?: PayAheadPreview
  yearPreview?: PayAheadPreview
  otherPreview?: PayAheadPreview
}) {
  const owes = Number(summary.dueNow) > 0
  // This month's bill not made yet: offer it by name (owner, 2026-12-26).
  const showThisMonth = canAhead && (monthPreview?.monthsAhead ?? 0) > 0
  // The term only when it reaches beyond this month; otherwise it is just this month's fee by another name.
  const showTerm = canAhead && Boolean(summary.termEnd) && (termPreview?.monthsAhead ?? 0) > (monthPreview?.monthsAhead ?? 0)
  const yearDone = yearPreview?.monthsAhead === 0 && !owes
  const otherAhead = otherPreview && otherPreview.monthsAhead > 0 ? span(otherPreview) : null

  return (
    <fieldset className="space-y-2">
      <legend className="mb-1.5 text-sm font-medium text-ink-700">Amount to pay</legend>

      {owes && (
        <Choice id="kind-due" checked={kind === 'due'} onSelect={() => onKind('due')}
          title={dueLabel(summary)} amount={formatMoney(summary.dueNow)}
          detail={summary.nextDueDate ? 'On the fee bills made so far' : null} />
      )}

      {showThisMonth && monthPreview?.toMonth && (
        <Choice id="kind-month" checked={kind === 'month'} onSelect={() => onKind('month')}
          title={`This month's fees (${showMonth(monthPreview.toMonth)})`}
          amount={formatMoney(monthPreview.totalToPay)}
          detail={owes ? 'With the fees due now' : null} />
      )}

      {showTerm && (
        <Choice id="kind-term" checked={kind === 'term'} onSelect={() => onKind('term')}
          title={`Fees to the end of this term (${showMonth(summary.termEnd!)})`}
          amount={termPreview ? formatMoney(termPreview.totalToPay) : '…'}
          detail={span(termPreview)} />
      )}

      {canAhead && !yearDone && (
        <Choice id="kind-year" checked={kind === 'year'} onSelect={() => onKind('year')}
          title={`Full school year ${summary.sessionName}`}
          amount={yearPreview ? formatMoney(yearPreview.totalToPay) : '…'}
          detail={span(yearPreview) ?? `To the end of ${showMonth(summary.yearEnd)}`} />
      )}

      {(owes || canAhead) && (
        <Choice id="kind-other" checked={kind === 'other'} onSelect={() => onKind('other')}
          title="Enter an amount"
          detail={canAhead ? 'Part payment, or advance payment towards the coming months.' : 'Part payment of the fees due now.'}>
          {kind === 'other' && (
            <span className="mt-2 block">
              <input
                id="amount"
                aria-label="Amount"
                className={fieldStyles}
                inputMode="decimal"
                placeholder="0.00"
                value={other}
                autoFocus
                onChange={(e) => onOther(e.target.value)}
              />
              {otherAhead && (
                <span className="mt-1 block text-xs text-ink-600">
                  The coming months’ fees are billed now for this payment ({otherAhead}).
                </span>
              )}
            </span>
          )}
        </Choice>
      )}
    </fieldset>
  )
}
