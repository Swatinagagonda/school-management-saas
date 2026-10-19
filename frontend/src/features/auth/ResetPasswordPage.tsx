import { zodResolver } from '@hookform/resolvers/zod'
import { CircleCheck, KeyRound, Link2Off } from 'lucide-react'
import { useEffect, useState } from 'react'
import { useForm } from 'react-hook-form'
import { Link, useNavigate } from 'react-router-dom'
import { z } from 'zod'
import { ApiError } from '@/api/client'
import { resetPasswordWithLink } from '@/api/endpoints/auth'
import { AuthLayout } from '@/components/layout/AuthLayout'
import { Alert } from '@/components/ui/Alert'
import { Button } from '@/components/ui/Button'
import { Input } from '@/components/ui/Input'

/** Mirrors the server's rule: length only, 10 to 200 characters. */
const schema = z
  .object({
    newPassword: z.string().min(10, 'Use at least 10 characters').max(200, 'Use at most 200 characters'),
    confirmPassword: z.string(),
  })
  .refine((values) => values.newPassword === values.confirmPassword, {
    path: ['confirmPassword'],
    message: 'The two passwords do not match',
  })

type Values = z.infer<typeof schema>

/**
 * The token from the emailed link.
 *
 * It travels in the URL fragment (#token=...), which browsers never send to a
 * server, so it stays out of access logs and Referer headers. A ?token= query
 * is accepted too, in case a mail client rewrites the link.
 */
function readToken(): string | null {
  const fromHash = new URLSearchParams(window.location.hash.replace(/^#/, '')).get('token')
  return fromHash ?? new URLSearchParams(window.location.search).get('token')
}

/** Choose a new password from an emailed link. */
export function ResetPasswordPage() {
  const navigate = useNavigate()
  const [token] = useState(readToken)
  const [done, setDone] = useState(false)
  const [linkInvalid, setLinkInvalid] = useState(false)
  const [formError, setFormError] = useState<string | null>(null)

  // Once read, the token is removed from the address bar and history.
  useEffect(() => {
    if (window.location.hash || window.location.search) {
      window.history.replaceState(window.history.state, '', window.location.pathname)
    }
  }, [])

  const {
    register,
    handleSubmit,
    formState: { errors, isSubmitting },
  } = useForm<Values>({ resolver: zodResolver(schema), defaultValues: { newPassword: '', confirmPassword: '' } })

  async function onSubmit(values: Values) {
    if (!token) return
    setFormError(null)
    try {
      await resetPasswordWithLink(token, values.newPassword)
      setDone(true)
    } catch (error) {
      if (error instanceof ApiError && error.code === 'TOKEN_INVALID') {
        setLinkInvalid(true)
      } else {
        setFormError(error instanceof ApiError ? error.message : 'Something went wrong. Please try again.')
      }
    }
  }

  if (done) {
    return (
      <AuthLayout
        illustrated
        icon={<CircleCheck className="size-6" aria-hidden="true" />}
        title="Password changed"
        description="Your new password is set, and every device you were signed in on has been signed out."
      >
        <Button fullWidth size="lg" onClick={() => navigate('/login', { replace: true })}>
          Sign in
        </Button>
      </AuthLayout>
    )
  }

  if (!token || linkInvalid) {
    return (
      <AuthLayout
        illustrated
        icon={<Link2Off className="size-6" aria-hidden="true" />}
        title="This link can't be used"
        description="Reset links work once and expire after a short time. Ask for a new one and use it straight away."
        footer={
          <Link to="/login" className="font-medium text-brand-700 hover:text-brand-800">
            Back to sign in
          </Link>
        }
      >
        <Button fullWidth size="lg" onClick={() => navigate('/forgot-password')}>
          Ask for a new link
        </Button>
      </AuthLayout>
    )
  }

  return (
    <AuthLayout
      illustrated
      icon={<KeyRound className="size-6" aria-hidden="true" />}
      title="Choose a new password"
      description="Use at least 10 characters. A few unrelated words are easy to remember and hard to guess."
    >
      <form onSubmit={handleSubmit(onSubmit)} noValidate className="space-y-5">
        {formError && <Alert tone="danger">{formError}</Alert>}
        <Input
          label="New password"
          type="password"
          autoComplete="new-password"
          autoFocus
          required
          error={errors.newPassword?.message}
          {...register('newPassword')}
        />
        <Input
          label="Confirm new password"
          type="password"
          autoComplete="new-password"
          required
          error={errors.confirmPassword?.message}
          {...register('confirmPassword')}
        />
        <Button type="submit" fullWidth size="lg" isLoading={isSubmitting}>
          Save new password
        </Button>
      </form>
    </AuthLayout>
  )
}
