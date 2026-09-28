import { zodResolver } from '@hookform/resolvers/zod'
import { useMutation, useQueryClient } from '@tanstack/react-query'
import { AlertCircle } from 'lucide-react'
import { useState } from 'react'
import { useForm } from 'react-hook-form'
import { useNavigate, useParams } from 'react-router-dom'
import { z } from 'zod'
import { ApiError } from '@/api/client'
import { addGuardian } from '@/api/endpoints/students'
import type { GuardianMatch, Relationship } from '@/api/types'
import { Button } from '@/components/ui/Button'
import { Card, CardBody, CardHeader } from '@/components/ui/Card'
import { Input } from '@/components/ui/Input'
import { BackLink, PageContainer, PageHeader } from '@/components/layout/PageHeader'
import { fieldStyles } from '@/components/ui/fieldStyles'
import { GuardianMatchPrompt } from './GuardianMatchPrompt'

const RELATIONSHIPS: Relationship[] = [
  'FATHER', 'MOTHER', 'GUARDIAN', 'GRANDPARENT', 'SIBLING', 'OTHER',
]

/** Mirrors GuardianRequest on the backend. */
const schema = z.object({
  firstName: z.string().min(1, 'First name is required').max(80),
  lastName: z.string().min(1, 'Last name is required').max(80),
  phone: z
    .string()
    .min(1, 'Phone number is required')
    .regex(/^[+0-9][0-9 ()+-]{6,29}$/, 'Enter a valid phone number'),
  alternatePhone: z.string().max(30),
  email: z.string().email('Enter a valid email address').or(z.literal('')),
  occupation: z.string().max(100),
  nationalId: z.string().max(40),
  address: z.string().max(500),
  relationship: z.string().min(1),
  primary: z.boolean(),
  emergencyContact: z.boolean(),
  canPickup: z.boolean(),
})

type FormValues = z.infer<typeof schema>

export function AddGuardianPage() {
  const { id } = useParams<{ id: string }>()
  const navigate = useNavigate()
  const queryClient = useQueryClient()
  const [formError, setFormError] = useState<string | null>(null)
  const [linked, setLinked] = useState<GuardianMatch | null>(null)

  const {
    register,
    handleSubmit,
    setValue,
    watch,
    formState: { errors, isSubmitting },
  } = useForm<FormValues>({
    resolver: zodResolver(schema),
    defaultValues: {
      firstName: '',
      lastName: '',
      phone: '',
      alternatePhone: '',
      email: '',
      occupation: '',
      nationalId: '',
      address: '',
      relationship: 'FATHER',
      primary: false,
      emergencyContact: false,
      canPickup: true,
    },
  })

  const mutation = useMutation({
    mutationFn: (values: FormValues) =>
      addGuardian(id!, {
        firstName: values.firstName,
        lastName: values.lastName,
        phone: values.phone,
        alternatePhone: values.alternatePhone || undefined,
        email: values.email || undefined,
        occupation: values.occupation || undefined,
        nationalId: values.nationalId || undefined,
        address: values.address || undefined,
        relationship: values.relationship as Relationship,
        primary: values.primary,
        emergencyContact: values.emergencyContact,
        canPickup: values.canPickup,
        existingGuardianId: linked?.id,
      }),
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: ['students'] })
      navigate(`/students/${id}`)
    },
  })

  function link(match: GuardianMatch) {
    setLinked(match)
    // The record on file is what gets linked; these keep the form valid.
    setValue('firstName', match.firstName, { shouldValidate: true })
    setValue('lastName', match.lastName, { shouldValidate: true })
    setValue('phone', match.phone, { shouldValidate: true })
    setValue('nationalId', match.nationalId ?? '')
  }

  async function onSubmit(values: FormValues) {
    setFormError(null)
    try {
      await mutation.mutateAsync(values)
    } catch (err) {
      // A duplicate link is a 422 from the server, not a field error.
      setFormError(err instanceof ApiError ? err.message : 'Could not add this guardian.')
    }
  }

  return (
    <PageContainer width="narrow">
      <BackLink to={`/students/${id}`}>Back to student</BackLink>

      <PageHeader
        title="Add guardian"
        description="Type the phone number or ID first: if this parent is already on file for a brother or sister, you can link the same record."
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
          <CardHeader title="Guardian details" />
          <CardBody className="grid gap-4 sm:grid-cols-2">
            <Input
              label="Phone"
              required
              readOnly={Boolean(linked)}
              error={errors.phone?.message}
              {...register('phone')}
            />
            <Input
              label="ID number"
              hint="Aadhaar or any ID the school records"
              readOnly={Boolean(linked)}
              error={errors.nationalId?.message}
              {...register('nationalId')}
            />
            <div className="sm:col-span-2">
              <GuardianMatchPrompt
                phone={watch('phone') ?? ''}
                nationalId={watch('nationalId') ?? ''}
                linked={linked}
                onLink={link}
                onUnlink={() => setLinked(null)}
              />
            </div>
            <Input
              label="First name"
              required
              readOnly={Boolean(linked)}
              error={errors.firstName?.message}
              {...register('firstName')}
            />
            <Input
              label="Last name"
              required
              readOnly={Boolean(linked)}
              error={errors.lastName?.message}
              {...register('lastName')}
            />
            <Input
              label="Alternate phone"
              disabled={Boolean(linked)}
              error={errors.alternatePhone?.message}
              {...register('alternatePhone')}
            />

            <div>
              <label
                htmlFor="relationship"
                className="mb-1.5 block text-sm font-medium text-ink-700"
              >
                Relationship <span className="text-danger-600">*</span>
              </label>
              <select
                id="relationship"
                className={fieldStyles}
                {...register('relationship')}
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
              error={errors.email?.message}
              {...register('email')}
            />
            <Input
              label="Occupation"
              error={errors.occupation?.message}
              disabled={Boolean(linked)}
              {...register('occupation')}
            />
            <div className="sm:col-span-2">
              <Input
                label="Address"
                disabled={Boolean(linked)}
                error={errors.address?.message}
                {...register('address')}
              />
            </div>

            <div className="space-y-2 sm:col-span-2">
              <label className="flex items-center gap-2.5 text-sm text-ink-700">
                <input
                  type="checkbox"
                  className="size-4 rounded border-ink-300 text-brand-600"
                  {...register('primary')}
                />
                Primary contact
              </label>
              <label className="flex items-center gap-2.5 text-sm text-ink-700">
                <input
                  type="checkbox"
                  className="size-4 rounded border-ink-300 text-brand-600"
                  {...register('emergencyContact')}
                />
                Emergency contact
              </label>
              <label className="flex items-center gap-2.5 text-sm text-ink-700">
                <input
                  type="checkbox"
                  className="size-4 rounded border-ink-300 text-brand-600"
                  {...register('canPickup')}
                />
                Allowed to collect the student
              </label>
            </div>
          </CardBody>
        </Card>

        <div className="flex justify-end gap-3">
          <Button type="button" variant="secondary" onClick={() => navigate(`/students/${id}`)}>
            Cancel
          </Button>
          <Button type="submit" isLoading={isSubmitting}>
            Add guardian
          </Button>
        </div>
      </form>
    </PageContainer>
  )
}
