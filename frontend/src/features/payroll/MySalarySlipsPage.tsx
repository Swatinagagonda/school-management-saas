import { useQuery } from '@tanstack/react-query'
import { ReceiptText } from 'lucide-react'
import { ApiError } from '@/api/client'
import { fetchMySalarySlips } from '@/api/endpoints/payroll'
import { PageContainer, PageHeader } from '@/components/layout/PageHeader'
import { Badge } from '@/components/ui/Badge'
import { Card } from '@/components/ui/Card'
import { EmptyState, ErrorState, TableSkeleton } from '@/components/ui/States'
import { formatMoney } from '@/features/finance/money'
import { PrintLink } from '@/features/finance/print/PrintLink'
import { monthLabel, printDate } from '@/features/finance/print/format'

/**
 * My salary slips (owner, 2026-11-18): a staff member's own issued and paid
 * slips, newest month first, each to print. The server only ever returns the
 * signed-in person's own; drafts stay with the office.
 */
export function MySalarySlipsPage() {
  const query = useQuery({ queryKey: ['payroll', 'mine'], queryFn: fetchMySalarySlips })

  return (
    <PageContainer>
      <PageHeader title="My salary slips" description="Your slips once the office has issued them, newest first." />
      {query.isPending ? (
        <TableSkeleton />
      ) : query.isError ? (
        <ErrorState
          message={query.error instanceof ApiError && query.error.status === 404
            ? 'There is no staff record linked to your account. The office can link it.'
            : 'Your salary slips could not be loaded.'}
          onRetry={() => void query.refetch()}
        />
      ) : query.data.length === 0 ? (
        <EmptyState icon={<ReceiptText className="size-6" />} title="No salary slips yet"
          description="A slip shows here once the office issues it." />
      ) : (
        <Card>
          <ul className="divide-y divide-ink-100" data-testid="my-slips">
            {query.data.map((slip) => (
              <li key={slip.id} className="flex flex-wrap items-center gap-x-4 gap-y-2 px-5 py-4">
                <div className="min-w-0 flex-1">
                  <p className="font-semibold text-ink-900">{monthLabel(slip.period)}</p>
                  <p className="text-sm text-ink-500">
                    <span className="font-mono">{slip.slipNumber}</span>
                    {slip.paidOn && <> · paid on {printDate(slip.paidOn)}</>}
                  </p>
                </div>
                <p className="font-semibold tabular-nums text-ink-900">{formatMoney(slip.netPay)}</p>
                <Badge tone={slip.status === 'PAID' ? 'success' : 'info'}>{slip.status === 'PAID' ? 'Paid' : 'Issued'}</Badge>
                <PrintLink to={`/print/my-salary-slip/${slip.id}`} label={`Print slip ${slip.slipNumber}`} compact />
              </li>
            ))}
          </ul>
        </Card>
      )}
    </PageContainer>
  )
}
