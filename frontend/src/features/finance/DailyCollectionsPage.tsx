import { useQuery } from '@tanstack/react-query'
import { Wallet } from 'lucide-react'
import { useState } from 'react'
import { ApiError } from '@/api/client'
import { fetchDailyCollections, fetchDayCash } from '@/api/endpoints/finance'
import type { DailyCollectionSheet } from '@/api/types'
import { PageContainer, PageHeader } from '@/components/layout/PageHeader'
import { Card, CardBody, CardHeader } from '@/components/ui/Card'
import { EmptyState, ErrorState, TableSkeleton } from '@/components/ui/States'
import { fieldStyles } from '@/components/ui/fieldStyles'
import { useAuth } from '@/features/auth/AuthProvider'
import { useCampusScope } from '@/features/scope/useCampusScope'
import { cn } from '@/lib/cn'
import { localToday } from '@/lib/dates'
import { DayCashSections } from './DayCashSections'
import { DATED_NOTE, hasDayCash } from './dayCash'
import { compareMoney, formatMoney } from './money'
import { methodLabel } from './print/format'
import { PrintLink } from './print/PrintLink'

/**
 * The day's money, for closing time: how much each person at the counter
 * took, split by cash, cheque and the rest; and, for those who may see the
 * accounts, the day's expenses and staff loan repayments and each person's
 * cash for the day, to hand over.
 */
export function DailyCollectionsPage() {
  const { campusId } = useCampusScope()
  const { can } = useAuth()
  const canCash = can('report:financial')
  const [date, setDate] = useState(localToday())
  const future = date > localToday()

  const query = useQuery({
    queryKey: ['finance', 'daily', date, campusId],
    queryFn: () => fetchDailyCollections(date, { campusId: campusId || undefined }),
    enabled: Boolean(date) && !future,
  })
  const cashQuery = useQuery({
    queryKey: ['finance', 'daily-cash', date, campusId],
    queryFn: () => fetchDayCash(date, campusId || undefined),
    enabled: Boolean(date) && !future && canCash,
  })
  const sheet = query.data
  const day = cashQuery.data
  const printParams = new URLSearchParams({ date, ...(campusId ? { campusId } : {}) })

  return (
    <PageContainer>
      <PageHeader
        title="Daily collection"
        description="One day's receipts, by who took them and how they were paid."
        action={
          !future && sheet && (sheet.receiptCount > 0 || hasDayCash(day)) ? (
            <PrintLink to={`/print/daily?${printParams.toString()}`} label="Print sheet" />
          ) : undefined
        }
      />

      <div className="mb-4 max-w-48">
        <label htmlFor="daily-date" className="mb-1 block text-xs font-medium text-ink-600">
          Date
        </label>
        <input
          id="daily-date"
          type="date"
          className={fieldStyles}
          value={date}
          max={localToday()}
          onChange={(e) => setDate(e.target.value)}
        />
      </div>
      <p className="mb-4 text-sm text-ink-500">{DATED_NOTE}</p>

      {future && (
        <Card>
          <CardBody className="p-0">
            <EmptyState title="That date is in the future" description="Choose today or an earlier day." />
          </CardBody>
        </Card>
      )}
      {!future && query.isPending && (
        <Card>
          <CardBody className="p-0">
            <TableSkeleton rows={4} columns={4} />
          </CardBody>
        </Card>
      )}
      {query.isError && (
        <Card>
          <CardBody className="p-0">
            <ErrorState
              message={query.error instanceof ApiError ? query.error.message : 'The collection sheet could not be loaded.'}
              onRetry={() => void query.refetch()}
            />
          </CardBody>
        </Card>
      )}
      {!future && sheet && <SheetView sheet={sheet} />}
      {!future && canCash && cashQuery.isError && (
        <Card className="mt-6">
          <CardBody className="p-0">
            <ErrorState
              message={cashQuery.error instanceof ApiError ? cashQuery.error.message : "The day's cash could not be loaded."}
              onRetry={() => void cashQuery.refetch()}
            />
          </CardBody>
        </Card>
      )}
      {!future && day && (
        <div className="mt-6">
          <DayCashSections day={day} />
        </div>
      )}
    </PageContainer>
  )
}

