import { zodResolver } from '@hookform/resolvers/zod'
import { AlertCircle, Building2, CheckCircle2 } from 'lucide-react'
import { useState } from 'react'
import { useForm } from 'react-hook-form'
import { Link, useNavigate } from 'react-router-dom'
import { z } from 'zod'
import { ApiError } from '@/api/client'
import { registerSchool } from '@/api/endpoints/auth'
import { Button } from '@/components/ui/Button'
import { Input } from '@/components/ui/Input'

/**
 * Mirrors the backend's Bean Validation rules on RegisterSchoolRequest.
 *
 * The subdomain pattern is identical to the one enforced by the DTO and by a
 * CHECK constraint on the table. Three layers say the same thing on purpose:
 * this one is for instant feedback, and the other two are what actually
 * protect the data.
 */
const schema = z.object({
  schoolName: z.string().min(1, 'School name is required').max(150),
  subdomain: z
    .string()
    .min(3, 'Subdomain must be at least 3 characters')
    .max(63)
    .regex(
      /^[a-z0-9]([a-z0-9-]*[a-z0-9])?$/,
      'Use lowercase letters, digits and hyphens only; cannot start or end with a hyphen',
    ),
  adminFirstName: z.string().min(1, 'First name is required').max(80),
  adminLastName: z.string().min(1, 'Last name is required').max(80),
  adminEmail: z.string().min(1, 'Email is required').email('Enter a valid email address'),
  password: z.string().min(10, 'Password must be at least 10 characters').max(200),
})

type FormValues = z.infer<typeof schema>

export function RegisterSchoolPage() {
  const navigate = useNavigate()
  const [formError, setFormError] = useState<string | null>(null)
  const [registeredEmail, setRegisteredEmail] = useState<string | null>(null)

  const {
    register,
    handleSubmit,
    setError,
    formState: { errors, isSubmitting },
  } = useForm<FormValues>({ resolver: zodResolver(schema) })

  async function onSubmit(values: FormValues) {
    setFormError(null)
    try {
      const result = await registerSchool(values)
      setRegisteredEmail(result.adminEmail)
    } catch (error) {
      if (error instanceof ApiError) {
        // Map per-field errors from the server onto the form, so a rule only
        // the backend can check (is this subdomain taken?) still lands next to
        // the field it concerns.
        const fieldErrors = error.fieldErrorMap()
        const keys = Object.keys(fieldErrors)
        if (keys.length > 0) {
          keys.forEach((field) => {
            if (field in values) {
              setError(field as keyof FormValues, { message: fieldErrors[field] })
            }
          })
        } else if (error.code === 'DUPLICATE_RESOURCE') {
          setError('subdomain', { message: 'That subdomain is already taken' })
        } else {
          setFormError(error.message)
        }
      } else {
        setFormError('Something went wrong. Please try again.')
      }
    }
  }

  if (registeredEmail) {
    return (
      <div className="flex min-h-dvh items-center justify-center bg-ink-100 px-4 py-10">
        <div className="w-full max-w-sm rounded-lg border border-ink-200 bg-white p-6 text-center shadow-card">
          <div className="mx-auto mb-4 flex size-12 items-center justify-center rounded-full bg-success-50 text-success-600">
            <CheckCircle2 className="size-6" aria-hidden="true" />
          </div>
          <h1 className="text-lg font-semibold text-ink-900">School created</h1>
          <p className="mt-2 text-sm text-ink-500">
            Sign in as <span className="font-medium text-ink-700">{registeredEmail}</span> to get
            started.
          </p>
          <Button className="mt-6" fullWidth onClick={() => navigate('/login')}>
            Go to sign in
          </Button>
        </div>
      </div>
    )
  }

  return (
    <div className="flex min-h-dvh items-center justify-center bg-ink-100 px-4 py-10">
      <div className="w-full max-w-md">
        <div className="mb-8 flex flex-col items-center text-center">
          <div className="mb-4 flex size-12 items-center justify-center rounded-xl bg-brand-600 text-white shadow-card">
            <Building2 className="size-6" aria-hidden="true" />
          </div>
          <h1 className="text-xl font-semibold text-ink-900">Register your school</h1>
          <p className="mt-1 text-sm text-ink-500">Starts a 14-day trial. No card required.</p>
        </div>

        <div className="rounded-lg border border-ink-200 bg-white p-6 shadow-card">
          <form onSubmit={handleSubmit(onSubmit)} noValidate className="space-y-4">
            {formError && (
              <div
                role="alert"
                className="flex items-start gap-2 rounded-md border border-danger-100 bg-danger-50 px-3 py-2.5 text-sm text-danger-700"
              >
                <AlertCircle className="mt-0.5 size-4 shrink-0" aria-hidden="true" />
                <span>{formError}</span>
              </div>
            )}

            <Input
              label="School name"
              placeholder="Green Valley School"
              required
              error={errors.schoolName?.message}
              {...register('schoolName')}
            />

            <Input
              label="Subdomain"
              placeholder="greenvalley"
              required
              hint="Becomes your web address. Lowercase letters, digits and hyphens."
              error={errors.subdomain?.message}
              {...register('subdomain')}
            />

            <div className="grid gap-4 sm:grid-cols-2">
              <Input
                label="Your first name"
                required
                error={errors.adminFirstName?.message}
                {...register('adminFirstName')}
              />
              <Input
                label="Your last name"
                required
                error={errors.adminLastName?.message}
                {...register('adminLastName')}
              />
            </div>

            <Input
              label="Your email"
              type="email"
              autoComplete="username"
              required
              error={errors.adminEmail?.message}
              {...register('adminEmail')}
            />

            <Input
              label="Password"
              type="password"
              autoComplete="new-password"
              required
              hint="At least 10 characters. Length matters more than symbols."
              error={errors.password?.message}
              {...register('password')}
            />

            <Button type="submit" fullWidth size="lg" isLoading={isSubmitting}>
              {isSubmitting ? 'Creating your school' : 'Create school'}
            </Button>
          </form>
        </div>

        <p className="mt-6 text-center text-sm text-ink-500">
          Already have an account?{' '}
          <Link to="/login" className="font-medium text-brand-600 hover:text-brand-700">
            Sign in
          </Link>
        </p>
      </div>
    </div>
  )
}
