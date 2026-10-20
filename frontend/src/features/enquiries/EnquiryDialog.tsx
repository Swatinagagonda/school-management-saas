import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { CalendarClock, PhoneCall, RotateCcw, UserPlus, XCircle } from 'lucide-react'
import { useState } from 'react'
import { Link } from 'react-router-dom'
import { ApiError } from '@/api/client'
import { changeEnquiryStatus, fetchEnquiry } from '@/api/endpoints/enquiries'
import type { Enquiry, EnquiryStatusRequest } from '@/api/types'
import { Badge } from '@/components/ui/Badge'
import { Button } from '@/components/ui/Button'
import { Modal } from '@/components/ui/Modal'
import { ErrorState, Skeleton } from '@/components/ui/States'
import { useToast } from '@/components/ui/ToastProvider'
import { fieldStyles } from '@/components/ui/fieldStyles'
import { localToday, showDate, showDateTime } from '@/lib/dates'
import { showPhone } from '@/lib/phone'
import { EnquiryFormDialog } from './EnquiryFormDialog'
import {
  childName,
  ENQUIRY_SOURCE_LABELS,
  ENQUIRY_STATUS_LABELS,
  ENQUIRY_STATUS_TONES,
  isOpen,
  parentName,
  RELATIONSHIP_LABELS,
  shortTime,
} from './labels'

/**
 * One enquiry: what the family said, where it has got to, and the next step.
 *
 * <p>Admit opens the normal admission form already filled in from here; the
 * enquiry is marked admitted only when that admission is saved.
 */
export function EnquiryDialog({ enquiryId, canManage, canAdmit, onClose }: {
  enquiryId: string
  canManage: boolean
  /** Also needs student:create: admitting is an admission. */
  canAdmit: boolean
  onClose: () => void
}) {
  const query = useQuery({ queryKey: ['enquiries', 'one', enquiryId], queryFn: () => fetchEnquiry(enquiryId) })
  const [editing, setEditing] = useState(false)

  const e = query.data
  return (
    <>
      <Modal
        open={!editing}
        onClose={onClose}
        size="md"
        title={e ? childName(e) : 'Enquiry'}
        description={e ? `${e.enquiryNumber} · recorded ${showDateTime(e.createdAt)}` : undefined}
        footer={
          <>
            {e && canManage && e.status !== 'ADMITTED' && (
              <Button variant="secondary" onClick={() => setEditing(true)}>Edit details</Button>
            )}
            <Button variant="secondary" onClick={onClose}>Close</Button>
          </>
        }
      >
        {query.isPending && (
          <div className="space-y-3" role="status" aria-label="Loading">
            {[0, 1, 2].map((i) => <Skeleton key={i} className="h-6 w-full" />)}
          </div>
        )}
        {query.isError && <ErrorState message="This enquiry could not be loaded." onRetry={() => void query.refetch()} />}
        {e && <Body enquiry={e} canManage={canManage} canAdmit={canAdmit} />}
      </Modal>
      {e && editing && (
        <EnquiryFormDialog open enquiry={e} onClose={() => setEditing(false)} />
      )}
    </>
  )
}

function Body({ enquiry: e, canManage, canAdmit }: { enquiry: Enquiry; canManage: boolean; canAdmit: boolean }) {
  return (
    <div className="space-y-5">
      <div className="flex flex-wrap items-center gap-2">
        <Badge tone={ENQUIRY_STATUS_TONES[e.status]}>{ENQUIRY_STATUS_LABELS[e.status]}</Badge>
        {e.status === 'VISIT_BOOKED' && e.visitOn && (
          <span className="text-sm text-ink-700">
            Visit on {showDate(e.visitOn)}{e.visitTime ? ` at ${shortTime(e.visitTime)}` : ''}
          </span>
        )}
        {e.status === 'CLOSED' && e.closedReason && (
          <span className="text-sm text-ink-700">{e.closedReason}</span>
        )}
        {e.status === 'ADMITTED' && e.studentId && (
          <Link to={`/students/${e.studentId}`} className="text-sm font-medium text-brand-700 hover:text-brand-800">
            Admitted as {e.studentAdmissionNumber}
          </Link>
        )}
      </div>

      <dl className="grid gap-x-6 gap-y-3 text-sm sm:grid-cols-2">
        <Item label="Child" value={childName(e)} />
        <Item label="Class wanted" value={e.className ?? 'Not decided'} />
        <Item label="Date of birth" value={e.dateOfBirth ? showDate(e.dateOfBirth) : 'Not given'} />
        <Item label="Gender" value={e.gender ? e.gender.charAt(0) + e.gender.slice(1).toLowerCase() : 'Not given'} />
        <Item label={RELATIONSHIP_LABELS[e.relationship]} value={parentName(e)} />
        <div>
          <dt className="text-ink-500">Phone</dt>
          <dd><a href={`tel:${e.phone}`} className="font-medium text-brand-700 hover:text-brand-800">{showPhone(e.phone)}</a></dd>
        </div>
        {e.email && <Item label="Email" value={e.email} />}
        <Item label="How they heard of us" value={ENQUIRY_SOURCE_LABELS[e.source]} />
        {e.notes && (
          <div className="sm:col-span-2">
            <dt className="text-ink-500">Notes</dt>
            <dd className="whitespace-pre-line text-ink-900">{e.notes}</dd>
          </div>
        )}
      </dl>

      {canManage && e.status !== 'ADMITTED' && <Actions enquiry={e} canAdmit={canAdmit} />}
    </div>
  )
}

