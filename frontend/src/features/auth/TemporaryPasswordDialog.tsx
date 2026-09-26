import { zodResolver } from '@hookform/resolvers/zod'
import { Check, Copy, KeyRound, Wand2 } from 'lucide-react'
import { useState } from 'react'
import { useForm } from 'react-hook-form'
import { z } from 'zod'
import { ApiError } from '@/api/client'
import { Alert } from '@/components/ui/Alert'
import { Button } from '@/components/ui/Button'
import { Input } from '@/components/ui/Input'
import { Modal } from '@/components/ui/Modal'
import { generateTemporaryPassword } from '@/lib/password'

const schema = z.object({
  temporaryPassword: z
    .string()
    .min(10, 'Use at least 10 characters')
    .max(200, 'Use at most 200 characters'),
})

type Values = z.infer<typeof schema>

/**
 * The school office's answer to "I forgot my password": set a temporary
 * password for someone else's login.
 *
 * The server makes them replace it at their next sign-in and signs out every
 * session they have. After saving, the password is shown once more with a
 * copy button, so it can be passed on -- it is never shown again.
 */
export function TemporaryPasswordDialog({
  name,
  onClose,
  onReset,
}: {
  /** Whose login this is, e.g. "Sara Rahman". */
  name: string
  onClose: () => void
  /** Performs the reset; rejects with the server's refusal. */
  onReset: (temporaryPassword: string) => Promise<void>
}) {
  const [formError, setFormError] = useState<string | null>(null)
  const [done, setDone] = useState<string | null>(null)
  const [copied, setCopied] = useState(false)

  const {
    register,
    handleSubmit,
    setValue,
    formState: { errors, isSubmitting },
  } = useForm<Values>({ resolver: zodResolver(schema), defaultValues: { temporaryPassword: '' } })

  async function onSubmit(values: Values) {
    setFormError(null)
    try {
      await onReset(values.temporaryPassword)
      setDone(values.temporaryPassword)
    } catch (err) {
      setFormError(err instanceof ApiError ? err.message : 'Could not reset the password.')
    }
  }

  async function copy() {
    if (!done) return
    try {
      await navigator.clipboard.writeText(done)
      setCopied(true)
    } catch {
      // Clipboard blocked; the password is on screen to copy by hand.
    }
  }

  const formId = 'temporary-password-form'

  if (done) {
    return (
      <Modal
        open
        onClose={onClose}
        title="Temporary password set"
        description={`Share it with ${name} securely. They will choose their own password when they next sign in.`}
        footer={<Button onClick={onClose}>Done</Button>}
      >
        <div className="flex items-center gap-2 rounded-xl border border-ink-200 bg-ink-50 p-3">
          <KeyRound className="size-4 shrink-0 text-ink-400" aria-hidden="true" />
          <code className="min-w-0 flex-1 break-all font-mono text-sm text-ink-900">{done}</code>
          <Button
            variant="secondary"
            size="sm"
            onClick={() => void copy()}
            leftIcon={copied ? <Check className="size-4" aria-hidden="true" /> : <Copy className="size-4" aria-hidden="true" />}
          >
            {copied ? 'Copied' : 'Copy'}
          </Button>
        </div>
        <p className="mt-3 text-xs text-ink-500">
          Every device they were signed in on has been signed out. This password is not shown again.
        </p>
      </Modal>
    )
  }

  return (
    <Modal
      open
      onClose={onClose}
      title={`Reset password for ${name}`}
      description="Set a temporary password. They must replace it with their own the next time they sign in."
      footer={
        <>
          <Button variant="secondary" onClick={onClose}>
            Cancel
          </Button>
          <Button type="submit" form={formId} isLoading={isSubmitting}>
            Reset password
          </Button>
        </>
      }
    >
      <form id={formId} onSubmit={handleSubmit(onSubmit)} noValidate className="space-y-3">
        {formError && <Alert tone="danger">{formError}</Alert>}
        <Input
          label="Temporary password"
          type="text"
          autoComplete="off"
          required
          leftIcon={<KeyRound className="size-4" aria-hidden="true" />}
          hint="At least 10 characters."
          error={errors.temporaryPassword?.message}
          {...register('temporaryPassword')}
        />
        <Button
          variant="tertiary"
          size="sm"
          onClick={() => setValue('temporaryPassword', generateTemporaryPassword(), { shouldValidate: true })}
          leftIcon={<Wand2 className="size-4" aria-hidden="true" />}
        >
          Generate a password
        </Button>
      </form>
    </Modal>
  )
}
