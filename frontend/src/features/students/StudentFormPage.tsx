import { zodResolver } from '@hookform/resolvers/zod'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { AlertCircle, Trash2, UserPlus } from 'lucide-react'
import { useEffect } from 'react'
import { useFieldArray, useForm } from 'react-hook-form'
import { useNavigate, useParams } from 'react-router-dom'
import { z } from 'zod'
import { ApiError } from '@/api/client'
import { fetchCampuses } from '@/api/endpoints/schoolAdmin'
import { admitStudent, fetchStudent, updateStudent } from '@/api/endpoints/students'
import type { Gender, Relationship, StudentRequest } from '@/api/types'
import { Button } from '@/components/ui/Button'
import { Card, CardBody, CardHeader } from '@/components/ui/Card'
import { Input } from '@/components/ui/Input'
import { PageContainer, PageHeader } from '@/components/layout/PageHeader'
import { ErrorState, Skeleton } from '@/components/ui/States'
import { useState } from 'react'

/**
 * Mirrors StudentRequest on the backend.
 *
 * <p>No admission number and no status: both are server-controlled, and a
 * client cannot set what it cannot send.
 */
const guardianSchema = z.object({
  firstName: z.string().min(1, 'First name is required').max(80),
  lastName: z.string().min(1, 'Last name is required').max(80),
  phone: z
    .string()
    .min(1, 'Phone number is required')
    .regex(/^[+0-9][0-9 ()+-]{6,29}$/, 'Enter a valid phone number'),
  email: z.string().email('Enter a valid email address').or(z.literal('')),
  occupation: z.string().max(100),
  relationship: z.string().min(1, 'Relationship is required'),
  primary: z.boolean(),
})

const schema = z
  .object({
    firstName: z.string().min(1, 'First name is required').max(80),
    lastName: z.string().min(1, 'Last name is required').max(80),
    dateOfBirth: z.string().min(1, 'Date of birth is required'),
    gender: z.string().min(1, 'Gender is required'),
    admissionDate: z.string().min(1, 'Admission date is required'),
    campusId: z.string(),
    bloodGroup: z.string().max(5),
    phone: z.string().max(30),
    email: z.string().email('Enter a valid email address').or(z.literal('')),
    address: z.string().max(500),
    city: z.string().max(100),
    guardians: z.array(guardianSchema),
  })
  // Cross-field rule. The server enforces it independently -- this is only
  // here so the user finds out before submitting.
  .refine((v) => !v.dateOfBirth || !v.admissionDate || v.admissionDate >= v.dateOfBirth, {
    message: 'Admission date cannot be before the date of birth',
    path: ['admissionDate'],
  })

type FormValues = z.infer<typeof schema>

const RELATIONSHIPS: Relationship[] = [
  'FATHER', 'MOTHER', 'GUARDIAN', 'GRANDPARENT', 'SIBLING', 'OTHER',
]

