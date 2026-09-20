import { zodResolver } from '@hookform/resolvers/zod'
import { useMutation, useQueryClient } from '@tanstack/react-query'
import { AlertCircle, ArrowLeft } from 'lucide-react'
import { useState } from 'react'
import { useForm } from 'react-hook-form'
import { Link, useNavigate, useParams } from 'react-router-dom'
import { z } from 'zod'
import { ApiError } from '@/api/client'
import { addGuardian } from '@/api/endpoints/students'
import type { Relationship } from '@/api/types'
import { Button } from '@/components/ui/Button'
import { Card, CardBody, CardHeader } from '@/components/ui/Card'
import { Input } from '@/components/ui/Input'
import { PageContainer, PageHeader } from '@/components/layout/PageHeader'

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
  email: z.string().email('Enter a valid email address').or(z.literal('')),
  occupation: z.string().max(100),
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

  const {
    register,
    handleSubmit,
    formState: { errors, isSubmitting },
  } = useForm<FormValues>({
    resolver: zodResolver(schema),
    defaultValues: {
      firstName: '',
      lastName: '',
      phone: '',
      email: '',
      occupation: '',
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
        email: values.email || undefined,
        occupation: values.occupation || undefined,
        relationship: values.relationship as Relationship,
        primary: values.primary,
        emergencyContact: values.emergencyContact,
        canPickup: values.canPickup,
      }),
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: ['students'] })
      navigate(`/students/${id}`)
    },
  })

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
    <PageContainer>
      <Link
        to={`/students/${id}`}
        className="mb-4 inline-flex items-center gap-1.5 text-sm text-ink-500 hover:text-ink-700"
      >
        <ArrowLeft className="size-4" aria-hidden="true" />
        Back to student
      </Link>

      <PageHeader
        title="Add guardian"
        description="If someone with this phone number is already on file, their existing record is reused."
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
          <CardHeader title="Guardian details" />
          <CardBody className="grid gap-4 sm:grid-cols-2">
            <Input
              label="First name"
              required
              error={errors.firstName?.message}
              {...register('firstName')}
            />
            <Input
              label="Last name"
              required
              error={errors.lastName?.message}
              {...register('lastName')}
            />
            <Input
              label="Phone"
              required
              error={errors.phone?.message}
              {...register('phone')}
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
                className="min-h-10 w-full rounded-md border border-ink-300 bg-white px-3 text-sm"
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
              {...register('occupation')}
            />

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
