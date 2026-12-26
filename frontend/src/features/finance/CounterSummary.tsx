import type { FeePlan, StudentFeeSummary } from '@/api/types'
import { formatMoney } from './money'

const PLAN_NAMES: Record<FeePlan, string> = {
  MONTHLY: 'Monthly',
  TWO_TERMS: 'Two terms',
  YEARLY: 'Yearly',
  OWN: 'Own plan',
}

/** Money as whole paise, from the server's "1234.50" strings: display arithmetic only. */
function paise(value: string): bigint {
  const negative = value.trim().startsWith('-')
  const [whole = '0', frac = '00'] = value.replace('-', '').trim().split('.')
  const digits = BigInt(whole || '0') * 100n + BigInt((frac + '00').slice(0, 2) || '0')
  return negative ? -digits : digits
}

function rupees(value: bigint): string {
  const sign = value < 0n ? '-' : ''
  const abs = value < 0n ? -value : value
  return `${sign}${abs / 100n}.${String(abs % 100n).padStart(2, '0')}`
}

function Row({ label, value, strong = false }: { label: string; value: string; strong?: boolean }) {
  return (
    <div className="flex items-baseline justify-between gap-4 py-1">
      <dt className={strong ? 'text-sm font-semibold text-ink-900' : 'text-sm text-ink-600'}>{label}</dt>
      <dd className={`text-right tabular-nums ${strong ? 'text-base font-semibold text-ink-950' : 'text-sm font-medium text-ink-900'}`}>
        {value}
      </dd>
    </div>
  )
}

/**
 * The family's fees at a glance (owner, 2026-12-26): the plan, the school year's fees, what is paid and what is due now.
 */
export function CounterSummary({ summary }: { summary: StudentFeeSummary }) {
  return (
    <section aria-label="Fees for this family" className="rounded-xl border border-ink-200 bg-ink-50/60 p-4">
      <p className="text-xs font-semibold uppercase tracking-wide text-ink-500">
        Fee summary · {summary.sessionName}
      </p>
      <dl className="mt-2 divide-y divide-ink-200/70">
        {summary.yearly && (
          <Row
            label="Payment plan"
            value={summary.plan ? PLAN_NAMES[summary.plan] : `${PLAN_NAMES[summary.defaultPlan]} (school default)`}
          />
        )}
        {/* The school year, not "this year" (owner, 2026-12-26): January's fee paid in December is the same year. */}
        {summary.yearToPay != null
          ? <Row label={`Fees for ${summary.sessionName}`} value={formatMoney(summary.yearToPay)} />
          : <Row label="Fee bills so far" value={formatMoney(summary.billedThisYear)} />}
        <Row label="Paid so far" value={formatMoney(summary.paidThisYear)} />
        {summary.remainingThisYear != null && (
          <Row label={`Left to pay for ${summary.sessionName}`} value={formatMoney(summary.remainingThisYear)} />
        )}
        <Row label="Due now" value={formatMoney(summary.dueNow)} strong />
      </dl>
    </section>
  )
}

/**
 * Just above "Record payment" (owner, 2026-12-26): what is being paid now and what will still be due after it,
 * against what is owed once any bills ahead are made.
 */
export function PayingNow({ payingNow, owed }: { payingNow: string; owed: string }) {
  const due = paise(owed)
  const typed = /^\d+(\.\d{0,2})?$/.test(payingNow.trim()) ? paise(payingNow) : null
  const after = typed === null ? null : due - typed
  if (typed === null || typed <= 0n) return null
  return (
    <div className="rounded-lg bg-ink-50/60 p-3 ring-1 ring-ink-200">
      <dl>
        <Row label="Paying now" value={formatMoney(rupees(typed))} />
        {after !== null && after >= 0n
          ? <Row label="Still due after this" value={formatMoney(rupees(after))} strong />
          : <p role="alert" className="pt-1 text-sm text-danger-700">
              That is more than is due ({formatMoney(rupees(due))}). Take at most the amount due.
            </p>}
      </dl>
    </div>
  )
}
