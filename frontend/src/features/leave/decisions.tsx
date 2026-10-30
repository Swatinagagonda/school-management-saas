import { useQuery } from '@tanstack/react-query'
import { TriangleAlert } from 'lucide-react'
import { useId, useState } from 'react'
import type { LeaveKind, LeaveSummary } from '@/api/types'
import { Badge } from '@/components/ui/Badge'
import { Button } from '@/components/ui/Button'
import { Modal } from '@/components/ui/Modal'
import { PersonPhoto } from '@/components/ui/PersonPhoto'
import { fieldStyles } from '@/components/ui/fieldStyles'
import { showDateTime } from '@/lib/dates'
import { LEAVE_STATUS_LABELS, LEAVE_STATUS_TONES, clashLine, leaveLine } from './labels'
import { errorText, fetchLeaveDetail, useLeaveDecisions } from './hooks'

/** Asks for the short reason a rejection needs, which the person who asked will see. */
export function RejectLeaveDialog({ row, onClose }: { row: LeaveSummary; onClose: () => void }) {
  const { reject } = useLeaveDecisions()
  const [reason, setReason] = useState('')
  const [error, setError] = useState<string | null>(null)
  const id = useId()

  return (
    <Modal
      open
      onClose={onClose}
      title={`Reject leave for ${row.name}?`}
      description={leaveLine(row)}
      footer={
        <>
          <Button variant="secondary" onClick={onClose}>Keep waiting</Button>
          <Button
            variant="danger"
            disabled={!reason.trim()}
            isLoading={reject.isPending}
            onClick={() =>
              reject.mutate(
                { row, reason: reason.trim() },
                { onSuccess: onClose, onError: (err) => setError(errorText(err, 'Could not reject the leave.')) },
              )
            }
          >
            Reject
          </Button>
        </>
      }
    >
      <label htmlFor={id} className="block text-sm font-medium text-ink-700">
        Reason <span className="font-normal text-ink-500">({row.kind === 'STUDENT' ? 'the family will see this' : 'they will see this'})</span>
      </label>
      <textarea
        id={id}
        rows={3}
        maxLength={255}
        required
        className={`${fieldStyles} mt-1.5`}
        placeholder="For example: exams that week; please ask for another date"
        value={reason}
        onChange={(e) => setReason(e.target.value)}
      />
      {error && <p role="alert" className="mt-2 text-sm text-danger-700">{error}</p>}
    </Modal>
  )
}

/**
 * One request in full, reason included: the only place a reason is shown to
 * the person deciding. The decision buttons are here too.
 */
export function LeaveDetailDialog({ id, kind = 'STAFF', canDecide, onClose }: {
  id: string
  kind?: LeaveKind
  canDecide: boolean
  onClose: () => void
}) {
  const detail = useQuery({ queryKey: ['leave', 'detail', kind, id], queryFn: () => fetchLeaveDetail(kind, id) })
  const { approve } = useLeaveDecisions()
  const [rejecting, setRejecting] = useState(false)
  const row = detail.data?.summary
  const decidable = canDecide && row?.status === 'REQUESTED' && !row.yours
  const clash = row ? clashLine(row) : null

  if (rejecting && row) {
    return <RejectLeaveDialog row={row} onClose={onClose} />
  }
  return (
    <Modal
      open
      onClose={onClose}
      size="md"
      title={row ? `Leave for ${row.name}` : 'Leave request'}
      description={row ? leaveLine(row) : undefined}
      footer={
        decidable && row ? (
          <>
            <Button variant="secondary" onClick={() => setRejecting(true)}>Reject</Button>
            <Button
              variant="success"
              isLoading={approve.isPending}
              onClick={() => approve.mutate(row, { onSuccess: onClose })}
            >
              Approve
            </Button>
          </>
        ) : undefined
      }
    >
      {detail.isPending && <p className="py-6 text-center text-sm text-ink-500">Loading…</p>}
      {detail.isError && <p role="alert" className="text-sm text-danger-700">The request could not be loaded.</p>}
      {row && detail.data && (
        <div className="space-y-4">
          <div className="flex items-center gap-3">
            <PersonPhoto name={row.name} photoUrl={row.photoUrl} size="lg" />
            <div className="min-w-0 flex-1 text-sm">
              <p className="truncate text-ink-600">{row.designation}</p>
              <Badge tone={LEAVE_STATUS_TONES[row.status]} className="mt-1">{LEAVE_STATUS_LABELS[row.status]}</Badge>
            </div>
          </div>
          {row.rerouted && row.status === 'REQUESTED' && (
            <p className="text-sm text-ink-700">The class teacher is away, so this has come to you.</p>
          )}
          {clash && row.status === 'REQUESTED' && (
            <p className="flex items-start gap-2 rounded-lg bg-warning-50 px-3 py-2 text-sm text-warning-700">
              <TriangleAlert className="mt-0.5 size-4 shrink-0" aria-hidden="true" />
              {clash}
            </p>
          )}
          <section aria-label="Reason">
            <h3 className="text-xs font-medium uppercase tracking-wide text-ink-600">Reason</h3>
            <p className="mt-1 whitespace-pre-line text-sm text-ink-900">{detail.data.reason}</p>
          </section>
          {detail.data.decisionNote && (
            <section aria-label="Why it was not approved">
              <h3 className="text-xs font-medium uppercase tracking-wide text-ink-600">Why it was not approved</h3>
              <p className="mt-1 text-sm text-ink-900">{detail.data.decisionNote}</p>
            </section>
          )}
          <p className="text-xs text-ink-600">
            Asked {showDateTime(row.requestedAt)}
            {detail.data.decidedBy && ` · decided by ${detail.data.decidedBy}, ${showDateTime(detail.data.decidedAt)}`}
          </p>
          {row.yours && row.status === 'REQUESTED' && (
            <p className="text-sm text-ink-600">This is your own leave: someone else decides on it.</p>
          )}
        </div>
      )}
    </Modal>
  )
}
