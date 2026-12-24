import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { ArrowLeft, FileText, Pencil, Plus, Trash2, UserCheck } from 'lucide-react'
import { useId, useState } from 'react'
import { Link, useNavigate, useParams } from 'react-router-dom'
import {
  addRound, changeStage, CONSENT_LABELS, deleteCandidate, deleteRound, fetchCandidate, fetchLetterPdf, fetchResume, LETTER_LABELS,
  removeResume, RESULT_LABELS,
  STAGE_LABELS, updateRound, type CandidateDetail, type HiringStage, type LetterFile, type Round, type RoundResult,
} from '@/api/endpoints/hiring'
import { PageContainer, PageHeader } from '@/components/layout/PageHeader'
import { Alert } from '@/components/ui/Alert'
import { Button } from '@/components/ui/Button'
import { Card, CardBody, CardHeader } from '@/components/ui/Card'
import { useConfirm } from '@/components/ui/ConfirmProvider'
import { Modal } from '@/components/ui/Modal'
import { ErrorState, Skeleton } from '@/components/ui/States'
import { useAuth } from '@/features/auth/AuthProvider'
import { fieldStyles } from '@/components/ui/fieldStyles'
import { cn } from '@/lib/cn'
import { Required } from './Required'
import { showDate } from '@/lib/dates'
import { saveBlob } from '@/api/endpoints/reports'
import { CandidateFormDialog } from './CandidateFormDialog'
import { CONFLICT, conflictOr, consentDay, STAFF_TYPES } from './hiringShared'
import { JoinDialog } from './JoinDialog'
import { RoundMessageDialog } from './RoundMessageDialog'
import { JoiningLetterDialog } from './JoiningLetterDialog'
import { LetterPreview } from './LetterPreview'
import { OfferDialog, PayDialog } from './OfferDialogs'
import { PapersForPostDialog } from './QuestionPapers'
import { StageBadge } from './StageBadge'

const RESULTS: RoundResult[] = ['PASSED', 'FAILED', 'ON_HOLD']

/**
 * One candidate (owner, 2026-12-15, step H1): details, the stage (forward only, or Rejected or Withdrawn; Joined only
 * by the joining step), and the interview rounds as a simple list. Delete asks first. If someone else changed the
 * candidate meanwhile, nothing is saved and a Reload button shows.
 */
