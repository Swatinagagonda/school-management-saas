import { zodResolver } from '@hookform/resolvers/zod'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { AlertCircle, CheckCircle2 } from 'lucide-react'
import { useEffect, useState } from 'react'
import { useForm } from 'react-hook-form'
import { z } from 'zod'
import { ApiError } from '@/api/client'
import { fetchSchool, updateSchool } from '@/api/endpoints/schoolAdmin'
import type { DayOfWeek } from '@/api/types'
import { Button } from '@/components/ui/Button'
import { Card, CardBody, CardHeader } from '@/components/ui/Card'
import { Input } from '@/components/ui/Input'
import { PageContainer, PageHeader } from '@/components/layout/PageHeader'
import { ErrorState, Skeleton } from '@/components/ui/States'
import { useAuth } from '@/features/auth/AuthProvider'
import { setMoneyCurrency } from '@/features/finance/money'
import { useSaved } from '@/lib/useSaved'
import { SaveStatus } from '@/components/ui/SaveStatus'
import { PrincipalPhotoCard } from './PrincipalPhotoCard'
import { SchoolLogoCard } from './SchoolLogoCard'
import { SchoolSignatureCard } from './SchoolSignatureCard'

const DAYS: DayOfWeek[] = [
  'MONDAY', 'TUESDAY', 'WEDNESDAY', 'THURSDAY', 'FRIDAY', 'SATURDAY', 'SUNDAY',
]

/** Mirrors UpdateSchoolRequest on the backend, field for field. */
const schema = z.object({
  name: z.string().min(1, 'School name is required').max(150),
  email: z.string().email('Enter a valid email address').max(255).or(z.literal('')),
  phone: z.string().max(30),
  address: z.string().max(500),
  city: z.string().max(100),
  country: z.string().max(100),
  timezone: z.string().min(1, 'Timezone is required').max(50),
  currency: z
    .string()
    .regex(/^[A-Z]{3}$/, 'Use a 3-letter ISO code, for example INR'),
  locale: z.string().min(1).max(10),
  workingDays: z.array(z.string()).min(1, 'Select at least one working day'),
  weekStartsOn: z.string().min(1),
  admissionNumberPrefix: z.string().max(10),
  // On every printout's letterhead when set (owner, 2026-11-06).
  affiliationNumber: z.string().max(40, 'Keep it under 40 characters'),
  udiseCode: z.string().regex(/^(\d{11})?$/, 'A UDISE code is 11 digits'),
  printWatermark: z.boolean(),
})

type FormValues = z.infer<typeof schema>

