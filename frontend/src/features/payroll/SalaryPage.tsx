import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { Banknote, CircleCheck, Hourglass, Wallet } from 'lucide-react'
import { useState } from 'react'
import { Link } from 'react-router-dom'
import { ApiError } from '@/api/client'
import { fetchSalaryMonth, generateSalaries, issueAllSlips } from '@/api/endpoints/payroll'
import type { GenerateSalaryResult } from '@/api/types'
import { PageContainer, PageHeader } from '@/components/layout/PageHeader'
import { Alert } from '@/components/ui/Alert'
import { Badge } from '@/components/ui/Badge'
import { Button } from '@/components/ui/Button'
import { Card, CardBody, CardHeader } from '@/components/ui/Card'
import { PersonPhoto } from '@/components/ui/PersonPhoto'
import { StatCard } from '@/components/ui/StatCard'
import { EmptyState, ErrorState, TableSkeleton } from '@/components/ui/States'
import { useToast } from '@/components/ui/ToastProvider'
import { fieldStyles } from '@/components/ui/fieldStyles'
import { useAuth } from '@/features/auth/AuthProvider'
import { formatMoney } from '@/features/finance/money'
import { PrintLink } from '@/features/finance/print/PrintLink'
import { monthLabel } from '@/features/finance/print/format'
import { localMonth } from '@/lib/dates'
import { PayrollSettingsCard } from './PayrollSettingsCard'
import { SlipDialog } from './SlipDialog'
import { SLIP_STATUS_LABELS, SLIP_STATUS_TONES, attendanceLine } from './labels'

/**
 * Staff salaries for a month: generate drafts from the staff register, add
 * bonuses and deductions, issue, pay and print.
 */
