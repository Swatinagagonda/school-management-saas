import { zodResolver } from '@hookform/resolvers/zod'
import { useAuth } from '@/features/auth/AuthProvider'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { AlertCircle, Inbox, Trash2, UserPlus } from 'lucide-react'
import { useEffect, useRef } from 'react'
import { useFieldArray, useForm } from 'react-hook-form'
import { Link, useNavigate, useParams, useSearchParams } from 'react-router-dom'
import { z } from 'zod'
import { isPhoneNumber, PHONE_MESSAGE } from '@/lib/phone'
import { ApiError } from '@/api/client'
import { fetchCampuses } from '@/api/endpoints/schoolAdmin'
import { enrolStudent, fetchClasses, fetchEnrollmentHistory, transferEnrollment } from '@/api/endpoints/academics'
import { fetchFirstBill } from '@/api/endpoints/finance'
import { Alert } from '@/components/ui/Alert'
import { fetchEnquiry } from '@/api/endpoints/enquiries'
import { addGuardian, admitStudent, fetchStudent, removeGuardian, removeStudentPhoto, updateStudent, uploadStudentPhoto } from '@/api/endpoints/students'
import type { Gender, GuardianMatch, GuardianRequest, Relationship, StudentRequest } from '@/api/types'
import { Button } from '@/components/ui/Button'
import { Card, CardBody, CardHeader } from '@/components/ui/Card'
import { Input } from '@/components/ui/Input'
import { PageContainer, PageHeader } from '@/components/layout/PageHeader'
import { ErrorState, Skeleton } from '@/components/ui/States'
import { useState } from 'react'
import { fieldStyles } from '@/components/ui/fieldStyles'
import { cn } from '@/lib/cn'
import { useSaved } from '@/lib/useSaved'
import { GuardianMatchPrompt } from './GuardianMatchPrompt'
import { PhotoCard } from '@/components/data/PhotoCard'
import { afterProfile, canBillAtAdmission } from './admission/admissionPaths'
import { AdmissionSteps } from './admission/AdmissionSteps'

/**
 * Mirrors StudentRequest on the backend.
 *
 * <p>No admission number and no status: both are server-controlled, and a
 * client cannot set what it cannot send.
 */
const guardianSchema = z.object({
  firstName: z.string().max(80),
  lastName: z.string().max(80),
  phone: z.string().refine((v) => !v || isPhoneNumber(v), PHONE_MESSAGE),
  email: z.string().email('Enter a valid email address').or(z.literal('')),
  occupation: z.string().max(100),
  relationship: z.string().min(1, 'Relationship is required'),
  primary: z.boolean(),
  emergencyContact: z.boolean(),
  canPickup: z.boolean(),
  /** Set when the clerk links a parent already on file. */
  existingGuardianId: z.string(),
})
  // A parent row left empty is simply not saved (owner, 2026-12-07: the Father row is open from the start, so an
  // admission with no parent yet must still go through). Once anything is typed, name and phone are needed.
  .superRefine((g, ctx) => {
    if (isBlankParent(g)) return
    if (!g.phone) ctx.addIssue({ code: 'custom', path: ['phone'], message: 'Phone number is required' })
    if (!g.firstName.trim()) ctx.addIssue({ code: 'custom', path: ['firstName'], message: 'First name is required' })
    if (!g.lastName.trim()) ctx.addIssue({ code: 'custom', path: ['lastName'], message: 'Last name is required' })
  })

/** A parent row with nothing typed in it: not saved. */
function isBlankParent(g: { firstName: string; lastName: string; phone: string; existingGuardianId: string }): boolean {
  return !g.firstName.trim() && !g.lastName.trim() && !g.phone.trim() && !g.existingGuardianId
}

/** A parent row as the server takes it. */
function toGuardian(g: FormValues['guardians'][number]): GuardianRequest {
  return {
    firstName: g.firstName,
    lastName: g.lastName,
    phone: g.phone,
    email: g.email || undefined,
    occupation: g.occupation || undefined,
    relationship: g.relationship as Relationship,
    primary: g.primary,
    emergencyContact: g.emergencyContact,
    canPickup: g.canPickup,
    existingGuardianId: g.existingGuardianId || undefined,
  }
}

