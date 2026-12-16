import { useMutation, useQuery } from '@tanstack/react-query'
import { useId, useState } from 'react'
import { fetchJoinForm, joinCandidate, type Candidate, type CandidateDetail, type JoinForm } from '@/api/endpoints/hiring'
import { fetchCampuses } from '@/api/endpoints/schoolAdmin'
import type { Gender, StaffType } from '@/api/types'
import { Alert } from '@/components/ui/Alert'
import { Button } from '@/components/ui/Button'
import { Modal } from '@/components/ui/Modal'
import { Skeleton } from '@/components/ui/States'
import { fieldStyles } from '@/components/ui/fieldStyles'
import { useAuth } from '@/features/auth/AuthProvider'
import { cn } from '@/lib/cn'
import { Required, RequiredNote } from './Required'
import { conflictOr, STAFF_TYPES } from './hiringShared'

/**
 * Mark as joined (owner, 2026-12-16, step H3): the staff form, already filled from the candidate and their offer letter.
 * The office adds only what is missing (gender, and anything else it likes); one save makes the staff record and marks
 * the candidate Joined. A sign-in can be given from the staff record afterwards.
 */
export function JoinDialog({ candidate, onClose, onJoined }: {
  candidate: Candidate
  onClose: () => void
  onJoined: (fresh: CandidateDetail) => void
}) {
  const form = useQuery({ queryKey: ['hiring', 'join-form', candidate.id], queryFn: () => fetchJoinForm(candidate.id) })
  return (
    <Modal open onClose={onClose} size="md" title={`Mark ${candidate.fullName} as joined`}
      description="Their staff record is made from these details, in one step. Check them, and add what is missing.">
      {form.isPending && <Skeleton className="h-64 w-full" />}
      {form.isError && <Alert tone="danger">{conflictOr(form.error, 'The details could not be loaded.')}</Alert>}
      {form.data && <JoinFields candidate={candidate} start={form.data} onClose={onClose} onJoined={onJoined} />}
    </Modal>
  )
}

