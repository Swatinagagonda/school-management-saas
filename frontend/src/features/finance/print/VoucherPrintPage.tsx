import { useQuery } from '@tanstack/react-query'
import { useParams, useSearchParams } from 'react-router-dom'
import { fetchVoucher, fetchVouchers } from '@/api/endpoints/finance'
import type { Voucher, VoucherSheet } from '@/api/types'
import { sectionLabel } from '@/lib/sectionLabel'
import { compareMoney, formatMoney, isPositive } from '../money'
import { dayBefore, describeLateFee, monthLabel, printDate } from './format'
import { LetterheadBlock, Paper, PrintShell } from './PrintShell'

const COPIES = ['Parent copy', 'Bank copy', 'School copy'] as const

/**
 * Fee vouchers: one invoice (`/print/voucher/:id`) or every unpaid invoice of
 * a month for a class or section (`/print/vouchers?period=2026-09&...`).
 *
 * Each voucher is one landscape A4 page with three copies side by side --
 * the parent keeps one, the bank keeps one, and the stamped school copy comes
 * back to the office. No barcode, by the school's decision.
 */
export function VoucherPrintPage() {
  const { id } = useParams()
  const [params] = useSearchParams()
  const period = params.get('period') ?? ''
  const scope = {
    campusId: params.get('campusId') ?? undefined,
    classId: params.get('classId') ?? undefined,
    sectionId: params.get('sectionId') ?? undefined,
  }

  const query = useQuery({
    queryKey: ['finance', 'voucher-print', id ?? null, period, scope],
    queryFn: () => (id ? fetchVoucher(id) : fetchVouchers(period, scope)),
    enabled: Boolean(id || period),
  })

  const sheet = query.data
  const title = id
    ? `Fee voucher${sheet?.vouchers[0] ? ` ${sheet.vouchers[0].invoice.invoiceNumber}` : ''}`
    : `Fee vouchers, ${monthLabel(period)}${sheet ? ` (${sheet.vouchers.length})` : ''}`

  return (
    <PrintShell
      title={title}
      orientation="landscape"
      isLoading={Boolean(id || period) && query.isPending}
      error={!id && !period ? new Error('missing') : query.error}
    >
      {sheet && sheet.vouchers.length === 0 && (
        <p className="py-16 text-center text-sm text-ink-600">
          No unpaid fee bills for {monthLabel(period)} in this selection.
        </p>
      )}
      {sheet?.vouchers.map((voucher) => (
        <Paper key={voucher.invoice.id} className="w-full break-after-page">
          <div className="grid grid-cols-1 divide-y divide-dashed divide-[#999] md:grid-cols-3 md:divide-x md:divide-y-0 print:grid-cols-3 print:divide-x print:divide-y-0">
            {COPIES.map((copy) => (
              <VoucherCopy key={copy} sheet={sheet} voucher={voucher} copy={copy} />
            ))}
          </div>
        </Paper>
      ))}
    </PrintShell>
  )
}

