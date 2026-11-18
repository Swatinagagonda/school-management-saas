import { useQuery } from '@tanstack/react-query'
import { useParams } from 'react-router-dom'
import { fetchMonthPrint, fetchMySlipPrint, fetchSlipPrint } from '@/api/endpoints/payroll'
import type { Letterhead, SalarySlip } from '@/api/types'
import { PersonPhoto } from '@/components/ui/PersonPhoto'
import { formatMoney, isPositive } from '@/features/finance/money'
import { LetterheadBlock, Paper, PrintShell } from '@/features/finance/print/PrintShell'
import { methodLabel, monthLabel, printDate } from '@/features/finance/print/format'
import { cutExplanation } from '../labels'

/**
 * Salary slips on A4, one to a page: a single slip (/print/salary-slip/:id)
 * or every issued and paid slip for a month (/print/salary-slips/:period).
 * {@code mine}: one of the signed-in person's own slips (/print/my-salary-slip/:id, 2026-11-18).
 */
/** One of the signed-in person's own slips (/print/my-salary-slip/:id, 2026-11-18). */
export function MySalarySlipPrintPage() {
  return <SalarySlipPrintPage mine />
}

export function SalarySlipPrintPage({ mine = false }: { mine?: boolean }) {
  const { id, period } = useParams()
  const query = useQuery({
    queryKey: ['payroll', 'print', mine ? 'mine' : 'office', id ?? period],
    queryFn: () => (id ? (mine ? fetchMySlipPrint(id) : fetchSlipPrint(id)) : fetchMonthPrint(period!)),
    enabled: Boolean(id || period),
  })

  const title = id
    ? query.data?.slips[0] ? `Salary slip ${query.data.slips[0].slip.slipNumber}` : 'Salary slip'
    : `Salary slips · ${monthLabel(period ?? '')}`

  return (
    <PrintShell title={title} isLoading={query.isPending} error={query.error}>
      {query.data && query.data.slips.length === 0 && (
        <p className="py-16 text-center text-sm text-ink-500">No issued slips for this month yet.</p>
      )}
      {query.data?.slips.map(({ slip, netInWords }) => (
        <Paper key={slip.id} className="w-full max-w-[210mm] break-after-page">
          <SlipSheet slip={slip} school={query.data.school} netInWords={netInWords} />
        </Paper>
      ))}
    </PrintShell>
  )
}