export function CandidatePage() {
  const { id = '' } = useParams<{ id: string }>()
  const navigate = useNavigate()
  const queryClient = useQueryClient()
  const confirm = useConfirm()
  const stageId = useId()
  const [error, setError] = useState<string | null>(null)
  const [editing, setEditing] = useState(false)
  const [round, setRound] = useState<Round | 'new' | null>(null)
  const [messaging, setMessaging] = useState<Round | null>(null)
  const [next, setNext] = useState<HiringStage | ''>('')
  const [paying, setPaying] = useState(false)
  const [offering, setOffering] = useState(false)
  const [papers, setPapers] = useState(false)
  const [preview, setPreview] = useState<LetterFile | null>(null)
  const [joining, setJoining] = useState(false)
  const [joiningLetter, setJoiningLetter] = useState(false)
  const { can } = useAuth()
  const canPay = can('hiring:pay')

  const detail = useQuery({ queryKey: ['hiring', 'candidate', id], queryFn: () => fetchCandidate(id) })
  const show = (fresh: CandidateDetail) => {
    queryClient.setQueryData(['hiring', 'candidate', id], fresh)
    void queryClient.invalidateQueries({ queryKey: ['hiring', 'candidates'] })
    void queryClient.invalidateQueries({ queryKey: ['hiring', 'counts'] })
  }
  const reload = () => { setError(null); void detail.refetch() }

  const move = useMutation({
    mutationFn: (to: HiringStage) => changeStage(id, to, detail.data!.candidate.version),
    onSuccess: (fresh) => { setNext(''); show(fresh) },
    onError: (err) => setError(conflictOr(err, 'The stage could not be changed.')),
  })
  const remove = useMutation({
    mutationFn: () => deleteCandidate(id),
    onSuccess: () => { void queryClient.invalidateQueries({ queryKey: ['hiring'] }); navigate('/hiring') },
    onError: (err) => setError(conflictOr(err, 'The candidate could not be deleted.')),
  })
  const openResume = useMutation({
    mutationFn: () => fetchResume(id),
    onSuccess: (file) => saveBlob(file.blob, file.fileName),
    onError: (err) => setError(conflictOr(err, 'The resume could not be downloaded.')),
  })
  const dropResume = useMutation({
    mutationFn: () => removeResume(id),
    onSuccess: show,
    onError: (err) => setError(conflictOr(err, 'The resume could not be removed.')),
  })
  const openLetter = useMutation({
    mutationFn: (letterId: string) => fetchLetterPdf(letterId),
    onSuccess: setPreview,
    onError: (err) => setError(conflictOr(err, 'The letter could not be opened.')),
  })
  const dropRound = useMutation({
    mutationFn: (roundId: string) => deleteRound(roundId),
    onSuccess: show,
    onError: (err) => setError(conflictOr(err, 'The round could not be removed.')),
  })

  if (detail.isPending) return <PageContainer><Skeleton className="h-64 w-full" /></PageContainer>
  if (detail.isError) {
    return <PageContainer><ErrorState title="The candidate could not be loaded" message="It may have been deleted, or the connection dropped." onRetry={() => void detail.refetch()} /></PageContainer>
  }
  const c = detail.data.candidate
  const open = c.nextStages.length > 0

  return (
    <PageContainer>
      <Link to="/hiring" className="mb-3 inline-flex items-center gap-1 text-sm font-medium text-brand-700 hover:underline">
        <ArrowLeft className="size-4" aria-hidden="true" /> Back to hiring
      </Link>
      <PageHeader title={c.fullName} description={`Applied for ${c.appliedFor} on ${showDate(c.appliedOn)}`}
        action={(
          <div className="flex gap-2">
            {c.stage === 'OFFER_SENT' && can('staff:create') && (
              <Button leftIcon={<UserCheck className="size-4" aria-hidden="true" />} onClick={() => { setError(null); setJoining(true) }}>
                Mark as joined
              </Button>
            )}
            {c.stage !== 'JOINED' && (
              <Button variant="secondary" leftIcon={<Pencil className="size-4" aria-hidden="true" />} onClick={() => { setError(null); setEditing(true) }}>
                Change details
              </Button>
            )}
            {c.stage !== 'JOINED' && (
              <Button variant="dangerGhost" leftIcon={<Trash2 className="size-4" aria-hidden="true" />} isLoading={remove.isPending}
                onClick={async () => {
                  setError(null)
                  if (await confirm({
                    title: `Delete ${c.fullName}?`,
                    description: 'The candidate and their interview rounds are removed. This cannot be undone.',
                    confirmLabel: 'Delete candidate',
                    tone: 'danger',
                  })) remove.mutate()
                }}>
                Delete
              </Button>
            )}
          </div>
        )} />
      {error && (
        <Alert tone={error === CONFLICT ? 'warning' : 'danger'} className="mb-4">
          <span>{error}</span>
          {error === CONFLICT && <Button size="sm" variant="secondary" className="ml-3" onClick={reload}>Reload</Button>}
        </Alert>
      )}
      <div className="grid gap-6 lg:grid-cols-[minmax(0,22rem)_minmax(0,1fr)]">
        <Card className="h-fit">
          <CardHeader title="Details" />
          <CardBody>
            <dl className="space-y-2 text-sm">
              <Row label="Stage"><StageBadge stage={c.stage} /> <span className="ml-1 text-xs text-ink-500">since {showDate(c.stageOn)}</span></Row>
              {c.staffId && (
                <Row label="Staff record">
                  <Link to={`/staff/${c.staffId}`} className="font-medium text-brand-700 hover:underline">{c.staffNumber ?? 'Open'}</Link>
                </Row>
              )}
              <Row label="Came from">{c.source === 'APPLY_LINK' ? 'The apply link (they applied themselves)' : 'Added by the school'}</Row>
              <Row label="Phone">{c.phone}</Row>
              {c.email && <Row label="Email">{c.email}</Row>}
              <Row label="Staff type">{STAFF_TYPES.find((t) => t.value === c.staffType)?.label ?? c.staffType}</Row>
              <Row label="Campus">{c.campusName ?? 'Whole school'}</Row>
              {canPay && (
                <Row label="Offered pay">
                  {c.offeredPay != null ? `${rupees(c.offeredPay)} a month` : 'Not set'}
                  {open && (
                    <Button size="sm" variant="secondary" className="ml-2" onClick={() => { setError(null); setPaying(true) }}>
                      {c.offeredPay != null ? 'Change' : 'Set pay'}
                    </Button>
                  )}
                </Row>
              )}
              {c.qualification && <Row label="Qualification">{c.qualification}</Row>}
              {c.experienceYears != null && <Row label="Experience">{c.experienceYears === 1 ? '1 year' : `${c.experienceYears} years`}</Row>}
              <Row label="Resume">
                {c.resume ? (
                  <>
                    <Button size="sm" variant="secondary" isLoading={openResume.isPending} onClick={() => { setError(null); openResume.mutate() }}
                      aria-label={`Download the resume, ${c.resume.fileName}`}>
                      Download
                    </Button>
                    <Button size="sm" variant="dangerGhost" className="ml-1" isLoading={dropResume.isPending}
                      onClick={async () => {
                        setError(null)
                        if (await confirm({
                          title: 'Remove the resume?',
                          description: `${c.resume?.fileName ?? 'The file'} is deleted. This cannot be undone.`,
                          confirmLabel: 'Remove resume',
                          tone: 'danger',
                        })) dropResume.mutate()
                      }}>
                      Remove
                    </Button>
                    <span className="mt-1 block truncate text-xs text-ink-500" title={c.resume.fileName}>{c.resume.fileName}</span>
                  </>
                ) : <span className="text-ink-500">None. Add one with Change details.</span>}
              </Row>
              {c.notes && <Row label="Notes"><span className="whitespace-pre-line">{c.notes}</span></Row>}
              <Row label="Kept on file">
                {c.keepOnFile && c.keepOnFileAt ? `Yes, for future openings (since ${consentDay(c.keepOnFileAt)})` : 'No'}
              </Row>
              <Row label="Agreed to notice">
                {c.consentAt
                  ? `${consentDay(c.consentAt)}, ${CONSENT_LABELS[c.consentHow ?? 'IN_PERSON'].toLowerCase()}`
                  : <span className="text-ink-500">Not recorded (added before December 2026)</span>}
              </Row>
            </dl>
            {open && (
              <div className="mt-4 border-t border-ink-100 pt-4">
                <label htmlFor={stageId} className="block text-sm font-medium text-ink-800">Move to
                  <select id={stageId} value={next} onChange={(e) => setNext(e.target.value as HiringStage)} className={cn(fieldStyles, 'mt-1')}>
                    <option value="">Choose…</option>
                    {c.nextStages.map((s) => <option key={s} value={s}>{STAGE_LABELS[s]}</option>)}
                  </select>
                </label>
                <Button className="mt-2" disabled={!next} isLoading={move.isPending}
                  onClick={async () => {
                    if (!next) return
                    setError(null)
                    const final = next === 'REJECTED' || next === 'WITHDRAWN'
                    if (final && !(await confirm({
                      title: `Mark ${c.fullName} as ${STAGE_LABELS[next]}?`,
                      description: 'This is final. The candidate is removed automatically 12 months later.',
                      confirmLabel: `Mark as ${STAGE_LABELS[next]}`,
                      tone: 'danger',
                    }))) return
                    move.mutate(next)
                  }}>
                  Move
                </Button>
                <p className="mt-2 text-xs text-ink-500">A candidate becomes Joined by the joining step, which makes their staff record.</p>
              </div>
            )}
          </CardBody>
        </Card>

        <div className="space-y-6">
        <Card>
          <CardHeader title="Interview rounds" description="A simple record of each round: who interviewed, when, and how it went."
            action={(
              <div className="flex flex-wrap gap-2">
                <Button size="sm" variant="secondary" leftIcon={<FileText className="size-4" aria-hidden="true" />} onClick={() => setPapers(true)}>
                  Question papers
                </Button>
                {open && (
                  <Button size="sm" leftIcon={<Plus className="size-4" aria-hidden="true" />} onClick={() => { setError(null); setRound('new') }}>Add round</Button>
                )}
              </div>
            )} />
          <CardBody>
            {detail.data.rounds.length === 0 && <p className="text-sm text-ink-600">No rounds yet.</p>}
            <ul className="divide-y divide-ink-100" aria-label="Rounds">
              {detail.data.rounds.map((r) => (
                <li key={r.id} className="flex flex-wrap items-start justify-between gap-3 py-3">
                  <div className="min-w-0 text-sm">
                    <p className="font-semibold text-ink-900">{r.roundName} · {RESULT_LABELS[r.result]}</p>
                    <p className="text-ink-600">{showDate(r.heldOn)} · {r.interviewer}</p>
                    {r.notes && <p className="mt-1 whitespace-pre-line text-ink-700">{r.notes}</p>}
                  </div>
                  <span className="flex flex-wrap gap-1">
                    {/* A ready-to-send message about this round (owner, 2026-12-16): copied or opened in WhatsApp. */}
                    <Button size="sm" variant="secondary" aria-label={`Message about ${r.roundName}`} onClick={() => setMessaging(r)}>Message</Button>
                  {open && (
                    <>
                      <Button size="sm" variant="secondary" aria-label={`Change ${r.roundName}`} onClick={() => { setError(null); setRound(r) }}>Change</Button>
                      <Button size="sm" variant="dangerGhost" aria-label={`Remove ${r.roundName}`}
                        onClick={async () => {
                          if (await confirm({ title: `Remove the round "${r.roundName}"?`, confirmLabel: 'Remove round', tone: 'danger' })) {
                            dropRound.mutate(r.id)
                          }
                        }}>Remove</Button>
                    </>
                  )}
                  </span>
                </li>
              ))}
            </ul>
          </CardBody>
        </Card>

        <Card>
          <CardHeader title="Letters" description="Each letter keeps its serial and what it printed, so a reprint is the same letter."
            action={c.stage === 'JOINED' && c.staffId && can('staff:read') ? (
              <Button size="sm" leftIcon={<FileText className="size-4" aria-hidden="true" />} onClick={() => { setError(null); setJoiningLetter(true) }}>
                Joining letter
              </Button>
            ) : canPay && (c.stage === 'SELECTED' || c.stage === 'OFFER_SENT') ? (
              <Button size="sm" leftIcon={<FileText className="size-4" aria-hidden="true" />} onClick={() => { setError(null); setOffering(true) }}>
                {c.stage === 'OFFER_SENT' ? 'New offer letter' : 'Issue offer letter'}
              </Button>
            ) : undefined} />
          <CardBody>
            {detail.data.letters.length === 0 && (
              <p className="text-sm text-ink-600">
                No letters yet. {c.stage === 'SELECTED' && !canPay ? 'Someone with the offered pay permission issues the offer letter.' : ''}
              </p>
            )}
            <ul className="divide-y divide-ink-100" aria-label="Letters">
              {detail.data.letters.map((l) => (
                <li key={l.id} className="flex flex-wrap items-center justify-between gap-3 py-3 text-sm">
                  <span>
                    <span className="font-semibold text-ink-900">{LETTER_LABELS[l.kind]}</span>
                    <span className="ml-2 font-mono text-xs text-ink-600">{l.serial}</span>
                    <span className="block text-ink-600">
                      Issued {showDate(l.issuedOn)} by {l.issuedBy}{l.joiningOn ? ` · joining ${showDate(l.joiningOn)}` : ''}
                    </span>
                  </span>
                  {l.canOpen ? (
                    <Button size="sm" variant="secondary" aria-label={`Open ${l.serial}`} isLoading={openLetter.isPending && openLetter.variables === l.id}
                      onClick={() => { setError(null); openLetter.mutate(l.id) }}>Open</Button>
                  ) : (
                    <span className="text-xs text-ink-500">Opens with the offered pay permission</span>
                  )}
                </li>
              ))}
            </ul>
          </CardBody>
        </Card>
        </div>
      </div>

      {paying && <PayDialog candidate={c} onClose={() => setPaying(false)} onSaved={(fresh) => { setPaying(false); show(fresh) }} />}
      {offering && (
        <OfferDialog candidate={c} onClose={() => setOffering(false)} onSetPay={() => { setOffering(false); setPaying(true) }}
          onIssued={(fresh) => { setOffering(false); show(fresh) }} />
      )}
      <LetterPreview file={preview} onClose={() => setPreview(null)} />
      {papers && <PapersForPostDialog post={c.appliedFor} onClose={() => setPapers(false)} />}
      {joiningLetter && c.staffId && (
        <JoiningLetterDialog staffId={c.staffId} name={c.fullName} onClose={() => setJoiningLetter(false)}
          onIssued={() => { setJoiningLetter(false); void detail.refetch() }} />
      )}
      {joining && (
        <JoinDialog candidate={c} onClose={() => setJoining(false)}
          onJoined={(fresh) => {
            setJoining(false)
            show(fresh)
            // On to the usual joining steps: documents, then classes.
            if (fresh.candidate.staffId) navigate(`/staff/join/${fresh.candidate.staffId}/documents`)
          }} />
      )}
      {editing && (
        <CandidateFormDialog open editing={c} onClose={() => setEditing(false)}
          onSaved={(fresh) => { setEditing(false); show(fresh) }} />
      )}
      {messaging && <RoundMessageDialog candidate={c} round={messaging} onClose={() => setMessaging(null)} />}
      {round && (
        <RoundDialog candidateId={c.id} round={round === 'new' ? undefined : round} onClose={() => setRound(null)}
          onSaved={(fresh) => { setRound(null); show(fresh) }} />
      )}
    </PageContainer>
  )
}

