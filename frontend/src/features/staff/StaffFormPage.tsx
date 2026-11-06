import { zodResolver } from '@hookform/resolvers/zod'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { AlertCircle, Info } from 'lucide-react'
import { useEffect, useState } from 'react'
import { useForm } from 'react-hook-form'
import { useNavigate, useParams } from 'react-router-dom'
import { z } from 'zod'
import { isPhoneNumber, PHONE_MESSAGE } from '@/lib/phone'
import { ApiError } from '@/api/client'
import { fetchCampuses } from '@/api/endpoints/schoolAdmin'
import { fetchGrantableRoles, fetchStaffMember, hireStaff, updateStaff, uploadStaffPhoto } from '@/api/endpoints/staff'
import { PhotoCard } from '@/components/data/PhotoCard'
import { useAuth } from '@/features/auth/AuthProvider'
import { JoiningSteps } from './joining/JoiningSteps'
import { nextJoiningStep } from './joining/joiningPath'
import type { Gender, GrantableRole, StaffRequest, StaffType } from '@/api/types'
import { LoginRoleCard } from './LoginRoleCard'
import { Button } from '@/components/ui/Button'
import { Card, CardBody, CardHeader } from '@/components/ui/Card'
import { Input } from '@/components/ui/Input'
import { PageContainer, PageHeader } from '@/components/layout/PageHeader'
import { ErrorState, Skeleton } from '@/components/ui/States'
import { fieldStyles } from '@/components/ui/fieldStyles'
import { useSaved } from '@/lib/useSaved'

/**
 * Mirrors StaffRequest on the backend.
 *
 * <p>No employee number and no status: both are server-controlled, and a
 * client cannot set what it cannot send.
 */
const schema = z
  .object({
    firstName: z.string().min(1, 'First name is required').max(80),
    lastName: z.string().min(1, 'Last name is required').max(80),
    gender: z.string().min(1, 'Gender is required'),
    phone: z
      .string()
      .min(1, 'Phone number is required')
      .refine(isPhoneNumber, PHONE_MESSAGE),
    designation: z.string().min(1, 'Designation is required').max(100),
    staffType: z.string().min(1, 'Staff type is required'),
    joiningDate: z.string().min(1, 'Joining date is required'),
    dateOfBirth: z.string(),
    campusId: z.string(),
    email: z.string().email('Enter a valid email address').or(z.literal('')),
    address: z.string().max(500),
    city: z.string().max(100),
    department: z.string().max(100),
    bloodGroup: z.string().max(5, 'At most 5 characters, e.g. AB+'),
    qualification: z.string().max(200),
    experienceYears: z.string(),
    basicSalary: z.string(),

    createLogin: z.boolean(),
    loginEmail: z.string(),
    initialPassword: z.string(),
    roleCode: z.string(),
  })
  .refine((v) => !v.dateOfBirth || v.joiningDate >= v.dateOfBirth, {
    message: 'Joining date cannot be before the date of birth',
    path: ['joiningDate'],
  })
  // Login fields are only required when a login is actually being created.
  // Marking them required outright would block every hire without an account.
  .refine((v) => !v.createLogin || v.loginEmail.length > 0, {
    message: 'Email is required for a login account',
    path: ['loginEmail'],
  })
  .refine((v) => !v.createLogin || v.initialPassword.length >= 10, {
    message: 'Password must be at least 10 characters',
    path: ['initialPassword'],
  })

type FormValues = z.infer<typeof schema>


