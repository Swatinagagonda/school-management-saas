import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useId, useState } from 'react'
import { useParams } from 'react-router-dom'
import { ApiError } from '@/api/client'
import { askChildLeave, cancelChildLeave, fetchChildLeave, previewChildLeave } from '@/api/endpoints/leave'
import type { LeaveDetail, LeaveType } from '@/api/types'
import { Badge } from '@/components/ui/Badge'
import { Button } from '@/components/ui/Button'
import { Card, CardBody, CardHeader } from '@/components/ui/Card'
import { useConfirm } from '@/components/ui/ConfirmProvider'
import { EmptyState, ErrorState, TableSkeleton } from '@/components/ui/States'
import { useToast } from '@/components/ui/ToastProvider'
import { fieldStyles } from '@/components/ui/fieldStyles'
import { LEAVE_STATUS_LABELS, LEAVE_STATUS_TONES, LEAVE_TYPE_LABELS, leaveDates, leaveDays, leaveLine } from '@/features/leave/labels'
import { localToday } from '@/lib/dates'

/** What a family can ask for: sick (also afterwards, up to 3 days back), a family event, or something else. */
const CHILD_LEAVE_TYPES: LeaveType[] = ['SICK', 'FAMILY', 'OTHER']

/**
 * A parent asking for their child's leave. The class teacher decides; the
 * parent is told in the portal inbox. Whole days only, counted as school days.
 */
export function ChildLeavePage() {
  const { childId = '' } = useParams()
  const queryClient = useQueryClient()
  const toast = useToast()
  const confirm = useConfirm()
  const ids = { type: useId(), from: useId(), to: useId(), reason: useId() }

  const [leaveType, setLeaveType] = useState<LeaveType>('SICK')
  const [fromDate, setFromDate] = useState(localToday())
  const [toDate, setToDate] = useState(localToday())
  const [reason, setReason] = useState('')
  const [error, setError] = useState<string | null>(null)

  const key = ['portal', 'child', childId, 'leave']
  const requests = useQuery({ queryKey: key, queryFn: () => fetchChildLeave(childId) })
  const preview = useQuery({
    queryKey: [...key, 'preview', leaveType, fromDate, toDate],
    queryFn: () => previewChildLeave(childId, { leaveType, fromDate, toDate }),
    enabled: Boolean(fromDate && toDate),
  })

  const ask = useMutation({
    mutationFn: () => askChildLeave(childId, { leaveType, fromDate, toDate, reason: reason.trim() }),
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: key })
      setReason('')
      setError(null)
      toast.success('Leave asked for. The class teacher will decide, and you will be told here.')
    },
    onError: (err) => setError(err instanceof ApiError ? err.message : 'Could not send the request.'),
  })

  const cancel = useMutation({
    mutationFn: (leaveId: string) => cancelChildLeave(childId, leaveId),
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: key })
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
        : 'Days already marked Excused stay as they are; later days go back to the usual register.',
      confirmLabel: waiting ? 'Withdraw' : 'Call off',
      tone: 'danger',
    })
    if (ok) cancel.mutate(request.summary.id)
  }

  const problem = preview.data?.problem ?? null
  const canSend = reason.trim().length > 0 && !problem && !preview.isFetching

  return (
    <div className="space-y-4">
      <Card>
        <CardHeader title="Ask for leave" description="The class teacher decides. Whole school days only." />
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
                {CHILD_LEAVE_TYPES.map((t) => <option key={t} value={t}>{LEAVE_TYPE_LABELS[t]}</option>)}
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

            <div aria-live="polite" className="text-sm sm:col-span-2" data-testid="leave-preview">
              {preview.data && !problem && (
                <p className="text-ink-700">
                  <span className="font-semibold text-ink-900">{leaveDays(preview.data.days)}</span> of school
                  {preview.data.skipped.length > 0 && (
                    <span className="text-ink-600">
                      {' '}({preview.data.skipped.map((s) => `${leaveDates(s.date, s.date)} ${s.why}`).join(', ')} skipped)
                    </span>
                  )}
                </p>
              )}
              {problem && <p className="text-warning-700">{problem}</p>}
            </div>

            <div className="sm:col-span-2">
              <label htmlFor={ids.reason} className="mb-1.5 block text-sm font-medium text-ink-700">
                Reason <span className="font-normal text-ink-500">(only the school staff who decide see it)</span>
              </label>
              <textarea id={ids.reason} rows={3} maxLength={500} className={fieldStyles} value={reason} onChange={(e) => setReason(e.target.value)} />
            </div>

            {error && <p role="alert" className="text-sm text-danger-700 sm:col-span-2">{error}</p>}
            <div className="sm:col-span-2">
              <Button type="submit" disabled={!canSend} isLoading={ask.isPending}>Ask for leave</Button>
            </div>
          </form>
        </CardBody>
      </Card>

      <Card>
        <CardHeader title="Requests" />
        {requests.isPending && <TableSkeleton rows={2} columns={3} />}
        {requests.isError && <ErrorState message="Leave could not be loaded." onRetry={() => void requests.refetch()} />}
        {requests.data && requests.data.length === 0 && <EmptyState title="No leave asked for yet" />}
        {requests.data && requests.data.length > 0 && (
          <ul className="divide-y divide-ink-100">
            {requests.data.map((request) => {
              const r = request.summary
              const lastDay = r.cutShortOn ?? r.toDate
              const canCallOff = r.status === 'REQUESTED' || (r.status === 'APPROVED' && lastDay > localToday())
              return (
                <li key={r.id} className="flex flex-col gap-2 px-4 py-3 sm:flex-row sm:items-start sm:gap-3 sm:px-5">
                  <div className="min-w-0 flex-1">
                    <p className="text-sm font-medium text-ink-900">{leaveLine(r)}</p>
                    <p className="mt-0.5 text-xs text-ink-600">{request.reason}</p>
                    {request.decisionNote && <p className="mt-0.5 text-xs text-danger-700">Not approved: {request.decisionNote}</p>}
                    {r.cutShortOn && <p className="mt-0.5 text-xs text-ink-600">Called off: leave ended on {leaveDates(r.cutShortOn, r.cutShortOn)}</p>}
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
    </div>
  )
}