/** "₹45,000.00", grouped the Indian way. */
function rupees(amount: number | string): string {
  return `₹${Number(amount).toLocaleString('en-IN', { minimumFractionDigits: 2, maximumFractionDigits: 2 })}`
}

function Row({ label, children }: { label: string; children: React.ReactNode }) {
  return (
    <div className="grid grid-cols-[7rem_1fr] gap-2">
      <dt className="text-ink-500">{label}</dt>
      <dd className="text-ink-900">{children}</dd>
    </div>
  )
}

function RoundDialog({ candidateId, round, onClose, onSaved }: {
  candidateId: string
  round?: Round
  onClose: () => void
  onSaved: (fresh: CandidateDetail) => void
}) {
  const ids = { name: useId(), who: useId(), on: useId(), result: useId(), notes: useId() }
  const [form, setForm] = useState({
    roundName: round?.roundName ?? '',
    interviewer: round?.interviewer ?? '',
    heldOn: round?.heldOn ?? new Date().toISOString().slice(0, 10),
    result: round?.result ?? ('PASSED' as RoundResult),
    notes: round?.notes ?? '',
  })
  const [error, setError] = useState<string | null>(null)
  const save = useMutation({
    mutationFn: () => {
      const body = { ...form, roundName: form.roundName.trim(), interviewer: form.interviewer.trim(), notes: form.notes.trim() || undefined }
      return round ? updateRound(round.id, body) : addRound(candidateId, body)
    },
    onSuccess: onSaved,
    onError: (err) => setError(conflictOr(err, 'The round could not be saved.')),
  })
  const ready = form.roundName.trim() && form.interviewer.trim() && form.heldOn

  return (
    <Modal open onClose={onClose} size="md" title={round ? `Change ${round.roundName}` : 'Add an interview round'}
      footer={(
        <>
          <Button variant="secondary" onClick={onClose}>Cancel</Button>
          <Button disabled={!ready} isLoading={save.isPending} onClick={() => { setError(null); save.mutate() }}>
            {round ? 'Save round' : 'Add round'}
          </Button>
        </>
      )}>
      <div className="space-y-3">
        {error && <Alert tone="danger">{error}</Alert>}
        <div className="grid gap-3 sm:grid-cols-2">
          <label htmlFor={ids.name} className="text-sm font-medium text-ink-800">Round<Required />
            <input id={ids.name} aria-required="true" value={form.roundName} maxLength={100} placeholder="Demo lesson"
              onChange={(e) => setForm((f) => ({ ...f, roundName: e.target.value }))} className={cn(fieldStyles, 'mt-1')} />
          </label>
          <label htmlFor={ids.who} className="text-sm font-medium text-ink-800">Who interviewed<Required />
            <input id={ids.who} aria-required="true" value={form.interviewer} maxLength={150} placeholder="Principal"
              onChange={(e) => setForm((f) => ({ ...f, interviewer: e.target.value }))} className={cn(fieldStyles, 'mt-1')} />
          </label>
          <label htmlFor={ids.on} className="text-sm font-medium text-ink-800">Date<Required />
            <input id={ids.on} aria-required="true" type="date" value={form.heldOn}
              onChange={(e) => setForm((f) => ({ ...f, heldOn: e.target.value }))} className={cn(fieldStyles, 'mt-1')} />
          </label>
          <label htmlFor={ids.result} className="text-sm font-medium text-ink-800">Result<Required />
            <select id={ids.result} aria-required="true" value={form.result}
              onChange={(e) => setForm((f) => ({ ...f, result: e.target.value as RoundResult }))} className={cn(fieldStyles, 'mt-1')}>
              {RESULTS.map((r) => <option key={r} value={r}>{RESULT_LABELS[r]}</option>)}
            </select>
          </label>
        </div>
        <label htmlFor={ids.notes} className="block text-sm font-medium text-ink-800">Notes (if any)
          <textarea id={ids.notes} value={form.notes} maxLength={1000} rows={3}
            onChange={(e) => setForm((f) => ({ ...f, notes: e.target.value }))} className={cn(fieldStyles, 'mt-1 h-auto py-2')} />
        </label>
      </div>
    </Modal>
  )
}
