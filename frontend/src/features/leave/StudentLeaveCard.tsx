import { CalendarOff } from 'lucide-react'
import { useState } from 'react'
import { Link } from 'react-router-dom'
import type { LeaveSummary } from '@/api/types'
import { Badge } from '@/components/ui/Badge'
import { Card, CardHeader } from '@/components/ui/Card'
import { ErrorState } from '@/components/ui/States'
import { LeaveRow } from './LeaveRow'
import { LeaveDetailDialog, RejectLeaveDialog } from './decisions'
import { useLeaveDecisions, usePendingStudentLeave } from './hooks'

const CARD_ROWS = 5

/**
 * The dashboard card for student leave: what a class teacher decides for
 * their own class, or what has come to the principal while a class teacher
 * is away. Shown to a class teacher always (with a short message when
 * nothing waits), and to anyone else only when something waits for them.
 */
export function StudentLeaveCard() {
  const board = usePendingStudentLeave(true)
  const { approve } = useLeaveDecisions()
  const [rejecting, setRejecting] = useState<LeaveSummary | null>(null)
  const [openId, setOpenId] = useState<string | null>(null)

  if (board.isPending) return null
  if (board.isError) {
    return (
      <Card className="min-w-0">
        <ErrorState message="Student leave requests could not be loaded." onRetry={() => void board.refetch()} />
      </Card>
    )
  }
  const { classTeacherOf, requests } = board.data
  if (classTeacherOf.length === 0 && requests.length === 0) return null

  return (
    <Card className="min-w-0" data-testid="student-leave-card">
      <CardHeader
        icon={<CalendarOff className="size-[18px]" aria-hidden="true" />}
        title={
          <span className="flex items-center gap-2">
            Student leave requests
            {requests.length > 0 && ' '}
            {requests.length > 0 && <Badge tone="warning">{requests.length}{' '}<span className="sr-only">waiting</span></Badge>}
          </span>
        }
        description={classTeacherOf.length > 0 ? `Class teacher of ${classTeacherOf.join(', ')}` : undefined}
        action={
          <Link to="/leave/requests?tab=students" aria-label="View all student leave requests" className="text-sm font-medium text-brand-700 hover:text-brand-800">
            View all
          </Link>
        }
      />
      {requests.length === 0 ? (
        <p className="px-5 py-4 text-sm text-ink-600">No leave requests waiting.</p>
      ) : (
        <>
          <ul className="divide-y divide-ink-100" aria-label="Student leave requests waiting">
            {requests.slice(0, CARD_ROWS).map((row) => (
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
          {requests.length > CARD_ROWS && (
            <Link to="/leave/requests?tab=students" className="block border-t border-ink-100 px-5 py-2.5 text-center text-sm font-medium text-brand-700 hover:bg-ink-50">
              {requests.length - CARD_ROWS} more waiting
            </Link>
          )}
        </>
      )}
      {rejecting && <RejectLeaveDialog row={rejecting} onClose={() => setRejecting(null)} />}
      {openId && <LeaveDetailDialog id={openId} kind="STUDENT" canDecide onClose={() => setOpenId(null)} />}
    </Card>
  )
}
