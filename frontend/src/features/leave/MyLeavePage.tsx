import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { CalendarOff, CalendarPlus } from 'lucide-react'
import { useId, useState } from 'react'
import { Link } from 'react-router-dom'
import { ApiError } from '@/api/client'
import { askLeave, cancelLeave, fetchMyLeave, previewLeave } from '@/api/endpoints/leave'
import type { LeaveDetail, LeaveType } from '@/api/types'
import { PageContainer, PageHeader } from '@/components/layout/PageHeader'
import { Badge } from '@/components/ui/Badge'
import { Button } from '@/components/ui/Button'
import { Card, CardBody, CardHeader } from '@/components/ui/Card'
import { useConfirm } from '@/components/ui/ConfirmProvider'
import { EmptyState, ErrorState, TableSkeleton } from '@/components/ui/States'
import { useToast } from '@/components/ui/ToastProvider'
import { fieldStyles } from '@/components/ui/fieldStyles'
import { useAuth } from '@/features/auth/AuthProvider'
import { localToday } from '@/lib/dates'
import {
  LEAVE_STATUS_LABELS,
  LEAVE_STATUS_TONES,
  LEAVE_TYPE_LABELS,
  STAFF_LEAVE_TYPES,
  leaveDates,
  leaveDays,
  leaveLine,
} from './labels'

/**
 * Your own leave: ask for it, see what was decided, and withdraw or call it
 * off. The working days are counted as you pick the dates, skipping weekly
 * offs and holidays, so you see what you are asking for before you send it.
 */
export function MyLeavePage() {
  const { user, can } = useAuth()
  // An office-only login has no staff record, so no leave of its own (the menu hides this page for it).
  if (user && user.staffMember === false) {
    return (
      <PageContainer>
        <PageHeader title="My leave" />
        <Card>
          <EmptyState
            title="This login is an office account"
            description="It is not linked to a staff record, so there is no leave of your own to ask for here. Staff ask from their own login."
            action={can('leave:approve') ? <Link to="/leave/requests" className="text-sm font-medium text-brand-700 hover:text-brand-800">Open leave requests</Link> : undefined}
          />
        </Card>
      </PageContainer>
    )
  }
  return <MyLeave />
}

