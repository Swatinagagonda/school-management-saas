import { keepPreviousData, useQuery } from '@tanstack/react-query'
import { Download, IndianRupee } from 'lucide-react'
import { useState } from 'react'
import { Link } from 'react-router-dom'
import { downloadPaymentsCsv, fetchPayments, fetchPaymentsBySchool, type PaymentFilters } from '@/api/endpoints/platform'
import type { PlatformPaymentRow, SchoolTotal } from '@/api/types'
import { DataTable } from '@/components/data/DataTable'
import { type DataColumn, usePageFor, usePageSize } from '@/components/data/table'
import { PageContainer, PageHeader } from '@/components/layout/PageHeader'
import { Button } from '@/components/ui/Button'
import { Card, CardBody } from '@/components/ui/Card'
import { EmptyState, ErrorState, Skeleton, TableSkeleton } from '@/components/ui/States'
import { fieldStyles } from '@/components/ui/fieldStyles'
import { useToast } from '@/components/ui/ToastProvider'
import { day, months, rupees } from './labels'

/**
 * Super Admin, Payments (owner, 2026-11-07): every payment recorded, with
 * totals at the top, a by-school view, filters by school and dates, and CSV.
 */
export function PlatformPaymentsPage() {
  const toast = useToast()
  const [view, setView] = useState<'payments' | 'schools'>('payments')
  const [filters, setFilters] = useState<PaymentFilters>({ school: '', from: '', to: '' })
  const [pageSize, setPageSize] = usePageSize('platform-payments', 20)
  const [page, setPage] = usePageFor(JSON.stringify({ filters, pageSize }))
  const [downloading, setDownloading] = useState(false)
  const list = useQuery({
    queryKey: ['platform', 'payments', { filters, page, pageSize }],
    queryFn: () => fetchPayments(filters, page, pageSize),
    placeholderData: keepPreviousData,
  })
  const bySchool = useQuery({
    queryKey: ['platform', 'payments', 'by-school', filters],
    queryFn: () => fetchPaymentsBySchool(filters),
    enabled: view === 'schools',
  })
  const set = (key: keyof PaymentFilters) => (e: React.ChangeEvent<HTMLInputElement>) => setFilters((f) => ({ ...f, [key]: e.target.value }))

  const paymentColumns: DataColumn<PlatformPaymentRow>[] = [
    { key: 'date', header: 'Date', width: 110, value: (p) => p.paidOn, cell: (p) => day(p.paidOn) },
    { key: 'id', header: 'School ID', width: 90, value: (p) => p.schoolId, cell: (p) => <span className="font-mono text-xs">{p.schoolId}</span> },
    { key: 'school', header: 'School', value: (p) => p.schoolName, cell: (p) => <Link to={`/platform/schools/${p.schoolUuid}`} className="text-brand-700 hover:underline">{p.schoolName}</Link> },
    { key: 'plan', header: 'Plan', value: (p) => p.planName },
    { key: 'period', header: 'Period', hideWhenNarrow: true, value: (p) => months(p.periodMonths) },
    { key: 'amount', header: 'Amount', kind: 'money', align: 'right', value: (p) => p.amount, cell: (p) => <span className="font-medium tabular-nums">{rupees(p.amount)}</span> },
    { key: 'method', header: 'UPI or bank', value: (p) => (p.method === 'UPI' ? 'UPI' : 'Bank') },
    { key: 'ref', header: 'Reference', hideWhenNarrow: true, value: (p) => p.reference, cell: (p) => <span className="font-mono text-xs">{p.reference}</span> },
    { key: 'until', header: 'Paid until', value: (p) => p.paidUntil, cell: (p) => day(p.paidUntil) },
  ]

  const totals = list.data?.totals

  return (
    <PageContainer width="wide">
      <PageHeader
        title="Payments"
        description="Every payment you recorded. Money comes to you by UPI or bank transfer; record it here."
        action={
          <Link to="/platform/payments/record"
            className="inline-flex min-h-10 items-center gap-2 rounded-lg bg-brand-600 px-4 text-sm font-medium text-white hover:bg-brand-700">
            <IndianRupee className="size-4" aria-hidden="true" /> Record payment
          </Link>
        }
      />
      <div className="mb-6 grid gap-3 sm:grid-cols-3">
        {totals ? (
          <>
            <Total label="Total received" value={rupees(totals.total)} note={`${totals.count} payments`} />
            <Total label="This month" value={rupees(totals.thisMonth)} />
            <Total label="This year" value={rupees(totals.thisYear)} />
          </>
        ) : (
          <Skeleton className="h-20 w-full sm:col-span-3" />
        )}
      </div>

      <Card>
        <CardBody className="grid gap-3 sm:grid-cols-[1fr_auto_auto_auto] sm:items-end">
          <div>
            <label htmlFor="pay-school" className="mb-1.5 block text-sm font-medium text-ink-700">School</label>
            <input id="pay-school" type="search" className={fieldStyles} placeholder="School ID or name" value={filters.school} onChange={set('school')} />
          </div>
          <div>
            <label htmlFor="pay-from" className="mb-1.5 block text-sm font-medium text-ink-700">From</label>
            <input id="pay-from" type="date" className={fieldStyles} value={filters.from} onChange={set('from')} />
          </div>
          <div>
            <label htmlFor="pay-to" className="mb-1.5 block text-sm font-medium text-ink-700">To</label>
            <input id="pay-to" type="date" className={fieldStyles} value={filters.to} onChange={set('to')} />
          </div>
          <Button variant="secondary" isLoading={downloading} leftIcon={<Download className="size-4" aria-hidden="true" />}
            onClick={async () => {
              setDownloading(true)
              try { await downloadPaymentsCsv(filters) } catch { toast.error('The CSV could not be downloaded.') } finally { setDownloading(false) }
            }}>
            CSV
          </Button>
        </CardBody>
        <div className="flex gap-1 px-4 pb-3 sm:px-6" role="group" aria-label="View">
          {(['payments', 'schools'] as const).map((v) => (
            <button key={v} type="button" aria-pressed={view === v} onClick={() => setView(v)}
              className={view === v ? 'rounded-lg bg-brand-50 px-3 py-1.5 text-sm font-medium text-brand-800' : 'rounded-lg px-3 py-1.5 text-sm text-ink-600 hover:bg-ink-100'}>
              {v === 'payments' ? 'Payments' : 'By school'}
            </button>
          ))}
        </div>
        <CardBody className="p-0">
          {view === 'payments' ? (
            list.isPending ? <TableSkeleton rows={5} /> : list.isError ? (
              <ErrorState message="The payments could not be loaded." onRetry={() => void list.refetch()} />
            ) : list.data.rows.length === 0 ? (
              <EmptyState title="No payments yet" description="Payments you record show here." />
            ) : (
              <DataTable
                columns={paymentColumns}
                page={{
                  content: list.data.rows, page: list.data.page, size: list.data.size, totalElements: list.data.totalElements,
                  totalPages: Math.ceil(list.data.totalElements / list.data.size), first: list.data.page === 0,
                  last: (list.data.page + 1) * list.data.size >= list.data.totalElements,
                }}
                rowKey={(p) => p.id}
                caption="Payments"
                noun="payments"
                onPageChange={setPage}
                pageSize={pageSize}
                onPageSizeChange={setPageSize}
                isFetching={list.isFetching}
                mobileRow={(p) => (
                  <div className="px-4 py-3">
                    <div className="flex items-center justify-between gap-2">
                      <p className="min-w-0 truncate font-medium text-ink-900">{p.schoolName}</p>
                      <p className="font-medium tabular-nums">{rupees(p.amount)}</p>
                    </div>
                    <p className="mt-0.5 text-xs text-ink-500">
                      {day(p.paidOn)} · <span className="font-mono">{p.schoolId}</span> · {p.planName}, {months(p.periodMonths)} · {p.method === 'UPI' ? 'UPI' : 'Bank'} · until {day(p.paidUntil)}
                    </p>
                  </div>
                )}
              />
            )
          ) : bySchool.isPending ? <TableSkeleton rows={5} /> : bySchool.isError ? (
            <ErrorState message="The totals could not be loaded." onRetry={() => void bySchool.refetch()} />
          ) : bySchool.data.length === 0 ? (
            <EmptyState title="No payments yet" description="Each school's total shows here." />
          ) : (
            <ul className="divide-y divide-ink-200">
              {bySchool.data.map((t: SchoolTotal) => (
                <li key={t.schoolUuid} className="flex items-center justify-between gap-3 px-4 py-3 sm:px-6">
                  <div className="min-w-0">
                    <Link to={`/platform/schools/${t.schoolUuid}`} className="font-medium text-brand-700 hover:underline">{t.schoolName}</Link>
                    <p className="text-xs text-ink-500">
                      <span className="font-mono">{t.schoolId}</span> · {t.payments} {t.payments === 1 ? 'payment' : 'payments'} · last {day(t.lastPaidOn)} · paid until {day(t.paidUntil)}
                    </p>
                  </div>
                  <p className="font-semibold tabular-nums">{rupees(t.total)}</p>
                </li>
              ))}
            </ul>
          )}
        </CardBody>
      </Card>
    </PageContainer>
  )
}

function Total({ label, value, note }: { label: string; value: string; note?: string }) {
  return (
    <Card>
      <CardBody>
        <p className="text-xs font-medium uppercase tracking-wide text-ink-500">{label}</p>
        <p className="mt-1 text-2xl font-semibold tabular-nums text-ink-900">{value}</p>
        {note && <p className="text-xs text-ink-500">{note}</p>}
      </CardBody>
    </Card>
  )
}
