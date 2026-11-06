import { useQuery } from '@tanstack/react-query'
import { useSearchParams } from 'react-router-dom'
import { fetchDailyCollections, fetchDayCash } from '@/api/endpoints/finance'
import type { DayCashPerson } from '@/api/types'
import { useAuth } from '@/features/auth/AuthProvider'
import { DATED_NOTE, HAND_OVER_NOTE, HAND_OVER_TITLE } from '../dayCash'
import { formatMoney } from '../money'
import { methodLabel, printDate } from './format'
import { LetterheadBlock, Paper, PrintShell } from './PrintShell'

/**
 * The day's collection on paper. For those who may see the accounts it also
 * carries the day's cash per person -- with a signature line each -- and the
 * expenses and staff loan repayments behind it; otherwise the signature lines
 * are on the collectors. One line at the foot for whoever receives the cash.
 */
export function DailySheetPrintPage() {
  const [params] = useSearchParams()
  const date = params.get('date') ?? undefined
  const campusId = params.get('campusId') ?? undefined

  const { can } = useAuth()
  const canCash = can('report:financial')

  const query = useQuery({
    queryKey: ['finance', 'daily', date, campusId ?? ''],
    queryFn: () => fetchDailyCollections(date, { campusId }),
  })
  const cashQuery = useQuery({
    queryKey: ['finance', 'daily-cash', date, campusId ?? ''],
    queryFn: () => fetchDayCash(date, campusId),
    enabled: canCash,
  })
  const sheet = query.data
  const day = cashQuery.data
  const methods = sheet ? Object.keys(sheet.byMethod) : []

  return (
    <PrintShell
      title={sheet ? `Daily collection, ${printDate(sheet.date)}` : 'Daily collection'}
      isLoading={query.isPending || (canCash && cashQuery.isPending)}
      error={query.error ?? cashQuery.error}
    >
      {sheet && (!canCash || day) && (
        <Paper className="w-full max-w-[210mm] px-8 py-6 text-[12px] leading-snug">
          {/* The shared letterhead (owner, 2026-11-06), as on every printout. */}
          <div className="mb-3">
            <LetterheadBlock compact />
          </div>
          <header className="flex items-end justify-between border-b-2 border-[#111] pb-2">
            <h2 className="text-lg font-bold">Daily collection</h2>
            <p className="text-sm font-semibold">{printDate(sheet.date)}</p>
          </header>
          <p className="mt-2 text-[11px] text-[#555]">{DATED_NOTE}</p>

          <p className="mt-3">
            {sheet.receiptCount} receipt{sheet.receiptCount === 1 ? '' : 's'} · total{' '}
            <span className="font-bold">{formatMoney(sheet.total)}</span>
            {methods.length > 0 && (
              <> ({methods.map((m) => `${methodLabel(m)} ${formatMoney(sheet.byMethod[m])}`).join(', ')})</>
            )}
          </p>

          <h3 className="mt-4 font-bold">By collector</h3>
          <table className="mt-1 w-full border-collapse text-left">
            <thead>
              <tr className="border-y border-[#111]">
                <th className="py-1">Collected by</th>
                <th className="py-1 text-right">Receipts</th>
                {methods.map((m) => (
                  <th key={m} className="py-1 text-right">{methodLabel(m)}</th>
                ))}
                <th className="py-1 text-right">Total</th>
                {!day && <th className="w-32 py-1 pl-4">Signature</th>}
              </tr>
            </thead>
            <tbody>
              {sheet.collectors.map((c) => (
                <tr key={c.name ?? 'unknown'} className="border-b border-[#ccc]">
                  <td className="py-2">{c.name ?? 'Not recorded'}</td>
                  <td className="py-2 text-right tabular-nums">{c.receiptCount}</td>
                  {methods.map((m) => (
                    <td key={m} className="py-2 text-right tabular-nums">{c.byMethod[m] ? formatMoney(c.byMethod[m]) : '—'}</td>
                  ))}
                  <td className="py-2 text-right font-bold tabular-nums">{formatMoney(c.total)}</td>
                  {!day && <td className="py-2 pl-4" />}
                </tr>
              ))}
            </tbody>
          </table>

          {day && (
            <>
              <h3 className="mt-5 font-bold">{HAND_OVER_TITLE}</h3>
              <p className="text-[11px] text-[#555]">{HAND_OVER_NOTE}</p>
              {day.people.length === 0 ? (
                <p className="mt-1">No cash was taken or paid out on this day.</p>
              ) : (
                <table className="mt-1 w-full border-collapse text-left">
                  <thead>
                    <tr className="border-y border-[#111]">
                      <th className="py-1">Person</th>
                      <th className="py-1 text-right">Fees</th>
                      <th className="py-1 text-right">Loan repayments</th>
                      <th className="py-1 text-right">Paid out</th>
                      <th className="py-1 text-right">To hand over</th>
                      <th className="w-32 py-1 pl-4">Signature</th>
                    </tr>
                  </thead>
                  <tbody>
                    {day.people.map((p) => (
                      <CashRow key={p.name ?? 'unknown'} label={p.name ?? 'Not recorded'} p={p} signature />
                    ))}
                  </tbody>
                  <tfoot>
                    <CashRow label="Total" p={day.totals} />
                  </tfoot>
                </table>
              )}

              <h3 className="mt-5 font-bold">Expenses</h3>
              {!day.allCampuses && (
                <p className="text-[11px] text-[#555]">This campus only. Expenses with no campus are on the All campuses sheet.</p>
              )}
              {day.expenses.length === 0 ? (
                <p className="mt-1">None.</p>
              ) : (
                <table className="mt-1 w-full border-collapse text-left">
                  <thead>
                    <tr className="border-y border-[#111]">
                      <th className="py-1">Category</th>
                      <th className="py-1">Description</th>
                      <th className="py-1">Method</th>
                      <th className="py-1">Recorded by</th>
                      <th className="py-1 text-right">Amount</th>
                    </tr>
                  </thead>
                  <tbody>
                    {day.expenses.map((e, i) => (
                      <tr key={i} className="break-inside-avoid border-b border-[#ddd]">
                        <td className="py-1">{e.category}</td>
                        <td className="py-1">{e.description ?? '—'}</td>
                        <td className="py-1">{methodLabel(e.method)}</td>
                        <td className="py-1">{e.recordedBy ?? '—'}</td>
                        <td className="py-1 text-right tabular-nums">{formatMoney(e.amount)}</td>
                      </tr>
                    ))}
                  </tbody>
                  <tfoot>
                    <tr className="border-b-2 border-[#111]">
                      <td colSpan={4} className="py-1.5 font-bold">Total</td>
                      <td className="py-1.5 text-right font-bold tabular-nums">{formatMoney(day.expensesTotal)}</td>
                    </tr>
                  </tfoot>
                </table>
              )}

              <h3 className="mt-5 font-bold">Staff loan repayments</h3>
              {day.repayments.length === 0 ? (
                <p className="mt-1">None.</p>
              ) : (
                <table className="mt-1 w-full border-collapse text-left">
                  <thead>
                    <tr className="border-y border-[#111]">
                      <th className="py-1">Receipt</th>
                      <th className="py-1">Staff</th>
                      <th className="py-1">Method</th>
                      <th className="py-1">Received by</th>
                      <th className="py-1 text-right">Amount</th>
                    </tr>
                  </thead>
                  <tbody>
                    {day.repayments.map((r) => (
                      <tr key={r.receiptNumber} className="break-inside-avoid border-b border-[#ddd]">
                        <td className="py-1 font-mono text-[11px]">{r.receiptNumber}</td>
                        <td className="py-1">
                          {r.staffName ?? 'Staff loan'}
                          {r.loanNumber && <span className="text-[#555]"> {r.loanNumber}</span>}
                        </td>
                        <td className="py-1">{methodLabel(r.method)}</td>
                        <td className="py-1">{r.receivedBy ?? '—'}</td>
                        <td className="py-1 text-right tabular-nums">{formatMoney(r.amount)}</td>
                      </tr>
                    ))}
                  </tbody>
                  <tfoot>
                    <tr className="border-b-2 border-[#111]">
                      <td colSpan={4} className="py-1.5 font-bold">Total</td>
                      <td className="py-1.5 text-right font-bold tabular-nums">{formatMoney(day.repaymentsTotal)}</td>
                    </tr>
                  </tfoot>
                </table>
              )}
            </>
          )}

          <h3 className="mt-5 font-bold">Receipts</h3>
          <table className="mt-1 w-full border-collapse text-left">
            <thead>
              <tr className="border-y border-[#111]">
                <th className="py-1">Receipt</th>
                <th className="py-1">Student</th>
                <th className="py-1">Method</th>
                <th className="py-1">Collected by</th>
                <th className="py-1 text-right">Amount</th>
              </tr>
            </thead>
            <tbody>
              {sheet.receipts.map((p) => (
                <tr key={p.id} className="break-inside-avoid border-b border-[#ddd]">
                  <td className="py-1 font-mono text-[11px]">{p.receiptNumber}</td>
                  <td className="py-1">
                    {p.studentName}
                    {p.reversal && <span className="text-[#555]"> (reverses {p.reversalOfReceipt})</span>}
                  </td>
                  <td className="py-1">
                    {methodLabel(p.method)}
                    {p.referenceNumber && <span className="text-[#555]"> {p.referenceNumber}</span>}
                  </td>
                  <td className="py-1">{p.receivedByName ?? '—'}</td>
                  <td className="py-1 text-right tabular-nums">{formatMoney(p.amount)}</td>
                </tr>
              ))}
            </tbody>
            <tfoot>
              <tr className="border-b-2 border-[#111]">
                <td colSpan={4} className="py-1.5 font-bold">Total</td>
                <td className="py-1.5 text-right font-bold tabular-nums">{formatMoney(sheet.total)}</td>
              </tr>
            </tfoot>
          </table>

          <footer className="mt-12 flex justify-end">
            <p className="w-56 border-t border-[#111] pt-1 text-center">Cash received by (name and signature)</p>
          </footer>
        </Paper>
      )}
    </PrintShell>
  )
}

function CashRow({ label, p, signature = false }: { label: string; p: DayCashPerson; signature?: boolean }) {
  return (
    <tr className={signature ? 'border-b border-[#ccc]' : 'border-b-2 border-[#111] font-bold'}>
      <td className="py-2">{label}</td>
      <td className="py-2 text-right tabular-nums">{formatMoney(p.feesCash)}</td>
      <td className="py-2 text-right tabular-nums">{formatMoney(p.loansCash)}</td>
      <td className="py-2 text-right tabular-nums">{formatMoney(p.spentCash)}</td>
      <td className="py-2 text-right font-bold tabular-nums">{formatMoney(p.toHandOver)}</td>
      <td className="py-2 pl-4" />
    </tr>
  )
}
