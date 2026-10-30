import { useQuery } from '@tanstack/react-query'
import { CalendarOff } from 'lucide-react'
import { useState } from 'react'
import { useSearchParams } from 'react-router-dom'
import { fetchLeaveRequests, fetchStudentLeaveBoard } from '@/api/endpoints/leave'
import type { LeaveKind, LeaveStatus, LeaveSummary } from '@/api/types'
import { PageContainer, PageHeader } from '@/components/layout/PageHeader'
import { Card, CardHeader } from '@/components/ui/Card'
import { EmptyState, ErrorState, TableSkeleton } from '@/components/ui/States'
import { useAuth } from '@/features/auth/AuthProvider'
import { cn } from '@/lib/cn'
import { LeaveRow } from './LeaveRow'
import { LeaveDetailDialog, RejectLeaveDialog } from './decisions'
import { PENDING_LEAVE_KEY, PENDING_STUDENT_LEAVE_KEY, useLeaveDecisions } from './hooks'
import { LEAVE_STATUS_LABELS } from './labels'

const FILTERS: LeaveStatus[] = ['REQUESTED', 'APPROVED', 'REJECTED', 'CANCELLED']

/**
 * Every leave request this reader decides: staff leave (leave:approve) and
 * student leave (a class teacher's own class, or what came to the principal
 * while a class teacher was away), each with the same Approve and Reject as
 * the dashboard cards, and the history behind them. A link from the inbox
 * opens one request (?open=, with ?tab=students for a child's).
 */
export function LeaveRequestsPage() {
  const { can } = useAuth()
  const decidesStaff = can('leave:approve')
  const [params, setParams] = useSearchParams()
  const kind: LeaveKind = params.get('tab') === 'students' || !decidesStaff ? 'STUDENT' : 'STAFF'
  const [status, setStatus] = useState<LeaveStatus>('REQUESTED')
  const [rejecting, setRejecting] = useState<LeaveSummary | null>(null)
  const openId = params.get('open')
  const { approve } = useLeaveDecisions()

  const list = useQuery({
    queryKey: kind === 'STAFF'
      ? status === 'REQUESTED' ? PENDING_LEAVE_KEY : ['leave', 'requests', status]
      : status === 'REQUESTED' ? PENDING_STUDENT_LEAVE_KEY : ['leave', 'students', status],
    queryFn: async () => (kind === 'STAFF'
      ? fetchLeaveRequests(status)
      : fetchStudentLeaveBoard(status)),
    staleTime: 0,
  })
  const rows: LeaveSummary[] | undefined = list.data === undefined ? undefined
    : Array.isArray(list.data) ? list.data : list.data.requests

  function go(next: { tab?: LeaveKind; open?: string | null }) {
    const tab = next.tab ?? kind
    const query: Record<string, string> = {}
    if (tab === 'STUDENT' && decidesStaff) query.tab = 'students'
    const open = next.open === undefined ? openId : next.open
    if (open) query.open = open
    setParams(query, { replace: true })
  }

  return (
    <PageContainer>
      <PageHeader
        title="Leave requests"
        description={kind === 'STAFF'
          ? 'Staff ask from their own My leave page. Approving marks the days as Leave in staff attendance.'
          : 'Parents ask in the portal. Approving shows the child as Excused on the register.'}
      />

      {decidesStaff && (
        <div role="tablist" aria-label="Whose leave" className="mb-3 flex gap-1 border-b border-ink-200">
          {(['STAFF', 'STUDENT'] as const).map((k) => (
            <button
              key={k}
              type="button"
              role="tab"
              aria-selected={kind === k}
              onClick={() => { setStatus('REQUESTED'); go({ tab: k, open: null }) }}
              className={cn(
                '-mb-px border-b-2 px-4 py-2 text-sm font-medium',
                kind === k ? 'border-brand-600 text-brand-700' : 'border-transparent text-ink-600 hover:text-ink-900',
              )}
            >
              {k === 'STAFF' ? 'Staff' : 'Students'}
            </button>
          ))}
        </div>
      )}

      <div role="group" aria-label="Show" className="mb-4 flex flex-wrap gap-2">
        {FILTERS.map((f) => (
          <button
            key={f}
            type="button"
            aria-pressed={status === f}
            onClick={() => setStatus(f)}
            className={cn(
              'rounded-full border px-3 py-1 text-sm font-medium',
              status === f ? 'border-brand-600 bg-brand-600 text-white' : 'border-ink-200 bg-white text-ink-700 hover:bg-ink-50',
            )}
          >
            {LEAVE_STATUS_LABELS[f]}
          </button>
        ))}
      </div>

      <Card>
        <CardHeader title={LEAVE_STATUS_LABELS[status]} icon={<CalendarOff className="size-[18px]" aria-hidden="true" />} />
        {list.isPending && <TableSkeleton rows={4} columns={3} />}
        {list.isError && <ErrorState message="Leave requests could not be loaded." onRetry={() => void list.refetch()} />}
        {rows && rows.length === 0 && (
          <EmptyState
            title={status === 'REQUESTED' ? 'No leave requests waiting' : 'Nothing here'}
            description={status === 'REQUESTED' ? 'New requests appear here and on the dashboard.' : undefined}
          />
        )}
        {rows && rows.length > 0 && (
          <ul className="divide-y divide-ink-100">
            {rows.map((row) => (
              <LeaveRow
                key={row.id}
                row={row}
                showStatus={status !== 'REQUESTED'}
                onOpen={() => go({ open: row.id })}
                onApprove={() => approve.mutate(row)}
                onReject={() => setRejecting(row)}
                approving={approve.isPending && approve.variables?.id === row.id}
              />
            ))}
          </ul>
        )}
      </Card>

      {rejecting && <RejectLeaveDialog row={rejecting} onClose={() => setRejecting(null)} />}
      {openId && <LeaveDetailDialog key={openId} id={openId} kind={kind} canDecide onClose={() => go({ open: null })} />}
    </PageContainer>
  )
}
