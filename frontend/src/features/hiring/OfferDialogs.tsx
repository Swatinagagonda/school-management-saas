import { useMutation } from '@tanstack/react-query'
import { useId, useState } from 'react'
import { issueOffer, setOfferedPay, type Candidate, type CandidateDetail } from '@/api/endpoints/hiring'
import { Alert } from '@/components/ui/Alert'
import { Button } from '@/components/ui/Button'
import { Modal } from '@/components/ui/Modal'
import { fieldStyles } from '@/components/ui/fieldStyles'
import { cn } from '@/lib/cn'
import { Required } from './Required'
import { conflictOr, probationText } from './hiringShared'

/** The pay offered, a month (hiring:pay only). */
export function PayDialog({ candidate, onClose, onSaved }: { candidate: Candidate; onClose: () => void; onSaved: (d: CandidateDetail) => void }) {
  const id = useId()
  const [amount, setAmount] = useState(candidate.offeredPay != null ? String(candidate.offeredPay) : '')
  const [error, setError] = useState<string | null>(null)
  const value = Number(amount)
  const ok = amount.trim() !== '' && Number.isFinite(value) && value > 0 && /^\d+(\.\d{1,2})?$/.test(amount.trim())
  const save = useMutation({
    mutationFn: () => setOfferedPay(candidate.id, value, candidate.version),
    onSuccess: onSaved,
    onError: (err) => setError(conflictOr(err, 'The pay could not be saved.')),
  })
  return (
    <Modal open onClose={onClose} size="sm" title={`Pay offered to ${candidate.fullName}`}
      footer={(
        <>
          <Button variant="secondary" onClick={onClose}>Cancel</Button>
          <Button disabled={!ok} isLoading={save.isPending} onClick={() => { setError(null); save.mutate() }}>Save pay</Button>
        </>
      )}>
      <div className="space-y-3">
        {error && <Alert tone="danger">{error}</Alert>}
        <label htmlFor={id} className="block text-sm font-medium text-ink-800">Pay a month (₹)<Required />
          <input id={id} inputMode="decimal" value={amount} placeholder="45000" onChange={(e) => setAmount(e.target.value)}
            className={cn(fieldStyles, 'mt-1')} />
        </label>
      </div>
    </Modal>
  )
}

function inDays(days: number): string {
  const d = new Date()
  d.setDate(d.getDate() + days)
  return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`
}

/**
 * Issue an offer letter (owner, 2026-12-16): the proposed joining date, and a few optional lines typed for this letter
 * only; no template editor. The candidate moves to Offer sent; a new version gets a new serial.
 */
export function OfferDialog({ candidate, onClose, onIssued, onSetPay }: {
  candidate: Candidate; onClose: () => void; onIssued: (d: CandidateDetail) => void; onSetPay: () => void
}) {
  const ids = { on: useId(), to: useId(), probation: useId(), hours: useId(), note: useId() }
  const [form, setForm] = useState({ joiningOn: inDays(15), reportingTo: '', probation: '', workingHours: '', note: '' })
  const [error, setError] = useState<string | null>(null)
  const set = (key: keyof typeof form) => (e: { target: { value: string } }) => setForm((f) => ({ ...f, [key]: e.target.value }))
  const payMissing = candidate.offeredPay == null || candidate.offeredPay === ''
  const issue = useMutation({
    mutationFn: () => issueOffer(candidate.id, {
      joiningOn: form.joiningOn,
      reportingTo: form.reportingTo.trim() || undefined,
      probation: form.probation ? probationText(Number(form.probation)) : undefined,
      workingHours: form.workingHours.trim() || undefined,
      note: form.note.trim() || undefined,
      version: candidate.version,
    }),
    onSuccess: onIssued,
    onError: (err) => setError(conflictOr(err, 'The offer letter could not be issued.')),
  })
  return (
    <Modal open onClose={onClose} size="md" title={`Offer letter for ${candidate.fullName}`}
      description={candidate.stage === 'OFFER_SENT' ? 'A new version gets a new serial; the earlier letter stays listed.' : 'The candidate moves to Offer sent.'}
      footer={(
        <>
          <Button variant="secondary" onClick={onClose}>Cancel</Button>
          <Button disabled={!form.joiningOn || payMissing} isLoading={issue.isPending} onClick={() => { setError(null); issue.mutate() }}>Issue offer letter</Button>
        </>
      )}>
      <div className="space-y-3">
        {payMissing && (
          <Alert tone="warning">
            <span className="flex flex-wrap items-center justify-between gap-2">
              Set the offered pay first.
              <Button size="sm" variant="secondary" onClick={onSetPay}>Set pay</Button>
            </span>
          </Alert>
        )}
        {error && <Alert tone="danger">{error}</Alert>}
        <label htmlFor={ids.on} className="block max-w-xs text-sm font-medium text-ink-800">Proposed date of joining<Required />
          <input id={ids.on} type="date" aria-required="true" value={form.joiningOn} min={inDays(0)} onChange={set('joiningOn')} className={cn(fieldStyles, 'mt-1')} />
        </label>
        <p className="text-xs text-ink-500">These lines are for this letter only, and each is optional.</p>
        <div className="grid gap-3 sm:grid-cols-2">
          <label htmlFor={ids.to} className="text-sm font-medium text-ink-800">Reporting to
            <input id={ids.to} value={form.reportingTo} maxLength={150} placeholder="The Principal" onChange={set('reportingTo')} className={cn(fieldStyles, 'mt-1')} />
          </label>
          <label htmlFor={ids.probation} className="text-sm font-medium text-ink-800">Probation period
            <select id={ids.probation} value={form.probation} onChange={set('probation')} className={cn(fieldStyles, 'mt-1')}>
              <option value="">Not stated</option>
              {Array.from({ length: 12 }, (_, i) => i + 1).map((n) => <option key={n} value={n}>{probationText(n)}</option>)}
            </select>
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
