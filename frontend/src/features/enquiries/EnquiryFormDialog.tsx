import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useState } from 'react'
import { ApiError } from '@/api/client'
import { fetchClasses } from '@/api/endpoints/academics'
import { createEnquiry, updateEnquiry } from '@/api/endpoints/enquiries'
import type { Enquiry, EnquirySource, Gender, Relationship } from '@/api/types'
import { Button } from '@/components/ui/Button'
import { Modal } from '@/components/ui/Modal'
import { useToast } from '@/components/ui/ToastProvider'
import { fieldStyles } from '@/components/ui/fieldStyles'
import { localToday } from '@/lib/dates'
import { isPhoneNumber, PHONE_MESSAGE } from '@/lib/phone'
import { useSaved } from '@/lib/useSaved'
import { ENQUIRY_SOURCE_LABELS, RELATIONSHIP_LABELS } from './labels'

const SOURCES = Object.keys(ENQUIRY_SOURCE_LABELS) as EnquirySource[]
const RELATIONSHIPS = Object.keys(RELATIONSHIP_LABELS) as Relationship[]
const EMAIL = /^[^\s@]+@[^\s@]+\.[^\s@]+$/

interface Fields {
  childFirstName: string
  childLastName: string
  dateOfBirth: string
  gender: Gender | ''
  classId: string
  parentFirstName: string
  parentLastName: string
  relationship: Relationship
  phone: string
  email: string
  source: EnquirySource
  notes: string
}

const EMPTY: Fields = {
  childFirstName: '', childLastName: '', dateOfBirth: '', gender: '', classId: '',
  parentFirstName: '', parentLastName: '', relationship: 'MOTHER', phone: '', email: '',
  source: 'WALK_IN', notes: '',
}

function fromEnquiry(e: Enquiry): Fields {
  return {
    childFirstName: e.childFirstName,
    childLastName: e.childLastName,
    dateOfBirth: e.dateOfBirth ?? '',
    gender: e.gender ?? '',
    classId: e.classId ?? '',
    parentFirstName: e.parentFirstName,
    parentLastName: e.parentLastName,
    relationship: e.relationship,
    phone: e.phone,
    email: e.email ?? '',
    source: e.source,
    notes: e.notes ?? '',
  }
}

/**
 * Records an enquiry, or corrects one. Only what a first phone call usually
 * gives is required: the child's name, a parent's name and a phone number.
 */
