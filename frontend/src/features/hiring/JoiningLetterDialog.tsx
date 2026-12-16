import { useMutation } from '@tanstack/react-query'
import { useId, useState } from 'react'
import { issueJoiningLetter, type Letter } from '@/api/endpoints/hiring'
import { Alert } from '@/components/ui/Alert'
import { Button } from '@/components/ui/Button'
import { Modal } from '@/components/ui/Modal'
import { fieldStyles } from '@/components/ui/fieldStyles'
import { cn } from '@/lib/cn'
import { conflictOr } from './CandidateFormDialog'

/** Issue a joining letter (owner, 2026-12-16, step H4): a few optional lines for this letter only. No pay on it. */
export function JoiningLetterDialog({ staffId, name, onClose, onIssued }: {
  staffId: string
  name: string
  onClose: () => void
  onIssued: (letters: Letter[]) => void
}) {
  const ids = { to: useId(), hours: useId(), note: useId() }
  const [form, setForm] = useState({ reportingTo: '', workingHours: '', note: '' })
  const [error, setError] = useState<string | null>(null)
  const set = (key: keyof typeof form) => (e: { target: { value: string } }) => setForm((f) => ({ ...f, [key]: e.target.value }))
  const issue = useMutation({
    mutationFn: () => issueJoiningLetter(staffId, {
      reportingTo: form.reportingTo.trim() || undefined,
      workingHours: form.workingHours.trim() || undefined,
      note: form.note.trim() || undefined,
    }),
    onSuccess: onIssued,
    onError: (err) => setError(conflictOr(err, 'The joining letter could not be issued.')),
  })
  return (
    <Modal open onClose={onClose} size="md" title={`Joining letter for ${name}`}
      description="Confirms they have joined, with their employee number. These lines are for this letter only, and each is optional."
      footer={(
        <>
          <Button variant="secondary" onClick={onClose}>Cancel</Button>
          <Button isLoading={issue.isPending} onClick={() => { setError(null); issue.mutate() }}>Issue joining letter</Button>
        </>
      )}>
      <div className="space-y-3">
        {error && <Alert tone="danger">{error}</Alert>}
        <div className="grid gap-3 sm:grid-cols-2">
          <label htmlFor={ids.to} className="text-sm font-medium text-ink-800">Reporting to
            <input id={ids.to} value={form.reportingTo} maxLength={150} placeholder="The Principal" onChange={set('reportingTo')} className={cn(fieldStyles, 'mt-1')} />
          </label>
          <label htmlFor={ids.hours} className="text-sm font-medium text-ink-800">Working hours
            <input id={ids.hours} value={form.workingHours} maxLength={100} placeholder="8:30 am to 3:30 pm" onChange={set('workingHours')} className={cn(fieldStyles, 'mt-1')} />
          </label>
        </div>
        <label htmlFor={ids.note} className="block text-sm font-medium text-ink-800">A note
          <textarea id={ids.note} value={form.note} maxLength={500} rows={2} onChange={set('note')} className={cn(fieldStyles, 'mt-1 h-auto py-2')} />
        </label>
      </div>
    </Modal>
  )
}
