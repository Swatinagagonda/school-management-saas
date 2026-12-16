import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useId, useState } from 'react'
import { ApiError } from '@/api/client'
import { addCandidate, updateCandidate, type Candidate, type CandidateDetail } from '@/api/endpoints/hiring'
import { fetchCampuses } from '@/api/endpoints/schoolAdmin'
import type { StaffType } from '@/api/types'
import { Alert } from '@/components/ui/Alert'
import { Button } from '@/components/ui/Button'
import { Modal } from '@/components/ui/Modal'
import { fieldStyles } from '@/components/ui/fieldStyles'
import { cn } from '@/lib/cn'
import { errorText } from '@/features/students/useStudentPdfs'

export const STAFF_TYPES: { value: StaffType; label: string }[] = [
  { value: 'TEACHING', label: 'Teaching' },
  { value: 'NON_TEACHING', label: 'Non-teaching' },
  { value: 'ADMIN', label: 'Office and admin' },
]

/** The message when someone else changed the candidate first (409). */
export const CONFLICT = 'Someone else changed this candidate. Reload to see their changes.'

export function conflictOr(err: unknown, fallback: string): string {
  return err instanceof ApiError && err.status === 409 ? CONFLICT : errorText(err, fallback)
}

function today(): string {
  const d = new Date()
  return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`
}

/**
 * Add a candidate, or change one (owner, 2026-12-15, step H1). A change carries the version seen; if someone changed
 * the candidate since, nothing is saved and the person is asked to reload. Never an Aadhaar number.
 */
export function CandidateFormDialog({ open, onClose, editing, onSaved }: {
  open: boolean
  onClose: () => void
  editing?: Candidate
  onSaved: (saved: CandidateDetail) => void
}) {
  const queryClient = useQueryClient()
  const ids = { first: useId(), last: useId(), phone: useId(), email: useId(), post: useId(), type: useId(), on: useId(), campus: useId(), notes: useId() }
  const [form, setForm] = useState(() => ({
    firstName: editing?.firstName ?? '',
    lastName: editing?.lastName ?? '',
    phone: editing?.phone ?? '',
    email: editing?.email ?? '',
    appliedFor: editing?.appliedFor ?? '',
    staffType: (editing?.staffType ?? 'TEACHING') as StaffType,
    appliedOn: editing?.appliedOn ?? today(),
    campusId: editing?.campusId ?? '',
    notes: editing?.notes ?? '',
  }))
  const [error, setError] = useState<string | null>(null)
  const campuses = useQuery({ queryKey: ['campuses'], queryFn: fetchCampuses, enabled: open })
  const set = (key: keyof typeof form) => (e: { target: { value: string } }) => setForm((f) => ({ ...f, [key]: e.target.value }))

  const save = useMutation({
    mutationFn: () => {
      const body = {
        firstName: form.firstName.trim(), lastName: form.lastName.trim(), phone: form.phone.trim(),
        email: form.email.trim() || undefined, appliedFor: form.appliedFor.trim(), staffType: form.staffType,
        appliedOn: form.appliedOn, campusId: form.campusId || undefined, notes: form.notes.trim() || undefined,
      }
      return editing ? updateCandidate(editing.id, { ...body, version: editing.version }) : addCandidate(body)
    },
    onSuccess: (saved) => {
      void queryClient.invalidateQueries({ queryKey: ['hiring'] })
      onSaved(saved)
    },
    onError: (err) => setError(conflictOr(err, 'The candidate could not be saved.')),
  })
  const ready = form.firstName.trim() && form.lastName.trim() && form.phone.trim() && form.appliedFor.trim() && form.appliedOn

  return (
    <Modal open={open} onClose={onClose} size="md" title={editing ? `Change ${editing.fullName}` : 'Add a candidate'}
      footer={(
        <>
          <Button variant="secondary" onClick={onClose}>Cancel</Button>
          <Button disabled={!ready} isLoading={save.isPending} onClick={() => { setError(null); save.mutate() }}>
            {editing ? 'Save changes' : 'Add candidate'}
          </Button>
        </>
      )}>
      <div className="space-y-3">
        {error && <Alert tone={error === CONFLICT ? 'warning' : 'danger'}>{error}</Alert>}
        <div className="grid gap-3 sm:grid-cols-2">
          <label htmlFor={ids.first} className="text-sm font-medium text-ink-800">First name
            <input id={ids.first} value={form.firstName} maxLength={80} onChange={set('firstName')} className={cn(fieldStyles, 'mt-1')} />
          </label>
          <label htmlFor={ids.last} className="text-sm font-medium text-ink-800">Last name
            <input id={ids.last} value={form.lastName} maxLength={80} onChange={set('lastName')} className={cn(fieldStyles, 'mt-1')} />
          </label>
          <label htmlFor={ids.phone} className="text-sm font-medium text-ink-800">Phone
            <input id={ids.phone} value={form.phone} maxLength={30} inputMode="tel" onChange={set('phone')} className={cn(fieldStyles, 'mt-1')} />
          </label>
          <label htmlFor={ids.email} className="text-sm font-medium text-ink-800">Email (if any)
            <input id={ids.email} type="email" value={form.email} maxLength={255} onChange={set('email')} className={cn(fieldStyles, 'mt-1')} />
          </label>
          <label htmlFor={ids.post} className="text-sm font-medium text-ink-800">Applied for
            <input id={ids.post} value={form.appliedFor} maxLength={100} placeholder="Mathematics teacher" onChange={set('appliedFor')} className={cn(fieldStyles, 'mt-1')} />
          </label>
          <label htmlFor={ids.type} className="text-sm font-medium text-ink-800">Staff type
            <select id={ids.type} value={form.staffType} onChange={set('staffType')} className={cn(fieldStyles, 'mt-1')}>
              {STAFF_TYPES.map((t) => <option key={t.value} value={t.value}>{t.label}</option>)}
            </select>
          </label>
          <label htmlFor={ids.on} className="text-sm font-medium text-ink-800">Applied on
            <input id={ids.on} type="date" value={form.appliedOn} max={today()} onChange={set('appliedOn')} className={cn(fieldStyles, 'mt-1')} />
          </label>
          {(campuses.data ?? []).length > 1 && (
            <label htmlFor={ids.campus} className="text-sm font-medium text-ink-800">Campus
              <select id={ids.campus} value={form.campusId} onChange={set('campusId')} className={cn(fieldStyles, 'mt-1')}>
                <option value="">Whole school</option>
                {(campuses.data ?? []).map((c) => <option key={c.id} value={c.id}>{c.name}</option>)}
              </select>
            </label>
          )}
        </div>
        <label htmlFor={ids.notes} className="block text-sm font-medium text-ink-800">Notes (if any)
          <textarea id={ids.notes} value={form.notes} maxLength={2000} rows={3} onChange={set('notes')} className={cn(fieldStyles, 'mt-1 h-auto py-2')} />
        </label>
      </div>
    </Modal>
  )
}
