import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { FileText } from 'lucide-react'
import { useState } from 'react'
import { fetchLetterPdf, fetchStaffLetters, LETTER_LABELS, type LetterFile } from '@/api/endpoints/hiring'
import { Alert } from '@/components/ui/Alert'
import { Button } from '@/components/ui/Button'
import { Card, CardBody, CardHeader } from '@/components/ui/Card'
import { showDate } from '@/lib/dates'
import { conflictOr } from './CandidateFormDialog'
import { JoiningLetterDialog } from './JoiningLetterDialog'
import { LetterPreview } from './LetterPreview'

/**
 * Hiring letters on a staff member's page (owner, 2026-12-16, step H4): the ones from hiring (an offer letter opens
 * only with the pay permission) and joining letters; a joining letter for someone working here now.
 */
export function StaffLettersCard({ staffId, name, working }: { staffId: string; name: string; working: boolean }) {
  const queryClient = useQueryClient()
  const [issuing, setIssuing] = useState(false)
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
        action={working ? <Button size="sm" variant="secondary" onClick={() => { setError(null); setIssuing(true) }}>Joining letter</Button> : undefined} />
      <CardBody>
        {error && <Alert tone="danger" className="mb-3">{error}</Alert>}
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
      <LetterPreview file={preview} onClose={() => setPreview(null)} />
    </Card>
  )
}
