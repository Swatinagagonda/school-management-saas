import { zodResolver } from '@hookform/resolvers/zod'
import { useMutation } from '@tanstack/react-query'
import { AlertCircle, CheckCircle2 } from 'lucide-react'
import { useState } from 'react'
import { useForm } from 'react-hook-form'
import { z } from 'zod'
import { ApiError } from '@/api/client'
import { bookDemo } from '@/api/endpoints/demo'
import { Button } from '@/components/ui/Button'
import { Input } from '@/components/ui/Input'
import { Modal } from '@/components/ui/Modal'

/**
 * Mirrors the server's Bean Validation, for instant feedback only. The server
 * checks the same things independently, because anything enforced solely in
 * the browser can be bypassed with one curl command.
 */
const schema = z.object({
  fullName: z.string().min(1, 'Your name is required').max(120),
  schoolName: z.string().min(1, "The school's name is required").max(160),
  city: z.string().min(1, 'City is required').max(80),
  phone: z
    .string()
    .min(1, 'A phone number is required')
    .refine((value) => (value.match(/\d/g) ?? []).length >= 7 && (value.match(/\d/g) ?? []).length <= 15,
      'Enter a valid phone number'),
  email: z.string().min(1, 'An email address is required').email('Enter a valid email address'),
  // Literal(true): an unticked box is a present value, and it is not consent.
  consent: z.literal(true, { message: 'Please tick the box so we may contact you' }),
  /** The spam trap: hidden from people, so only a bot fills it in. */
  website: z.string().max(200).optional(),
})

type Values = z.infer<typeof schema>

/**
 * "Book a demo".
 *
 * <p>The form holds a name, a phone number and an email, so it is a POST with
 * a body and the reply repeats none of it. On success the fields are replaced
 * by a thank-you rather than left filled in: there is nothing more to do, and
 * a form still on screen invites a second send.
 */
export function BookDemoDialog({ open, onClose }: { open: boolean; onClose: () => void }) {
  const [done, setDone] = useState<string | null>(null)
  const [formError, setFormError] = useState<string | null>(null)

  const {
    register,
    handleSubmit,
    reset,
    formState: { errors },
  } = useForm<Values>({
    resolver: zodResolver(schema),
    defaultValues: { fullName: '', schoolName: '', city: '', phone: '', email: '', website: '' },
  })

  const send = useMutation({
    mutationFn: bookDemo,
    onSuccess: (result) => setDone(result.message),
    onError: (error) =>
      setFormError(
        error instanceof ApiError ? error.message : 'Something went wrong. Please try again.',
      ),
  })

  function close() {
    onClose()
    // Only after it has gone, so the thank-you does not flash back to a form.
    setTimeout(() => {
      setDone(null)
      setFormError(null)
      reset()
    }, 200)
  }

  return (
    <Modal
      open={open}
      onClose={close}
      title={done ? 'Thank you' : 'Book a consultation'}
      description={
        done ? undefined : 'Tell us where to reach you and we will walk you through the system.'
      }
    >
      {done ? (
        <div className="flex items-start gap-3 py-2">
          <CheckCircle2 className="mt-0.5 size-5 shrink-0 text-success-600" aria-hidden="true" />
          <div>
            <p className="text-sm text-ink-700">{done}</p>
            <Button className="mt-4" onClick={close}>
              Close
            </Button>
          </div>
        </div>
      ) : (
        <form
          noValidate
          className="space-y-4"
          onSubmit={handleSubmit(({ website, ...values }) => {
            setFormError(null)
            // The trap is sent only when something is in it: a person's form
            // carries exactly what they typed and nothing more.
            send.mutate(website ? { ...values, website } : values)
          })}
        >
          {formError && (
            <div
              role="alert"
              className="flex items-start gap-2 rounded-lg border border-danger-100 bg-danger-50/70 px-3 py-2.5 text-sm text-danger-700"
            >
              <AlertCircle className="mt-0.5 size-4 shrink-0" aria-hidden="true" />
              <span>{formError}</span>
            </div>
          )}

          <Input label="Your name" autoFocus error={errors.fullName?.message} {...register('fullName')} />
          <Input label="School name" error={errors.schoolName?.message} {...register('schoolName')} />

          <div className="grid gap-4 sm:grid-cols-2">
            <Input label="City" error={errors.city?.message} {...register('city')} />
            <Input
              label="Phone"
              type="tel"
              placeholder="+91 98450 12345"
              error={errors.phone?.message}
              {...register('phone')}
            />
          </div>

          <Input label="Email" type="email" error={errors.email?.message} {...register('email')} />

          {/* A spam trap (before-launch list, item 10). Off-screen rather than
              display:none, which some bots skip; out of the tab order, and
              hidden from screen readers, so no person ever meets it. */}
          <div aria-hidden="true" className="absolute -left-[9999px] top-auto size-px overflow-hidden" data-testid="demo-trap">
            <label htmlFor="demo-website">Website</label>
            <input id="demo-website" type="text" tabIndex={-1} autoComplete="off" {...register('website')} />
          </div>

          <div>
            <label className="flex items-start gap-2.5 text-sm text-ink-700">
              <input
                type="checkbox"
                className="mt-0.5 size-4 shrink-0 rounded border-ink-300 text-brand-600 focus:ring-brand-500"
                {...register('consent')}
              />
              <span>
                You may call or email me about a demonstration. We will not share these details
                with anyone else.
              </span>
            </label>
            {errors.consent && (
              <p className="mt-1.5 text-sm text-danger-600">{errors.consent.message}</p>
            )}
          </div>

          <div className="flex justify-end gap-2 pt-1">
            <Button type="button" variant="ghost" onClick={close}>
              Cancel
            </Button>
            <Button type="submit" isLoading={send.isPending}>
              {send.isPending ? 'Sending' : 'Request a demo'}
            </Button>
          </div>
        </form>
      )}
    </Modal>
  )
}
