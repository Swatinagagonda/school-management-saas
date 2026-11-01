import { useQuery } from '@tanstack/react-query'
import { CheckCircle2, Phone, TriangleAlert } from 'lucide-react'
import { useState } from 'react'
import { ApiError } from '@/api/client'
import { fetchDefaulters } from '@/api/endpoints/finance'
import type { DefaulterRow } from '@/api/types'
import { DataTable } from '@/components/data/DataTable'
import { type ClassFilter, type DataColumn, exportColumns, NO_CLASS_FILTER, pageOf, usePageFor, usePageSize } from '@/components/data/table'
import { ExportMenu } from '@/components/data/ExportMenu'
import { FilterBar } from '@/components/data/FilterBar'
import { Badge } from '@/components/ui/Badge'
import { Card, CardBody, CardHeader } from '@/components/ui/Card'
import { PageContainer, PageHeader } from '@/components/layout/PageHeader'
import { EmptyState, ErrorState, TableSkeleton } from '@/components/ui/States'
import { fieldStyles } from '@/components/ui/fieldStyles'
import { useCampusScope } from '@/features/scope/useCampusScope'
import { formatMoney, isPositive } from './money'
import { localToday } from '@/lib/dates'
import { showPhone } from '@/lib/phone'

function today(): string {
  return localToday()
}

/** An ageing bucket: blank when nothing is in it, so the eye lands on what is. */
function bucket(value: string, className?: string) {
  return isPositive(value) ? <span className={className}>{formatMoney(value)}</span> : <span className="text-ink-300">—</span>
}

const COLUMNS: DataColumn<DefaulterRow>[] = [
  {
    key: 'student',
    header: 'Student',
    value: (r) => r.studentName,
    cell: (row) => (
      <>
        <div className="flex items-center gap-2">
          <span className="font-medium text-ink-900">{row.studentName}</span>
          {isPositive(row.over90Days) && (
            <Badge tone="danger">
              <TriangleAlert className="size-3" aria-hidden="true" />
              {row.oldestDebtDays}d
            </Badge>
          )}
        </div>
        <p className="mt-0.5 text-xs text-ink-500">
          {row.admissionNumber}
          {row.className ? ` · ${row.className}` : ''}
          {row.overdueInvoices > 1 ? ` · ${row.overdueInvoices} fee bills` : ''}
        </p>
        {row.guardianPhone && (
          <a
            href={`tel:${row.guardianPhone}`}
            className="mt-1 inline-flex items-center gap-1 text-xs text-brand-700 hover:underline"
          >
            <Phone className="size-3" aria-hidden="true" />
            {showPhone(row.guardianPhone)}
          </a>
        )}
      </>
    ),
  },
  { key: 'admission', header: 'Admission no.', exportOnly: true, value: (r) => r.admissionNumber },
  { key: 'class', header: 'Class', exportOnly: true, value: (r) => r.className },
  { key: 'phone', header: 'Guardian phone', exportOnly: true, value: (r) => r.guardianPhone },
  { key: 'invoices', header: 'Overdue fee bills', exportOnly: true, kind: 'number', value: (r) => r.overdueInvoices },
  { key: 'b0', header: '0–30 days', kind: 'money', value: (r) => r.current0To30, cell: (r) => bucket(r.current0To30, 'text-ink-600') },
  { key: 'b31', header: '31–60', kind: 'money', value: (r) => r.days31To60, cell: (r) => bucket(r.days31To60, 'text-warning-700') },
  { key: 'b61', header: '61–90', kind: 'money', value: (r) => r.days61To90, cell: (r) => bucket(r.days61To90, 'text-warning-700') },
  { key: 'b90', header: '90+', kind: 'money', value: (r) => r.over90Days, cell: (r) => bucket(r.over90Days, 'font-medium text-danger-700') },
  {
    key: 'total',
    header: 'Total',
    kind: 'money',
    value: (r) => r.totalOutstanding,
    cell: (r) => <span className="font-semibold text-ink-900">{formatMoney(r.totalOutstanding)}</span>,
  },
  { key: 'oldest', header: 'Oldest (days)', exportOnly: true, kind: 'number', value: (r) => r.oldestDebtDays },
]

/**
 * Who owes money, and for how long (FEE-14).
 *
 * Ageing buckets are the point. A parent thirty days behind gets a reminder;
 * one ninety days behind is a different conversation, and a single "owes
 * 40,000" cannot tell the office which call to make. The guardian's phone
 * number is on every row because the whole purpose of this list is to ring
 * people.
 */