/** An empty parent row: Father, the main contact, open from the start of an admission (owner, 2026-12-07). */
function blankParent(relationship: string, first: boolean) {
  return {
    firstName: '', lastName: '', phone: '', email: '', occupation: '', relationship,
    primary: first, emergencyContact: first, canPickup: true, existingGuardianId: '',
  }
}

const schema = z
  .object({
    firstName: z.string().min(1, 'First name is required').max(80),
    lastName: z.string().min(1, 'Last name is required').max(80),
    dateOfBirth: z.string().min(1, 'Date of birth is required'),
    gender: z.string().min(1, 'Gender is required'),
    admissionDate: z.string().min(1, 'Admission date is required'),
    campusId: z.string(),
    previousSchool: z.string().max(200),
    /** Admission only: place the student in a section straight away. */
    classId: z.string(),
    sectionId: z.string(),
    rollNumber: z.string().max(20),
    bloodGroup: z.string().max(5),
    nationality: z.string().max(60),
    religion: z.string().max(60),
    phone: z.string().max(30).refine(isPhoneNumber, PHONE_MESSAGE),
    email: z.string().email('Enter a valid email address').or(z.literal('')),
    address: z.string().max(500),
    city: z.string().max(100),
    guardians: z.array(guardianSchema),
  })
  // Cross-field rule. The server enforces it independently -- this is only
  // here so the user finds out before submitting.
  .refine((v) => !v.classId || Boolean(v.sectionId), {
    message: 'Choose a section, or set the class back to "Not yet"',
    path: ['sectionId'],
  })
  .refine((v) => !v.dateOfBirth || !v.admissionDate || v.admissionDate >= v.dateOfBirth, {
    message: 'Admission date cannot be before the date of birth',
    path: ['admissionDate'],
  })

type FormValues = z.infer<typeof schema>

const RELATIONSHIPS: Relationship[] = [
  'FATHER', 'MOTHER', 'GUARDIAN', 'GRANDPARENT', 'SIBLING', 'OTHER',
]

/**
 * `admission`: step 1 again for a student just admitted (owner, 2026-12-11): back from Fees or Documents, the
 * saved profile opens in this form with the admission steps on top, not the full profile page; saving goes on to
 * the next step.
 */
