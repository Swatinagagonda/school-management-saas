import type { DayCash, DayCashPerson } from '@/api/types'
import { Card, CardBody, CardHeader } from '@/components/ui/Card'
import { cn } from '@/lib/cn'
import { compareMoney, formatMoney } from './money'
import { HAND_OVER_NOTE, HAND_OVER_TITLE } from './dayCash'
import { methodLabel } from './print/format'

function personName(p: DayCashPerson) {
  return p.name ?? 'Not recorded'
}

/**
 * The day's cash per person, then the expenses and staff loan repayments
 * behind it. Every amount is the server's, totalled there.
 */
export function DayCashSections({ day }: { day: DayCash }) {
  return (
    <div className="space-y-6">
      <Card>
        <CardHeader title={HAND_OVER_TITLE} description={HAND_OVER_NOTE} />
        <CardBody className="p-0">
          {day.people.length === 0 ? (
            <p className="px-5 py-4 text-sm text-ink-500">No cash was taken or paid out on this day.</p>
          ) : (
            <>
              <ul className="divide-y divide-ink-100 sm:hidden" aria-label={HAND_OVER_TITLE}>
                {[...day.people, day.totals].map((p, i) => (
                  <li key={i} className="px-4 py-3">
                    <div className="flex items-baseline justify-between gap-3">
                      <p className="font-medium text-ink-900">{i === day.people.length ? 'Total' : personName(p)}</p>
                      <HandOver amount={p.toHandOver} />
                    </div>
                    <p className="mt-0.5 text-xs text-ink-500">
                      Fees {formatMoney(p.feesCash)} · Loans {formatMoney(p.loansCash)} · Paid out {formatMoney(p.spentCash)}
                    </p>
                  </li>
                ))}
              </ul>
              <table className="hidden w-full text-sm sm:table">
                <caption className="sr-only">{HAND_OVER_TITLE}</caption>
                <thead>
                  <tr className="border-b border-ink-200 text-left text-xs font-medium text-ink-500">
                    <th scope="col" className="px-5 py-2.5">Person</th>
                    <th scope="col" className="px-3 py-2.5 text-right">Fees in cash</th>
                    <th scope="col" className="px-3 py-2.5 text-right">Loan repayments in cash</th>
                    <th scope="col" className="px-3 py-2.5 text-right">Paid out in cash</th>
                    <th scope="col" className="px-5 py-2.5 text-right">To hand over</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-ink-100">
                  {day.people.map((p) => (
                    <PersonRow key={p.name ?? 'unknown'} label={personName(p)} p={p} />
                  ))}
                </tbody>
                <tfoot className="border-t-2 border-ink-200 font-semibold">
                  <PersonRow label="Total" p={day.totals} />
                </tfoot>
              </table>
            </>
          )}
        </CardBody>
      </Card>

      <Card>
        <CardHeader
          title="Expenses"
          description={
            day.allCampuses
              ? `${day.expenses.length} on this day · ${formatMoney(day.expensesTotal)}`
              : `${day.expenses.length} for this campus · ${formatMoney(day.expensesTotal)}. Expenses with no campus are counted under All campuses only.`
          }
        />
        <CardBody className="p-0">
          {day.expenses.length === 0 ? (
            <p className="px-5 py-4 text-sm text-ink-500">No expenses dated this day.</p>
          ) : (
            <ul className="divide-y divide-ink-100">
              {day.expenses.map((e, i) => (
                <li key={i} className="flex items-start justify-between gap-3 px-5 py-2.5">
                  <div className="min-w-0">
                    <p className="text-sm font-medium text-ink-900">
                      {e.category}
                      {e.description && <span className="font-normal text-ink-600"> · {e.description}</span>}
                    </p>
                    <p className="text-xs text-ink-500">
                      {methodLabel(e.method)} · recorded by {e.recordedBy ?? 'not recorded'}
                    </p>
                  </div>
                  <span className="shrink-0 text-sm font-medium tabular-nums text-ink-900">{formatMoney(e.amount)}</span>
                </li>
              ))}
            </ul>
          )}
        </CardBody>
      </Card>

      <Card>
        <CardHeader
          title="Staff loan repayments"
          description={`${day.repayments.length} on this day · ${formatMoney(day.repaymentsTotal)}`}
        />
        <CardBody className="p-0">
          {day.repayments.length === 0 ? (
            <p className="px-5 py-4 text-sm text-ink-500">No loan repayments by hand dated this day.</p>
          ) : (
            <ul className="divide-y divide-ink-100">
              {day.repayments.map((r) => (
                <li key={r.receiptNumber} className="flex items-start justify-between gap-3 px-5 py-2.5">
                  <div className="min-w-0">
                    <p className="text-sm font-medium text-ink-900">{r.staffName ?? 'Staff loan'}</p>
                    <p className="text-xs text-ink-500">
                      {r.receiptNumber}
                      {r.loanNumber ? ` · ${r.loanNumber}` : ''} · {methodLabel(r.method)} · received by{' '}
                      {r.receivedBy ?? 'not recorded'}
                    </p>
                  </div>
                  <span className="shrink-0 text-sm font-medium tabular-nums text-ink-900">{formatMoney(r.amount)}</span>
                </li>
              ))}
            </ul>
          )}
        </CardBody>
      </Card>
    </div>
  )
}

function PersonRow({ label, p }: { label: string; p: DayCashPerson }) {
  return (
    <tr>
      <th scope="row" className="px-5 py-2.5 text-left font-medium text-ink-900">{label}</th>
      <td className="px-3 py-2.5 text-right tabular-nums text-ink-700">{formatMoney(p.feesCash)}</td>
      <td className="px-3 py-2.5 text-right tabular-nums text-ink-700">{formatMoney(p.loansCash)}</td>
      <td className="px-3 py-2.5 text-right tabular-nums text-ink-700">{formatMoney(p.spentCash)}</td>
      <td className="px-5 py-2.5 text-right">
        <HandOver amount={p.toHandOver} />
      </td>
    </tr>
  )
}

function HandOver({ amount }: { amount: string }) {
  return (
    <span className={cn('font-semibold tabular-nums', compareMoney(amount, '0') < 0 ? 'text-danger-700' : 'text-ink-900')}>
      {formatMoney(amount)}
    </span>
  )
}
