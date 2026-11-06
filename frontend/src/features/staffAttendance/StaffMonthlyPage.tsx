import { useQuery } from '@tanstack/react-query'
import { CalendarDays } from 'lucide-react'
import { useState } from 'react'
import { ApiError } from '@/api/client'
import { fetchStaffMonth } from '@/api/endpoints/staffAttendance'
import type { StaffAttendanceStatus } from '@/api/types'
import { PageContainer, PageHeader } from '@/components/layout/PageHeader'
import { ExportMenu } from '@/components/data/ExportMenu'
import type { ExportColumn } from '@/lib/tableExport'
import type { StaffMonthRow } from '@/api/types'
import { Badge } from '@/components/ui/Badge'
import { Card, CardBody, CardHeader } from '@/components/ui/Card'
import { EmptyState, ErrorState, TableSkeleton } from '@/components/ui/States'
import { fieldStyles } from '@/components/ui/fieldStyles'
import { cn } from '@/lib/cn'
import { localMonth, showMonth } from '@/lib/dates'
import { STATUS_LABELS, STATUS_ORDER } from './labels'

/** Short letters for the grid; the legend below spells them out, so colour is never the only signal. */
const CELL: Record<StaffAttendanceStatus, { short: string; className: string }> = {
  PRESENT: { short: 'P', className: 'bg-success-50 text-success-700' },
  LATE: { short: 'L', className: 'bg-warning-50 text-warning-700' },
  HALF_DAY: { short: 'H', className: 'bg-info-50 text-info-700' },
  ABSENT: { short: 'A', className: 'bg-danger-50 text-danger-700' },
  LEAVE: { short: 'Lv', className: 'bg-ink-100 text-ink-600' },
}

/**
 * Staff attendance across a month (owner, 2026-11-06), laid out like the students' Monthly attendance:
 * staff down, days across, each person's percentage at the end. Days still to come and holidays are never
 * counted; leave is left out of the percentage; with nothing marked a person shows "Not marked".
 */
