import { keepPreviousData, useQuery } from '@tanstack/react-query'
import { ReceiptText } from 'lucide-react'
import { useState } from 'react'
import { ApiError } from '@/api/client'
import { fetchPayments } from '@/api/endpoints/finance'
import type { PaymentResponse } from '@/api/types'
import { DataTable } from '@/components/data/DataTable'
import { type ClassFilter, type DataColumn, exportColumns, fetchAllPages, NO_CLASS_FILTER, usePageFor, usePageSize } from '@/components/data/table'
import { ExportMenu } from '@/components/data/ExportMenu'
import { FilterBar } from '@/components/data/FilterBar'
import { PageContainer, PageHeader } from '@/components/layout/PageHeader'
import { Badge } from '@/components/ui/Badge'
import { Card, CardBody } from '@/components/ui/Card'
import { EmptyState, ErrorState, TableSkeleton } from '@/components/ui/States'
import { fieldStyles } from '@/components/ui/fieldStyles'
import { useCampusScope } from '@/features/scope/useCampusScope'
import { cn } from '@/lib/cn'
import { compareMoney, formatMoney } from './money'
import { localMonth, localToday, showDate } from '@/lib/dates'
import { PrintLink } from './print/PrintLink'

function methodLabel(method: string): string {
  const lower = method.replace('_', ' ').toLowerCase()
  return lower.charAt(0).toUpperCase() + lower.slice(1)
}

function today(): string {
  return localToday()
}

/**
 * The first of this month (2026-11-13): the page opens on this month so far,
 * not only today, so it is never empty first thing in the morning.
 */
function monthStart(): string {
  return `${localMonth()}-01`
}

const COLUMNS: DataColumn<PaymentResponse>[] = [
  {
    key: 'receipt',
    header: 'Receipt',
    value: (p) => p.receiptNumber,
    cell: (p) => (
      <>
        <p className="font-mono text-xs text-ink-800">{p.receiptNumber}</p>
        {p.reversal && <p className="text-xs text-ink-500">reverses {p.reversalOfReceipt}</p>}
      </>
    ),
  },
  { key: 'date', header: 'Date', value: (p) => p.paymentDate },
  {
    key: 'student',
    header: 'Student',
    value: (p) => p.studentName,
    cell: (p) => (
      <>
        <p className="font-medium text-ink-900">{p.studentName}</p>
        <p className="text-xs text-ink-500">{p.admissionNumber}</p>
      </>
    ),
  },
  { key: 'admission', header: 'Admission no.', exportOnly: true, value: (p) => p.admissionNumber },
  {
    key: 'method',
    header: 'Method',
    value: (p) => methodLabel(p.method),
    cell: (p) => (
      <>
        {methodLabel(p.method)}
        {p.referenceNumber && <p className="text-xs text-ink-500">{p.referenceNumber}</p>}
      </>
    ),
  },
  { key: 'reference', header: 'Reference', exportOnly: true, value: (p) => p.referenceNumber },
  { key: 'receivedBy', header: 'Received by', value: (p) => p.receivedByName },
  {
    key: 'status',
    header: 'Status',
    value: (p) => methodLabel(p.status),
    cell: (p) =>
      p.status === 'REVERSED' ? <Badge tone="neutral">Reversed</Badge> : p.reversal ? <Badge tone="warning">Reversal</Badge> : null,
  },
  {
    key: 'amount',
    header: 'Amount',
    kind: 'money',
    value: (p) => p.amount,
    cell: (p) => (
      <span className={cn('font-medium', compareMoney(p.amount, '0') < 0 ? 'text-danger-700' : 'text-ink-900')}>
        {formatMoney(p.amount)}
      </span>
    ),
  },
  {
    key: 'print',
    header: 'Print',
    screenOnly: true,
    align: 'right',
    value: () => '',
    cell: (p) => <PrintLink to={`/print/receipt/${p.id}`} label={`Print receipt ${p.receiptNumber}`} compact />,
  },
]

/**
 * Every receipt the school has issued: the day's collection, one class's
 * payments, or a month for the accounts. Reversals appear as their own
 * negative lines, so the column adds up to what is really in the till.
 */
