import { zodResolver } from '@hookform/resolvers/zod'
import { AlertCircle, Lock, Mail } from 'lucide-react'
import { useState } from 'react'
import { useForm } from 'react-hook-form'
import { Link, useLocation, useNavigate } from 'react-router-dom'
import { z } from 'zod'
import { ApiError } from '@/api/client'
import { AuthLayout } from '@/components/layout/AuthLayout'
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
    <AuthLayout
      title="Welcome back"
      description="Sign in to your school workspace, Parent Portal or Student Portal."
      footer={
        <>
          New school?{' '}
          <Link to="/register" className="font-medium text-brand-700 hover:text-brand-800">
            Register your school
          </Link>
        </>
      }
    >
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

            <div className="-mt-2 flex justify-end">
              <Link to="/forgot-password" className="text-sm font-medium text-brand-700 hover:text-brand-800">
                Forgot password?
              </Link>
            </div>

            <Button type="submit" fullWidth size="lg" isLoading={isSubmitting}>
              {isSubmitting ? 'Signing in' : 'Sign in'}
            </Button>
          </form>
    </AuthLayout>
  )
}
