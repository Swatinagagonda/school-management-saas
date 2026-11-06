import { useQuery } from '@tanstack/react-query'
import { CalendarDays } from 'lucide-react'
import { useState } from 'react'
import { ApiError } from '@/api/client'
import { fetchRegister } from '@/api/endpoints/attendance'
import { fetchSections } from '@/api/endpoints/academics'
import type { AttendanceStatus } from '@/api/types'
import { Badge } from '@/components/ui/Badge'
import { Card, CardBody, CardHeader } from '@/components/ui/Card'
import { PageContainer, PageHeader } from '@/components/layout/PageHeader'
import { ExportMenu } from '@/components/data/ExportMenu'
import type { ExportColumn } from '@/lib/tableExport'
import { EmptyState, ErrorState, TableSkeleton } from '@/components/ui/States'
import { fieldStyles } from '@/components/ui/fieldStyles'
import { cn } from '@/lib/cn'
import { STATUS_LABELS, STATUS_ORDER } from './statusLabels'
import { localMonth, localToday, showDate, showMonth } from '@/lib/dates'

/**
 * Short letters, because a month grid has no room for words.
 *
 * The legend below the table carries the meaning, so colour is never the only
 * signal -- the letter is readable regardless of colour vision.
 */
const CELL: Record<AttendanceStatus, { short: string; className: string }> = {
  PRESENT: { short: STATUS_LABELS.PRESENT.short, className: 'bg-success-50 text-success-700' },
  ABSENT: { short: STATUS_LABELS.ABSENT.short, className: 'bg-danger-50 text-danger-700' },
  LATE: { short: STATUS_LABELS.LATE.short, className: 'bg-warning-50 text-warning-700' },
  HALF_DAY: { short: STATUS_LABELS.HALF_DAY.short, className: 'bg-info-50 text-info-700' },
  EXCUSED: { short: STATUS_LABELS.EXCUSED.short, className: 'bg-ink-100 text-ink-600' },
}

/** Spelled out for the phone tally, where the grid's legend is not on screen. */
const LONG = (status: AttendanceStatus) => STATUS_LABELS[status].label

function monthBounds(month: string): { from: string; to: string } {
  // Parsed explicitly rather than by destructuring split(): under
  // noUncheckedIndexedAccess the elements are possibly-undefined, and a
  // silent NaN here would request a nonsensical range from the server.
  const year = Number(month.slice(0, 4))
  const monthIndex = Number(month.slice(5, 7)) - 1

  const from = new Date(Date.UTC(year, monthIndex, 1))
  // Day 0 of the next month is the last day of this one.
  const to = new Date(Date.UTC(year, monthIndex + 1, 0))

  return { from: from.toISOString().slice(0, 10), to: to.toISOString().slice(0, 10) }
}

function currentMonth(): string {
  return localMonth()
}

