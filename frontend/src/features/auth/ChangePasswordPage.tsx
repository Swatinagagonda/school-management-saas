import { zodResolver } from '@hookform/resolvers/zod'
import { AlertCircle, KeyRound, Lock } from 'lucide-react'
import { useState } from 'react'
import { useForm } from 'react-hook-form'
import { useLocation, useNavigate } from 'react-router-dom'
import { z } from 'zod'
import { ApiError } from '@/api/client'
import { changePassword } from '@/api/endpoints/auth'
import { Button } from '@/components/ui/Button'
import { Input } from '@/components/ui/Input'
import { useAuth } from './AuthProvider'

/** Mirrors the server's rule: length only, 10 to 200 characters. */
const schema = z
  .object({
    currentPassword: z.string().min(1, 'Enter your current password'),
    newPassword: z
      .string()
      .min(10, 'Use at least 10 characters')
      .max(200, 'Use at most 200 characters'),
    confirmPassword: z.string(),
  })
  .refine((values) => values.newPassword === values.confirmPassword, {
    path: ['confirmPassword'],
    message: 'The two passwords do not match',
  })
  .refine((values) => values.newPassword !== values.currentPassword, {
    path: ['newPassword'],
    message: 'Choose a password different from the current one',
  })

type FormValues = z.infer<typeof schema>

/**
 * Change your own password.
 *
 * Reached two ways: by choice, and -- for every account the school created,
 * staff or portal -- on first sign-in, because the server refuses anything
 * else until the temporary password is replaced (D4).
 *
 * The server ends every session when the password changes, including this
 * tab's refresh token. So on success the page signs straight back in with the
 * new password, rather than leaving a session that dies on the next reload.
 */
export function ChangePasswordPage() {
  const { user, signIn, signOut } = useAuth()
  const navigate = useNavigate()
  const location = useLocation()
  const [formError, setFormError] = useState<string | null>(null)

  const required = user?.mustChangePassword ?? false
  const from = (location.state as { from?: string } | null)?.from ?? '/'

  const {
    register,
    handleSubmit,
    formState: { errors, isSubmitting },
  } = useForm<FormValues>({
    resolver: zodResolver(schema),
    defaultValues: { currentPassword: '', newPassword: '', confirmPassword: '' },
  })

  async function onSubmit(values: FormValues) {
    setFormError(null)
    try {
      await changePassword(values.currentPassword, values.newPassword)
    } catch (error) {
      setFormError(
        error instanceof ApiError ? error.message : 'Something went wrong. Please try again.',
      )
      return
    }

    try {
      await signIn(user?.email ?? '', values.newPassword)
      navigate(from === '/change-password' ? '/' : from, { replace: true })
    } catch {
      // The password did change; only the automatic sign-in failed.
      await signOut()
      navigate('/login', { replace: true })
    }
  }

  return (
    <div className="flex min-h-dvh items-center justify-center bg-ink-100 px-4 py-10">
      <div className="w-full max-w-sm">
        <div className="mb-8 flex flex-col items-center text-center">
          <div className="mb-4 flex size-12 items-center justify-center rounded-xl bg-brand-600 text-white shadow-card">
            <KeyRound className="size-6" aria-hidden="true" />
          </div>
          <h1 className="text-xl font-semibold text-ink-900">
            {required ? 'Choose your own password' : 'Change password'}
          </h1>
          <p className="mt-1 text-sm text-ink-500">
            {required
              ? 'Your school set a temporary password for this account. Replace it to continue.'
              : 'You will stay signed in on this device; other devices are signed out.'}
          </p>
        </div>

        <div className="rounded-lg border border-ink-200 bg-white p-6 shadow-card">
          <form onSubmit={handleSubmit(onSubmit)} noValidate className="space-y-4">
            {formError && (
              <div
                role="alert"
                className="flex items-start gap-2 rounded-md bg-danger-50 px-3 py-2 text-sm text-danger-700"
              >
                <AlertCircle className="mt-0.5 size-4 shrink-0" aria-hidden="true" />
                <span>{formError}</span>
              </div>
            )}

            <Input
              label="Current password"
              type="password"
              autoComplete="current-password"
              leftIcon={<Lock className="size-4" aria-hidden="true" />}
              error={errors.currentPassword?.message}
              required
              {...register('currentPassword')}
            />
            <Input
              label="New password"
              type="password"
              autoComplete="new-password"
              hint="At least 10 characters."
              error={errors.newPassword?.message}
              required
              {...register('newPassword')}
            />
            <Input
              label="Confirm new password"
              type="password"
              autoComplete="new-password"
              error={errors.confirmPassword?.message}
              required
              {...register('confirmPassword')}
            />

            <Button type="submit" fullWidth isLoading={isSubmitting}>
              Save password
            </Button>
            <Button variant="ghost" fullWidth onClick={() => void signOut()}>
              Sign out
            </Button>
          </form>
        </div>
      </div>
    </div>
  )
}
