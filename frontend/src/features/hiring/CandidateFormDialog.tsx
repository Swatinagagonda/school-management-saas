import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useId, useState } from 'react'
import {
  addCandidate, CONSENT_LABELS, fetchHiringNotice, RESUME_ACCEPT, RESUME_MAX_BYTES, updateCandidate, uploadResume,
  type Candidate, type CandidateDetail, type ConsentHow,
} from '@/api/endpoints/hiring'
import { fetchCampuses } from '@/api/endpoints/schoolAdmin'
import type { StaffType } from '@/api/types'
import { Alert } from '@/components/ui/Alert'
import { Button } from '@/components/ui/Button'
import { Modal } from '@/components/ui/Modal'
import { fieldStyles } from '@/components/ui/fieldStyles'
import { cn } from '@/lib/cn'
import { errorText } from '@/features/students/useStudentPdfs'
import { Required, RequiredNote } from './Required'
import { CONFLICT, conflictOr, consentDay, STAFF_TYPES } from './hiringShared'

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
  const ids = {
    first: useId(), last: useId(), phone: useId(), email: useId(), post: useId(), type: useId(), on: useId(), campus: useId(),
    notes: useId(), qualification: useId(), years: useId(), resume: useId(), how: useId(), agreed: useId(), keep: useId(),
  }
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
    qualification: editing?.qualification ?? '',
    experienceYears: editing?.experienceYears == null ? '' : String(editing.experienceYears),
    consentHow: '' as ConsentHow | '',
  }))
  const [keepOnFile, setKeepOnFile] = useState(editing?.keepOnFile ?? false)
  const [agreed, setAgreed] = useState(false)
  const [resume, setResume] = useState<File | null>(null)
  const [resumeError, setResumeError] = useState<string | null>(null)
  /** Saved, but the resume did not go up: the candidate is kept and the office is told. */
  const [savedOnly, setSavedOnly] = useState<{ detail: CandidateDetail; message: string } | null>(null)
  const notice = useQuery({ queryKey: ['hiring', 'notice'], queryFn: fetchHiringNotice, enabled: open && !editing })
  const [error, setError] = useState<string | null>(null)
  const campuses = useQuery({ queryKey: ['campuses'], queryFn: fetchCampuses, enabled: open })
  const set = (key: keyof typeof form) => (e: { target: { value: string } }) => setForm((f) => ({ ...f, [key]: e.target.value }))

  const years = form.experienceYears.trim()
  const yearsOk = years === '' || (/^\d{1,2}$/.test(years) && Number(years) <= 60)
  const save = useMutation({
    mutationFn: async () => {
      const body = {
        firstName: form.firstName.trim(), lastName: form.lastName.trim(), phone: form.phone.trim(),
        email: form.email.trim() || undefined, appliedFor: form.appliedFor.trim(), staffType: form.staffType,
        appliedOn: form.appliedOn, campusId: form.campusId || undefined, notes: form.notes.trim() || undefined,
        qualification: form.qualification.trim() || undefined, experienceYears: years === '' ? undefined : Number(years),
        keepOnFile,
      }
      const saved = editing
        ? await updateCandidate(editing.id, { ...body, version: editing.version })
        : await addCandidate({ ...body, consentHow: form.consentHow || undefined })
      if (!resume) return { saved }
      try {
        return { saved: await uploadResume(saved.candidate.id, resume) }
      } catch (err) {
        return { saved, resumeFailed: errorText(err, 'The resume could not be uploaded.') }
      }
    },
    onSuccess: ({ saved, resumeFailed }) => {
      void queryClient.invalidateQueries({ queryKey: ['hiring'] })
      if (resumeFailed) {
        setSavedOnly({ detail: saved, message: `${saved.candidate.fullName} is saved, but the resume could not be uploaded: ${resumeFailed} You can add it from their page.` })
        return
      }
      onSaved(saved)
    },
    onError: (err) => setError(conflictOr(err, 'The candidate could not be saved.')),
  })
  const consentReady = Boolean(editing) || (form.consentHow !== '' && agreed)
  const ready = form.firstName.trim() && form.lastName.trim() && form.phone.trim() && form.appliedFor.trim() && form.appliedOn
    && yearsOk && !resumeError && consentReady

  const pickResume = (file: File | null) => {
    setResumeError(null)
    setResume(null)
    if (!file) return
    if (!/\.(pdf|docx)$/i.test(file.name)) { setResumeError('Choose a PDF or a Word file (.docx).'); return }
    if (file.size > RESUME_MAX_BYTES) { setResumeError('A resume can be at most 5 MB.'); return }
    setResume(file)
  }

  return (
    <Modal open={open} onClose={onClose} size="md" title={editing ? `Change ${editing.fullName}` : 'Add a candidate'}
      footer={(
        <>
          {savedOnly ? (
            <Button onClick={() => onSaved(savedOnly.detail)}>Close</Button>
          ) : (
            <>
              <Button variant="secondary" onClick={onClose}>Cancel</Button>
              <Button disabled={!ready} isLoading={save.isPending} onClick={() => { setError(null); save.mutate() }}>
                {editing ? 'Save changes' : 'Add candidate'}
              </Button>
            </>
          )}
        </>
      )}>
      <div className="space-y-3">
        {error && <Alert tone={error === CONFLICT ? 'warning' : 'danger'}>{error}</Alert>}
        {savedOnly && <Alert tone="warning">{savedOnly.message}</Alert>}
        <RequiredNote />
        <div className="grid gap-3 sm:grid-cols-2">
          <label htmlFor={ids.first} className="text-sm font-medium text-ink-800">First name<Required />
            <input id={ids.first} aria-required="true" value={form.firstName} maxLength={80} onChange={set('firstName')} className={cn(fieldStyles, 'mt-1')} />
          </label>
          <label htmlFor={ids.last} className="text-sm font-medium text-ink-800">Last name<Required />
            <input id={ids.last} aria-required="true" value={form.lastName} maxLength={80} onChange={set('lastName')} className={cn(fieldStyles, 'mt-1')} />
          </label>
          <label htmlFor={ids.phone} className="text-sm font-medium text-ink-800">Phone<Required />
            <input id={ids.phone} aria-required="true" value={form.phone} maxLength={30} inputMode="tel" onChange={set('phone')} className={cn(fieldStyles, 'mt-1')} />
          </label>
          <label htmlFor={ids.email} className="text-sm font-medium text-ink-800">Email (if any)
            <input id={ids.email} type="email" value={form.email} maxLength={255} onChange={set('email')} className={cn(fieldStyles, 'mt-1')} />
          </label>
          <label htmlFor={ids.post} className="text-sm font-medium text-ink-800">Applied for<Required />
            <input id={ids.post} aria-required="true" value={form.appliedFor} maxLength={100} placeholder="Mathematics teacher" onChange={set('appliedFor')} className={cn(fieldStyles, 'mt-1')} />
          </label>
          <label htmlFor={ids.type} className="text-sm font-medium text-ink-800">Staff type<Required />
            <select id={ids.type} aria-required="true" value={form.staffType} onChange={set('staffType')} className={cn(fieldStyles, 'mt-1')}>
              {STAFF_TYPES.map((t) => <option key={t.value} value={t.value}>{t.label}</option>)}
            </select>
          </label>
          <label htmlFor={ids.on} className="text-sm font-medium text-ink-800">Applied on<Required />
            <input id={ids.on} aria-required="true" type="date" value={form.appliedOn} max={today()} onChange={set('appliedOn')} className={cn(fieldStyles, 'mt-1')} />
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
        <div className="grid gap-3 sm:grid-cols-2">
          <label htmlFor={ids.qualification} className="text-sm font-medium text-ink-800">Qualification (if any)
            <input id={ids.qualification} value={form.qualification} maxLength={200} placeholder="M.Sc., B.Ed." onChange={set('qualification')} className={cn(fieldStyles, 'mt-1')} />
          </label>
          <label htmlFor={ids.years} className="text-sm font-medium text-ink-800">Years of experience (if any)
            <input id={ids.years} inputMode="numeric" value={form.experienceYears} maxLength={2} onChange={set('experienceYears')} className={cn(fieldStyles, 'mt-1')} />
          </label>
        </div>
        {!yearsOk && <p className="text-xs text-danger-600">Years of experience must be a whole number from 0 to 60.</p>}
        <label htmlFor={ids.resume} className="block text-sm font-medium text-ink-800">
          {editing?.resume ? 'Replace the resume (if you like)' : 'Resume (if any)'}
          <input id={ids.resume} type="file" accept={RESUME_ACCEPT} onChange={(e) => pickResume(e.target.files?.[0] ?? null)}
            className="mt-1 block w-full text-sm text-ink-700 file:mr-3 file:rounded-lg file:border-0 file:bg-ink-100 file:px-3 file:py-2 file:text-sm file:font-medium file:text-ink-800 hover:file:bg-ink-200" />
        </label>
        <p className="text-xs text-ink-500">
          A PDF or Word (.docx) file, up to 5 MB.{editing?.resume ? ` Now: ${editing.resume.fileName}.` : ''}
        </p>
        {resumeError && <p className="text-xs text-danger-600">{resumeError}</p>}

        {editing ? (
          <p className="rounded-lg bg-ink-50 px-3 py-2 text-xs text-ink-600">
            {editing.consentAt
              ? `Agreed to the school's notice on ${consentDay(editing.consentAt)} (${CONSENT_LABELS[editing.consentHow ?? 'IN_PERSON']}).`
              : 'No agreement to the notice is recorded: this candidate was added before December 2026.'}
          </p>
        ) : (
          <section aria-labelledby={`${ids.agreed}-title`} className="rounded-lg border border-ink-200 p-3">
            <h3 id={`${ids.agreed}-title`} className="text-sm font-semibold text-ink-900">
              {notice.data?.title ?? "The school's notice to the candidate"}
            </h3>
            <p className="mt-1 text-xs text-ink-500">Under India's DPDP Act, 2023: show or read this to the candidate before keeping their details.</p>
            {notice.data && (
              <ul className="mt-2 list-disc space-y-1 pl-5 text-xs text-ink-700">
                {notice.data.points.map((p) => <li key={p}>{p}</li>)}
              </ul>
            )}
            <label htmlFor={ids.how} className="mt-3 block max-w-xs text-sm font-medium text-ink-800">How did they agree?<Required />
              <select id={ids.how} aria-required="true" value={form.consentHow} onChange={set('consentHow')} className={cn(fieldStyles, 'mt-1')}>
                <option value="">Choose</option>
                {(['ON_PAPER', 'BY_EMAIL', 'IN_PERSON', 'BY_PHONE'] as ConsentHow[]).map((h) => <option key={h} value={h}>{CONSENT_LABELS[h]}</option>)}
              </select>
            </label>
            <label htmlFor={ids.agreed} className="mt-3 flex items-start gap-2 text-sm text-ink-800">
              <input id={ids.agreed} type="checkbox" aria-required="true" checked={agreed} onChange={(e) => setAgreed(e.target.checked)} className="mt-0.5 size-4" />
              <span>The candidate is 18 or older, has been given this notice, and agreed.<Required /></span>
            </label>
          </section>
        )}
        <label htmlFor={ids.keep} className="flex items-start gap-2 text-sm text-ink-800">
          <input id={ids.keep} type="checkbox" checked={keepOnFile} onChange={(e) => setKeepOnFile(e.target.checked)} className="mt-0.5 size-4" />
          <span>
            The candidate agreed to be kept on file for future openings (optional).
            <span className="block text-xs text-ink-500">
              {editing ? 'Untick if they withdraw it.' : 'Only then are they kept beyond 12 months without activity.'}
            </span>
          </span>
        </label>
      </div>
    </Modal>
  )
}