function SheetView({ sheet }: { sheet: DailyCollectionSheet }) {
  if (sheet.receiptCount === 0) {
    return (
      <Card>
        <CardBody className="p-0">
          <EmptyState
            icon={<Wallet className="size-6" aria-hidden="true" />}
            title="Nothing collected on this day"
            description="Receipts appear here as soon as a payment is recorded."
          />
        </CardBody>
      </Card>
    )
  }

  const methods = Object.keys(sheet.byMethod)

  return (
    <div className="space-y-6">
      <div className="grid gap-3 sm:grid-cols-3">
        <Stat label="Total collected" value={formatMoney(sheet.total)} strong tint="success" />
        <Stat label="Receipts" value={String(sheet.receiptCount)} strong tint="brand" />
        <Stat
          tint="info"
          label="By method"
          value={methods.map((m) => `${methodLabel(m)} ${formatMoney(sheet.byMethod[m])}`).join(' · ')}
        />
      </div>

      <Card>
        <CardHeader title="By collector" description="Receipts by who took them and how they were paid." />
        <CardBody className="p-0">
          <ul className="divide-y divide-ink-100 sm:hidden" aria-label="By collector">
            {sheet.collectors.map((c) => (
              <li key={c.name ?? 'unknown'} className="px-4 py-3">
                <div className="flex items-baseline justify-between gap-3">
                  <p className="font-medium text-ink-900">{c.name ?? 'Not recorded'}</p>
                  <p className="font-semibold tabular-nums text-ink-900">{formatMoney(c.total)}</p>
                </div>
                <p className="mt-0.5 text-xs text-ink-500">
                  {c.receiptCount} receipt{c.receiptCount === 1 ? '' : 's'} ·{' '}
                  {Object.entries(c.byMethod).map(([m, amount]) => `${methodLabel(m)} ${formatMoney(amount)}`).join(' · ')}
                </p>
              </li>
            ))}
          </ul>
          <table className="hidden w-full text-sm sm:table">
            <thead>
              <tr className="border-b border-ink-200 text-left text-xs font-medium text-ink-500">
                <th className="px-5 py-2.5">Collected by</th>
                <th className="px-3 py-2.5 text-right">Receipts</th>
                {methods.map((m) => (
                  <th key={m} className="px-3 py-2.5 text-right">{methodLabel(m)}</th>
                ))}
                <th className="px-5 py-2.5 text-right">Total</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-ink-100">
              {sheet.collectors.map((c) => (
                <tr key={c.name ?? 'unknown'}>
                  <td className="px-5 py-2.5 font-medium text-ink-900">{c.name ?? 'Not recorded'}</td>
                  <td className="px-3 py-2.5 text-right tabular-nums text-ink-700">{c.receiptCount}</td>
                  {methods.map((m) => (
                    <td key={m} className="px-3 py-2.5 text-right tabular-nums text-ink-700">
                      {c.byMethod[m] ? formatMoney(c.byMethod[m]) : '—'}
                    </td>
                  ))}
                  <td className="px-5 py-2.5 text-right font-semibold tabular-nums text-ink-900">{formatMoney(c.total)}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </CardBody>
      </Card>

      <Card>
        <CardHeader title="Receipts" />
        <CardBody className="p-0">
          <ul className="divide-y divide-ink-100">
            {sheet.receipts.map((p) => (
              <li key={p.id} className="flex items-start justify-between gap-3 px-5 py-2.5">
                <div className="min-w-0">
                  <p className="text-sm font-medium text-ink-900">{p.studentName}</p>
                  <p className="text-xs text-ink-500">
                    {p.receiptNumber} · {methodLabel(p.method)}
                    {p.referenceNumber ? ` · ${p.referenceNumber}` : ''}
                    {p.receivedByName ? ` · ${p.receivedByName}` : ''}
                    {p.reversal ? ` · reverses ${p.reversalOfReceipt}` : ''}
                  </p>
                </div>
                <span
                  className={cn(
                    'shrink-0 text-sm font-medium tabular-nums',
                    compareMoney(p.amount, '0') < 0 ? 'text-danger-700' : 'text-ink-900',
                  )}
                >
                  {formatMoney(p.amount)}
                </span>
              </li>
            ))}
          </ul>
        </CardBody>
      </Card>
    </div>
  )
}

const STAT_TINTS = {
  success: 'border-success-100! bg-linear-to-br from-success-50 to-white',
  brand: 'border-brand-100! bg-linear-to-br from-brand-50 to-white',
  info: 'border-info-100! bg-linear-to-br from-info-50 to-white',
}

function Stat({ label, value, strong = false, tint }: {
  label: string
  value: string
  strong?: boolean
  tint: keyof typeof STAT_TINTS
}) {
  return (
    <Card className={STAT_TINTS[tint]}>
      <CardBody>
        <p className="text-xs font-medium text-ink-600">{label}</p>
        <p className={cn('mt-1 text-ink-900', strong ? 'text-xl font-semibold tabular-nums' : 'text-sm')}>{value}</p>
      </CardBody>
    </Card>
  )
}
