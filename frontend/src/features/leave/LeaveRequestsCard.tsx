import { CalendarOff } from 'lucide-react'
import { useState } from 'react'
import { Link } from 'react-router-dom'
import type { LeaveSummary } from '@/api/types'
import { Badge } from '@/components/ui/Badge'
import { Card, CardHeader } from '@/components/ui/Card'
import { ErrorState } from '@/components/ui/States'
import { LeaveRow } from './LeaveRow'
import { LeaveDetailDialog, RejectLeaveDialog } from './decisions'
import { useLeaveDecisions, usePendingLeave } from './hooks'

/** Rows on the card before "View all" takes over. */
const CARD_ROWS = 5

/**
 * The dashboard's leave card, for whoever decides (leave:approve): each
 * waiting request with Approve and Reject on its row. A decided row goes at
 * once, and the count here and in the menu goes down with it.
 */
export function LeaveRequestsCard() {
  const pending = usePendingLeave(true)
  const { approve } = useLeaveDecisions()
  const [rejecting, setRejecting] = useState<LeaveSummary | null>(null)
  const [openId, setOpenId] = useState<string | null>(null)
  const rows = pending.data ?? []
  const waiting = rows.filter((r) => !r.yours).length

  return (
    <Card className="min-w-0" data-testid="leave-card">
      <CardHeader
        icon={<CalendarOff className="size-[18px]" aria-hidden="true" />}
        title={
          <span className="flex items-center gap-2">
            Leave requests
            {waiting > 0 && ' '}
            {waiting > 0 && <Badge tone="warning">{waiting}{' '}<span className="sr-only">waiting</span></Badge>}
          </span>
        }
        action={
          <Link to="/leave/requests" aria-label="View all leave requests" className="text-sm font-medium text-brand-700 hover:text-brand-800">
            View all
          </Link>
        }
      />
      {pending.isPending ? (
        <p className="px-5 py-4 text-sm text-ink-600">Loading…</p>
      ) : pending.isError ? (
        <ErrorState message="Leave requests could not be loaded." onRetry={() => void pending.refetch()} />
      ) : rows.length === 0 ? (
        <p className="px-5 py-4 text-sm text-ink-600">No leave requests waiting.</p>
      ) : (
        <>
          <ul className="divide-y divide-ink-100" aria-label="Leave requests waiting">
            {rows.slice(0, CARD_ROWS).map((row) => (
              <LeaveRow
                key={row.id}
                row={row}
                onOpen={() => setOpenId(row.id)}
                onApprove={() => approve.mutate(row)}
                onReject={() => setRejecting(row)}
                approving={approve.isPending && approve.variables?.id === row.id}
              />
            ))}
          </ul>
          {rows.length > CARD_ROWS && (
            <Link to="/leave/requests" className="block border-t border-ink-100 px-5 py-2.5 text-center text-sm font-medium text-brand-700 hover:bg-ink-50">
              {rows.length - CARD_ROWS} more waiting
            </Link>
          )}
        </>
      )}
      {rejecting && <RejectLeaveDialog row={rejecting} onClose={() => setRejecting(null)} />}
      {openId && <LeaveDetailDialog id={openId} canDecide onClose={() => setOpenId(null)} />}
    </Card>
  )
}
