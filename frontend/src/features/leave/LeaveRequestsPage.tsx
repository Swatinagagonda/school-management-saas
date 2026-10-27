import { useQuery } from '@tanstack/react-query'
import { CalendarOff } from 'lucide-react'
import { useState } from 'react'
import { useSearchParams } from 'react-router-dom'
import { fetchLeaveRequests } from '@/api/endpoints/leave'
import type { LeaveStatus, LeaveSummary } from '@/api/types'
import { PageContainer, PageHeader } from '@/components/layout/PageHeader'
import { Card, CardHeader } from '@/components/ui/Card'
import { EmptyState, ErrorState, TableSkeleton } from '@/components/ui/States'
import { cn } from '@/lib/cn'
import { LeaveRow } from './LeaveRow'
import { LeaveDetailDialog, RejectLeaveDialog } from './decisions'
import { PENDING_LEAVE_KEY, useLeaveDecisions } from './hooks'
import { LEAVE_STATUS_LABELS } from './labels'

const FILTERS: LeaveStatus[] = ['REQUESTED', 'APPROVED', 'REJECTED', 'CANCELLED']

/**
 * Every staff leave request, for whoever decides: waiting ones first, with
 * the same Approve and Reject as the dashboard card, and the history behind
 * them. A link from the inbox opens one request (?open=).
 */
export function LeaveRequestsPage() {
  const [params, setParams] = useSearchParams()
  const [status, setStatus] = useState<LeaveStatus>('REQUESTED')
  const [rejecting, setRejecting] = useState<LeaveSummary | null>(null)
  const openId = params.get('open')
  const { approve } = useLeaveDecisions()

  const list = useQuery({
    queryKey: status === 'REQUESTED' ? PENDING_LEAVE_KEY : ['leave', 'requests', status],
    queryFn: () => fetchLeaveRequests(status),
    staleTime: 0,
  })

  function open(id: string | null) {
    setParams(id ? { open: id } : {}, { replace: true })
  }

  return (
    <PageContainer>
      <PageHeader
        title="Leave requests"
        description="Staff ask from their own My leave page. Approving marks the days as Leave in staff attendance."
      />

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
        {list.data && list.data.length === 0 && (
          <EmptyState
            title={status === 'REQUESTED' ? 'No leave requests waiting' : 'Nothing here'}
            description={status === 'REQUESTED' ? 'New requests appear here and on the dashboard.' : undefined}
          />
        )}
        {list.data && list.data.length > 0 && (
          <ul className="divide-y divide-ink-100">
            {list.data.map((row) => (
              <LeaveRow
                key={row.id}
                row={row}
                showStatus={status !== 'REQUESTED'}
                onOpen={() => open(row.id)}
                onApprove={() => approve.mutate(row)}
                onReject={() => setRejecting(row)}
                approving={approve.isPending && approve.variables?.id === row.id}
              />
            ))}
          </ul>
        )}
      </Card>

      {rejecting && <RejectLeaveDialog row={rejecting} onClose={() => setRejecting(null)} />}
      {openId && <LeaveDetailDialog key={openId} id={openId} canDecide onClose={() => open(null)} />}
    </PageContainer>
  )
}
