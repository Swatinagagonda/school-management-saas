import { zodResolver } from '@hookform/resolvers/zod'
import { AlertCircle, KeyRound, Lock } from 'lucide-react'
import { useState } from 'react'
import { useForm } from 'react-hook-form'
import { useLocation, useNavigate } from 'react-router-dom'
import { z } from 'zod'
import { ApiError } from '@/api/client'
import { changePassword } from '@/api/endpoints/auth'
import { AuthLayout } from '@/components/layout/AuthLayout'
import { Button } from '@/components/ui/Button'
import { Input } from '@/components/ui/Input'
import { isPortalOnly } from './access'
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
      // The password did change; only the automatic sign-in failed. Send them
      // back to their own door while we still know which one it is -- after
      // signOut there is no user left to ask.
      const door = isPortalOnly(user) ? '/portal/login' : '/login'
      await signOut()
      navigate(door, { replace: true })
    }
  }

  return (
    <AuthLayout
      icon={<KeyRound className="size-6" aria-hidden="true" />}
      title={required ? 'Choose your own password' : 'Change password'}
      description={
        required
          ? 'Your school set a temporary password for this account. Replace it to continue.'
          : 'You will stay signed in on this device; other devices are signed out.'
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

            <Button type="submit" fullWidth size="lg" isLoading={isSubmitting}>
              Save password
            </Button>
            {required ? (
              <Button variant="ghost" fullWidth onClick={() => void signOut()}>
                Sign out
              </Button>
            ) : (
              <Button variant="ghost" fullWidth onClick={() => navigate(from === '/change-password' ? '/' : from)}>
                Cancel
              </Button>
            )}
          </form>
    </AuthLayout>
  )
}