export function StudentFormPage() {
  const { id } = useParams<{ id: string }>()
  const isEdit = Boolean(id)
  const navigate = useNavigate()
  const queryClient = useQueryClient()
  const [formError, setFormError] = useState<string | null>(null)

  const { data: campuses } = useQuery({
    queryKey: ['settings', 'campuses'],
    queryFn: fetchCampuses,
  })

  const existing = useQuery({
    queryKey: ['students', id],
    queryFn: () => fetchStudent(id!),
    enabled: isEdit,
  })

  const {
    register,
    handleSubmit,
    control,
    reset,
    setError,
    formState: { errors, isSubmitting },
  } = useForm<FormValues>({
    resolver: zodResolver(schema),
    defaultValues: {
      firstName: '', lastName: '', dateOfBirth: '', gender: '', admissionDate: '',
      campusId: '', bloodGroup: '', phone: '', email: '', address: '', city: '',
      guardians: [],
    },
  })

  const guardians = useFieldArray({ control, name: 'guardians' })

  useEffect(() => {
    if (!existing.data) return
    const s = existing.data
    reset({
      firstName: s.firstName,
      lastName: s.lastName,
      dateOfBirth: s.dateOfBirth,
      gender: s.gender,
      admissionDate: s.admissionDate,
      campusId: s.campusId ?? '',
      bloodGroup: s.bloodGroup ?? '',
      phone: s.phone ?? '',
      email: s.email ?? '',
      address: s.address ?? '',
      city: s.city ?? '',
      // Guardians are edited from the detail screen, where they can be added
      // and removed individually against the real records.
      guardians: [],
    })
  }, [existing.data, reset])

  const mutation = useMutation({
    mutationFn: (payload: StudentRequest) =>
      isEdit ? updateStudent(id!, payload) : admitStudent(payload),
    onSuccess: (student) => {
      void queryClient.invalidateQueries({ queryKey: ['students'] })
      void queryClient.invalidateQueries({ queryKey: ['dashboard'] })
      navigate(`/students/${student.id}`)
    },
  })

  async function onSubmit(values: FormValues) {
    setFormError(null)
    try {
      await mutation.mutateAsync({
        firstName: values.firstName,
        lastName: values.lastName,
        dateOfBirth: values.dateOfBirth,
        gender: values.gender as Gender,
        admissionDate: values.admissionDate,
        campusId: values.campusId || undefined,
        bloodGroup: values.bloodGroup || undefined,
        phone: values.phone || undefined,
        email: values.email || undefined,
        address: values.address || undefined,
        city: values.city || undefined,
        guardians: isEdit
          ? undefined
          : values.guardians.map((g) => ({
              firstName: g.firstName,
              lastName: g.lastName,
              phone: g.phone,
              email: g.email || undefined,
              occupation: g.occupation || undefined,
              relationship: g.relationship as Relationship,
              primary: g.primary,
              emergencyContact: false,
              canPickup: true,
            })),
      })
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

  if (isEdit && existing.isPending) {
    return (
      <PageContainer>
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
      <PageContainer>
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
    <PageContainer>
      <PageHeader
        title={isEdit ? 'Edit student' : 'Admit student'}
        description={
          isEdit
            ? `Admission number ${existing.data?.admissionNumber ?? ''}`
            : 'The admission number is generated automatically.'
        }
      />

      <form onSubmit={handleSubmit(onSubmit)} noValidate className="space-y-6">
        {formError && (
          <div
            role="alert"
            className="flex items-start gap-2 rounded-md border border-danger-100 bg-danger-50 px-3 py-2.5 text-sm text-danger-700"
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
                className="min-h-10 w-full rounded-md border border-ink-300 bg-white px-3 text-sm"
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
                className="min-h-10 w-full rounded-md border border-ink-300 bg-white px-3 text-sm"
                {...register('campusId')}
              >
                <option value="">Primary campus</option>
                {campuses?.map((c) => (
                  <option key={c.id} value={c.id}>{c.name}</option>
                ))}
              </select>
            </div>

            <Input label="Blood group" error={errors.bloodGroup?.message} {...register('bloodGroup')} />
            <Input label="Phone" error={errors.phone?.message} {...register('phone')} />
            <Input label="Email" type="email" error={errors.email?.message} {...register('email')} />
            <Input label="City" error={errors.city?.message} {...register('city')} />
            <div className="sm:col-span-2">
              <Input label="Address" error={errors.address?.message} {...register('address')} />
            </div>
          </CardBody>
        </Card>

        {!isEdit && (
          <Card>
            <CardHeader
              title="Guardians"
              description="A guardian already on file with the same phone number is reused, keeping siblings together."
              action={
                <Button
                  type="button"
                  variant="secondary"
                  size="sm"
                  leftIcon={<UserPlus className="size-4" aria-hidden="true" />}
                  onClick={() =>
                    guardians.append({
                      firstName: '', lastName: '', phone: '', email: '',
                      occupation: '', relationship: 'FATHER',
                      primary: guardians.fields.length === 0,
                    })
                  }
                >
                  Add guardian
                </Button>
              }
            />
            <CardBody className="space-y-4">
              {guardians.fields.length === 0 && (
                <p className="text-sm text-ink-500">
                  No guardians added. You can also add them later from the student's page.
                </p>
              )}

              {guardians.fields.map((field, index) => (
                <div key={field.id} className="rounded-md border border-ink-200 p-4">
                  <div className="mb-3 flex items-center justify-between">
                    <p className="text-sm font-medium text-ink-700">Guardian {index + 1}</p>
                    <Button
                      type="button"
                      variant="ghost"
                      size="sm"
                      onClick={() => guardians.remove(index)}
                      leftIcon={<Trash2 className="size-4" aria-hidden="true" />}
                    >
                      Remove
                    </Button>
                  </div>

                  <div className="grid gap-3 sm:grid-cols-2">
                    <Input
                      label="First name"
                      required
                      error={errors.guardians?.[index]?.firstName?.message}
                      {...register(`guardians.${index}.firstName`)}
                    />
                    <Input
                      label="Last name"
                      required
                      error={errors.guardians?.[index]?.lastName?.message}
                      {...register(`guardians.${index}.lastName`)}
                    />
                    <Input
                      label="Phone"
                      required
                      error={errors.guardians?.[index]?.phone?.message}
                      {...register(`guardians.${index}.phone`)}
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
                        className="min-h-10 w-full rounded-md border border-ink-300 bg-white px-3 text-sm"
                        {...register(`guardians.${index}.relationship`)}
                      >
                        {RELATIONSHIPS.map((r) => (
                          <option key={r} value={r}>
                            {r.charAt(0) + r.slice(1).toLowerCase()}
                          </option>
                        ))}
                      </select>
                    </div>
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
                  </div>

                  <label className="mt-3 flex items-center gap-2.5 text-sm text-ink-700">
                    <input
                      type="checkbox"
                      className="size-4 rounded border-ink-300 text-brand-600"
                      {...register(`guardians.${index}.primary`)}
                    />
                    Primary contact
                  </label>
                </div>
              ))}
            </CardBody>
          </Card>
        )}

        <div className="flex justify-end gap-3">
          <Button type="button" variant="secondary" onClick={() => navigate('/students')}>
            Cancel
          </Button>
          <Button type="submit" isLoading={isSubmitting}>
            {isEdit ? 'Save changes' : 'Admit student'}
          </Button>
        </div>
      </form>
    </PageContainer>
  )
}