export function SalaryPage() {
  const { can } = useAuth()
  const canManage = can('payroll:manage')
  const queryClient = useQueryClient()
  const toast = useToast()
  const [period, setPeriod] = useState(localMonth())
  const [selectedId, setSelectedId] = useState<string | null>(null)
  const [result, setResult] = useState<GenerateSalaryResult | null>(null)
  const [error, setError] = useState<string | null>(null)

  const month = useQuery({ queryKey: ['payroll', 'month', period], queryFn: () => fetchSalaryMonth(period) })

  const generate = useMutation({
    mutationFn: () => generateSalaries(period),
    onSuccess: (next) => {
      setResult(next)
      void queryClient.invalidateQueries({ queryKey: ['payroll', 'month', period] })
      void queryClient.invalidateQueries({ queryKey: ['payroll', 'loans'] })
    },
    onError: (err) => setError(err instanceof ApiError ? err.message : 'Could not generate salaries.'),
  })

  const issueAll = useMutation({
    mutationFn: () => issueAllSlips(period),
    onSuccess: (next) => {
      queryClient.setQueryData(['payroll', 'month', period], next)
      void queryClient.invalidateQueries({ queryKey: ['payroll', 'loans'] })
      const ownLeft = next.slips.some((s) => s.yours && s.status === 'DRAFT')
      toast.success(`${next.totals.issued} slip${next.totals.issued === 1 ? '' : 's'} issued for ${monthLabel(period)}.`
        + (ownLeft ? ' Your own slip is left for someone else to issue.' : ''))
    },
    onError: (err) => setError(err instanceof ApiError ? err.message : 'Could not issue the slips.'),
  })

  const data = month.data
  const selected = data?.slips.find((s) => s.id === selectedId) ?? null
  const printable = data ? data.totals.issued + data.totals.paid : 0
  const withUnmarked = data?.slips.filter((s) => s.status === 'DRAFT' && s.unmarkedDays > 0).length ?? 0
  const name = monthLabel(period)

  return (
    <PageContainer>
      <PageHeader
        title="Staff salary"
        description="Worked out from staff attendance. Add bonuses or deductions, then issue, pay and print."
        action={
          printable > 0 ? (
            <PrintLink to={`/print/salary-slips/${period}`} label="Print issued slips" className="border border-ink-200" />
          ) : undefined
        }
      />

      <div className="mb-4 flex flex-wrap items-end gap-3">
        <div className="w-44">
          <label htmlFor="pay-month" className="mb-1 block text-xs font-medium text-ink-600">Month</label>
          <input
            id="pay-month"
            type="month"
            className={fieldStyles}
            value={period}
            max={localMonth()}
            onChange={(e) => {
              if (!e.target.value) return
              setPeriod(e.target.value)
              setSelectedId(null)
              setResult(null)
              setError(null)
            }}
          />
        </div>
        {canManage && (
          <>
            <Button onClick={() => { setError(null); setResult(null); generate.mutate() }} isLoading={generate.isPending}>
              {data && data.totals.slips > 0 ? `Generate ${name} again` : `Generate salary for ${name}`}
            </Button>
            {data && data.totals.drafts > 0 && (
              <Button variant="secondary" onClick={() => { setError(null); issueAll.mutate() }} isLoading={issueAll.isPending}>
                Issue all {data.totals.drafts} draft{data.totals.drafts === 1 ? '' : 's'}
              </Button>
            )}
          </>
        )}
      </div>

      {error && <Alert tone="danger" className="mb-4">{error}</Alert>}

      {result && (
        <Alert tone={result.skipped.length > 0 ? 'warning' : 'success'} className="mb-4">
          <p>
            {result.created} new, {result.refreshed} worked out again
            {result.locked > 0 ? `, ${result.locked} already issued and left as they were` : ''}.
          </p>
          {result.skipped.length > 0 && (
            <ul className="mt-1 list-disc pl-5">
              {result.skipped.map((s) => (
                <li key={s.staffId}>{s.name}: {s.reason}</li>
              ))}
            </ul>
          )}
        </Alert>
      )}

      {data && !data.monthOver && data.totals.slips > 0 && (
        <Alert tone="info" className="mb-4">
          {name} is not over yet. Days still to come count as not marked, and are paid.
        </Alert>
      )}
      {data && data.monthOver && withUnmarked > 0 && (
        <Alert tone="warning" className="mb-4">
          {withUnmarked} draft{withUnmarked === 1 ? ' has' : 's have'} days nobody marked. Those days are paid.{' '}
          <Link to="/staff/attendance" className="font-medium underline">Put the staff register right</Link>, then
          generate the month again.
        </Alert>
      )}

      {data && data.totals.slips > 0 && (
        <div className="mb-4 grid gap-3 sm:grid-cols-2 lg:grid-cols-4">
          <StatCard label="Net pay" value={formatMoney(data.totals.netTotal)} icon={<Wallet className="size-[18px]" />} />
          <StatCard label="Paid" value={formatMoney(data.totals.paidTotal)} tone="success"
            icon={<CircleCheck className="size-[18px]" />} detail={`${data.totals.paid} slip${data.totals.paid === 1 ? '' : 's'}`} />
          <StatCard label="Still to pay" value={formatMoney(data.totals.unpaidTotal)} tone="warning"
            icon={<Hourglass className="size-[18px]" />} />
          <StatCard label="Slips" value={`${data.totals.slips} of ${data.eligible}`} tone="info"
            icon={<Banknote className="size-[18px]" />}
            detail={`${data.totals.drafts} draft · ${data.totals.issued} issued · ${data.totals.paid} paid`} />
        </div>
      )}

      <Card>
        <CardHeader title={`Salary slips · ${name}`} />
        <CardBody className="p-0">
          {month.isPending && <TableSkeleton rows={5} columns={3} />}
          {month.isError && (
            <ErrorState message="Salary slips could not be loaded." onRetry={() => void month.refetch()} />
          )}
          {data && data.slips.length === 0 && (
            <EmptyState
              title={`No salary slips for ${name}`}
              description={
                canManage
                  ? `Generate salary for ${name} to make a draft slip for each of the ${data.eligible} staff on the payroll.`
                  : 'Nobody has generated salaries for this month yet.'
              }
            />
          )}
          {data && data.slips.length > 0 && (
            <ul className="divide-y divide-ink-100">
              {data.slips.map((slip) => (
                <li key={slip.id}>
                  <button
                    type="button"
                    onClick={() => setSelectedId(slip.id)}
                    className="flex w-full items-start gap-3 px-4 py-3 text-left hover:bg-ink-50 sm:items-center sm:px-5"
                    aria-label={`${slip.staffName}, ${SLIP_STATUS_LABELS[slip.status]}, net pay ${formatMoney(slip.netPay)}`}
                  >
                    <PersonPhoto name={slip.staffName} photoUrl={slip.photoUrl} />
                    <div className="min-w-0 flex-1">
                      <p className="truncate text-sm font-medium text-ink-900">{slip.staffName}</p>
                      <p className="text-xs text-ink-500">{attendanceLine(slip)}</p>
                    </div>
                    <div className="flex shrink-0 flex-col items-end gap-1 sm:flex-row sm:items-center sm:gap-3">
                      <div className="text-right">
                        <p className={`text-sm font-semibold tabular-nums ${slip.status === 'CANCELLED' ? 'text-ink-500 line-through' : 'text-ink-900'}`}>
                          {formatMoney(slip.netPay)}
                        </p>
                        <p className="hidden text-xs text-ink-500 sm:block">{slip.slipNumber}</p>
                      </div>
                      <Badge tone={SLIP_STATUS_TONES[slip.status]} className="justify-center sm:w-20">
                        {SLIP_STATUS_LABELS[slip.status]}
                      </Badge>
                    </div>
                  </button>
                </li>
              ))}
            </ul>
          )}
        </CardBody>
      </Card>

      {selected && (
        <SlipDialog key={selected.id} slip={selected} canManage={canManage} onClose={() => setSelectedId(null)} />
      )}

      {canManage && (
        <div className="mt-8">
          <PayrollSettingsCard />
        </div>
      )}
    </PageContainer>
  )
}