function VoucherCopy({ sheet, voucher, copy }: { sheet: VoucherSheet; voucher: Voucher; copy: string }) {
  const { invoice } = voucher
  const currency = sheet.school.currency
  const money = (amount: string) => formatMoney(amount, currency)
  const bank = sheet.bank
  const hasBank = Boolean(bank.bankName || bank.accountNumber || bank.ifsc || bank.upiId)
  const rule = describeLateFee(sheet.lateFee)
  const place = [invoice.className, voucher.sectionName && sectionLabel(voucher.sectionName)].filter(Boolean).join(', ')

  return (
    <section className="break-inside-avoid px-4 py-4 text-[11px] leading-snug" aria-label={copy}>
      <header className="border-b-2 border-[#111] pb-2">
        <div className="flex items-start justify-between gap-2">
          <LetterheadBlock school={sheet.school} compact />
          <p className="shrink-0 text-right text-[9px] font-semibold uppercase tracking-wider text-[#555]">{copy}</p>
        </div>
        <p className="mt-1.5 text-sm font-bold">Fee voucher · {monthLabel(invoice.billingPeriod)}</p>
      </header>

      <dl className="mt-2 grid grid-cols-2 gap-x-3 gap-y-0.5">
        <Field label="Voucher no." value={invoice.invoiceNumber} strong />
        <Field label="Issued" value={printDate(invoice.issueDate)} />
        <Field label="Student" value={invoice.studentName} strong />
        <Field label="Admission no." value={invoice.admissionNumber} />
        <Field label="Class" value={place || '—'} />
        {voucher.rollNumber && <Field label="Roll no." value={voucher.rollNumber} />}
      </dl>

      <table className="mt-2 w-full border-collapse text-left">
        <thead>
          <tr className="border-y border-[#111]">
            <th className="py-0.5 font-semibold">Fee</th>
            <th className="py-0.5 text-right font-semibold">Amount</th>
          </tr>
        </thead>
        <tbody>
          {invoice.items.map((item) => (
            <tr key={item.id} className="border-b border-[#ddd]">
              <td className="py-0.5">{item.description}</td>
              <td className="py-0.5 text-right tabular-nums">{money(item.amount)}</td>
            </tr>
          ))}
        </tbody>
      </table>

      <dl className="mt-1 space-y-0.5">
        <Line label="Subtotal" value={money(invoice.grossAmount)} />
        {isPositive(invoice.discountAmount) && <Line label="Concession" value={`- ${money(invoice.discountAmount)}`} />}
        {isPositive(invoice.fineAmount) && <Line label="Late fee" value={money(invoice.fineAmount)} />}
        {isPositive(invoice.paidAmount) && <Line label="Already paid" value={`- ${money(invoice.paidAmount)}`} />}
        <div className="flex justify-between border-y-2 border-[#111] py-1 text-[13px] font-bold">
          <dt>Payable by {printDate(invoice.dueDate)}</dt>
          <dd className="tabular-nums">{money(invoice.balanceAmount)}</dd>
        </div>
      </dl>
      {voucher.amountInWords && <p className="mt-1 italic">{voucher.amountInWords}</p>}

      {voucher.lateFrom && voucher.amountAfterDue && compareMoney(voucher.amountAfterDue, invoice.balanceAmount) > 0 && (
        <p className="mt-1.5 font-semibold">
          From {printDate(voucher.lateFrom)}: {money(voucher.amountAfterDue)}
          <span className="font-normal"> (pay by {printDate(dayBefore(voucher.lateFrom))} to avoid the late fee)</span>
        </p>
      )}
      {rule && <p className="mt-1 text-[10px] text-[#444]">{rule}</p>}

      {hasBank && (
        <div className="mt-2 rounded border border-[#bbb] px-2 py-1.5">
          <p className="text-[9px] font-semibold uppercase tracking-wider text-[#555]">Pay at the bank</p>
          {bank.bankName && <p>{[bank.bankName, bank.branch].filter(Boolean).join(', ')}</p>}
          {bank.accountName && <p>A/c name: {bank.accountName}</p>}
          {bank.accountNumber && <p>A/c no.: <span className="font-semibold">{bank.accountNumber}</span></p>}
          {bank.ifsc && <p>IFSC: <span className="font-semibold">{bank.ifsc}</span></p>}
          {bank.upiId && <p>UPI: <span className="font-semibold">{bank.upiId}</span></p>}
        </div>
      )}
      {sheet.voucherNote && <p className="mt-1.5 text-[10px]">{sheet.voucherNote}</p>}

      <footer className="mt-6 flex justify-between gap-3 text-[10px]">
        <p className="w-24 border-t border-[#111] pt-0.5 text-center">Depositor</p>
        <p className="w-24 border-t border-[#111] pt-0.5 text-center">Received / stamp</p>
      </footer>
    </section>
  )
}

function Field({ label, value, strong = false }: { label: string; value: string; strong?: boolean }) {
  return (
    <div className="min-w-0">
      <dt className="text-[9px] uppercase tracking-wide text-[#666]">{label}</dt>
      <dd className={strong ? 'truncate font-bold' : 'truncate'}>{value}</dd>
    </div>
  )
}

function Line({ label, value }: { label: string; value: string }) {
  return (
    <div className="flex justify-between">
      <dt>{label}</dt>
      <dd className="tabular-nums">{value}</dd>
    </div>
  )
}