export function StaffMonthlyPage() {
  const [month, setMonth] = useState(localMonth())
  const query = useQuery({ queryKey: ['staff-attendance', 'month', month], queryFn: () => fetchStaffMonth(month) })
  const data = query.data

  const daysLine = !data
    ? ''
    : data.schoolDaysSoFar === 0
      ? 'This month has not started yet: nothing to count.'
      : data.schoolDaysSoFar < data.schoolDays
        ? `${data.schoolDays} school days this month, ${data.schoolDaysSoFar} so far`
        : `${data.schoolDays} school days`

  return (
    <PageContainer width="wide">
      <PageHeader
        title="Monthly attendance"
        description="Staff attendance across a month, with each person's percentage."
        action={
          // The month on screen, as Excel or a printout (owner, 2026-11-06).
          <ExportMenu
            disabled={!data || data.rows.length === 0}
            build={async () => {
              const m = data!
              const columns: ExportColumn<StaffMonthRow>[] = [
                { header: 'Employee no.', value: (row) => row.employeeNumber },
                { header: 'Name', value: (row) => row.name },
                ...m.dates.map((d, i): ExportColumn<StaffMonthRow> => ({
                  header: String(Number(d.slice(8, 10))),
                  value: (row) => {
                    const cell = row.days[i]
                    return cell?.status ? CELL[cell.status].short : cell?.working ? '' : '-'
                  },
                })),
                { header: 'Present', kind: 'number', value: (row) => row.present },
                { header: 'Late', kind: 'number', value: (row) => row.late },
                { header: 'Absent', kind: 'number', value: (row) => row.absent },
                { header: 'Leave', kind: 'number', value: (row) => row.leave },
                { header: '%', value: (row) => row.percentage ?? 'Not marked' },
              ]
              return {
                truncated: false,
                request: {
                  fileName: `staff-monthly-attendance-${month}`,
                  title: `Staff monthly attendance · ${showMonth(month)}`,
                  subtitle: daysLine,
                  columns,
                  rows: m.rows,
                },
              }
            }}
          />
        }
      />

      <Card className="mb-6">
        <CardBody>
          <div className="max-w-xs space-y-1.5">
            <label htmlFor="staff-month" className="block text-sm font-medium text-ink-700">
              Month
            </label>
            <input
              id="staff-month"
              type="month"
              className={fieldStyles}
              value={month}
              max={localMonth()}
              onChange={(e) => e.target.value && setMonth(e.target.value)}
            />
          </div>
        </CardBody>
      </Card>

      {query.isPending && (
        <Card>
          <CardBody>
            <TableSkeleton rows={6} columns={8} />
          </CardBody>
        </Card>
      )}
      {query.isError && (
        <Card>
          <CardBody className="p-0">
            <ErrorState
              message={query.error instanceof ApiError ? query.error.message : 'Monthly attendance could not be loaded.'}
              onRetry={() => void query.refetch()}
            />
          </CardBody>
        </Card>
      )}
      {data && data.rows.length === 0 && (
        <Card>
          <CardBody>
            <EmptyState
              title="No staff yet"
              description="Staff members appear here once they are added under Teachers & staff."
              icon={<CalendarDays className="size-6" aria-hidden="true" />}
            />
          </CardBody>
        </Card>
      )}

      {data && data.rows.length > 0 && (
        <Card>
          <CardHeader title="All staff" description={daysLine} />
          <CardBody className="p-0">
            {/* A tally per person on phones; the day-by-day grid from tablets up. */}
            <ul className="divide-y divide-ink-200 sm:hidden">
              {data.rows.map((row) => (
                <li key={row.staffId} className="px-4 py-3">
                  <div className="flex items-center justify-between gap-3">
                    <div className="min-w-0">
                      <p className="truncate font-medium text-ink-900">{row.name}</p>
                      {row.designation && <p className="truncate text-xs text-ink-500">{row.designation}</p>}
                    </div>
                    <PercentBadge percentage={row.percentage} />
                  </div>
                  <div className="mt-1.5 flex flex-wrap gap-x-3 gap-y-1 text-xs text-ink-600">
                    {([['PRESENT', row.present], ['LATE', row.late], ['HALF_DAY', row.halfDay], ['ABSENT', row.absent], ['LEAVE', row.leave]] as const)
                      .filter(([, n]) => n > 0)
                      .map(([status, n]) => (
                        <span key={status}>
                          {STATUS_LABELS[status]} {n}
                        </span>
                      ))}
                  </div>
                </li>
              ))}
            </ul>

            <div className="hidden overflow-x-auto sm:block">
              <table className="w-full border-collapse text-xs">
                <thead className="bg-ink-50/80">
                  <tr className="border-b border-ink-200">
                    <th className="sticky left-0 z-10 bg-ink-50 px-3 py-2 text-left text-xs font-semibold uppercase tracking-wide text-ink-500">
                      Staff
                    </th>
                    {data.dates.map((d) => (
                      <th key={d} className="px-1 py-2 text-center font-medium text-ink-500" title={d}>
                        {Number(d.slice(8, 10))}
                      </th>
                    ))}
                    <th className="px-3 py-2 text-right text-xs font-semibold uppercase tracking-wide text-ink-500">%</th>
                  </tr>
                </thead>
                <tbody>
                  {data.rows.map((row) => (
                    <tr key={row.staffId} className="border-b border-ink-100 transition-colors hover:bg-brand-50/40">
                      <td className="sticky left-0 z-10 max-w-44 truncate bg-white px-3 py-1.5 text-ink-900" title={row.designation ?? undefined}>
                        {row.name}
                      </td>
                      {row.days.map((cell) => (
                        <td key={cell.date} className="px-0.5 py-1.5 text-center">
                          <span
                            className={cn(
                              'inline-flex size-6 items-center justify-center rounded font-medium',
                              cell.status ? CELL[cell.status].className : cell.working ? 'text-ink-300' : 'bg-ink-100 text-ink-500',
                            )}
                            title={cell.status ? `${cell.date} — ${STATUS_LABELS[cell.status]}` : cell.working ? `${cell.date} — not marked` : `${cell.date} — not a working day`}
                          >
                            {cell.status ? CELL[cell.status].short : cell.working ? '·' : '—'}
                          </span>
                        </td>
                      ))}
                      <td className="px-3 py-1.5 text-right">
                        <PercentBadge percentage={row.percentage} short />
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          </CardBody>
        </Card>
      )}

      {data && data.rows.length > 0 && (
        <p className="mt-4 text-xs text-ink-500">
          {STATUS_ORDER.map((s) => `${CELL[s].short} ${STATUS_LABELS[s].toLowerCase()}`).join(' · ')} · · unmarked working
          day · — not a working day or a holiday. A half day counts as 0.5; leave is left out of the
          percentage.
        </p>
      )}
    </PageContainer>
  )
}

function PercentBadge({ percentage, short = false }: { percentage: string | null; short?: boolean }) {
  if (percentage == null) return <Badge tone="neutral">{short ? '—' : 'Not marked'}</Badge>
  return <Badge tone={Number(percentage) < 75 ? 'danger' : 'success'}>{percentage}%</Badge>
}