export function ReceiptsPage() {
  const { campusId, campuses } = useCampusScope()
  const [classFilter, setClassFilter] = useState<ClassFilter>(NO_CLASS_FILTER)
  const [from, setFrom] = useState(monthStart())
  const [to, setTo] = useState(today())
  const [pageSize, setPageSize] = usePageSize('receipts')

  const filters = {
    campusId: campusId || undefined,
    classId: classFilter.classId || undefined,
    sectionId: classFilter.sectionId || undefined,
    from: from || undefined,
    to: to || undefined,
  }
  const badRange = Boolean(from && to && from > to)

  const [page, setPage] = usePageFor(JSON.stringify({ filters, pageSize }))

  const query = useQuery({
    queryKey: ['finance', 'payments', { ...filters, page, pageSize }],
    queryFn: () => fetchPayments(page, pageSize, filters),
    enabled: !badRange,
    placeholderData: keepPreviousData,
  })

  async function buildExport() {
    const { rows, truncated } = await fetchAllPages((p, size) => fetchPayments(p, size, filters))
    const campus = campuses.find((c) => c.id === campusId)?.name
    const range = from === to ? from : `${from || 'start'} to ${to || 'today'}`
    return {
      truncated,
      request: {
        fileName: `receipts-${from || 'all'}-${to || 'all'}`,
        title: `Receipts, ${range}`,
        subtitle: [campus, `${rows.length} receipts`].filter(Boolean).join(' · '),
        columns: exportColumns(COLUMNS),
        rows,
      },
    }
  }

  const data = query.data

  return (
    <PageContainer width="wide">
      <PageHeader
        title="Receipts"
        description="Every payment received, with who took it."
        action={<ExportMenu build={buildExport} disabled={!data || data.totalElements === 0} csv />}
      />

      <FilterBar
        value={classFilter}
        onChange={setClassFilter}
        onClear={() => {
          setFrom(monthStart())
          setTo(today())
        }}
        hasOtherFilters={from !== monthStart() || to !== today()}
      >
        <div className="min-w-36 flex-1 sm:flex-none">
          <label htmlFor="receipts-from" className="mb-1 block text-xs font-medium text-ink-600">From</label>
          <input id="receipts-from" type="date" className={fieldStyles} value={from} onChange={(e) => setFrom(e.target.value)} />
        </div>
        <div className="min-w-36 flex-1 sm:flex-none">
          <label htmlFor="receipts-to" className="mb-1 block text-xs font-medium text-ink-600">To</label>
          <input id="receipts-to" type="date" className={fieldStyles} value={to} onChange={(e) => setTo(e.target.value)} />
        </div>
      </FilterBar>

      <Card>
        <CardBody className="p-0">
          {badRange && (
            <EmptyState title="Check the dates" description="The start date is after the end date." />
          )}
          {!badRange && query.isPending && <TableSkeleton rows={6} columns={6} />}
          {query.isError && (
            <ErrorState
              message={query.error instanceof ApiError ? query.error.message : 'Receipts could not be loaded.'}
              onRetry={() => void query.refetch()}
            />
          )}
          {!badRange && data && data.content.length === 0 && (
            <EmptyState
              icon={<ReceiptText className="size-6" aria-hidden="true" />}
              title="No receipts in this view"
              description="Choose other dates, or another class or section."
            />
          )}
          {!badRange && data && data.content.length > 0 && (
            <DataTable
              columns={COLUMNS}
              page={data}
              rowKey={(p) => p.id}
              caption="Receipts"
              noun="receipts"
              onPageChange={setPage}
              pageSize={pageSize}
              onPageSizeChange={setPageSize}
              isFetching={query.isFetching}
              mobileRow={(p) => (
                <div className="flex items-start justify-between gap-3 px-4 py-3">
                  <div className="min-w-0">
                    <p className="font-medium text-ink-900">{p.studentName}</p>
                    <p className="mt-0.5 text-xs text-ink-500">
                      {p.receiptNumber} · {showDate(p.paymentDate)} · {methodLabel(p.method)}
                    </p>
                    {p.receivedByName && <p className="text-xs text-ink-500">Received by {p.receivedByName}</p>}
                  </div>
                  <div className="flex shrink-0 flex-col items-end">
                    <p className={cn('font-semibold', compareMoney(p.amount, '0') < 0 ? 'text-danger-700' : 'text-ink-900')}>
                      {formatMoney(p.amount)}
                    </p>
                    <PrintLink to={`/print/receipt/${p.id}`} label={`Print receipt ${p.receiptNumber}`} compact />
                  </div>
                </div>
              )}
            />
          )}
        </CardBody>
      </Card>
    </PageContainer>
  )
}
