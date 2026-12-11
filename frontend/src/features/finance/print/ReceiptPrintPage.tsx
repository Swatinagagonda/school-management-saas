import { useQuery } from '@tanstack/react-query'
import { useParams } from 'react-router-dom'
import { fetchReceiptPrint } from '@/api/endpoints/finance'
import type { ReceiptPrint } from '@/api/types'
import { showMonth } from '@/lib/dates'
import { sectionLabel } from '@/lib/sectionLabel'
import { formatMoney } from '../money'
import { methodLabel, printDate } from './format'
import { LetterheadBlock, Paper, PrintShell } from './PrintShell'

const COPIES = ['Parent copy', 'School copy'] as const
const RELATIONSHIP: Record<string, string> = { FATHER: 'Father', MOTHER: 'Mother', GUARDIAN: 'Guardian', GRANDPARENT: 'Grandparent' }

/**
 * A fee receipt on A4: the same receipt twice, one for the parent to keep and
 * one for the school's file, with a cut line between them.
 */
export function ReceiptPrintPage() {
  const { id = '' } = useParams()
  const query = useQuery({
    queryKey: ['finance', 'receipt-print', id],
    queryFn: () => fetchReceiptPrint(id),
    enabled: Boolean(id),
  })

  return (
    <PrintShell
      title={query.data ? `Receipt ${query.data.payment.receiptNumber}` : 'Receipt'}
      isLoading={query.isPending}
      error={query.error}
    >
      {query.data && (
        <Paper className="w-full max-w-[210mm]">
          {COPIES.map((copy, index) => (
            <div key={copy}>
              {index > 0 && (
                <div className="flex items-center gap-2 px-6 text-[10px] uppercase tracking-wider text-[#888]">
                  <span className="flex-1 border-t border-dashed border-[#999]" />
                  cut here
                  <span className="flex-1 border-t border-dashed border-[#999]" />
                </div>
              )}
              <ReceiptCopy data={query.data} copy={copy} />
            </div>
          ))}
        </Paper>
      )}
    </PrintShell>
  )
}

function ReceiptCopy({ data, copy }: { data: ReceiptPrint; copy: string }) {
  const { payment, school } = data
  const place = [data.className, data.sectionName && sectionLabel(data.sectionName)].filter(Boolean).join(', ')

  return (
    <section className="break-inside-avoid px-6 py-5 text-[12px] leading-snug" aria-label={copy}>
      <header className="flex flex-wrap items-start justify-between gap-3 border-b-2 border-[#111] pb-3">
        <LetterheadBlock school={school} />
        <div className="text-right">
          <p className="text-[10px] font-semibold uppercase tracking-wider text-[#555]">{copy}</p>
          <p className="text-base font-bold">{payment.reversal ? 'Reversal receipt' : 'Fee receipt'}</p>
        </div>
      </header>

      <dl className="mt-3 grid grid-cols-2 gap-x-6 gap-y-1 sm:grid-cols-3">
        <Field label="Receipt no." value={payment.receiptNumber} strong />
        <Field label="Date" value={printDate(payment.paymentDate)} />
        <Field label="Admission no." value={payment.admissionNumber} />
        <Field label="Student" value={payment.studentName} strong />
        <Field label="Class" value={place || '—'} />
        {data.rollNumber && <Field label="Roll no." value={data.rollNumber} />}
        {data.sessionName && <Field label="School year" value={data.sessionName} />}
        {data.parentName && (
          <Field
            label={RELATIONSHIP[data.parentRelationship ?? ''] ?? 'Parent'}
            value={[data.parentName, data.parentPhone].filter(Boolean).join(' · ')}
          />
        )}
      </dl>

      {payment.reversal && payment.reversalOfReceipt && (
        <p className="mt-2 font-semibold">This reverses receipt {payment.reversalOfReceipt}. No money was received.</p>
      )}

      <table className="mt-3 w-full border-collapse text-left">
        <thead>
          <tr className="border-y border-[#111]">
            <th className="py-1 font-semibold">Fee bill</th>
            <th className="py-1 text-right font-semibold">Amount applied</th>
            <th className="py-1 text-right font-semibold">Still due on it</th>
          </tr>
        </thead>
        <tbody>
          {payment.allocations.map((line) => {
            const bill = data.bills?.find((b) => b.invoiceNumber === line.invoiceNumber)
            return (
              <tr key={line.invoiceId} className="border-b border-[#ddd] align-top">
                <td className="py-1">
                  <span className="font-semibold">{line.invoiceNumber}</span>
                  {bill?.billingPeriod && <span className="text-[#555]"> · {showMonth(bill.billingPeriod)}</span>}
                  {/* Each fee by name (owner, 2026-12-11). */}
                  {bill && bill.lines.length > 0 && (
                    <ul className="mt-0.5 text-[11px] text-[#333]">
                      {bill.lines.map((fee, i) => (
                        <li key={i} className="flex justify-between gap-4">
                          <span>{fee.name}</span>
                          <span className="tabular-nums">{formatMoney(fee.amount, school.currency)}</span>
                        </li>
                      ))}
                    </ul>
                  )}
                </td>
                <td className="py-1 text-right tabular-nums">{formatMoney(line.allocatedAmount, school.currency)}</td>
                <td className="py-1 text-right tabular-nums">{formatMoney(line.invoiceBalanceAfter, school.currency)}</td>
              </tr>
            )
          })}
        </tbody>
        <tfoot>
          <tr className="border-b-2 border-[#111]">
            <td className="py-1.5 font-bold">Total received</td>
            <td className="py-1.5 text-right text-sm font-bold tabular-nums">
              {formatMoney(payment.amount, school.currency)}
            </td>
            <td />
          </tr>
        </tfoot>
      </table>

      {data.amountInWords && <p className="mt-2 italic">{data.amountInWords}</p>}

      <dl className="mt-2 grid grid-cols-2 gap-x-6 gap-y-1 sm:grid-cols-3">
        <Field label="Paid by" value={methodLabel(payment.method)} />
        {payment.referenceNumber && <Field label="Reference" value={payment.referenceNumber} />}
        <Field label="Received by" value={payment.receivedByName ?? '—'} />
      </dl>

      {/* What is still owed, and what falls due next (owner, 2026-12-11). */}
      {!payment.reversal && data.balanceDue != null && (
        <dl className="mt-2 grid grid-cols-2 gap-x-6 gap-y-1 border-t border-[#ddd] pt-2">
          <Field label="Still to pay (all bills)" value={formatMoney(data.balanceDue, school.currency)} strong />
          {data.nextDueAmount && (
            <Field
              label="Next to pay"
              value={`${formatMoney(data.nextDueAmount, school.currency)}${data.nextDueDate ? ` by ${printDate(data.nextDueDate)}` : ''}${data.nextDueLabel ? ` (${data.nextDueLabel})` : ''}`}
            />
          )}
        </dl>
      )}

      <footer className="mt-8 flex items-end justify-between gap-4 text-[11px] text-[#444]">
        <p>This receipt was generated by the school&apos;s fee system.</p>
        <p className="w-44 border-t border-[#111] pt-1 text-center text-[#111]">Authorised signature</p>
      </footer>
    </section>
  )
}

function Field({ label, value, strong = false }: { label: string; value: string; strong?: boolean }) {
  return (
    <div className="min-w-0">
      <dt className="text-[10px] uppercase tracking-wide text-[#666]">{label}</dt>
      <dd className={strong ? 'truncate font-bold' : 'truncate'}>{value}</dd>
    </div>
  )
}
