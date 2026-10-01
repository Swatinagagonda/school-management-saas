import { useQuery } from '@tanstack/react-query'
import { HandCoins, Plus } from 'lucide-react'
import { useState } from 'react'
import { fetchLoans } from '@/api/endpoints/payroll'
import type { StaffLoanStatus } from '@/api/types'
import { PageContainer, PageHeader } from '@/components/layout/PageHeader'
import { Badge } from '@/components/ui/Badge'
import { Button } from '@/components/ui/Button'
import { Card, CardBody, CardHeader } from '@/components/ui/Card'
import { PersonPhoto } from '@/components/ui/PersonPhoto'
import { EmptyState, ErrorState, TableSkeleton } from '@/components/ui/States'
import { cn } from '@/lib/cn'
import { useAuth } from '@/features/auth/AuthProvider'
import { formatMoney } from '@/features/finance/money'
import { monthLabel } from '@/features/finance/print/format'
import { LoanDialog } from './LoanDialog'
import { NewLoanDialog } from './NewLoanDialog'
import { LOAN_STATUS_LABELS, LOAN_STATUS_TONES } from './labels'

const FILTERS: { label: string; status?: StaffLoanStatus }[] = [
  { label: 'All' },
  { label: 'Waiting for approval', status: 'REQUESTED' },
  { label: 'Being repaid', status: 'APPROVED' },
  { label: 'Repaid', status: 'CLOSED' },
]

/**
 * Staff loans: interest-free advances, repaid from salary each month. A
 * school admin approves each one; generating salaries then deducts it.
 */
export function LoansPage() {
  const { can } = useAuth()
  const canManage = can('payroll:manage')
  const canApprove = can('loan:approve')
  const [status, setStatus] = useState<StaffLoanStatus | undefined>(undefined)
  const [openId, setOpenId] = useState<string | null>(null)
  const [creating, setCreating] = useState(false)

  const loans = useQuery({ queryKey: ['payroll', 'loans', 'list', status ?? 'all'], queryFn: () => fetchLoans(status) })

  return (
    <PageContainer>
      <PageHeader
        title="Staff loans"
        description="Interest-free advances, repaid from salary each month once a school admin approves them."
        action={
          canManage ? (
            <Button leftIcon={<Plus className="size-4" />} onClick={() => setCreating(true)}>New loan</Button>
          ) : undefined
        }
      />

      <div role="group" aria-label="Show" className="mb-4 flex flex-wrap gap-2">
        {FILTERS.map((f) => (
          <button
            key={f.label}
            type="button"
            aria-pressed={status === f.status}
            onClick={() => setStatus(f.status)}
            className={cn(
              'rounded-full border px-3 py-1 text-sm font-medium',
              status === f.status
                ? 'border-brand-600 bg-brand-600 text-white'
                : 'border-ink-200 bg-white text-ink-700 hover:bg-ink-50',
            )}
          >
            {f.label}
          </button>
        ))}
      </div>

      <Card>
        <CardHeader title="Loans" icon={<HandCoins className="size-[18px]" aria-hidden="true" />} />
        <CardBody className="p-0">
          {loans.isPending && <TableSkeleton rows={4} columns={3} />}
          {loans.isError && <ErrorState message="Loans could not be loaded." onRetry={() => void loans.refetch()} />}
          {loans.data && loans.data.length === 0 && (
            <EmptyState
              title="No loans here"
              description={canManage ? 'Record a loan with New loan. A school admin approves it.' : 'Nobody has recorded a loan yet.'}
            />
          )}
          {loans.data && loans.data.length > 0 && (
            <ul className="divide-y divide-ink-100">
              {loans.data.map((loan) => (
                <li key={loan.id}>
                  <button
                    type="button"
                    onClick={() => setOpenId(loan.id)}
                    aria-label={`${loan.staffName}, ${loan.loanNumber}, ${LOAN_STATUS_LABELS[loan.status]}, ${formatMoney(loan.remaining)} left`}
                    className="flex w-full items-start gap-3 px-4 py-3 text-left hover:bg-ink-50 sm:items-center sm:px-5"
                  >
                    <PersonPhoto name={loan.staffName} photoUrl={loan.photoUrl} />
                    <div className="min-w-0 flex-1">
                      <p className="truncate text-sm font-medium text-ink-900">{loan.staffName}</p>
                      <p className="text-xs text-ink-500">
                        {loan.loanNumber} · {formatMoney(loan.amount)} at {formatMoney(loan.instalment)} a month from{' '}
                        {monthLabel(loan.startPeriod)}
                      </p>
                    </div>
                    <div className="flex shrink-0 flex-col items-end gap-1 sm:flex-row sm:items-center sm:gap-3">
                      <div className="text-right">
                        <p className="text-sm font-semibold tabular-nums text-ink-900">{formatMoney(loan.remaining)}</p>
                        <p className="text-xs text-ink-500">left</p>
                      </div>
                      <Badge tone={LOAN_STATUS_TONES[loan.status]} className="justify-center sm:w-40">
                        {LOAN_STATUS_LABELS[loan.status]}
                      </Badge>
                    </div>
                  </button>
                </li>
              ))}
            </ul>
          )}
        </CardBody>
      </Card>

      {openId && (
        <LoanDialog key={openId} loanId={openId} canManage={canManage} canApprove={canApprove} onClose={() => setOpenId(null)} />
      )}
      <NewLoanDialog open={creating} onClose={() => setCreating(false)} />
    </PageContainer>
  )
}