export function SchoolProfilePage() {
  const queryClient = useQueryClient()
  const { can } = useAuth()
  const [saved, setSaved] = useState(false)
  const button = useSaved()
  const [formError, setFormError] = useState<string | null>(null)

  const { data, isPending, isError, error, refetch } = useQuery({
    queryKey: ['settings', 'school'],
    queryFn: fetchSchool,
  })

  const {
    register,
    handleSubmit,
    reset,
    watch,
    setValue,
    formState: { errors, isSubmitting, isDirty },
  } = useForm<FormValues>({ resolver: zodResolver(schema) })

  // Populate once the school arrives. reset() also makes this the new
  // "pristine" state, so isDirty tracks real edits rather than the initial fill.
  useEffect(() => {
    if (!data) return
    reset({
      name: data.name,
      email: data.email ?? '',
      phone: data.phone ?? '',
      address: data.address ?? '',
      city: data.city ?? '',
      country: data.country ?? '',
      timezone: data.timezone,
      currency: data.currency,
      locale: data.locale,
      workingDays: data.settings.workingDays,
      weekStartsOn: data.settings.weekStartsOn,
      admissionNumberPrefix: data.settings.admissionNumberPrefix ?? 'ADM',
      affiliationNumber: data.settings.affiliationNumber ?? '',
      udiseCode: data.settings.udiseCode ?? '',
      printWatermark: data.settings.printWatermark ?? true,
    // keepDirtyValues: the school is refetched when the logo changes, and that
    // must not throw away fields the user is halfway through editing.
    }, { keepDirtyValues: true })
  }, [data, reset])

  const mutation = useMutation({
    mutationFn: updateSchool,
    onSuccess: (updated) => {
      // Both the profile and the dashboard show school data, so both are stale.
      queryClient.setQueryData(['settings', 'school'], updated)
      void queryClient.invalidateQueries({ queryKey: ['dashboard'] })
      setSaved(true)
      button.markSaved()
      setFormError(null)
    },
  })

  const workingDays = watch('workingDays') ?? []

  function toggleDay(day: DayOfWeek) {
    const next = workingDays.includes(day)
      ? workingDays.filter((d) => d !== day)
      : [...workingDays, day]
    setValue('workingDays', next, { shouldDirty: true, shouldValidate: true })
    setSaved(false)
  }

  async function onSubmit(values: FormValues) {
    setSaved(false)
    setFormError(null)
    try {
      await mutation.mutateAsync({
        name: values.name,
        email: values.email || undefined,
        phone: values.phone || undefined,
        address: values.address || undefined,
        city: values.city || undefined,
        country: values.country || undefined,
        timezone: values.timezone,
        currency: values.currency,
        locale: values.locale,
        settings: {
          workingDays: values.workingDays as DayOfWeek[],
          weekStartsOn: values.weekStartsOn as DayOfWeek,
          admissionNumberPrefix: values.admissionNumberPrefix || undefined,
          affiliationNumber: values.affiliationNumber.trim() || null,
          udiseCode: values.udiseCode.trim() || null,
          printWatermark: values.printWatermark,
        },
      })
      // Amounts elsewhere switch to the new currency without signing in again.
      setMoneyCurrency(values.currency)
    } catch (err) {
      setFormError(err instanceof ApiError ? err.message : 'Could not save your changes.')
    }
  }

  if (isPending) {
    return (
      <PageContainer width="narrow">
        <PageHeader title="School profile" />
        <Card>
          <CardBody className="space-y-4" role="status" aria-label="Loading">
            <span className="sr-only">Loading</span>
            {[0, 1, 2, 3].map((i) => (
              <Skeleton key={i} className="h-10 w-full" />
            ))}
          </CardBody>
        </Card>
      </PageContainer>
    )
  }

  if (isError) {
    return (
      <PageContainer width="narrow">
        <PageHeader title="School profile" />
        <ErrorState
          message={error instanceof ApiError ? error.message : 'An unexpected error occurred.'}
          onRetry={() => void refetch()}
        />
      </PageContainer>
    )
  }

  return (
    <PageContainer width="narrow">
      <PageHeader
        title="School profile"
        description="Appears on receipts, notices and result cards."
      />

      {/* Outside the form: the logo saves on its own, the moment it is chosen. */}
      <div className="mb-6">
        <SchoolLogoCard logoUrl={data.logoUrl} canEdit={can('school:configure')} />
      </div>
      {/* Only the office sees it: a signature is not for every screen. */}
      {can('school:configure') && (
        <div className="mb-6">
          <SchoolSignatureCard signatureUrl={data.signatureUrl} />
        </div>
      )}
      {/* The principal's own photo (owner, 2026-12-11); the card hides itself for anyone else. */}
      <div className="mb-6 empty:hidden">
        <PrincipalPhotoCard />
      </div>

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

        {saved && !isDirty && (
          <div
            role="status"
            className="flex items-start gap-2 rounded-lg border border-success-100 bg-success-50/70 px-3 py-2.5 text-sm text-success-700"
          >
            <CheckCircle2 className="mt-0.5 size-4 shrink-0" aria-hidden="true" />
            <span>Your changes have been saved.</span>
          </div>
        )}

        <Card>
          <CardHeader title="Identity" description={`School ID ${data.schoolId} · Code ${data.code} · ${data.subdomain}`} />
          <CardBody className="grid gap-4 sm:grid-cols-2">
            <div className="sm:col-span-2">
              <Input label="School name" required error={errors.name?.message} {...register('name')} />
            </div>
            <Input label="Email" type="email" error={errors.email?.message} {...register('email')} />
            <Input label="Phone" error={errors.phone?.message} {...register('phone')} />
            <div className="sm:col-span-2">
              <Input label="Address" error={errors.address?.message} {...register('address')} />
            </div>
            <Input label="City" error={errors.city?.message} {...register('city')} />
            <Input label="Country" error={errors.country?.message} {...register('country')} />
          </CardBody>
        </Card>

        <Card>
          <CardHeader
            title="Printouts"
            description="Every printout carries the school's logo, name, address, phone and email, and these numbers when filled in."
          />
          <CardBody className="grid gap-4 sm:grid-cols-2">
            <Input label="Affiliation number" hint="From your board, for example CBSE." error={errors.affiliationNumber?.message} {...register('affiliationNumber')} />
            <Input label="UDISE code" inputMode="numeric" hint="11 digits." error={errors.udiseCode?.message} {...register('udiseCode')} />
            <label className="flex items-start gap-2.5 text-sm sm:col-span-2">
              <input type="checkbox" className="mt-0.5 size-4 rounded border-ink-300" {...register('printWatermark')} />
              <span>
                <span className="block font-medium text-ink-900">Watermark on printouts</span>
                <span className="block text-xs text-ink-500">
                  A faint school logo behind every printout, or the school&apos;s name when there is no logo. Light enough to read over, and it prints in black and white.
                </span>
              </span>
            </label>
          </CardBody>
        </Card>

        <Card>
          <CardHeader
            title="Regional"
            description="Used to format dates and money throughout the product."
          />
          <CardBody className="grid gap-4 sm:grid-cols-3">
            <Input label="Timezone" required error={errors.timezone?.message} {...register('timezone')} />
            <Input
              label="Currency"
              required
              hint="3-letter ISO code"
              error={errors.currency?.message}
              {...register('currency')}
            />
            <Input label="Locale" required error={errors.locale?.message} {...register('locale')} />
          </CardBody>
        </Card>

        <Card>
          <CardHeader
            title="Operations"
            description="Attendance will not allow marking on a non-working day."
          />
          <CardBody className="space-y-4">
            <fieldset>
              <legend className="mb-2 text-sm font-medium text-ink-700">Working days</legend>
              <div className="flex flex-wrap gap-2">
                {DAYS.map((day) => {
                  const selected = workingDays.includes(day)
                  return (
                    <button
                      key={day}
                      type="button"
                      onClick={() => toggleDay(day)}
                      aria-pressed={selected}
                      className={
                        selected
                          ? 'rounded-md border border-brand-600 bg-brand-50 px-3 py-1.5 text-sm font-medium text-brand-700'
                          : 'rounded-md border border-ink-300 bg-white px-3 py-1.5 text-sm text-ink-600 hover:bg-ink-50'
                      }
                    >
                      {day.charAt(0) + day.slice(1, 3).toLowerCase()}
                    </button>
                  )
                })}
              </div>
              {errors.workingDays && (
                <p role="alert" className="mt-1.5 text-xs text-danger-600">
                  {errors.workingDays.message}
                </p>
              )}
            </fieldset>

            <Input
              label="Admission number prefix"
              hint="Used when generating student admission numbers."
              error={errors.admissionNumberPrefix?.message}
              {...register('admissionNumberPrefix')}
            />
          </CardBody>
        </Card>

        <div className="flex flex-wrap items-center justify-end gap-3">
          {/* Plain words beside Save (owner, 2026-12-07): the message at the top is out of sight down here. */}
          <SaveStatus changed={isDirty} saved={saved} />
          <Button type="submit" isLoading={isSubmitting} disabled={!isDirty} saved={button.saved}>
            Save changes
          </Button>
        </div>
      </form>
    </PageContainer>
  )
}
