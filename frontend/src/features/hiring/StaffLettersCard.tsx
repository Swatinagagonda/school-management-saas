import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { FileText } from 'lucide-react'
import { useId, useState } from 'react'
import { fetchLetterPdf, fetchStaffLetters, issueExperienceCertificate, LETTER_LABELS, type LetterFile } from '@/api/endpoints/hiring'
import { Alert } from '@/components/ui/Alert'
import { Button } from '@/components/ui/Button'
import { Card, CardBody, CardHeader } from '@/components/ui/Card'
import { Modal } from '@/components/ui/Modal'
import { fieldStyles } from '@/components/ui/fieldStyles'
import { cn } from '@/lib/cn'
import { showDate } from '@/lib/dates'
import { conflictOr } from './CandidateFormDialog'
import { JoiningLetterDialog } from './JoiningLetterDialog'
import { LetterPreview } from './LetterPreview'

/**
 * Hiring letters on a staff member's page (owner, 2026-12-16, step H4): the ones from hiring (an offer letter opens
 * only with the pay permission) and joining letters; a joining letter for someone working here now; an experience
 * certificate (H5) for someone working here or who has left, once their last working day is on the record.
 */
export function StaffLettersCard({ staffId, name, working, left = false, leftOn = null }: {
  staffId: string
  name: string
  working: boolean
  left?: boolean
  leftOn?: string | null
}) {
  const queryClient = useQueryClient()
  const [issuing, setIssuing] = useState(false)
  const [certifying, setCertifying] = useState(false)
  const [preview, setPreview] = useState<LetterFile | null>(null)
  const [error, setError] = useState<string | null>(null)
  const letters = useQuery({ queryKey: ['hiring', 'staff-letters', staffId], queryFn: () => fetchStaffLetters(staffId) })
  const open = useMutation({
    mutationFn: (id: string) => fetchLetterPdf(id),
    onSuccess: setPreview,
    onError: (err) => setError(conflictOr(err, 'The letter could not be opened.')),
  })

  return (
    <Card>
      <CardHeader title="Hiring letters" icon={<FileText className="size-[18px]" aria-hidden="true" />}
        action={(working || left) ? (
          <span className="flex flex-wrap gap-2">
            {working && <Button size="sm" variant="secondary" onClick={() => { setError(null); setIssuing(true) }}>Joining letter</Button>}
            <Button size="sm" variant="secondary" disabled={left && !leftOn} onClick={() => { setError(null); setCertifying(true) }}>
              Experience certificate
            </Button>
          </span>
        ) : undefined} />
      <CardBody>
        {error && <Alert tone="danger" className="mb-3">{error}</Alert>}
        {left && !leftOn && (
          <p className="mb-3 text-sm text-warning-700">Add their last working day (Employment status) to issue an experience certificate.</p>
        )}
        {letters.data && letters.data.length === 0 && <p className="text-sm text-ink-600">No letters yet.</p>}
        <ul className="divide-y divide-ink-100" aria-label="Hiring letters">
          {(letters.data ?? []).map((l) => (
            <li key={l.id} className="flex flex-wrap items-center justify-between gap-3 py-2 text-sm">
              <span>
                <span className="font-semibold text-ink-900">{LETTER_LABELS[l.kind]}</span>
                <span className="ml-2 font-mono text-xs text-ink-600">{l.serial}</span>
                <span className="block text-ink-600">Issued {showDate(l.issuedOn)} by {l.issuedBy}</span>
              </span>
              {l.canOpen ? (
                <Button size="sm" variant="secondary" aria-label={`Open ${l.serial}`}
                  isLoading={open.isPending && open.variables === l.id} onClick={() => { setError(null); open.mutate(l.id) }}>Open</Button>
              ) : (
                <span className="text-xs text-ink-500">Opens with the offered pay permission</span>
              )}
            </li>
          ))}
        </ul>
      </CardBody>
      {issuing && (
        <JoiningLetterDialog staffId={staffId} name={name} onClose={() => setIssuing(false)}
          onIssued={(fresh) => {
            setIssuing(false)
            queryClient.setQueryData(['hiring', 'staff-letters', staffId], fresh)
            void queryClient.invalidateQueries({ queryKey: ['hiring', 'candidate'] })
          }} />
      )}
      {certifying && (
        <ExperienceDialog staffId={staffId} name={name} onClose={() => setCertifying(false)}
          onIssued={(fresh) => {
            setCertifying(false)
            queryClient.setQueryData(['hiring', 'staff-letters', staffId], fresh)
          }} />
      )}
      <LetterPreview file={preview} onClose={() => setPreview(null)} />
    </Card>
  )
}

/** An experience certificate (owner, 2026-12-16, step H5): the dates come from the staff record; one optional line. */
function ExperienceDialog({ staffId, name, onClose, onIssued }: {
  staffId: string
  name: string
  onClose: () => void
  onIssued: (letters: Awaited<ReturnType<typeof issueExperienceCertificate>>) => void
}) {
  const id = useId()
  const [note, setNote] = useState('')
  const [error, setError] = useState<string | null>(null)
  const issue = useMutation({
    mutationFn: () => issueExperienceCertificate(staffId, note.trim() || undefined),
    onSuccess: onIssued,
    onError: (err) => setError(conflictOr(err, 'The experience certificate could not be issued.')),
  })
  return (
    <Modal open onClose={onClose} size="md" title={`Experience certificate for ${name}`}
      description="The name, designation and dates come from the staff record. No reason for leaving is printed."
      footer={(
        <>
          <Button variant="secondary" onClick={onClose}>Cancel</Button>
          <Button isLoading={issue.isPending} onClick={() => { setError(null); issue.mutate() }}>Issue certificate</Button>
        </>
      )}>
      <div className="space-y-3">
        {error && <Alert tone="danger">{error}</Alert>}
        <label htmlFor={id} className="block text-sm font-medium text-ink-800">One line of your own (if you like)
          <textarea id={id} value={note} maxLength={300} rows={2} placeholder="Their work and conduct were found satisfactory."
            onChange={(e) => setNote(e.target.value)} className={cn(fieldStyles, 'mt-1 h-auto py-2')} />
        </label>
      </div>
    </Modal>
  )
}
