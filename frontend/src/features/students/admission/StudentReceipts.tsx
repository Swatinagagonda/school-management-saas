import { useQuery } from '@tanstack/react-query'
import { Link } from 'react-router-dom'
import { fetchStudentPayments } from '@/api/endpoints/finance'
import { Card, CardBody, CardHeader } from '@/components/ui/Card'
import { formatMoney } from '@/features/finance/money'
import { PrintLink } from '@/features/finance/print/PrintLink'
import { showDate } from '@/lib/dates'

/**
 * The student's fee receipts, each with Print, and a link to every receipt in Fees › Receipts (owner, 2026-12-11:
 * "where is the fee receipt?"), on the Fees and Documents steps and
 * the Done page ("in documents should include fee receipt"). Shown once there is at least one.
 */
export function StudentReceipts({ studentId }: { studentId: string }) {
  const receipts = useQuery({ queryKey: ['finance', 'student-payments', studentId], queryFn: () => fetchStudentPayments(studentId) })
  const list = receipts.data ?? []
  if (list.length === 0) return null
  return (
    <Card>
      <CardHeader
        title="Receipts"
        description="Every fee receipt for this student. All the school's receipts are in Fees › Receipts."
        action={<Link to="/fees/receipts" className="text-sm font-medium text-brand-700 hover:underline">All fee receipts</Link>}
      />
      <CardBody className="divide-y divide-ink-100 p-0">
        {list.map((payment) => (
          <div key={payment.id} className="flex flex-wrap items-center justify-between gap-3 px-5 py-3">
            <div className="min-w-0">
              <p className="text-sm font-medium text-ink-900">{payment.receiptNumber}</p>
              <p className="text-xs text-ink-600">{showDate(payment.paymentDate)} · {formatMoney(payment.amount)}</p>
            </div>
            <PrintLink to={`/print/receipt/${payment.id}`} label={`Print receipt ${payment.receiptNumber}`} compact={false} />
          </div>
        ))}
      </CardBody>
    </Card>
  )
}

/**
 * On the Done page, each fee receipt as one more paper button beside the others (owner, 2026-12-11: "feels like two
 * times, place the fee receipt there itself"). Nothing when no fee was collected.
 */
export function FeeReceiptButtons({ studentId }: { studentId: string }) {
  const receipts = useQuery({ queryKey: ['finance', 'student-payments', studentId], queryFn: () => fetchStudentPayments(studentId) })
  const list = (receipts.data ?? []).filter((p) => !p.reversal)
  return (
    <>
      {list.map((payment) => (
        <PrintLink
          key={payment.id}
          to={`/print/receipt/${payment.id}`}
          label={list.length === 1 ? 'Print fee receipt' : `Print fee receipt ${payment.receiptNumber}`}
          className="min-h-11 justify-center text-base"
        />
      ))}
    </>
  )
}