function JoinFields({ candidate, start, onClose, onJoined }: {
  candidate: Candidate
  start: JoinForm
  onClose: () => void
  onJoined: (fresh: CandidateDetail) => void
}) {
  const { can } = useAuth()
  const canSalary = can('payroll:manage')
  const ids = {
    first: useId(), last: useId(), gender: useId(), phone: useId(), email: useId(), post: useId(), type: useId(),
    on: useId(), dob: useId(), campus: useId(), address: useId(), qualification: useId(), years: useId(), salary: useId(),
  }
  const campuses = useQuery({ queryKey: ['campuses'], queryFn: fetchCampuses })
  const [f, setF] = useState({
    firstName: start.firstName, lastName: start.lastName, gender: '' as Gender | '', phone: start.phone,
    email: start.email ?? '', designation: start.designation, staffType: start.staffType as StaffType,
    joiningDate: start.joiningDate, dateOfBirth: '', campusId: start.campusId ?? '', address: '', qualification: '',
    experienceYears: '', basicSalary: start.basicSalary != null ? String(start.basicSalary) : '',
  })
  const [error, setError] = useState<string | null>(null)
  const set = (key: keyof typeof f) => (e: { target: { value: string } }) => setF((x) => ({ ...x, [key]: e.target.value }))
  const ready = f.firstName.trim() && f.lastName.trim() && f.gender && f.phone.trim() && f.designation.trim() && f.joiningDate

  const save = useMutation({
    mutationFn: () => joinCandidate(candidate.id, {
      firstName: f.firstName.trim(), lastName: f.lastName.trim(), gender: f.gender as Gender, phone: f.phone.trim(),
      designation: f.designation.trim(), staffType: f.staffType, joiningDate: f.joiningDate,
      dateOfBirth: f.dateOfBirth || undefined, campusId: f.campusId || undefined, email: f.email.trim() || undefined,
      address: f.address.trim() || undefined, qualification: f.qualification.trim() || undefined,
      experienceYears: f.experienceYears ? Number(f.experienceYears) : undefined,
      basicSalary: canSalary && f.basicSalary ? Number(f.basicSalary) : undefined,
    }, start.version),
    onSuccess: onJoined,
    onError: (err) => setError(conflictOr(err, 'They could not be marked as joined.')),
  })

  return (
    <div className="space-y-3">
      {error && <Alert tone="danger">{error}</Alert>}
      <RequiredNote />
      <div className="grid gap-3 sm:grid-cols-2">
        <Field id={ids.first} label="First name" required><input id={ids.first} value={f.firstName} maxLength={80} onChange={set('firstName')} className={cn(fieldStyles, 'mt-1')} /></Field>
        <Field id={ids.last} label="Last name" required><input id={ids.last} value={f.lastName} maxLength={80} onChange={set('lastName')} className={cn(fieldStyles, 'mt-1')} /></Field>
        <Field id={ids.gender} label="Gender" required>
          <select id={ids.gender} value={f.gender} onChange={set('gender')} className={cn(fieldStyles, 'mt-1')}>
            <option value="">Choose…</option>
            <option value="FEMALE">Female</option>
            <option value="MALE">Male</option>
            <option value="OTHER">Other</option>
          </select>
        </Field>
        <Field id={ids.phone} label="Phone" required><input id={ids.phone} value={f.phone} maxLength={30} onChange={set('phone')} className={cn(fieldStyles, 'mt-1')} /></Field>
        <Field id={ids.post} label="Designation" required><input id={ids.post} value={f.designation} maxLength={100} onChange={set('designation')} className={cn(fieldStyles, 'mt-1')} /></Field>
        <Field id={ids.type} label="Staff type" required>
          <select id={ids.type} value={f.staffType} onChange={set('staffType')} className={cn(fieldStyles, 'mt-1')}>
            {STAFF_TYPES.map((t) => <option key={t.value} value={t.value}>{t.label}</option>)}
          </select>
        </Field>
        <Field id={ids.on} label="Joining date" required><input id={ids.on} type="date" value={f.joiningDate} max={today()} onChange={set('joiningDate')} className={cn(fieldStyles, 'mt-1')} /></Field>
        <Field id={ids.dob} label="Date of birth (if you like)"><input id={ids.dob} type="date" value={f.dateOfBirth} onChange={set('dateOfBirth')} className={cn(fieldStyles, 'mt-1')} /></Field>
        <Field id={ids.email} label="Email (if any)"><input id={ids.email} type="email" value={f.email} maxLength={255} onChange={set('email')} className={cn(fieldStyles, 'mt-1')} /></Field>
        {(campuses.data ?? []).length > 1 && (
          <Field id={ids.campus} label="Campus">
            <select id={ids.campus} value={f.campusId} onChange={set('campusId')} className={cn(fieldStyles, 'mt-1')}>
              <option value="">Main campus</option>
              {(campuses.data ?? []).map((c) => <option key={c.id} value={c.id}>{c.name}</option>)}
            </select>
          </Field>
        )}
        <Field id={ids.qualification} label="Qualification (if you like)"><input id={ids.qualification} value={f.qualification} maxLength={200} onChange={set('qualification')} className={cn(fieldStyles, 'mt-1')} /></Field>
        <Field id={ids.years} label="Years of experience (if you like)"><input id={ids.years} type="number" min={0} max={60} value={f.experienceYears} onChange={set('experienceYears')} className={cn(fieldStyles, 'mt-1')} /></Field>
        {canSalary && (
          <Field id={ids.salary} label="Basic salary a month (₹)"><input id={ids.salary} inputMode="decimal" value={f.basicSalary} onChange={set('basicSalary')} className={cn(fieldStyles, 'mt-1')} /></Field>
        )}
      </div>
      <Field id={ids.address} label="Address (if you like)"><input id={ids.address} value={f.address} maxLength={500} onChange={set('address')} className={cn(fieldStyles, 'mt-1')} /></Field>
      <p className="text-xs text-ink-500">
        Mark them as joined on the day they join, or after. A sign-in, documents and classes can be added on the next
        steps or from the staff record.
      </p>
      <div className="flex justify-end gap-2 border-t border-ink-100 pt-3">
        <Button variant="secondary" onClick={onClose}>Cancel</Button>
        <Button disabled={!ready} isLoading={save.isPending} onClick={() => { setError(null); save.mutate() }}>Mark as joined</Button>
      </div>
    </div>
  )
}

function today(): string {
  const d = new Date()
  return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`
}

function Field({ id, label, required, children }: { id: string; label: string; required?: boolean; children: React.ReactNode }) {
  return <label htmlFor={id} className="text-sm font-medium text-ink-800">{label}{required && <Required />}{children}</label>
}
