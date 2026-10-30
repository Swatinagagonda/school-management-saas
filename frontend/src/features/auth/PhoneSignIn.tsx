import { AlertCircle, ChevronRight, KeyRound, Smartphone } from 'lucide-react'
import { useState, type FormEvent } from 'react'
import { useLocation, useNavigate } from 'react-router-dom'
import { ApiError } from '@/api/client'
import * as authApi from '@/api/endpoints/auth'
import type { LoginResponse, PhoneAccountChoice } from '@/api/types'
import { Alert } from '@/components/ui/Alert'
import { Button } from '@/components/ui/Button'
import { Input } from '@/components/ui/Input'
import { useAuth } from './AuthProvider'

type Step =
  | { name: 'phone' }
  | { name: 'code'; testCode: string | null }
  | { name: 'choose'; token: string; choices: PhoneAccountChoice[] }

/** "9845011111" or "+91 98450 11111" as "+91 98450 11111", for "we sent a code to". */
function shown(phone: string): string {
  const digits = phone.replace(/\D/g, '')
  const ten = digits.length >= 10 ? digits.slice(-10) : digits
  return ten.length === 10 ? `+91 ${ten.slice(0, 5)} ${ten.slice(5)}` : phone
}

/**
 * Signing in with a mobile number and a 6-digit code, for parents and
 * students: no email to type and no password to remember. The number, then
 * the code, then -- only when the number has more than one login, such as a
 * parent at two schools -- which one.
 *
 * Until an SMS provider is chosen the server runs in test mode: no SMS is
 * sent, and the code comes back to show here, with a note saying so.
 */
export function PhoneSignIn({ submitClassName }: { submitClassName?: string }) {
  const { acceptSession } = useAuth()
  const navigate = useNavigate()
  const location = useLocation()
  const from = (location.state as { from?: string } | null)?.from ?? '/'

  const [step, setStep] = useState<Step>({ name: 'phone' })
  const [phone, setPhone] = useState('')
  const [code, setCode] = useState('')
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState<string | null>(null)
  const [fieldError, setFieldError] = useState<string | null>(null)

  function failed(err: unknown) {
    setError(err instanceof ApiError ? err.message : 'Something went wrong. Please try again.')
  }

  function signedIn(session: LoginResponse) {
    acceptSession(session)
    navigate(from, { replace: true })
  }

  async function sendCode(event?: FormEvent) {
    event?.preventDefault()
    setError(null)
    setFieldError(null)
    if (phone.replace(/\D/g, '').length < 10) {
      setFieldError('Enter your 10-digit mobile number')
      return
    }
    setBusy(true)
    try {
      const sent = await authApi.sendPhoneCode(phone)
      setCode('')
      setStep({ name: 'code', testCode: sent.testCode ?? null })
    } catch (err) {
      failed(err)
    } finally {
      setBusy(false)
    }
  }

  async function checkCode(event: FormEvent) {
    event.preventDefault()
    setError(null)
    setFieldError(null)
    if (!/^\d{6}$/.test(code)) {
      setFieldError('Enter the 6-digit code')
      return
    }
    setBusy(true)
    try {
      const result = await authApi.verifyPhoneCode(phone, code)
      if (result.signedIn) {
        signedIn(result.signedIn)
      } else if (result.choiceToken && result.choices?.length) {
        setStep({ name: 'choose', token: result.choiceToken, choices: result.choices })
      }
    } catch (err) {
      failed(err)
    } finally {
      setBusy(false)
    }
  }

  async function choose(token: string, accountId: string) {
    setError(null)
    setBusy(true)
    try {
      signedIn(await authApi.choosePhoneAccount(token, accountId))
    } catch (err) {
      failed(err)
      setBusy(false)
    }
  }

  const alert = error && (
    <div
      role="alert"
      className="flex items-start gap-2 rounded-lg border border-danger-100 bg-danger-50/70 px-3 py-2.5 text-sm text-danger-700"
    >
      <AlertCircle className="mt-0.5 size-4 shrink-0" aria-hidden="true" />
      <span>{error}</span>
    </div>
  )

  if (step.name === 'choose') {
    return (
      <div className="space-y-4">
        {alert}
        <p className="text-sm text-ink-700">This number is used by more than one login. Which one?</p>
        <ul className="space-y-2" aria-label="Logins for this number">
          {step.choices.map((choice) => (
            <li key={choice.id}>
              <button
                type="button"
                disabled={busy}
                onClick={() => void choose(step.token, choice.id)}
                className="flex w-full items-center gap-3 rounded-lg border border-ink-200 bg-white px-4 py-3 text-left hover:border-brand-300 hover:bg-brand-50 disabled:opacity-60"
              >
                <span className="min-w-0 flex-1">
                  <span className="block truncate text-sm font-semibold text-ink-900">{choice.name} · {choice.kind}</span>
                  <span className="block truncate text-xs text-ink-600">{choice.schoolName}</span>
                </span>
                <ChevronRight className="size-4 shrink-0 text-ink-400" aria-hidden="true" />
              </button>
            </li>
          ))}
        </ul>
      </div>
    )
  }

  if (step.name === 'code') {
    return (
      <form onSubmit={(e) => void checkCode(e)} noValidate className="space-y-5">
        {alert}
        <p className="text-sm text-ink-700">
          We sent a 6-digit code to <span className="font-semibold text-ink-900">{shown(phone)}</span>.
        </p>
        {step.testCode && (
          <Alert tone="warning" title="Test mode: no SMS is sent yet">
            Your code is <span className="font-mono font-semibold tracking-widest">{step.testCode}</span>
          </Alert>
        )}
        <Input
          label="6-digit code"
          inputMode="numeric"
          autoComplete="one-time-code"
          autoFocus
          maxLength={6}
          placeholder="123456"
          leftIcon={<KeyRound className="size-4" aria-hidden="true" />}
          value={code}
          onChange={(e) => setCode(e.target.value.replace(/\D/g, '').slice(0, 6))}
          error={fieldError ?? undefined}
        />
        <Button type="submit" fullWidth size="lg" isLoading={busy} className={submitClassName}>
          {busy ? 'Checking' : 'Sign in'}
        </Button>
        <div className="flex justify-between gap-3 text-sm">
          <button
            type="button"
            className="font-medium text-brand-700 hover:text-brand-800"
            onClick={() => {
              setStep({ name: 'phone' })
              setError(null)
            }}
          >
            Change number
          </button>
          <button type="button" className="font-medium text-brand-700 hover:text-brand-800" onClick={() => void sendCode()}>
            Send a new code
          </button>
        </div>
      </form>
    )
  }

  return (
    <form onSubmit={(e) => void sendCode(e)} noValidate className="space-y-5">
      {alert}
      <Input
        label="Mobile number"
        type="tel"
        inputMode="tel"
        autoComplete="tel"
        autoFocus
        placeholder="98450 12345"
        hint="The number the school has for you."
        leftIcon={<Smartphone className="size-4" aria-hidden="true" />}
        value={phone}
        onChange={(e) => setPhone(e.target.value)}
        error={fieldError ?? undefined}
      />
      <Button type="submit" fullWidth size="lg" isLoading={busy} className={submitClassName}>
        {busy ? 'Sending' : 'Send code'}
      </Button>
    </form>
  )
}
