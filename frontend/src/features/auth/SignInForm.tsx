import { zodResolver } from '@hookform/resolvers/zod'
import { AlertCircle, Lock, Mail } from 'lucide-react'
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
const signInSchema = z.object({
  email: z
    .string()
    .min(1, 'Email is required')
    // Only the shape something@something: the platform operator signs in as
    // admin@localhost, which the stricter check refused before the server
    // ever saw it (2026-11-07). Whether the account exists is the server's call.
    .regex(/^[^\s@]+@[^\s@]+$/, 'Enter a valid email address')
    .max(255, 'Email must be at most 255 characters'),
  password: z.string().min(1, 'Password is required'),
})

type SignInValues = z.infer<typeof signInSchema>

/**
 * The sign-in fields, shared by the staff and family sign-in pages.
 *
 * <p><strong>The two pages differ only in wording and artwork.</strong> The
 * request, the validation and the error handling are this one component, so
 * neither page can reveal whether an address exists or what kind of account
 * it is. A parent who arrives at the staff page still signs in and is sent to
 * the portal by {@code ProtectedRoute}; telling them "wrong page" would leak
 * exactly what the identical error message is there to hide.
 */
export function SignInForm({
  emailLabel = 'Email',
  emailPlaceholder = 'you@school.edu',
  submitLabel = 'Sign in',
  submitClassName,
  platform = false,
}: {
  /** The platform sign-in page: the Super Admin's door, and straight to its home after. */
  platform?: boolean
  emailLabel?: string
  emailPlaceholder?: string
  submitLabel?: string
  /** The portal's own colour, from the card that opened the page. */
  submitClassName?: string
}) {
  const { signIn } = useAuth()
  const navigate = useNavigate()
  const location = useLocation()
  const [formError, setFormError] = useState<string | null>(null)
  const prefilledEmail = new URLSearchParams(location.search).get('email') ?? ''

  const {
    register,
    handleSubmit,
    formState: { errors, isSubmitting },
  } = useForm<SignInValues>({
    resolver: zodResolver(signInSchema),
    // "Switch account" opens this page with the account's email filled in.
    defaultValues: { email: prefilledEmail, password: '' },
  })

  // Where the user was heading before being redirected here.
  const from = (location.state as { from?: string } | null)?.from ?? '/'

  async function onSubmit(values: SignInValues) {
    setFormError(null)
    try {
      await signIn(values.email, values.password, platform)
      navigate(platform ? '/platform/schools' : from, { replace: true })
    } catch (error) {
      // The server's message is shown as-is. It is deliberately generic for
      // credential failures and specific for lockout or suspension.
      setFormError(
        error instanceof ApiError ? error.message : 'Something went wrong. Please try again.',
      )
    }
  }

  return (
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
        label={emailLabel}
        type="email"
        autoComplete="username"
        autoFocus={!prefilledEmail}
        placeholder={emailPlaceholder}
        leftIcon={<Mail className="size-4" aria-hidden="true" />}
        error={errors.email?.message}
        {...register('email')}
      />

      <Input
        label="Password"
        type="password"
        autoComplete="current-password"
        autoFocus={Boolean(prefilledEmail)}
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

      <Button type="submit" fullWidth size="lg" isLoading={isSubmitting} className={submitClassName}>
        {isSubmitting ? 'Signing in' : submitLabel}
      </Button>
    </form>
  )
}
