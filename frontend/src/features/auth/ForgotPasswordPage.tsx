import { zodResolver } from '@hookform/resolvers/zod'
import { ArrowLeft, KeyRound, Mail, MailCheck } from 'lucide-react'
import { useState } from 'react'
import { useForm } from 'react-hook-form'
import { Link } from 'react-router-dom'
import { z } from 'zod'
import { ApiError } from '@/api/client'
import { requestPasswordReset } from '@/api/endpoints/auth'
import { AuthLayout } from '@/components/layout/AuthLayout'
import { Alert } from '@/components/ui/Alert'
import { Button } from '@/components/ui/Button'
import { Input } from '@/components/ui/Input'

const schema = z.object({
  email: z.string().trim().min(1, 'Email is required').email('Enter a valid email address'),
})

type Values = z.infer<typeof schema>

function BackToSignIn() {
  return (
    <Link to="/login" className="inline-flex items-center gap-1.5 font-medium text-brand-700 hover:text-brand-800">
      <ArrowLeft className="size-4" aria-hidden="true" />
      Back to sign in
    </Link>
  )
}

/**
 * "Forgot password?" -- ask for a reset link by email.
 *
 * The reply is the same whether or not the address has an account, so this
 * page never reveals who is registered. It also points to the other way back
 * in, the school office, which works even where email is not set up.
 */
export function ForgotPasswordPage() {
  const [sentTo, setSentTo] = useState<string | null>(null)
  const [message, setMessage] = useState<string | null>(null)
  const [formError, setFormError] = useState<string | null>(null)

  const {
    register,
    handleSubmit,
    formState: { errors, isSubmitting },
  } = useForm<Values>({ resolver: zodResolver(schema), defaultValues: { email: '' } })

  async function onSubmit(values: Values) {
    setFormError(null)
    try {
      setMessage(await requestPasswordReset(values.email))
      setSentTo(values.email)
    } catch (error) {
      setFormError(error instanceof ApiError ? error.message : 'Something went wrong. Please try again.')
    }
  }

  if (sentTo) {
    return (
      <AuthLayout
        illustrated
        icon={<MailCheck className="size-6" aria-hidden="true" />}
        title="Check your email"
        description={message}
        footer={<BackToSignIn />}
      >
        <div className="space-y-4">
          <p className="rounded-xl border border-ink-200/80 bg-white px-4 py-3 text-sm text-ink-600">
            We sent it to <span className="font-medium text-ink-900">{sentTo}</span>, if an account uses that
            address. Check your spam folder too.
          </p>
          <Alert tone="info" title="No email?">
            Your school office can reset your password for you. They will give you a temporary password to sign
            in with.
          </Alert>
          <Button variant="secondary" fullWidth onClick={() => setSentTo(null)}>
            Try a different email
          </Button>
        </div>
      </AuthLayout>
    )
  }

  return (
    <AuthLayout
      illustrated
      icon={<KeyRound className="size-6" aria-hidden="true" />}
      title="Forgot your password?"
      description="Enter the email you sign in with and we'll send you a link to choose a new password."
      footer={<BackToSignIn />}
    >
      <form onSubmit={handleSubmit(onSubmit)} noValidate className="space-y-5">
        {formError && <Alert tone="danger">{formError}</Alert>}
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
        <Button type="submit" fullWidth size="lg" isLoading={isSubmitting}>
          Send reset link
        </Button>
        <p className="text-center text-xs text-ink-500">
          Parents and students can also ask the school office to reset their password.
        </p>
      </form>
    </AuthLayout>
  )
}