function MyLeave() {
  const queryClient = useQueryClient()
  const toast = useToast()
  const confirm = useConfirm()
  const ids = { type: useId(), from: useId(), to: useId(), half: useId(), reason: useId() }

  const [leaveType, setLeaveType] = useState<LeaveType>('CASUAL')
  const [fromDate, setFromDate] = useState(localToday())
  const [toDate, setToDate] = useState(localToday())
  const [halfDay, setHalfDay] = useState(false)
  const [reason, setReason] = useState('')
  const [error, setError] = useState<string | null>(null)

  const mine = useQuery({ queryKey: ['leave', 'mine'], queryFn: fetchMyLeave })
  const datesSet = Boolean(fromDate && toDate)
  const single = fromDate === toDate
  const preview = useQuery({
    queryKey: ['leave', 'preview', leaveType, fromDate, toDate, single && halfDay],
    queryFn: () => previewLeave({ leaveType, fromDate, toDate, halfDay: single && halfDay }),
    enabled: datesSet,
  })

  const ask = useMutation({
    mutationFn: () => askLeave({ leaveType, fromDate, toDate, halfDay: single && halfDay, reason: reason.trim() }),
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: ['leave'] })
      setReason('')
      setHalfDay(false)
      setError(null)
      toast.success(direct ? 'Leave recorded.' : 'Leave asked for. You will be told when it is decided.')
    },
    onError: (err) => setError(err instanceof ApiError ? err.message : 'Could not send the request.'),
  })

  const cancel = useMutation({
    mutationFn: (id: string) => cancelLeave(id),
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: ['leave'] })
      toast.success('Done.')
    },
    onError: (err) => toast.error(err instanceof ApiError ? err.message : 'Could not change the request.'),
  })

  async function callOff(request: LeaveDetail) {
    const waiting = request.summary.status === 'REQUESTED'
    const ok = await confirm({
      title: waiting ? 'Withdraw this request?' : 'Call off this leave?',
      description: waiting
        ? leaveLine(request.summary)
        : 'Days not yet taken are given back and no longer show as leave. Whoever approved it is told.',
      confirmLabel: waiting ? 'Withdraw' : 'Call off',
      tone: 'danger',
    })
    if (ok) cancel.mutate(request.summary.id)
  }

  const problem = preview.data?.problem ?? null
  // Nobody else in the school could approve it, so sending records it now.
  const direct = preview.data?.recordedDirectly === true
  const canSend = datesSet && reason.trim().length > 0 && !problem && !preview.isFetching

  return (
    <PageContainer>
      <PageHeader title="My leave" description="Ask for leave here. The principal decides, and you are told in your inbox." />

      <div className="grid items-start gap-4 lg:grid-cols-3">
        <Card className="min-w-0 lg:col-span-2">
          <CardHeader title="Ask for leave" icon={<CalendarPlus className="size-[18px]" aria-hidden="true" />} />
          <CardBody>
            <form
              className="grid gap-4 sm:grid-cols-2"
              onSubmit={(e) => {
                e.preventDefault()
                if (canSend) ask.mutate()
              }}
            >
              <div className="sm:col-span-2">
                <label htmlFor={ids.type} className="mb-1.5 block text-sm font-medium text-ink-700">Type</label>
                <select id={ids.type} className={fieldStyles} value={leaveType} onChange={(e) => setLeaveType(e.target.value as LeaveType)}>
                  {STAFF_LEAVE_TYPES.map((t) => <option key={t} value={t}>{LEAVE_TYPE_LABELS[t]}</option>)}
                </select>
              </div>
              <div>
                <label htmlFor={ids.from} className="mb-1.5 block text-sm font-medium text-ink-700">From</label>
                <input
                  id={ids.from}
                  type="date"
                  className={fieldStyles}
                  value={fromDate}
                  onChange={(e) => {
                    setFromDate(e.target.value)
                    if (!toDate || e.target.value > toDate) setToDate(e.target.value)
                  }}
                />
              </div>
              <div>
                <label htmlFor={ids.to} className="mb-1.5 block text-sm font-medium text-ink-700">To</label>
                <input id={ids.to} type="date" className={fieldStyles} value={toDate} min={fromDate} onChange={(e) => setToDate(e.target.value)} />
              </div>
              {single && (
                <label htmlFor={ids.half} className="flex items-center gap-2 text-sm text-ink-700 sm:col-span-2">
                  <input id={ids.half} type="checkbox" className="size-4 rounded border-ink-300" checked={halfDay} onChange={(e) => setHalfDay(e.target.checked)} />
                  Half day
                </label>
              )}

              {/* The count, as the dates are picked. */}
              <div aria-live="polite" className="text-sm sm:col-span-2" data-testid="leave-preview">
                {preview.data && !problem && (
                  <p className="text-ink-700">
                    <span className="font-semibold text-ink-900">{leaveDays(preview.data.days, single && halfDay)}</span>{' '}
                    of leave
                    {preview.data.skipped.length > 0 && (
                      <span className="text-ink-600">
                        {' '}({preview.data.skipped.map((s) => `${leaveDates(s.date, s.date)} ${s.why}`).join(', ')} skipped)
                      </span>
                    )}
                  </p>
                )}
                {problem && <p className="text-warning-700">{problem}</p>}
                {direct && !problem && (
                  <p className="mt-1 text-ink-600">Nobody else approves leave in this school, so this will be recorded straight away.</p>
                )}
              </div>

              <div className="sm:col-span-2">
                <label htmlFor={ids.reason} className="mb-1.5 block text-sm font-medium text-ink-700">
                  Reason <span className="font-normal text-ink-500">(only you and whoever decides see it)</span>
                </label>
                <textarea id={ids.reason} rows={3} maxLength={500} className={fieldStyles} value={reason} onChange={(e) => setReason(e.target.value)} />
              </div>

              {error && <p role="alert" className="text-sm text-danger-700 sm:col-span-2">{error}</p>}
              <div className="sm:col-span-2">
                <Button type="submit" disabled={!canSend} isLoading={ask.isPending}>{direct ? 'Record leave' : 'Ask for leave'}</Button>
              </div>
            </form>
          </CardBody>
        </Card>

        <Card className="min-w-0">
          <CardHeader title={mine.data ? `Taken in ${mine.data.yearLabel}` : 'Taken this year'} icon={<CalendarOff className="size-[18px]" aria-hidden="true" />} />
          <CardBody>
            {mine.data && mine.data.taken.length === 0 && <p className="text-sm text-ink-600">No approved leave yet.</p>}
            {mine.data && mine.data.taken.length > 0 && (
              <dl className="grid grid-cols-2 gap-2">
                {mine.data.taken.map((t) => (
                  <div key={t.leaveType} className="rounded-lg bg-ink-50 px-3 py-2">
                    <dt className="text-xs text-ink-600">{LEAVE_TYPE_LABELS[t.leaveType]}</dt>
                    <dd className="text-sm font-semibold text-ink-900">{leaveDays(t.days)}</dd>
                  </div>
                ))}
              </dl>
            )}
          </CardBody>
        </Card>
      </div>

      <Card className="mt-4">
        <CardHeader title="Your requests" />
        {mine.isPending && <TableSkeleton rows={3} columns={3} />}
        {mine.isError && <ErrorState message="Your leave could not be loaded." onRetry={() => void mine.refetch()} />}
        {mine.data && mine.data.requests.length === 0 && <EmptyState title="No leave asked for yet" />}
        {mine.data && mine.data.requests.length > 0 && (
          <ul className="divide-y divide-ink-100">
            {mine.data.requests.map((request) => {
              const r = request.summary
              const today = localToday()
              const lastDay = r.cutShortOn ?? r.toDate
              const canCallOff = r.status === 'REQUESTED' || (r.status === 'APPROVED' && lastDay > today)
              return (
                <li key={r.id} className="flex flex-col gap-2 px-4 py-3 sm:flex-row sm:items-start sm:gap-3 sm:px-5">
                  <div className="min-w-0 flex-1">
                    <p className="text-sm font-medium text-ink-900">{leaveLine(r)}</p>
                    <p className="mt-0.5 text-xs text-ink-600">{request.reason}</p>
                    {request.decisionNote && <p className="mt-0.5 text-xs text-danger-700">Not approved: {request.decisionNote}</p>}
                    {r.cutShortOn && <p className="mt-0.5 text-xs text-ink-600">Called off: leave ended on {leaveDates(r.cutShortOn, r.cutShortOn)}</p>}
                    {r.selfRecorded && <p className="mt-0.5 text-xs text-ink-600">Recorded by you: nobody else approves leave in this school</p>}
                  </div>
                  <div className="flex shrink-0 items-center gap-2">
                    <Badge tone={LEAVE_STATUS_TONES[r.status]}>{LEAVE_STATUS_LABELS[r.status]}</Badge>
                    {canCallOff && (
                      <Button size="sm" variant="secondary" onClick={() => void callOff(request)}>
                        {r.status === 'REQUESTED' ? 'Withdraw' : 'Call off'}
                      </Button>
                    )}
                  </div>
                </li>
              )
            })}
          </ul>
        )}
      </Card>
    </PageContainer>
  )
}
