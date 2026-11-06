import { useQuery } from '@tanstack/react-query'
import { Award, CalendarRange, Wallet } from 'lucide-react'
import { fetchEnrollmentHistory } from '@/api/endpoints/academics'
import { fetchStudentHistory } from '@/api/endpoints/exams'
import { fetchStudentInvoices } from '@/api/endpoints/finance'
import { Badge, type BadgeTone } from '@/components/ui/Badge'
import { Card, CardBody, CardHeader } from '@/components/ui/Card'
import { useAuth } from '@/features/auth/AuthProvider'
import { formatMoneyShort, isPositive } from '@/features/finance/money'
import { showDate } from '@/lib/dates'

const PLACE_LABEL: Record<string, { label: string; tone: BadgeTone }> = {
  ENROLLED: { label: 'In class', tone: 'success' },
  COMPLETED: { label: 'Completed', tone: 'info' },
  TRANSFERRED_OUT: { label: 'Moved section', tone: 'neutral' },
  WITHDRAWN: { label: 'Left', tone: 'warning' },
}

const OUTCOME_LABEL: Record<string, string> = { PASS: 'Passed', FAIL: 'Not passed', INCOMPLETE: 'Incomplete', NO_MARKS: 'No marks' }

/** Adds money strings without a float. */
function total(amounts: string[]): string {
  const paise = amounts.reduce((sum, amount) => {
    const [whole = '0', fraction = '00'] = amount.split('.')
    return sum + BigInt(whole) * 100n + BigInt(fraction.padEnd(2, '0').slice(0, 2))
  }, 0n)
  return `${paise / 100n}.${String(paise % 100n).padStart(2, '0')}`
}

/**
 * A student's years at the school, their results and their fees, on their page (owner, 2026-11-06), so a
 * former student's record and marks can still be found. Each card shows only to those who may see it.
 */
export function StudentHistory({ studentId }: { studentId: string }) {
  const { can } = useAuth()
  const years = useQuery({ queryKey: ['academics', 'history', studentId], queryFn: () => fetchEnrollmentHistory(studentId) })
  const results = useQuery({
    queryKey: ['exams', 'history', studentId],
    queryFn: () => fetchStudentHistory(studentId),
    enabled: can('result:read'),
  })
  const bills = useQuery({
    queryKey: ['finance', 'invoices', 'student', studentId],
    queryFn: () => fetchStudentInvoices(studentId),
    enabled: can('invoice:read'),
  })
  const counted = (bills.data ?? []).filter((bill) => bill.status !== 'VOID')
  const unpaid = counted.filter((bill) => isPositive(bill.balanceAmount))

  return (
    <>
      <Card>
        <CardHeader title="School years" icon={<CalendarRange className="size-[18px]" aria-hidden="true" />} />
        <CardBody className="p-0">
          {years.data && years.data.length === 0 && <p className="px-5 py-4 text-sm text-ink-500">Not placed in a class yet.</p>}
          <ul className="divide-y divide-ink-200">
            {years.data?.map((year) => (
              <li key={year.id} className="flex flex-wrap items-center gap-2 px-5 py-3 text-sm">
                <span className="w-20 shrink-0 font-medium text-ink-900">{year.sessionName}</span>
                <span className="flex-1 text-ink-700">
                  {year.sectionName.startsWith(year.className) ? year.sectionName : `${year.className} ${year.sectionName}`}
                  {year.rollNumber ? ` · Roll ${year.rollNumber}` : ''} · from {showDate(year.enrolledOn)}
                </span>
                <Badge tone={PLACE_LABEL[year.status]?.tone ?? 'neutral'}>{PLACE_LABEL[year.status]?.label ?? year.status}</Badge>
              </li>
            ))}
          </ul>
        </CardBody>
      </Card>

      {can('result:read') && (
        <Card>
          <CardHeader title="Results" icon={<Award className="size-[18px]" aria-hidden="true" />} description="Published exams, every school year." />
          <CardBody className="p-0">
            {results.data && results.data.length === 0 && <p className="px-5 py-4 text-sm text-ink-500">No published results yet.</p>}
            <ul className="divide-y divide-ink-200">
              {results.data?.map((result) => (
                <li key={`${result.examId}-${result.sectionId}`} className="flex flex-wrap items-center gap-2 px-5 py-3 text-sm">
                  <span className="min-w-0 flex-1">
                    <span className="block font-medium text-ink-900">{result.examName}</span>
                    <span className="block text-xs text-ink-500">{result.sessionName} · {result.className} {result.sectionName}</span>
                  </span>
                  <span className="text-ink-800">{result.percentage}%{result.grade ? ` · ${result.grade}` : ''}</span>
                  <Badge tone={result.outcome === 'PASS' ? 'success' : result.outcome === 'FAIL' ? 'danger' : 'neutral'}>
                    {OUTCOME_LABEL[result.outcome] ?? result.outcome}
                  </Badge>
                </li>
              ))}
            </ul>
          </CardBody>
        </Card>
      )}

      {can('invoice:read') && bills.data && (
        <Card>
          <CardHeader title="Fees" icon={<Wallet className="size-[18px]" aria-hidden="true" />} />
          <CardBody>
            {counted.length === 0 ? (
              <p className="text-sm text-ink-500">No fee bills yet.</p>
            ) : (
              <p className="text-sm text-ink-800" data-testid="fees-summary">
                {counted.length} fee {counted.length === 1 ? 'bill' : 'bills'} · {formatMoneyShort(total(counted.map((b) => b.netAmount)))} billed ·{' '}
                {unpaid.length === 0
                  ? 'all paid'
                  : `${formatMoneyShort(total(unpaid.map((b) => b.balanceAmount)))} unpaid on ${unpaid.length} ${unpaid.length === 1 ? 'bill' : 'bills'}`}
              </p>
            )}
          </CardBody>
        </Card>
      )}
    </>
  )
}
