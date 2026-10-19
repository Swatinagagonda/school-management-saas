import { zodResolver } from '@hookform/resolvers/zod'
import { AlertCircle, Building2, CheckCircle2 } from 'lucide-react'
import { useState } from 'react'
import { useForm } from 'react-hook-form'
import { Link, useNavigate } from 'react-router-dom'
import { z } from 'zod'
import { ApiError } from '@/api/client'
import { AuthLayout } from '@/components/layout/AuthLayout'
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
      <AuthLayout
        illustrated
        icon={<CheckCircle2 className="size-6" aria-hidden="true" />}
        title="School created"
        description={
          <>
            Sign in as <span className="font-medium text-ink-800">{registeredEmail}</span> to get started.
          </>
        }
      >
        <Button fullWidth size="lg" onClick={() => navigate('/login')}>
          Go to sign in
        </Button>
      </AuthLayout>
    )
  }

  return (
    <AuthLayout
      illustrated
      wide
      icon={<Building2 className="size-6" aria-hidden="true" />}
      title="Register your school"
      description="Starts a 14-day trial. No card required."
      footer={
        <>
          Already have an account?{' '}
          <Link to="/login" className="font-medium text-brand-700 hover:text-brand-800">
            Sign in
          </Link>
        </>
      }
    >
        {/* The frame already puts the form in a card; a second box inside it only adds weight. */}
        <div>
          <form onSubmit={handleSubmit(onSubmit)} noValidate className="space-y-5">
            {formError && (
              <div
                role="alert"
                className="flex items-start gap-2 rounded-lg border border-danger-100 bg-danger-50/70 px-3 py-2.5 text-sm text-danger-700"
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
    </AuthLayout>
  )
}