export function DefaultersPage() {
  const [asOf, setAsOf] = useState(today())
  const [classFilter, setClassFilter] = useState<ClassFilter>(NO_CLASS_FILTER)
  const [pageSize, setPageSize] = usePageSize('defaulters')
  const { campusId, campuses } = useCampusScope()

  const scope = {
    campusId: campusId || undefined,
    classId: classFilter.classId || undefined,
    sectionId: classFilter.sectionId || undefined,
  }

  const [page, setPage] = usePageFor(JSON.stringify({ asOf, scope, pageSize }))

  const { data, isPending, isError, error, refetch } = useQuery({
    queryKey: ['finance', 'defaulters', asOf, scope],
    queryFn: () => fetchDefaulters(asOf, scope),
  })

  async function buildExport() {
    const campus = campuses.find((c) => c.id === campusId)?.name
    return {
      truncated: false,
      request: {
        fileName: `defaulters-${asOf}`,
        title: `Fees overdue as of ${asOf}`,
        subtitle: [campus, data && `${data.studentCount} families · ${formatMoney(data.totalOutstanding)} owed`]
          .filter(Boolean).join(' · '),
        columns: exportColumns(COLUMNS),
        rows: data?.rows ?? [],
      },
    }
  }

  return (
    <PageContainer width="wide">
      <PageHeader
        title="Fees overdue"
        description="Overdue balances, aged so the office knows which call to make first."
        action={<ExportMenu build={buildExport} disabled={!data || data.rows.length === 0} />}
      />

      <FilterBar value={classFilter} onChange={setClassFilter} onClear={() => setAsOf(today())} hasOtherFilters={asOf !== today()}>
        <div className="min-w-40 flex-1 sm:flex-none">
          <label htmlFor="asOf" className="mb-1 block text-xs font-medium text-ink-600">As of</label>
          <input id="asOf" type="date" className={fieldStyles} value={asOf} onChange={(e) => setAsOf(e.target.value)} />
        </div>
      </FilterBar>

      <Card>
        <CardHeader
          title="Outstanding"
          description={
            data && data.studentCount > 0
              ? `${data.studentCount} family(ies) · ${formatMoney(data.totalOutstanding)} owed`
              : undefined
          }
        />
        <CardBody className="p-0">
          {isPending && <TableSkeleton rows={6} columns={6} />}

          {isError && (
            <ErrorState
              message={error instanceof ApiError ? error.message : 'An unexpected error occurred.'}
              onRetry={() => void refetch()}
            />
          )}

          {data && data.rows.length === 0 && (
            <EmptyState
              icon={<CheckCircle2 className="size-6" aria-hidden="true" />}
              title="Nobody is overdue"
              description="Every issued fee bill in this view is either paid or not yet due."
            />
          )}

          {data && data.rows.length > 0 && (
            <DataTable
              columns={COLUMNS}
              page={pageOf(data.rows, page, pageSize)}
              rowKey={(r) => r.studentId}
              caption="Fees overdue"
              noun="families"
              onPageChange={setPage}
              pageSize={pageSize}
              onPageSizeChange={setPageSize}
              // Phones: this is a screen somebody works through while ringing
              // families, phone in hand, so the number is a tap away.
              mobileRow={(row) => (
                <div className="px-4 py-3">
                  <div className="flex items-start justify-between gap-2">
                    <div className="min-w-0">
                      <p className="font-medium text-ink-900">{row.studentName}</p>
                      <p className="mt-0.5 text-xs text-ink-500">
                        {row.admissionNumber}
                        {row.className ? ` · ${row.className}` : ''}
                        {row.overdueInvoices > 1 ? ` · ${row.overdueInvoices} fee bills` : ''}
                      </p>
                    </div>
                    <p className="shrink-0 text-right font-semibold text-ink-900">{formatMoney(row.totalOutstanding)}</p>
                  </div>
                  <div className="mt-2 flex flex-wrap items-center gap-2">
                    {isPositive(row.over90Days) && (
                      <Badge tone="danger">
                        <TriangleAlert className="size-3" aria-hidden="true" />
                        {row.oldestDebtDays}d overdue
                      </Badge>
                    )}
                    {row.guardianPhone && (
                      <a
                        href={`tel:${row.guardianPhone}`}
                        className="inline-flex min-h-9 items-center gap-1 rounded-md px-2 text-xs text-brand-700 hover:underline"
                      >
                        <Phone className="size-3" aria-hidden="true" />
                        {showPhone(row.guardianPhone)}
                      </a>
                    )}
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
