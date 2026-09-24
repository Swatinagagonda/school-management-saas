import { useQuery } from '@tanstack/react-query'
import { useState, type FormEvent } from 'react'
import { useSearchParams } from 'react-router-dom'
import { fetchAttendance, scopeKey } from '@/api/endpoints/portal'
import { Badge } from '@/components/ui/Badge'
import { Button } from '@/components/ui/Button'
import { Card, CardBody } from '@/components/ui/Card'
import { Input } from '@/components/ui/Input'
import { formatDate } from './format'
import { PortalQuery } from './PortalQuery'
import { usePortalScope } from './usePortalScope'

/**
 * Attendance summary, from the same service the staff screens use.
 *
 * Defaults to "this session so far" (the server's own default). An absence
 * notification links here with `?date=`, which opens that single day.
 * The range rules -- order, maximum length -- are the server's; a range it
 * refuses comes back as a message rather than being second-guessed here.
 */
export function AttendancePage() {
  const scope = usePortalScope()
  const [params] = useSearchParams()
  const linkedDay = params.get('date') ?? ''

  const [range, setRange] = useState({ from: linkedDay, to: linkedDay })
  const [draft, setDraft] = useState(range)

  const query = useQuery({
    queryKey: [...scopeKey(scope), 'attendance', range.from, range.to],
    queryFn: () => fetchAttendance(scope, range.from, range.to),
  })

  function apply(event: FormEvent) {
    event.preventDefault()
    setRange(draft)
  }

  function reset() {
    const session = { from: '', to: '' }
    setDraft(session)
    setRange(session)
  }

  return (
    <div className="space-y-4">
      <Card>
        <CardBody>
          <form onSubmit={apply} className="grid gap-3 sm:grid-cols-[1fr_1fr_auto_auto] sm:items-end">
            <Input
              label="From"
              type="date"
              value={draft.from}
              onChange={(event) => setDraft({ ...draft, from: event.target.value })}
            />
            <Input
              label="To"
              type="date"
              value={draft.to}
              onChange={(event) => setDraft({ ...draft, to: event.target.value })}
            />
            <Button type="submit" variant="secondary">
              Show
            </Button>
            <Button variant="ghost" onClick={reset}>
              This session
            </Button>
          </form>
        </CardBody>
      </Card>

      <PortalQuery query={query} subject="this attendance record">
        {(summary) => (
          <Card>
            <CardBody className="space-y-5">
              <div className="flex flex-wrap items-center gap-3">
                <p className="text-3xl font-semibold text-ink-900">
                  {summary.countedDays > 0 ? `${summary.percentage}%` : '—'}
                </p>
                {summary.belowMinimum && (
                  <Badge tone="warning" withDot>
                    Below the {summary.minimumPercentage}% minimum
                  </Badge>
                )}
                <p className="w-full text-sm text-ink-500">
                  {formatDate(summary.from)} to {formatDate(summary.to)}
                  {summary.countedDays === 0 && ' -- no attendance recorded in this period'}
                </p>
              </div>

              <dl className="grid grid-cols-2 gap-3 sm:grid-cols-5">
                {[
                  ['Present', summary.presentDays],
                  ['Absent', summary.absentDays],
                  ['Late', summary.lateDays],
                  ['Half day', summary.halfDays],
                  ['Excused', summary.excusedDays],
                ].map(([label, value]) => (
                  <div key={label} className="rounded-md bg-ink-50 px-3 py-2">
                    <dt className="text-xs text-ink-500">{label}</dt>
                    <dd className="text-lg font-semibold text-ink-900">{value}</dd>
                  </div>
                ))}
              </dl>
            </CardBody>
          </Card>
        )}
      </PortalQuery>
    </div>
  )
}
