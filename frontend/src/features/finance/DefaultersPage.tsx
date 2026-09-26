import { useQuery } from '@tanstack/react-query'
import { CheckCircle2, Phone, TriangleAlert } from 'lucide-react'
import { useState } from 'react'
import { ApiError } from '@/api/client'
import { fetchDefaulters } from '@/api/endpoints/finance'
import { Badge } from '@/components/ui/Badge'
import { Card, CardBody, CardHeader } from '@/components/ui/Card'
import { PageContainer, PageHeader } from '@/components/layout/PageHeader'
import { EmptyState, ErrorState, TableSkeleton } from '@/components/ui/States'
import { fieldStyles } from '@/components/ui/fieldStyles'
import { formatMoney, isPositive } from './money'

function today(): string {
  return new Date().toISOString().slice(0, 10)
}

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

  const { data, isPending, isError, error, refetch } = useQuery({
    queryKey: ['finance', 'defaulters', asOf],
    queryFn: () => fetchDefaulters(asOf),
  })

  return (
    <PageContainer width="wide">
      <PageHeader
        title="Defaulters"
        description="Overdue balances, aged so the office knows which call to make first."
      />

      <Card className="mb-6">
        <CardBody>
          <div className="space-y-1.5 sm:max-w-xs">
            <label htmlFor="asOf" className="block text-sm font-medium text-ink-700">
              As of
            </label>
            <input
              id="asOf"
              type="date"
              className={fieldStyles}
              value={asOf}
              onChange={(e) => setAsOf(e.target.value)}
            />
          </div>
        </CardBody>
      </Card>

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
              description="Every issued invoice is either paid or not yet due."
            />
          )}

          {data && data.rows.length > 0 && (
            <>
              {/* Cards on phones: six ageing columns cannot be read at 360px,
                  and this is a screen somebody works through while actually
                  ringing families, phone in hand. */}
              <ul className="divide-y divide-ink-200 sm:hidden">
                {data.rows.map((row) => (
                  <li key={row.studentId} className="px-4 py-3">
                    <div className="flex items-start justify-between gap-2">
                      <div className="min-w-0">
                        <p className="font-medium text-ink-900">{row.studentName}</p>
                        <p className="mt-0.5 text-xs text-ink-500">
                          {row.admissionNumber}
                          {row.className ? ` · ${row.className}` : ''}
                          {row.overdueInvoices > 1
                            ? ` · ${row.overdueInvoices} invoices`
                            : ''}
                        </p>
                      </div>
                      <p className="shrink-0 text-right font-semibold text-ink-900">
                        {formatMoney(row.totalOutstanding)}
                      </p>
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
                          {row.guardianPhone}
                        </a>
                      )}
                    </div>
                  </li>
                ))}
              </ul>

              <div className="hidden overflow-x-auto sm:block">
              <table className="w-full border-collapse text-sm">
                <thead className="bg-ink-50/80">
                  <tr className="border-b border-ink-200 text-left">
                    <th className="px-5 py-2.5 text-xs font-semibold uppercase tracking-wide text-ink-500 whitespace-nowrap">Student</th>
                    <th className="px-3 py-2.5 text-right text-xs font-semibold uppercase tracking-wide text-ink-500 whitespace-nowrap">0–30</th>
                    <th className="px-3 py-2.5 text-right text-xs font-semibold uppercase tracking-wide text-ink-500 whitespace-nowrap">31–60</th>
                    <th className="px-3 py-2.5 text-right text-xs font-semibold uppercase tracking-wide text-ink-500 whitespace-nowrap">61–90</th>
                    <th className="px-3 py-2.5 text-right text-xs font-semibold uppercase tracking-wide text-ink-500 whitespace-nowrap">90+</th>
                    <th className="px-5 py-2.5 text-right text-xs font-semibold uppercase tracking-wide text-ink-500 whitespace-nowrap">Total</th>
                  </tr>
                </thead>
                <tbody>
                  {data.rows.map((row) => (
                    <tr key={row.studentId} className="border-b border-ink-100 transition-colors hover:bg-brand-50/40">
                      <td className="px-5 py-3">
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
                          {row.overdueInvoices > 1 ? ` · ${row.overdueInvoices} invoices` : ''}
                        </p>
                        {row.guardianPhone && (
                          <a
                            href={`tel:${row.guardianPhone}`}
                            className="mt-1 inline-flex items-center gap-1 text-xs text-brand-700 hover:underline"
                          >
                            <Phone className="size-3" aria-hidden="true" />
                            {row.guardianPhone}
                          </a>
                        )}
                      </td>
                      <td className="px-3 py-3 text-right text-ink-600">
                        {isPositive(row.current0To30) ? formatMoney(row.current0To30) : '—'}
                      </td>
                      <td className="px-3 py-3 text-right text-warning-700">
                        {isPositive(row.days31To60) ? formatMoney(row.days31To60) : '—'}
                      </td>
                      <td className="px-3 py-3 text-right text-warning-700">
                        {isPositive(row.days61To90) ? formatMoney(row.days61To90) : '—'}
                      </td>
                      <td className="px-3 py-3 text-right font-medium text-danger-700">
                        {isPositive(row.over90Days) ? formatMoney(row.over90Days) : '—'}
                      </td>
                      <td className="px-5 py-3 text-right font-semibold text-ink-900">
                        {formatMoney(row.totalOutstanding)}
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
              </div>
            </>
          )}
        </CardBody>
      </Card>
    </PageContainer>
  )
}