function SlipSheet({ slip, school, netInWords }: { slip: SalarySlip; school: Letterhead; netInWords?: string | null }) {
  const money = (amount: string) => formatMoney(amount, school.currency)
  const bonuses = slip.lines.filter((l) => l.kind === 'BONUS')
  const deductions = slip.lines.filter((l) => l.kind === 'DEDUCTION')
  const earnings = [{ label: 'Basic salary', amount: slip.basicSalary }, ...bonuses]
  const less = [
    ...(isPositive(slip.attendanceCut) ? [{ label: `Attendance (${cutExplanation(slip)})`, amount: slip.attendanceCut }] : []),
    ...deductions.map((line) => ({ label: line.label, amount: line.amount })),
  ]

  return (
    <section className="px-8 py-7 text-[12px] leading-snug" aria-label={`Salary slip ${slip.slipNumber}`}>
      <header className="flex flex-wrap items-start justify-between gap-3 border-b-2 border-[#111] pb-3">
        <LetterheadBlock school={school} />
        <div className="text-right">
          <p className="text-base font-bold">Salary slip</p>
          <p className="font-semibold">{monthLabel(slip.period)}</p>
          <p className="text-[11px] text-[#555]">{slip.slipNumber}</p>
        </div>
      </header>

      {slip.status === 'DRAFT' && (
        <p className="mt-3 border border-dashed border-[#111] py-1 text-center font-bold uppercase tracking-widest">
          Draft · not final
        </p>
      )}

      <div className="mt-4 flex items-start gap-4">
        <PersonPhoto name={slip.staffName} photoUrl={slip.photoUrl} size="lg" className="size-16! rounded-md!" />
        <dl className="grid flex-1 grid-cols-2 gap-x-6 gap-y-1 sm:grid-cols-3">
          <Field label="Name" value={slip.staffName} strong />
          <Field label="Employee no." value={slip.employeeNumber} />
          <Field label="Designation" value={slip.designation || '—'} />
          {slip.department && <Field label="Department" value={slip.department} />}
          <Field label="Pay days" value={`${slip.basisDays}`} />
          <Field label="Days paid" value={slip.paidDays} />
        </dl>
      </div>

      <table className="mt-4 w-full table-fixed border-collapse text-center">
        <caption className="mb-1 text-left text-[10px] font-semibold uppercase tracking-wide text-[#555]">Attendance</caption>
        <thead>
          <tr className="border-y border-[#111]">
            {['Present', 'Late', 'Half day', 'Absent', 'Leave', 'Offs & holidays', 'Not marked'].map((h) => (
              <th key={h} className="px-0.5 py-1 font-semibold break-words">{h}</th>
            ))}
          </tr>
        </thead>
        <tbody>
          <tr className="border-b border-[#111] tabular-nums">
            {[slip.presentDays, slip.lateDays, slip.halfDays, slip.absentDays, slip.leaveDays, slip.offDays, slip.unmarkedDays].map((n, i) => (
              <td key={i} className="py-1">{n}</td>
            ))}
          </tr>
        </tbody>
      </table>
      {slip.notEmployedDays > 0 && (
        <p className="mt-1 text-[11px]">Joined during the month: {slip.notEmployedDays} day{slip.notEmployedDays === 1 ? '' : 's'} before joining are not paid.</p>
      )}

      <div className="mt-4 grid grid-cols-2 gap-6">
        <Column title="Earnings" rows={earnings} total={slip.grossPay} totalLabel="Gross" money={money} />
        <Column title="Deductions" rows={less} total={slip.totalDeduction} totalLabel="Total deductions" money={money} />
      </div>

      <div className="mt-4 flex items-baseline justify-between border-y-2 border-[#111] py-2">
        <span className="text-sm font-bold">Net pay</span>
        <span className="text-lg font-bold tabular-nums">{money(slip.netPay)}</span>
      </div>
      {netInWords && <p className="mt-1 italic">{netInWords}</p>}

      {slip.status === 'PAID' && (
        <p className="mt-2">
          Paid on {printDate(slip.paidOn)} by {methodLabel(slip.paymentMethod ?? '')}
          {slip.paymentReference ? `, reference ${slip.paymentReference}` : ''}.
        </p>
      )}

      <footer className="mt-14 flex items-end justify-between gap-4 text-[11px]">
        <p className="w-44 border-t border-[#111] pt-1 text-center">Employee&apos;s signature</p>
        <p className="w-44 border-t border-[#111] pt-1 text-center">Authorised signature</p>
      </footer>
      <p className="mt-4 text-[10px] text-[#666]">This slip was generated by the school&apos;s salary system.</p>
    </section>
  )
}

function Column({
  title,
  rows,
  total,
  totalLabel,
  money,
}: {
  title: string
  rows: { label: string; amount: string }[]
  total: string
  totalLabel: string
  money: (amount: string) => string
}) {
  return (
    <table className="w-full border-collapse text-left">
      <thead>
        <tr className="border-y border-[#111]">
          <th className="py-1 font-semibold">{title}</th>
          <th className="py-1 text-right font-semibold">Amount</th>
        </tr>
      </thead>
      <tbody>
        {rows.length === 0 && (
          <tr className="border-b border-[#ddd]"><td className="py-1 text-[#666]" colSpan={2}>None</td></tr>
        )}
        {rows.map((row, i) => (
          <tr key={i} className="border-b border-[#ddd]">
            <td className="py-1 pr-2">{row.label}</td>
            <td className="py-1 text-right tabular-nums">{money(row.amount)}</td>
          </tr>
        ))}
      </tbody>
      <tfoot>
        <tr className="border-b border-[#111]">
          <td className="py-1 font-semibold">{totalLabel}</td>
          <td className="py-1 text-right font-semibold tabular-nums">{money(total)}</td>
        </tr>
      </tfoot>
    </table>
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
