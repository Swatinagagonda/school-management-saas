import { zodResolver } from '@hookform/resolvers/zod'
import { AlertCircle, GraduationCap, Lock, Mail } from 'lucide-react'
import { useState } from 'react'
import { useForm } from 'react-hook-form'
import { Link, useLocation, useNavigate } from 'react-router-dom'
import { z } from 'zod'
import { ApiError } from '@/api/client'
import { Button } from '@/components/ui/Button'
import { Input } from '@/components/ui/Input'
import { useAuth } from './AuthProvider'

/**
 * Client-side schema, mirroring the backend's Bean Validation rules.
 *
 * This exists for instant feedback only. The server validates independently,
 * because anything enforced solely in the browser can be bypassed with a
 * single curl command.
 *
 * Note there is no minimum-length rule on the password: a length policy
 * applies when a password is SET, not when it is checked. Enforcing it here
 * would tell an attacker their guess was too short to be the real one.
 */
const loginSchema = z.object({
  email: z
    .string()
    .min(1, 'Email is required')
    .email('Enter a valid email address')
    .max(255, 'Email must be at most 255 characters'),
  password: z.string().min(1, 'Password is required'),
})

type LoginFormValues = z.infer<typeof loginSchema>

export function LoginPage() {
  const { signIn } = useAuth()
  const navigate = useNavigate()
  const location = useLocation()
  const [formError, setFormError] = useState<string | null>(null)

  const {
    register,
    handleSubmit,
    formState: { errors, isSubmitting },
  } = useForm<LoginFormValues>({
    resolver: zodResolver(loginSchema),
    defaultValues: { email: '', password: '' },
  })

  // Where the user was heading before being redirected here.
  const from = (location.state as { from?: string } | null)?.from ?? '/'

  async function onSubmit(values: LoginFormValues) {
    setFormError(null)
    try {
      await signIn(values.email, values.password)
      navigate(from, { replace: true })
    } catch (error) {
      // The server's message is shown as-is. It is deliberately generic for
      // credential failures and specific for lockout or suspension.
      setFormError(
        error instanceof ApiError ? error.message : 'Something went wrong. Please try again.',
      )
    }
  }

  return (
    <div className="flex min-h-dvh items-center justify-center bg-ink-100 px-4 py-10">
      <div className="w-full max-w-sm">
        <div className="mb-8 flex flex-col items-center text-center">
          <div className="mb-4 flex size-12 items-center justify-center rounded-xl bg-brand-600 text-white shadow-card">
            <GraduationCap className="size-6" aria-hidden="true" />
          </div>
          <h1 className="text-xl font-semibold text-ink-900">School Management</h1>
          <p className="mt-1 text-sm text-ink-500">Sign in to continue</p>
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
              label="Email"
              type="email"
              autoComplete="username"
              autoFocus
              placeholder="you@school.edu"
              leftIcon={<Mail className="size-4" aria-hidden="true" />}
              error={errors.email?.message}
              {...register('email')}
            />

            <Input
              label="Password"
              type="password"
              autoComplete="current-password"
              placeholder="Enter your password"
              leftIcon={<Lock className="size-4" aria-hidden="true" />}
              error={errors.password?.message}
              {...register('password')}
            />

            <Button type="submit" fullWidth size="lg" isLoading={isSubmitting}>
              {isSubmitting ? 'Signing in' : 'Sign in'}
            </Button>
          </form>
        </div>

        <p className="mt-6 text-center text-sm text-ink-500">
          New school?{' '}
          <Link to="/register" className="font-medium text-brand-600 hover:text-brand-700">
            Register here
          </Link>
        </p>
      </div>
    </div>
  )
}