export function EnquiryFormDialog({ open, enquiry, onClose, onSaved }: {
  open: boolean
  /** Given: correct this enquiry. Absent: record a new one. */
  enquiry?: Enquiry
  onClose: () => void
  onSaved?: (enquiry: Enquiry) => void
}) {
  const queryClient = useQueryClient()
  const toast = useToast()
  const button = useSaved()
  const [fields, setFields] = useState<Fields>(enquiry ? fromEnquiry(enquiry) : EMPTY)
  const [touched, setTouched] = useState(false)
  const [error, setError] = useState<string | null>(null)

  const classes = useQuery({ queryKey: ['academics', 'classes'], queryFn: fetchClasses, enabled: open })

  const set = <K extends keyof Fields>(key: K, value: Fields[K]) => setFields((f) => ({ ...f, [key]: value }))

  const problems: Partial<Record<keyof Fields, string>> = {}
  if (!fields.childFirstName.trim()) problems.childFirstName = "The child's first name is required"
  if (!fields.childLastName.trim()) problems.childLastName = "The child's last name is required"
  if (!fields.parentFirstName.trim()) problems.parentFirstName = "The parent's first name is required"
  if (!fields.parentLastName.trim()) problems.parentLastName = "The parent's last name is required"
  if (!fields.phone.trim()) problems.phone = 'A phone number is required'
  else if (!isPhoneNumber(fields.phone.trim())) problems.phone = PHONE_MESSAGE
  if (fields.email.trim() && !EMAIL.test(fields.email.trim())) problems.email = 'Enter a valid email address'
  if (fields.dateOfBirth && fields.dateOfBirth >= localToday()) problems.dateOfBirth = 'Date of birth must be in the past'
  const valid = Object.keys(problems).length === 0

  const save = useMutation({
    mutationFn: () => {
      const payload = {
        childFirstName: fields.childFirstName.trim(),
        childLastName: fields.childLastName.trim(),
        dateOfBirth: fields.dateOfBirth || undefined,
        gender: fields.gender || undefined,
        classId: fields.classId || undefined,
        parentFirstName: fields.parentFirstName.trim(),
        parentLastName: fields.parentLastName.trim(),
        relationship: fields.relationship,
        phone: fields.phone.trim(),
        email: fields.email.trim() || undefined,
        source: fields.source,
        notes: fields.notes.trim() || undefined,
      }
      return enquiry ? updateEnquiry(enquiry.id, payload) : createEnquiry(payload)
    },
    onSuccess: (saved) => {
      void queryClient.invalidateQueries({ queryKey: ['enquiries'] })
      toast.success(enquiry ? 'Enquiry updated.' : `Enquiry ${saved.enquiryNumber} recorded.`)
      button.markSavedThen(() => {
        onSaved?.(saved)
        close()
      })
    },
    onError: (err) => setError(err instanceof ApiError ? err.message : 'Could not save the enquiry.'),
  })

  function close() {
    setFields(enquiry ? fromEnquiry(enquiry) : EMPTY)
    setTouched(false)
    setError(null)
    onClose()
  }

  function submit() {
    setTouched(true)
    setError(null)
    if (valid) save.mutate()
  }

  const shown = (key: keyof Fields) => (touched ? problems[key] : undefined)

  return (
    <Modal
      open={open}
      onClose={close}
      size="md"
      title={enquiry ? `Edit enquiry ${enquiry.enquiryNumber}` : 'New enquiry'}
      description={enquiry ? undefined : 'A family asking about a place. Admit from it later without typing anything again.'}
      footer={
        <>
          <Button variant="secondary" onClick={close}>Cancel</Button>
          <Button onClick={submit} isLoading={save.isPending} saved={button.saved}>{enquiry ? 'Save changes' : 'Record enquiry'}</Button>
        </>
      }
    >
      <div className="space-y-5">
        <fieldset className="grid gap-4 sm:grid-cols-2">
          <legend className="mb-2 text-sm font-semibold text-ink-900">The child</legend>
          <Text id="enq-child-first" label="First name" required value={fields.childFirstName}
            error={shown('childFirstName')} onChange={(v) => set('childFirstName', v)} maxLength={80} />
          <Text id="enq-child-last" label="Last name" required value={fields.childLastName}
            error={shown('childLastName')} onChange={(v) => set('childLastName', v)} maxLength={80} />
          <Text id="enq-dob" label="Date of birth" type="date" value={fields.dateOfBirth}
            error={shown('dateOfBirth')} onChange={(v) => set('dateOfBirth', v)} max={localToday()} />
          <div>
            <label htmlFor="enq-gender" className="mb-1 block text-sm font-medium text-ink-700">Gender</label>
            <select id="enq-gender" className={fieldStyles} value={fields.gender}
              onChange={(e) => set('gender', e.target.value as Gender | '')}>
              <option value="">Not given</option>
              <option value="FEMALE">Female</option>
              <option value="MALE">Male</option>
              <option value="OTHER">Other</option>
            </select>
          </div>
          <div className="sm:col-span-2">
            <label htmlFor="enq-class" className="mb-1 block text-sm font-medium text-ink-700">Class wanted</label>
            <select id="enq-class" className={fieldStyles} value={fields.classId} onChange={(e) => set('classId', e.target.value)}>
              <option value="">{classes.isPending ? 'Loading classes…' : 'Not decided'}</option>
              {classes.data?.map((c) => <option key={c.id} value={c.id}>{c.name}</option>)}
            </select>
          </div>
        </fieldset>

        <fieldset className="grid gap-4 sm:grid-cols-2">
          <legend className="mb-2 text-sm font-semibold text-ink-900">The parent</legend>
          <Text id="enq-parent-first" label="First name" required value={fields.parentFirstName}
            error={shown('parentFirstName')} onChange={(v) => set('parentFirstName', v)} maxLength={80} />
          <Text id="enq-parent-last" label="Last name" required value={fields.parentLastName}
            error={shown('parentLastName')} onChange={(v) => set('parentLastName', v)} maxLength={80} />
          <div>
            <label htmlFor="enq-relationship" className="mb-1 block text-sm font-medium text-ink-700">Relationship</label>
            <select id="enq-relationship" className={fieldStyles} value={fields.relationship}
              onChange={(e) => set('relationship', e.target.value as Relationship)}>
              {RELATIONSHIPS.map((r) => <option key={r} value={r}>{RELATIONSHIP_LABELS[r]}</option>)}
            </select>
          </div>
          <Text id="enq-phone" label="Phone" required type="tel" value={fields.phone} placeholder="+91 98450 12345"
            error={shown('phone')} onChange={(v) => set('phone', v)} maxLength={30} />
          <div className="sm:col-span-2">
            <Text id="enq-email" label="Email" type="email" value={fields.email}
              error={shown('email')} onChange={(v) => set('email', v)} maxLength={255} />
          </div>
        </fieldset>

        <fieldset className="grid gap-4 sm:grid-cols-2">
          <legend className="mb-2 text-sm font-semibold text-ink-900">The enquiry</legend>
          <div>
            <label htmlFor="enq-source" className="mb-1 block text-sm font-medium text-ink-700">How they heard of us</label>
            <select id="enq-source" className={fieldStyles} value={fields.source}
              onChange={(e) => set('source', e.target.value as EnquirySource)}>
              {SOURCES.map((s) => <option key={s} value={s}>{ENQUIRY_SOURCE_LABELS[s]}</option>)}
            </select>
          </div>
          <div className="sm:col-span-2">
            <label htmlFor="enq-notes" className="mb-1 block text-sm font-medium text-ink-700">Notes</label>
            <textarea id="enq-notes" rows={3} maxLength={2000} className={fieldStyles} value={fields.notes}
              placeholder="For example: has an elder sister in Grade 7; wants the bus from Jayanagar"
              onChange={(e) => set('notes', e.target.value)} />
          </div>
        </fieldset>

        {error && <p role="alert" className="text-sm text-danger-700">{error}</p>}
      </div>
    </Modal>
  )
}

/** A labelled text field with its error underneath. */
function Text({ id, label, value, onChange, error, required, type = 'text', placeholder, maxLength, max }: {
  id: string
  label: string
  value: string
  onChange: (value: string) => void
  error?: string
  required?: boolean
  type?: string
  placeholder?: string
  maxLength?: number
  max?: string
}) {
  return (
    <div>
      <label htmlFor={id} className="mb-1 block text-sm font-medium text-ink-700">
        {label}
        {required && <span className="text-danger-600" aria-hidden="true"> *</span>}
      </label>
      <input id={id} type={type} className={fieldStyles} value={value} placeholder={placeholder} maxLength={maxLength}
        max={max} required={required} aria-invalid={error ? true : undefined}
        aria-describedby={error ? `${id}-error` : undefined} onChange={(e) => onChange(e.target.value)} />
      {error && <p id={`${id}-error`} className="mt-1 text-xs text-danger-700">{error}</p>}
    </div>
  )
}