function Item({ label, value }: { label: string; value: string }) {
  return (
    <div>
      <dt className="text-ink-500">{label}</dt>
      <dd className="font-medium text-ink-900">{value}</dd>
    </div>
  )
}

/** The next steps from where the enquiry is now. */
function Actions({ enquiry: e, canAdmit }: { enquiry: Enquiry; canAdmit: boolean }) {
  const queryClient = useQueryClient()
  const toast = useToast()
  const [step, setStep] = useState<'visit' | 'close' | null>(null)
  const [visitOn, setVisitOn] = useState(e.visitOn ?? localToday())
  const [visitTime, setVisitTime] = useState(shortTime(e.visitTime))
  const [reason, setReason] = useState('')
  const [error, setError] = useState<string | null>(null)

  const move = useMutation({
    mutationFn: (request: EnquiryStatusRequest) => changeEnquiryStatus(e.id, request),
    onSuccess: (saved) => {
      void queryClient.invalidateQueries({ queryKey: ['enquiries'] })
      toast.success(`Enquiry is now ${ENQUIRY_STATUS_LABELS[saved.status]}.`)
      setStep(null)
      setReason('')
      setError(null)
    },
    onError: (err) => setError(err instanceof ApiError ? err.message : 'Could not change the enquiry.'),
  })

  if (e.status === 'CLOSED') {
    return (
      <div className="border-t border-ink-100 pt-4">
        <Button variant="secondary" leftIcon={<RotateCcw className="size-4" />} isLoading={move.isPending}
          onClick={() => move.mutate({ status: 'NEW' })}>
          Reopen
        </Button>
        {error && <p role="alert" className="mt-2 text-sm text-danger-700">{error}</p>}
      </div>
    )
  }

  return (
    <div className="space-y-4 border-t border-ink-100 pt-4">
      <div className="flex flex-wrap gap-2">
        {canAdmit && isOpen(e.status) && (
          <Link
            to={`/students/new?enquiry=${e.id}`}
            className="inline-flex h-10 items-center gap-2 rounded-lg bg-brand-600 px-4 text-sm font-semibold text-white shadow-sm hover:bg-brand-700"
          >
            <UserPlus className="size-4" aria-hidden="true" />
            Admit
          </Link>
        )}
        {e.status !== 'CONTACTED' && (
          <Button variant="secondary" leftIcon={<PhoneCall className="size-4" />} isLoading={move.isPending && step === null}
            onClick={() => { setError(null); move.mutate({ status: 'CONTACTED' }) }}>
            Mark contacted
          </Button>
        )}
        <Button variant="secondary" leftIcon={<CalendarClock className="size-4" />}
          aria-expanded={step === 'visit'} onClick={() => setStep(step === 'visit' ? null : 'visit')}>
          {e.status === 'VISIT_BOOKED' ? 'Change visit' : 'Book a visit'}
        </Button>
        <Button variant="secondary" leftIcon={<XCircle className="size-4" />}
          aria-expanded={step === 'close'} onClick={() => setStep(step === 'close' ? null : 'close')}>
          Close enquiry
        </Button>
      </div>

      {step === 'visit' && (
        <form
          className="flex flex-wrap items-end gap-3"
          onSubmit={(ev) => {
            ev.preventDefault()
            setError(null)
            move.mutate({ status: 'VISIT_BOOKED', visitOn, visitTime: visitTime || undefined })
          }}
        >
          <div>
            <label htmlFor="enq-visit-on" className="mb-1 block text-sm font-medium text-ink-700">Day of the visit</label>
            <input id="enq-visit-on" type="date" required min={localToday()} className={fieldStyles} value={visitOn}
              onChange={(ev) => setVisitOn(ev.target.value)} />
          </div>
          <div>
            <label htmlFor="enq-visit-time" className="mb-1 block text-sm font-medium text-ink-700">Time (optional)</label>
            <input id="enq-visit-time" type="time" className={fieldStyles} value={visitTime}
              onChange={(ev) => setVisitTime(ev.target.value)} />
          </div>
          <Button type="submit" isLoading={move.isPending}>Book visit</Button>
        </form>
      )}

      {step === 'close' && (
        <form
          className="flex flex-wrap items-end gap-3"
          onSubmit={(ev) => {
            ev.preventDefault()
            setError(null)
            move.mutate({ status: 'CLOSED', reason: reason.trim() })
          }}
        >
          <div className="min-w-0 flex-1">
            <label htmlFor="enq-close-reason" className="mb-1 block text-sm font-medium text-ink-700">Why is it being closed?</label>
            <input id="enq-close-reason" required maxLength={255} className={fieldStyles} value={reason}
              placeholder="For example: chose another school" onChange={(ev) => setReason(ev.target.value)} />
          </div>
          <Button type="submit" variant="danger" isLoading={move.isPending} disabled={!reason.trim()}>Close enquiry</Button>
        </form>
      )}

      {error && <p role="alert" className="text-sm text-danger-700">{error}</p>}
    </div>
  )
}