export function StudentFormPage({ admission = false }: { admission?: boolean } = {}) {
  const { id } = useParams<{ id: string }>()
  const button = useSaved()
  const isEdit = Boolean(id)
  // The class, the parents and the photo: on a new admission, and on step 1 again (owner, 2026-12-11, "ok a").
  const placing = !isEdit || admission
  // Documents handed in at admission (owner, 2026-11-06), recorded once the student is admitted.
  // The photo chosen before the student exists; uploaded right after the student is saved (owner, 2026-11-06).
  const [photo, setPhoto] = useState<{ file: File; url: string } | null>(null)
  // Admitting from an enquiry: the form starts filled in from it, and saving
  // marks it admitted in the same step. See EnquiryService.admit.
  const [params] = useSearchParams()
  const enquiryId = isEdit ? null : params.get('enquiry')
  const navigate = useNavigate()
  const queryClient = useQueryClient()
  const [formError, setFormError] = useState<string | null>(null)

  // The campus list is school settings (school:read): the principal admits without it (2026-11-18).
  const { can } = useAuth()
  const { data: campuses } = useQuery({
    queryKey: ['settings', 'campuses'],
    queryFn: fetchCampuses,
    enabled: can('school:read'),
  })

  const { data: classes } = useQuery({
    queryKey: ['academics', 'classes'],
    queryFn: fetchClasses,
    enabled: placing,
  })

  const existing = useQuery({
    queryKey: ['students', id],
    queryFn: () => fetchStudent(id!),
    enabled: isEdit,
  })

  // Step 1 again: where the student sits now, and whether the first bill was already made (owner, 2026-12-11).
  const history = useQuery({
    queryKey: ['students', id, 'enrollments'],
    queryFn: () => fetchEnrollmentHistory(id!),
    enabled: admission && isEdit,
  })
  const current = history.data?.find((e) => e.status === 'ENROLLED')
  const firstBill = useQuery({
    queryKey: ['students', id, 'first-bill'],
    queryFn: () => fetchFirstBill(id!),
    enabled: admission && isEdit && canBillAtAdmission(can),
    retry: false,
  })
  const savedParents = admission ? existing.data?.guardians ?? [] : []
  const dropParent = useMutation({
    mutationFn: (guardianId: string) => removeGuardian(id!, guardianId),
    onSuccess: (student) => queryClient.setQueryData(['students', id], student),
  })

  const enquiry = useQuery({
    queryKey: ['enquiries', 'one', enquiryId],
    queryFn: () => fetchEnquiry(enquiryId!),
    enabled: Boolean(enquiryId),
  })

  const {
    register,
    handleSubmit,
    control,
    reset,
    setError,
    setValue,
    watch,
    formState: { errors, isSubmitting },
  } = useForm<FormValues>({
    resolver: zodResolver(schema),
    defaultValues: {
      firstName: '', lastName: '', dateOfBirth: '', gender: '', admissionDate: '',
      campusId: '', previousSchool: '', classId: '', sectionId: '', rollNumber: '',
      bloodGroup: '', nationality: '', religion: '',
      phone: '', email: '', address: '', city: '',
      // The Father row is open from the start of a new admission (owner, 2026-12-07). Editing starts with none: a row
      // drawn before the saved student fills the form left a half-made parent behind that blocked Save (2026-12-11).
      guardians: isEdit ? [] : [blankParent('FATHER', true)],
    },
  })

  const guardians = useFieldArray({ control, name: 'guardians' })
  const chosenClass = classes?.find((c) => c.id === watch('classId'))

  // Parents linked from the "already on file" prompt, by the field's stable
  // id -- indexes shift when a guardian above is removed.
  const [linked, setLinked] = useState<Record<string, GuardianMatch>>({})
  // A parent's extra details (email, occupation, who may collect the child), shown on "More" (owner, 2026-12-07).
  const [moreFor, setMoreFor] = useState<Record<string, boolean>>({})

  function linkGuardian(fieldId: string, index: number, match: GuardianMatch) {
    setLinked((current) => ({ ...current, [fieldId]: match }))
    // The server uses the record on file; these only keep the form valid and
    // show the clerk who was linked.
    setValue(`guardians.${index}.firstName`, match.firstName, { shouldValidate: true })
    setValue(`guardians.${index}.lastName`, match.lastName, { shouldValidate: true })
    setValue(`guardians.${index}.phone`, match.phone, { shouldValidate: true })
    setValue(`guardians.${index}.existingGuardianId`, match.id)
  }

  function unlinkGuardian(fieldId: string, index: number) {
    setLinked(({ [fieldId]: _removed, ...rest }) => rest)
    setValue(`guardians.${index}.existingGuardianId`, '')
  }

  const loaded = useRef(false)
  useEffect(() => {
    if (!existing.data) return
    // Step 1 again: filled in once; a later refresh (a photo, a parent removed) keeps what was typed.
    if (admission && loaded.current) return
    loaded.current = true
    const s = existing.data
    reset({
      firstName: s.firstName,
      lastName: s.lastName,
      dateOfBirth: s.dateOfBirth,
      gender: s.gender,
      admissionDate: s.admissionDate,
      campusId: s.campusId ?? '',
      previousSchool: s.previousSchool ?? '',
      classId: '',
      sectionId: '',
      rollNumber: '',
      bloodGroup: s.bloodGroup ?? '',
      nationality: s.nationality ?? '',
      religion: s.religion ?? '',
      phone: s.phone ?? '',
      email: s.email ?? '',
      address: s.address ?? '',
      city: s.city ?? '',
      // Guardians are edited from the detail screen, where they can be added
      // and removed individually against the real records.
      guardians: [],
    })
  }, [existing.data, reset, admission])

  // Step 1 again: the class and section the student is in now, once the class list is there to show them.
  const placed = useRef(false)
  useEffect(() => {
    if (!admission || placed.current || !existing.data || !history.data || !classes) return
    placed.current = true
    if (current) {
      setValue('classId', current.classId)
      setValue('sectionId', current.sectionId)
      setValue('rollNumber', current.rollNumber ?? '')
    }
  }, [admission, existing.data, history.data, classes, current, setValue])

  // Filled in from the enquiry once, when it arrives; after that the form is
  // the clerk's. Nothing from the enquiry is typed again. It waits for the
  // classes too: a select cannot show a class whose option is not there yet.
  const prefilled = useRef(false)
  useEffect(() => {
    if (!enquiry.data || !classes || prefilled.current) return
    prefilled.current = true
    const e = enquiry.data
    reset({
      firstName: e.childFirstName, lastName: e.childLastName, dateOfBirth: e.dateOfBirth ?? '', gender: e.gender ?? '',
      admissionDate: '', campusId: '', previousSchool: '', classId: e.classId ?? '', sectionId: '', rollNumber: '',
      bloodGroup: '', nationality: '', religion: '',
      phone: '', email: '', address: '', city: '',
      guardians: [{
        firstName: e.parentFirstName, lastName: e.parentLastName, phone: e.phone, email: e.email ?? '',
        occupation: '', relationship: e.relationship,
        primary: true, emergencyContact: true, canPickup: true, existingGuardianId: '',
      }],
    })
  }, [enquiry.data, classes, reset])

  /** Step 1 again (owner, 2026-12-11): place or move the student, then add the new parents. */
  async function saveAdmissionExtras(values: FormValues) {
    const section = values.sectionId
    if (section && section !== current?.sectionId) {
      const rollNumber = values.rollNumber || undefined
      if (current) await transferEnrollment(current.id, { sectionId: section, rollNumber })
      else await enrolStudent({ studentId: id!, sectionId: section, rollNumber })
    }
    // Each parent added is taken off the form, so trying again after a failure never adds one twice.
    const rows = values.guardians.map((g, index) => ({ g, index })).filter(({ g }) => !isBlankParent(g))
    const added: number[] = []
    try {
      for (const { g, index } of rows) {
        await addGuardian(id!, toGuardian(g))
        added.push(index)
      }
    } finally {
      if (added.length) guardians.remove(added)
    }
  }

  const mutation = useMutation({
    mutationFn: async ({ payload, values }: { payload: StudentRequest; values: FormValues }) => {
      if (!isEdit) return enquiryId ? admitStudent(payload, enquiryId) : admitStudent(payload)
      const saved = await updateStudent(id!, payload)
      if (admission) await saveAdmissionExtras(values)
      return saved
    },
    onSuccess: async (student) => {
      if (!isEdit && photo) {
        // A photo that fails to upload can be added later on the student's page; the admission stands.
        await uploadStudentPhoto(student.id, photo.file).catch(() => undefined)
      }
      void queryClient.invalidateQueries({ queryKey: ['students'] })
      void queryClient.invalidateQueries({ queryKey: ['dashboard'] })
      if (admission) void queryClient.invalidateQueries({ queryKey: ['enrollments'] })
      if (enquiryId) void queryClient.invalidateQueries({ queryKey: ['enquiries'] })
      // A new admission goes on to Fees for whoever bills (owner, 2026-12-07), else Documents (2026-11-06).
      button.markSavedThen(() => navigate(isEdit && !admission ? `/students/${student.id}` : afterProfile(student.id, canBillAtAdmission(can))))
    },
  })

  // Save never fails silently (owner, 2026-12-11): when something blocks it, say so beside the button too.
  const [blocked, setBlocked] = useState(false)
  function onInvalid() {
    setBlocked(true)
  }

  async function onSubmit(values: FormValues) {
    setBlocked(false)
    setFormError(null)
    try {
      await mutation.mutateAsync({ values, payload: {
        firstName: values.firstName,
        lastName: values.lastName,
        dateOfBirth: values.dateOfBirth,
        gender: values.gender as Gender,
        admissionDate: values.admissionDate,
        campusId: values.campusId || undefined,
        previousSchool: values.previousSchool || undefined,
        // Placement happens on admission only; afterwards it is a transfer.
        sectionId: isEdit ? undefined : values.sectionId || undefined,
        rollNumber: isEdit ? undefined : values.rollNumber || undefined,
        bloodGroup: values.bloodGroup || undefined,
        nationality: values.nationality || undefined,
        religion: values.religion || undefined,
        // No photoUrl: the server keeps the photo on file when none is sent.
        phone: values.phone || undefined,
        email: values.email || undefined,
        address: values.address || undefined,
        city: values.city || undefined,
        guardians: isEdit
          ? undefined
          : values.guardians.filter((g) => !isBlankParent(g)).map(toGuardian),
      } })
    } catch (err) {
      if (err instanceof ApiError) {
        // Field errors from the server land beside the field they concern.
        const fieldErrors = err.fieldErrorMap()
        const keys = Object.keys(fieldErrors)
        if (keys.length > 0) {
          keys.forEach((field) => {
            if (field in values) {
              setError(field as keyof FormValues, { message: fieldErrors[field] })
            }
          })
        } else {
          setFormError(err.message)
        }
      } else {
        setFormError('Could not save this student.')
      }
    }
  }

  // Step 1 again: the roll number belongs to the section, so it changes only with a new section.
  const rollLocked = admission && Boolean(current) && watch('sectionId') === current?.sectionId
  const billStays = admission && Boolean(firstBill.data?.existing) && Boolean(current)
    && Boolean(watch('classId')) && watch('classId') !== current?.classId

  if (isEdit && existing.isPending) {
    return (
      <PageContainer width="narrow">
        <PageHeader title="Edit student" />
        <Card>
          <CardBody className="space-y-4" role="status" aria-label="Loading">
            <span className="sr-only">Loading</span>
            {[0, 1, 2, 3].map((i) => <Skeleton key={i} className="h-10 w-full" />)}
          </CardBody>
        </Card>
      </PageContainer>
    )
  }

  if (isEdit && existing.isError) {
    return (
      <PageContainer width="narrow">
        <PageHeader title="Edit student" />
        <ErrorState
          message={
            existing.error instanceof ApiError
              ? existing.error.message
              : 'An unexpected error occurred.'
          }
          onRetry={() => void existing.refetch()}
        />
      </PageContainer>
    )
  }

  return (
    <PageContainer width="narrow">
      {(!isEdit || admission) && <AdmissionSteps current="profile" studentId={admission ? id : undefined} />}
      <PageHeader
        title={isEdit && !admission ? 'Edit student' : 'Admit student'}
        description={
          isEdit
            ? `Admission number ${existing.data?.admissionNumber ?? ''}`
            : 'The admission number is generated automatically.'
        }
      />

      <form onSubmit={handleSubmit(onSubmit, onInvalid)} noValidate className="space-y-6">
        {enquiry.data && (
          <div
            role="status"
            className="flex items-start gap-2 rounded-lg border border-brand-100 bg-brand-50/70 px-3 py-2.5 text-sm text-brand-800"
          >
            <Inbox className="mt-0.5 size-4 shrink-0" aria-hidden="true" />
            <span>
              Filled in from enquiry <strong>{enquiry.data.enquiryNumber}</strong>.{' '}
              {enquiry.data.status === 'ADMITTED'
                ? `It was already admitted as ${enquiry.data.studentAdmissionNumber}, so admitting again will be refused.`
                : enquiry.data.status === 'CLOSED'
                  ? 'It is closed: reopen it on the Enquiries page before admitting.'
                  : 'Check the details, add what is missing, and admit; the enquiry is marked admitted at the same time.'}{' '}
              <Link to="/enquiries" className="font-medium underline hover:text-brand-900">Back to enquiries</Link>
            </span>
          </div>
        )}
        {enquiry.isError && (
          <div role="alert" className="rounded-lg border border-danger-100 bg-danger-50/70 px-3 py-2.5 text-sm text-danger-700">
            The enquiry could not be loaded, so nothing was filled in. You can still admit the student by hand.
          </div>
        )}
        {formError && (
          <div
            role="alert"
            className="flex items-start gap-2 rounded-lg border border-danger-100 bg-danger-50/70 px-3 py-2.5 text-sm text-danger-700"
          >
            <AlertCircle className="mt-0.5 size-4 shrink-0" aria-hidden="true" />
            <span>{formError}</span>
          </div>
        )}

        <Card>
          <CardHeader title="Student details" />
          <CardBody className="grid gap-4 sm:grid-cols-2">
            <Input label="First name" required error={errors.firstName?.message} {...register('firstName')} />
            <Input label="Last name" required error={errors.lastName?.message} {...register('lastName')} />
            <Input
              label="Date of birth"
              type="date"
              required
              error={errors.dateOfBirth?.message}
              {...register('dateOfBirth')}
            />

            <div>
              <label htmlFor="gender" className="mb-1.5 block text-sm font-medium text-ink-700">
                Gender <span className="text-danger-600">*</span>
              </label>
              <select
                id="gender"
                className={fieldStyles}
                {...register('gender')}
              >
                <option value="">Select</option>
                <option value="MALE">Male</option>
                <option value="FEMALE">Female</option>
                <option value="OTHER">Other</option>
              </select>
              {errors.gender && (
                <p role="alert" className="mt-1.5 text-xs text-danger-600">{errors.gender.message}</p>
              )}
            </div>

            <Input
              label="Admission date"
              type="date"
              required
              error={errors.admissionDate?.message}
              {...register('admissionDate')}
            />

            <div>
              <label htmlFor="campusId" className="mb-1.5 block text-sm font-medium text-ink-700">
                Campus
              </label>
              <select
                id="campusId"
                className={fieldStyles}
                {...register('campusId')}
              >
                <option value="">Primary campus</option>
                {campuses?.map((c) => (
                  <option key={c.id} value={c.id}>{c.name}</option>
                ))}
              </select>
            </div>

            {placing && (
              <>
                <div>
                  <label htmlFor="classId" className="mb-1.5 block text-sm font-medium text-ink-700">
                    Class
                  </label>
                  <select
                    id="classId"
                    className={fieldStyles}
                    {...register('classId', { onChange: () => { setValue('sectionId', ''); if (admission) setValue('rollNumber', '') } })}
                  >
                    <option value="">Not yet — place later</option>
                    {classes?.map((c) => (
                      <option key={c.id} value={c.id}>{c.name}</option>
                    ))}
                  </select>
                </div>
                <div>
                  <label htmlFor="sectionId" className="mb-1.5 block text-sm font-medium text-ink-700">
                    Section
                  </label>
                  <select
                    id="sectionId"
                    className={fieldStyles}
                    // Step 1 again: a roll number belongs to its section, so a new section starts without one.
                    {...register('sectionId', {
                      onChange: (e) => {
                        if (admission && current) setValue('rollNumber', e.target.value === current.sectionId ? current.rollNumber ?? '' : '')
                      },
                    })}
                  >
                    <option value="">{chosenClass ? 'Choose a section' : 'Choose a class first'}</option>
                    {chosenClass?.sections.map((s) => (
                      <option key={s.id} value={s.id}>{s.name}</option>
                    ))}
                  </select>
                </div>
                <Input
                  label="Roll number"
                  hint={rollLocked ? 'Changed from the class list, or with a new section' : 'Optional'}
                  disabled={rollLocked}
                  error={errors.rollNumber?.message}
                  {...register('rollNumber')}
                />
                {/* "ok a" (owner, 2026-12-11): a class change after the first bill is allowed; the bill stays. */}
                {billStays && (
                  <div className="sm:col-span-2">
                    <Alert tone="warning">
                      The fee bill made for {current?.className} stays as it is; change it from Fee bills.
                    </Alert>
                  </div>
                )}
              </>
            )}

            <Input label="Previous school" error={errors.previousSchool?.message} {...register('previousSchool')} />
            <Input label="Blood group" error={errors.bloodGroup?.message} {...register('bloodGroup')} />
            <Input
              label="Nationality"
              placeholder="e.g. Indian"
              error={errors.nationality?.message}
              {...register('nationality')}
            />
            <Input label="Religion" error={errors.religion?.message} {...register('religion')} />
            <Input label="Phone" error={errors.phone?.message} {...register('phone')} />
            <Input label="Email" type="email" error={errors.email?.message} {...register('email')} />
            <Input label="City" error={errors.city?.message} {...register('city')} />
            <div className="sm:col-span-2">
              <Input label="Address" error={errors.address?.message} {...register('address')} />
            </div>
          </CardBody>
        </Card>

        {placing && (
          <Card>
            <CardHeader
              title="Guardians"
              description="Enter the parent's phone number first: if they are already on file, siblings can share one record. Leave it empty to add guardians later."
              action={
                <Button
                  type="button"
                  variant="secondary"
                  size="sm"
                  leftIcon={<UserPlus className="size-4" aria-hidden="true" />}
                  onClick={() => {
                    // Mother next if there is a Father row and no Mother yet; otherwise another guardian.
                    const has = (r: string) => watch('guardians').some((g) => g.relationship === r)
                    const next = has('FATHER') && !has('MOTHER') ? 'MOTHER' : has('MOTHER') && !has('FATHER') ? 'FATHER' : 'GUARDIAN'
                    guardians.append(blankParent(next, guardians.fields.length === 0 && savedParents.length === 0))
                  }}
                >
                  Add guardian
                </Button>
              }
            />
            <CardBody className="space-y-4">
              {/* Step 1 again: the parents already saved, each removable (owner, 2026-12-11). */}
              {savedParents.map((g) => (
                <div key={g.id} className="flex items-center justify-between gap-3 rounded-md border border-ink-200 p-3">
                  <div className="min-w-0">
                    <p className="truncate text-sm font-medium text-ink-900">{g.fullName}</p>
                    <p className="truncate text-xs text-ink-600">
                      {g.relationship.charAt(0) + g.relationship.slice(1).toLowerCase()} · {g.phone}{g.primary ? ' · Main contact' : ''}
                    </p>
                  </div>
                  <Button
                    type="button"
                    variant="dangerGhost"
                    size="sm"
                    isLoading={dropParent.isPending && dropParent.variables === g.id}
                    onClick={() => dropParent.mutate(g.id)}
                    leftIcon={<Trash2 className="size-4" aria-hidden="true" />}
                    aria-label={`Remove ${g.fullName}`}
                  >
                    Remove
                  </Button>
                </div>
              ))}
              {dropParent.isError && (
                <p role="alert" className="text-sm text-danger-700">
                  {dropParent.error instanceof ApiError ? dropParent.error.message : 'Could not remove this guardian.'}
                </p>
              )}
              {guardians.fields.length === 0 && savedParents.length === 0 && (
                <p className="text-sm text-ink-500">
                  No guardians added. You can also add them later from the student's page.
                </p>
              )}

              {guardians.fields.map((field, index) => (
                <div key={field.id} className="rounded-md border border-ink-200 p-4">
                  <div className="mb-3 flex items-center justify-between">
                    <p className="text-sm font-medium text-ink-700">
                      {(() => {
                        const r = watch(`guardians.${index}.relationship`) ?? ''
                        return r ? r.charAt(0) + r.slice(1).toLowerCase() : `Guardian ${index + 1}`
                      })()}
                    </p>
                    <Button
                      type="button"
                      variant="dangerGhost"
                      size="sm"
                      onClick={() => {
                        unlinkGuardian(field.id, index)
                        guardians.remove(index)
                      }}
                      leftIcon={<Trash2 className="size-4" aria-hidden="true" />}
                    >
                      Remove
                    </Button>
                  </div>

                  <div className="grid gap-3 sm:grid-cols-2">
                    <Input
                      label="Phone"
                      required
                      readOnly={Boolean(linked[field.id])}
                      error={errors.guardians?.[index]?.phone?.message}
                      {...register(`guardians.${index}.phone`)}
                    />
                    <div className="sm:col-span-2">
                      <GuardianMatchPrompt
                        phone={watch(`guardians.${index}.phone`) ?? ''}
                        linked={linked[field.id] ?? null}
                        onLink={(match) => linkGuardian(field.id, index, match)}
                        onUnlink={() => unlinkGuardian(field.id, index)}
                      />
                    </div>
                    <Input
                      label="First name"
                      required
                      readOnly={Boolean(linked[field.id])}
                      error={errors.guardians?.[index]?.firstName?.message}
                      {...register(`guardians.${index}.firstName`)}
                    />
                    <Input
                      label="Last name"
                      required
                      readOnly={Boolean(linked[field.id])}
                      error={errors.guardians?.[index]?.lastName?.message}
                      {...register(`guardians.${index}.lastName`)}
                    />
                    <div>
                      <label
                        htmlFor={`rel-${index}`}
                        className="mb-1.5 block text-sm font-medium text-ink-700"
                      >
                        Relationship <span className="text-danger-600">*</span>
                      </label>
                      <select
                        id={`rel-${index}`}
                        className={fieldStyles}
                        {...register(`guardians.${index}.relationship`)}
                      >
                        {RELATIONSHIPS.map((r) => (
                          <option key={r} value={r}>
                            {r.charAt(0) + r.slice(1).toLowerCase()}
                          </option>
                        ))}
                      </select>
                    </div>
                    {moreFor[field.id] && (
                      <>
                        <Input
                          label="Email"
                          type="email"
                          error={errors.guardians?.[index]?.email?.message}
                          {...register(`guardians.${index}.email`)}
                        />
                        <Input
                          label="Occupation"
                          error={errors.guardians?.[index]?.occupation?.message}
                          {...register(`guardians.${index}.occupation`)}
                        />
                      </>
                    )}
                  </div>

                  {!moreFor[field.id] && (
                    <button type="button" className="mt-2 text-sm font-medium text-brand-700 hover:underline"
                      onClick={() => setMoreFor((m) => ({ ...m, [field.id]: true }))}>
                      More: email, occupation, contacts
                    </button>
                  )}
                  <div className={cn('mt-3 flex flex-wrap gap-x-6 gap-y-2', !moreFor[field.id] && 'hidden')}>
                    <label className="flex items-center gap-2.5 text-sm text-ink-700">
                      <input
                        type="checkbox"
                        className="size-4 rounded border-ink-300 text-brand-600"
                        {...register(`guardians.${index}.primary`)}
                      />
                      Primary contact
                    </label>
                    <label className="flex items-center gap-2.5 text-sm text-ink-700">
                      <input
                        type="checkbox"
                        className="size-4 rounded border-ink-300 text-brand-600"
                        {...register(`guardians.${index}.emergencyContact`)}
                      />
                      Emergency contact
                    </label>
                    <label className="flex items-center gap-2.5 text-sm text-ink-700">
                      <input
                        type="checkbox"
                        className="size-4 rounded border-ink-300 text-brand-600"
                        {...register(`guardians.${index}.canPickup`)}
                      />
                      May collect the child
                    </label>
                  </div>
                </div>
              ))}
            </CardBody>
          </Card>
        )}

        {/* The profile photo, on the same step: held here and uploaded once the student is saved. */}
        {!isEdit && (
          <PhotoCard
            name="New student"
            firstName="the student"
            photoUrl={photo?.url ?? null}
            canEdit
            inputId="admission-photo-file"
            upload={async (file) => {
              if (photo) URL.revokeObjectURL(photo.url)
              setPhoto({ file, url: URL.createObjectURL(file) })
            }}
            remove={async () => {
              if (photo) URL.revokeObjectURL(photo.url)
              setPhoto(null)
            }}
            invalidate={['admission', 'new-photo']}
            hint="Optional. Saved with the student; it can also be added later."
          />
        )}

        {/* Step 1 again: the saved student's photo, changed straight away (owner, 2026-12-11). */}
        {admission && existing.data && (
          <PhotoCard
            name={existing.data.fullName}
            firstName={existing.data.firstName}
            photoUrl={existing.data.photoUrl ?? null}
            canEdit
            inputId="admission-photo-file"
            upload={(file) => uploadStudentPhoto(id!, file).then((s) => queryClient.setQueryData(['students', id], s))}
            remove={() => removeStudentPhoto(id!).then((s) => queryClient.setQueryData(['students', id], s))}
            invalidate={['students', id]}
          />
        )}

        {/* On a phone the buttons stay at the bottom of the screen. */}
        <div className="sticky bottom-[calc(4.5rem+env(safe-area-inset-bottom))] z-10 -mx-4 flex justify-end gap-3 border-t border-ink-200 bg-canvas/95 px-4 py-3 backdrop-blur sm:static sm:mx-0 sm:border-0 sm:bg-transparent sm:p-0">
          {(blocked || formError) && (
            <p role="alert" className="mr-auto self-center text-sm text-danger-700">
              {formError ?? 'Some details need fixing: see the fields marked in red.'}
            </p>
          )}
          <Button type="button" variant="secondary" onClick={() => navigate('/students')}>
            Cancel
          </Button>
          <Button type="submit" isLoading={isSubmitting} saved={button.saved}>
            {isEdit && !admission ? 'Save changes' : 'Save and continue'}
          </Button>
        </div>
      </form>
    </PageContainer>
  )
}