export function StaffFormPage() {
  const { id } = useParams<{ id: string }>()
  const button = useSaved()
  const isEdit = Boolean(id)
  const navigate = useNavigate()
  const queryClient = useQueryClient()
  const [formError, setFormError] = useState<string | null>(null)

  const { data: campuses } = useQuery({
    queryKey: ['settings', 'campuses'],
    queryFn: fetchCampuses,
  })

  const existing = useQuery({
    queryKey: ['staff', id],
    queryFn: () => fetchStaffMember(id!),
    enabled: isEdit,
  })

  // The server's allow-list, so this cannot fall behind it again: Principal
  // and Office clerk (V31) once could be granted but not chosen here.
  const grantable = useQuery({
    queryKey: ['staff', 'grantable-roles'],
    queryFn: fetchGrantableRoles,
    enabled: !isEdit,
  })

  const {
    register,
    handleSubmit,
    reset,
    watch,
    setError,
    formState: { errors, isSubmitting },
  } = useForm<FormValues>({
    resolver: zodResolver(schema),
    defaultValues: {
      firstName: '', lastName: '', gender: '', phone: '', designation: '',
      staffType: 'TEACHING', joiningDate: '', dateOfBirth: '', campusId: '',
      email: '', address: '', city: '', department: '', bloodGroup: '', qualification: '',
      experienceYears: '', basicSalary: '',
      createLogin: false, loginEmail: '', initialPassword: '', roleCode: 'TEACHER',
    },
  })

  const createLogin = watch('createLogin')

  useEffect(() => {
    if (!existing.data) return
    const s = existing.data
    reset({
      firstName: s.firstName,
      lastName: s.lastName,
      gender: s.gender,
      phone: s.phone,
      designation: s.designation,
      staffType: s.staffType,
      joiningDate: s.joiningDate,
      dateOfBirth: s.dateOfBirth ?? '',
      campusId: s.campusId ?? '',
      email: s.email ?? '',
      address: s.address ?? '',
      city: s.city ?? '',
      department: s.department ?? '',
      bloodGroup: s.bloodGroup ?? '',
      qualification: s.qualification ?? '',
      experienceYears: s.experienceYears?.toString() ?? '',
      basicSalary: s.basicSalary ?? '',
      createLogin: false,
      loginEmail: '',
      initialPassword: '',
      roleCode: 'TEACHER',
    })
  }, [existing.data, reset])

  // Adding a staff member is step 1 of 4 (owner, 2026-11-07): the photo is chosen here and uploaded once saved.
  const { can, refreshUser } = useAuth()
  const [photo, setPhoto] = useState<{ file: File; url: string } | null>(null)
  // Which next steps this person may take depends on their permissions; read them afresh, so a tab opened
  // before a permission was granted (staff documents, 2026-11-07) does not skip the Documents step.
  useEffect(() => {
    if (!isEdit) void refreshUser().catch(() => undefined)
  }, [isEdit, refreshUser])

  const mutation = useMutation({
    mutationFn: (payload: StaffRequest) =>
      isEdit ? updateStaff(id!, payload) : hireStaff(payload),
    onSuccess: async (member) => {
      if (!isEdit && photo) {
        // A photo that fails can be added later on the staff page; the staff member is saved.
        await uploadStaffPhoto(member.id, photo.file).catch(() => undefined)
      }
      void queryClient.invalidateQueries({ queryKey: ['staff'] })
      void queryClient.invalidateQueries({ queryKey: ['dashboard'] })
      const next = isEdit
        ? `/staff/${member.id}`
        : nextJoiningStep(1, member.id, {
            canDocuments: can('staff_document:manage'),
            teaching: member.staffType === 'TEACHING',
            canAssign: can('academics:manage'),
          })
      button.markSavedThen(() => navigate(next))
    },
  })

  async function onSubmit(values: FormValues) {
    setFormError(null)
    try {
      await mutation.mutateAsync({
        firstName: values.firstName,
        lastName: values.lastName,
        gender: values.gender as Gender,
        phone: values.phone,
        designation: values.designation,
        staffType: values.staffType as StaffType,
        joiningDate: values.joiningDate,
        dateOfBirth: values.dateOfBirth || undefined,
        campusId: values.campusId || undefined,
        email: values.email || undefined,
        address: values.address || undefined,
        city: values.city || undefined,
        department: values.department || undefined,
        bloodGroup: values.bloodGroup.trim() || undefined,
        qualification: values.qualification || undefined,
        experienceYears: values.experienceYears ? Number(values.experienceYears) : undefined,
        // Sent as a string so it stays exact: a JSON number is a float in
        // most parsers, and a salary must not lose precision in transit.
        basicSalary: values.basicSalary || undefined,
        login: values.createLogin
          ? {
              email: values.loginEmail,
              initialPassword: values.initialPassword,
              roleCode: values.roleCode as GrantableRole,
            }
          : undefined,
      })
    } catch (err) {
      if (err instanceof ApiError) {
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
        setFormError('Could not save this staff member.')
      }
    }
  }

  if (isEdit && existing.isPending) {
    return (
      <PageContainer width="narrow">
        <PageHeader title="Edit staff member" />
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
        <PageHeader title="Edit staff member" />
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
      {!isEdit && <JoiningSteps current={1} />}
      <PageHeader
        title={isEdit ? 'Edit staff member' : 'Add staff member'}
        description={
          isEdit
            ? `Employee number ${existing.data?.employeeNumber ?? ''}`
            : 'The employee number is generated automatically.'
        }
      />

      <form onSubmit={handleSubmit(onSubmit)} noValidate className="space-y-6">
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
          <CardHeader title="Personal details" />
          <CardBody className="grid gap-4 sm:grid-cols-2">
            <Input label="First name" required error={errors.firstName?.message} {...register('firstName')} />
            <Input label="Last name" required error={errors.lastName?.message} {...register('lastName')} />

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
              label="Date of birth"
              type="date"
              error={errors.dateOfBirth?.message}
              {...register('dateOfBirth')}
            />
            <Input label="Phone" required error={errors.phone?.message} {...register('phone')} />
            <Input label="Email" type="email" error={errors.email?.message} {...register('email')} />
            <Input label="City" error={errors.city?.message} {...register('city')} />
            <div className="sm:col-span-2">
              <Input label="Address" error={errors.address?.message} {...register('address')} />
            </div>
          </CardBody>
        </Card>

        <Card>
          <CardHeader title="Employment" />
          <CardBody className="grid gap-4 sm:grid-cols-2">
            <Input
              label="Designation"
              required
              placeholder="Senior Teacher"
              error={errors.designation?.message}
              {...register('designation')}
            />

            <div>
              <label htmlFor="staffType" className="mb-1.5 block text-sm font-medium text-ink-700">
                Staff type <span className="text-danger-600">*</span>
              </label>
              <select
                id="staffType"
                className={fieldStyles}
                {...register('staffType')}
              >
                <option value="TEACHING">Teaching</option>
                <option value="NON_TEACHING">Support</option>
                <option value="ADMIN">Administration</option>
              </select>
              <p className="mt-1.5 text-xs text-ink-500">
                Only teaching staff can be assigned classes.
              </p>
            </div>

            <Input
              label="Joining date"
              type="date"
              required
              error={errors.joiningDate?.message}
              {...register('joiningDate')}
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

            <Input label="Department" error={errors.department?.message} {...register('department')} />
            <Input
              label="Blood group"
              placeholder="e.g. O+"
              hint="Printed on the staff ID card."
              error={errors.bloodGroup?.message}
              {...register('bloodGroup')}
            />
            <Input label="Qualification" error={errors.qualification?.message} {...register('qualification')} />
            <Input
              label="Years of experience"
              type="number"
              min="0"
              error={errors.experienceYears?.message}
              {...register('experienceYears')}
            />
            <Input
              label="Basic salary (monthly)"
              type="number"
              step="0.01"
              min="0"
              hint="Visible only on the staff member's own page."
              error={errors.basicSalary?.message}
              {...register('basicSalary')}
            />
          </CardBody>
        </Card>

        {!isEdit && (
          <Card>
            <CardHeader
              title="Sign-in account"
              description="Optional. Staff who never use the system do not need one."
            />
            <CardBody className="space-y-4">
              <label className="flex items-center gap-2.5 text-sm text-ink-700">
                <input
                  type="checkbox"
                  className="size-4 rounded border-ink-300 text-brand-600"
                  {...register('createLogin')}
                />
                Create a sign-in account for this person
              </label>

              {createLogin && (
                <>
                  <div className="flex items-start gap-2 rounded-lg border border-info-100 bg-info-50/70 px-3 py-2.5 text-sm text-info-700">
                    <Info className="mt-0.5 size-4 shrink-0" aria-hidden="true" />
                    <span>
                      You set an initial password because email delivery is not built yet. They
                      will be required to change it when they first sign in.
                    </span>
                  </div>

                  <div className="grid gap-4 sm:grid-cols-2">
                    <Input
                      label="Login email"
                      type="email"
                      required
                      error={errors.loginEmail?.message}
                      {...register('loginEmail')}
                    />
                    <Input
                      label="Initial password"
                      type="password"
                      required
                      autoComplete="new-password"
                      hint="At least 10 characters."
                      error={errors.initialPassword?.message}
                      {...register('initialPassword')}
                    />

                    <div className="sm:col-span-2">
                      <label htmlFor="roleCode" className="mb-1.5 block text-sm font-medium text-ink-700">
                        Role <span className="text-danger-600">*</span>
                      </label>
                      {/* Drawn once the roles are here: a select cannot show a choice whose option is missing. */}
                      {grantable.data ? (
                        <select
                          id="roleCode"
                          className={fieldStyles}
                          {...register('roleCode')}
                        >
                          {grantable.data.map((r) => (
                            <option key={r.code} value={r.code}>{r.name}</option>
                          ))}
                        </select>
                      ) : (
                        <p id="roleCode" className="text-sm text-ink-500">
                          {grantable.isError ? 'The roles could not be loaded.' : 'Loading roles…'}
                        </p>
                      )}
                      <p className="mt-1.5 text-xs text-ink-500">
                        {grantable.data?.find((r) => r.code === watch('roleCode'))?.description}
                      </p>
                    </div>
                  </div>
                </>
              )}
            </CardBody>
          </Card>
        )}

        {/* The profile photo, on the same step: held here and uploaded once the staff member is saved. */}
        {!isEdit && (
          <PhotoCard
            name="New staff member"
            firstName="the staff member"
            photoUrl={photo?.url ?? null}
            canEdit
            inputId="joining-photo-file"
            upload={async (file) => {
              if (photo) URL.revokeObjectURL(photo.url)
              setPhoto({ file, url: URL.createObjectURL(file) })
            }}
            remove={async () => {
              if (photo) URL.revokeObjectURL(photo.url)
              setPhoto(null)
            }}
            invalidate={['joining', 'new-photo']}
            hint="Optional. Saved with the staff member; it can also be added later."
          />
        )}

        {/* On a phone the buttons stay above the bottom menu. */}
        <div className="sticky bottom-[calc(4.5rem+env(safe-area-inset-bottom))] z-10 -mx-4 flex justify-end gap-3 border-t border-ink-200 bg-canvas/95 px-4 py-3 backdrop-blur sm:static sm:mx-0 sm:border-0 sm:bg-transparent sm:p-0">
          <Button type="button" variant="secondary" onClick={() => navigate('/staff')}>
            Cancel
          </Button>
          <Button type="submit" isLoading={isSubmitting} saved={button.saved}>
            {isEdit ? 'Save changes' : 'Save and continue'}
          </Button>
        </div>
      </form>

      {/* Outside the form: its own endpoint, its own confirmation, never part of Save changes. */}
      {isEdit && existing.data && (
        <div className="mt-6">
          <LoginRoleCard staff={existing.data} />
        </div>
      )}
    </PageContainer>
  )
}
