import { TriangleAlert } from 'lucide-react'
import type { LeaveSummary } from '@/api/types'
import { Badge } from '@/components/ui/Badge'
import { Button } from '@/components/ui/Button'
import { PersonPhoto } from '@/components/ui/PersonPhoto'
import { LEAVE_STATUS_LABELS, LEAVE_STATUS_TONES, clashLine, leaveLine } from './labels'

/**
 * One request: who, when, how many days and what kind, and on a waiting
 * request the clash line and the two decisions. Never the reason -- that is
 * only in the detail, opened from the name.
 *
 * On a phone the row stacks: name and dates, the clash line, then the two
 * buttons side by side.
 */
export function LeaveRow({ row, onOpen, onApprove, onReject, approving, showStatus = false }: {
  row: LeaveSummary
  onOpen: () => void
  /** Absent when this reader cannot decide. */
  onApprove?: () => void
  onReject?: () => void
  approving?: boolean
  showStatus?: boolean
}) {
  const clash = row.status === 'REQUESTED' ? clashLine(row) : null
  const decidable = row.status === 'REQUESTED' && !row.yours && onApprove && onReject

  return (
    <li className="flex flex-col gap-2.5 px-4 py-3 sm:flex-row sm:items-center sm:gap-3 sm:px-5" data-testid="leave-row">
      <div className="flex min-w-0 flex-1 items-start gap-3">
        <PersonPhoto name={row.name} photoUrl={row.photoUrl} />
        <div className="min-w-0 flex-1">
          <button
            type="button"
            onClick={onOpen}
            className="max-w-full truncate rounded text-left text-sm font-medium text-ink-900 hover:text-brand-700 hover:underline"
            aria-label={`${row.name}: open the request`}
          >
            {row.name}
          </button>
          <p className="text-xs text-ink-600">
            {row.kind === 'STUDENT' && row.designation ? `${row.designation} · ` : ''}
            {leaveLine(row)}
          </p>
          {row.selfRecorded && (
            <p className="mt-0.5 text-xs text-ink-600">Recorded by self: nobody else could approve it</p>
          )}
          {row.rerouted && row.status === 'REQUESTED' && (
            <p className="mt-0.5 text-xs text-ink-600">Class teacher away: sent to you</p>
          )}
          {clash && (
            <p className="mt-0.5 flex items-center gap-1 text-xs font-medium text-warning-700">
              <TriangleAlert className="size-3.5 shrink-0" aria-hidden="true" />
              {clash}
            </p>
          )}
        </div>
        {showStatus && (
          <Badge tone={LEAVE_STATUS_TONES[row.status]} className="shrink-0">{LEAVE_STATUS_LABELS[row.status]}</Badge>
        )}
      </div>
      {decidable && (
        <div className="grid grid-cols-2 gap-2 sm:flex sm:shrink-0">
          <Button size="sm" variant="secondary" onClick={onReject} aria-label={`Reject leave for ${row.name}`}>
            Reject
          </Button>
          <Button size="sm" variant="success" onClick={onApprove} isLoading={approving} aria-label={`Approve leave for ${row.name}`}>
            Approve
          </Button>
        </div>
      )}
      {row.yours && row.status === 'REQUESTED' && (
        <p className="text-xs text-ink-600 sm:shrink-0">Yours: someone else decides</p>
      )}
    </li>
  )
}