/** The monthly register: students as rows, days as columns (ATT-6). */
export function AttendanceRegisterPage() {
  const [sectionId, setSectionId] = useState('')
  const [month, setMonth] = useState(currentMonth())

  const { from, to } = monthBounds(month)

  const sectionsQuery = useQuery({
    queryKey: ['academics', 'sections'],
    queryFn: fetchSections,
  })

  const registerQuery = useQuery({
    queryKey: ['attendance', 'register', sectionId, from, to],
    queryFn: () => fetchRegister(sectionId, from, to),
    enabled: Boolean(sectionId),
  })


  const register = registerQuery.data

  return (
    <PageContainer width="wide">
      <PageHeader
        title="Monthly attendance"
        description="Attendance across a month, with each student's percentage."
        action={
          // The month on screen, as Excel or a printout (owner, 2026-11-06).
          <ExportMenu
            disabled={!registerQuery.data || registerQuery.data.rows.length === 0}
            build={async () => {
              const r = registerQuery.data!
              type Row = (typeof r.rows)[number]
              const columns: ExportColumn<Row>[] = [
                { header: 'Roll', value: (row) => row.rollNumber ?? '' },
                { header: 'Student', value: (row) => row.studentName },
                ...r.dates.map((d, i): ExportColumn<Row> => ({
                  header: String(Number(d.slice(8, 10))),
                  value: (row) => {
                    const cell = row.days[i]
                    return cell?.status ? CELL[cell.status].short : cell?.working ? '' : '-'
                  },
                })),
                { header: 'Present', kind: 'number', value: (row) => row.presentDays },
                { header: 'Absent', kind: 'number', value: (row) => row.absentDays },
                { header: 'Late', kind: 'number', value: (row) => row.lateDays },
                { header: '%', value: (row) => (row.countedDays === 0 ? 'Not marked' : row.percentage) },
              ]
              return {
                truncated: false,
                request: {
                  fileName: `monthly-attendance-${r.sectionName.replace(/\W+/g, '-')}-${month}`,
                  title: `Monthly attendance · ${r.sectionName} · ${showMonth(month)}`,
                  subtitle: schoolDaysLine(r.schoolDays, r.rows[0]?.days ?? []),
                  columns,
                  rows: r.rows,
                },
              }
            }}
          />
        }
      />

      <Card className="mb-6">
        <CardBody>
          <div className="grid gap-4 sm:grid-cols-2">
            <div className="space-y-1.5">
              <label htmlFor="section" className="block text-sm font-medium text-ink-700">
                Section
              </label>
              <select
                id="section"
                className={fieldStyles}
                value={sectionId}
                onChange={(e) => setSectionId(e.target.value)}
              >
                <option value="">Choose a section</option>
                {sectionsQuery.data?.map((section) => (
                  <option key={section.id} value={section.id}>
                    {section.displayName}
                  </option>
                ))}
              </select>
            </div>

            <div className="space-y-1.5">
              <label htmlFor="month" className="block text-sm font-medium text-ink-700">
                Month
              </label>
              <input
                id="month"
                type="month"
                className={fieldStyles}
                value={month}
                max={localMonth()}
                onChange={(e) => setMonth(e.target.value)}
              />
            </div>
          </div>
        </CardBody>
      </Card>

      {!sectionId && (
        <Card>
          <CardBody className="p-0">
            <EmptyState
              icon={<CalendarDays className="size-6" aria-hidden="true" />}
              title="Choose a section"
              description="Pick a section and a month to see its register."
            />
          </CardBody>
        </Card>
      )}

      {sectionId && registerQuery.isPending && (
        <Card>
          <CardBody className="p-0">
            <TableSkeleton rows={6} columns={8} />
          </CardBody>
        </Card>
      )}

      {sectionId && registerQuery.isError && (
        <Card>
          <CardBody className="p-0">
            <ErrorState
              message={
                registerQuery.error instanceof ApiError
                  ? registerQuery.error.message
                  : 'An unexpected error occurred.'
              }
              onRetry={() => void registerQuery.refetch()}
            />
          </CardBody>
        </Card>
      )}

      {register && register.rows.length === 0 && (
        <Card>
          <CardBody className="p-0">
            <EmptyState
              icon={<CalendarDays className="size-6" aria-hidden="true" />}
              title="Nobody enrolled"
              description="This section has no students for the current session."
            />
          </CardBody>
        </Card>
      )}

      {register && register.rows.length > 0 && (
        <Card>
          <CardHeader
            title={register.sectionName}
            description={schoolDaysLine(register.schoolDays, register.rows[0]?.days ?? [])}
          />
          <CardBody className="p-0">
            {/* A tally per student on phones.
                The day-by-day grid is the one layout that genuinely does not
                transfer: 31 columns cannot be cards, and horizontally
                scrolling a month on a 360px screen means hunting for a date
                you cannot see. What someone actually wants on a phone is how
                a child is doing, so that is what this shows -- the grid is
                still there from sm up, for the day someone needs to find. */}
            <ul className="divide-y divide-ink-200 sm:hidden">
              {register.rows.map((row) => {
                const tally = row.days.reduce<Partial<Record<AttendanceStatus, number>>>(
                  (counts, cell) =>
                    cell.status
                      ? { ...counts, [cell.status]: (counts[cell.status] ?? 0) + 1 }
                      : counts,
                  {},
                )

                return (
                  <li key={row.studentId} className="px-4 py-3">
                    <div className="flex items-center justify-between gap-3">
                      <p className="min-w-0 truncate font-medium text-ink-900">
                        {row.studentName}
                      </p>
                      <Badge tone={row.countedDays === 0 ? 'neutral' : Number(row.percentage) < 75 ? 'danger' : 'success'}>
                        {row.countedDays === 0 ? 'Not marked' : `${row.percentage}%`}
                      </Badge>
                    </div>

                    <div className="mt-1.5 flex flex-wrap gap-x-3 gap-y-1 text-xs text-ink-600">
                      {(Object.keys(CELL) as AttendanceStatus[])
                        .filter((status) => (tally[status] ?? 0) > 0)
                        .map((status) => (
                          <span key={status}>
                            {LONG(status)} {tally[status]}
                          </span>
                        ))}
                      {row.days.every((cell) => !cell.status) && (
                        <span className="text-ink-500">Not yet marked</span>
                      )}
                    </div>
                  </li>
                )
              })}
            </ul>

            {/* Horizontal scroll rather than wrapping: a month is 31 columns
                and squeezing them would make every cell unreadable. */}
            <div className="hidden overflow-x-auto sm:block">
              <table className="w-full border-collapse text-xs">
                <thead className="bg-ink-50/80">
                  <tr className="border-b border-ink-200">
                    <th className="sticky left-0 z-10 bg-ink-50 px-3 py-2 text-left text-xs font-semibold uppercase tracking-wide text-ink-500">
                      Student
                    </th>
                    {register.dates.map((d) => (
                      <th
                        key={d}
                        className="px-1 py-2 text-center font-medium text-ink-500"
                        title={d}
                      >
                        {Number(d.slice(8, 10))}
                      </th>
                    ))}
                    <th className="px-3 py-2 text-right text-xs font-semibold uppercase tracking-wide text-ink-500 whitespace-nowrap">%</th>
                  </tr>
                </thead>
                <tbody>
                  {register.rows.map((row) => (
                    <tr key={row.studentId} className="border-b border-ink-100 transition-colors hover:bg-brand-50/40">
                      <td className="sticky left-0 z-10 max-w-40 truncate bg-white px-3 py-1.5 text-ink-900">
                        {row.studentName}
                      </td>
                      {row.days.map((cell) => (
                        <td key={cell.date} className="px-0.5 py-1.5 text-center">
                          <span
                            className={cn(
                              'inline-flex size-6 items-center justify-center rounded font-medium',
                              cell.status
                                ? CELL[cell.status].className
                                : cell.working
                                  ? 'text-ink-300'
                                  : 'bg-ink-100 text-ink-500',
                            )}
                            title={
                              cell.holiday
                                ? `${showDate(cell.date)} — holiday`
                                : !cell.working
                                  ? `${cell.date} — non-working day`
                                  : cell.date
                            }
                          >
                            {cell.status ? CELL[cell.status].short : cell.working ? '·' : '—'}
                          </span>
                        </td>
                      ))}
                      <td className="px-3 py-1.5 text-right">
                        <Badge tone={row.countedDays === 0 ? 'neutral' : Number(row.percentage) < 75 ? 'danger' : 'success'}>
                          {row.countedDays === 0 ? '—' : `${row.percentage}%`}
                        </Badge>
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          </CardBody>
        </Card>
      )}

      {register && register.rows.length > 0 && (
        <p className="mt-4 text-xs text-ink-500">
          {STATUS_ORDER.map((s) => `${STATUS_LABELS[s].short} ${STATUS_LABELS[s].label.toLowerCase()}`).join(' · ')}
          {' '}· · unmarked school day · — non-working day. A half day counts as 0.5; excused days are left out of the
          percentage entirely.
        </p>
      )}
    </PageContainer>
  )
}

/**
 * "22 school days this month, 4 so far", "This month has not started yet", or for a past month "22 school
 * days" (owner, 2026-11-06): days still to come are never counted against anyone.
 */
function schoolDaysLine(total: number, cells: { date: string; working: boolean; holiday: boolean }[]): string {
  const today = localToday()
  const days = (n: number) => (n === 1 ? '1 school day' : `${n} school days`)
  if (cells.length > 0 && cells[0]!.date > today) return 'This month has not started yet: nothing to count.'
  if (cells.length > 0 && cells[cells.length - 1]!.date > today) {
    const soFar = cells.filter((c) => c.date <= today && c.working && !c.holiday).length
    return `${days(total)} this month, ${soFar} so far`
  }
  return days(total)
}
