import { useMutation, useQueryClient } from '@tanstack/react-query'
import { useState } from 'react'
import { ApiError } from '@/api/client'
import { setGuardianAlerts } from '@/api/endpoints/messaging'
import type { GuardianResponse, StudentDetail } from '@/api/types'
import { useToast } from '@/components/ui/ToastProvider'
import { printDate } from '@/features/finance/print/format'

/**
 * A parent's choices about SMS and WhatsApp alerts, as the office records
 * them: opted out, and agreed to WhatsApp (dated). Alerts go to the primary
 * guardian only, so the choices matter there; they are kept for every parent
 * in case that changes. Read-only without student:update.
 */
export function GuardianAlertChoices({
  studentId,
  guardian,
  canEdit,
}: {
  studentId: string
  guardian: GuardianResponse
  canEdit: boolean
}) {
  const queryClient = useQueryClient()
  const toast = useToast()
  // The boxes show the choice at once, in the same click, while it saves; if
  // saving fails they go back to what is stored.
  const [choosing, setChoosing] = useState<{ alertsOptOut: boolean; whatsappAgreed: boolean } | null>(null)
  const save = useMutation({
    mutationFn: (choices: { alertsOptOut: boolean; whatsappAgreed: boolean }) =>
      setGuardianAlerts(studentId, guardian.id, choices),
    onSuccess: (detail: StudentDetail) => {
      queryClient.setQueryData(['students', studentId], detail)
      void queryClient.invalidateQueries({ queryKey: ['students', studentId] })
      toast.success(`Alert choices saved for ${guardian.fullName}.`)
    },
    onError: (error) => toast.error(error instanceof ApiError ? error.message : 'The choice could not be saved.'),
    onSettled: () => setChoosing(null),
  })
  const stored = { alertsOptOut: guardian.alertsOptOut, whatsappAgreed: guardian.whatsappAgreedOn != null }
  const shown = choosing ?? stored
  const agreed = stored.whatsappAgreed
  const choose = (choices: { alertsOptOut: boolean; whatsappAgreed: boolean }) => {
    setChoosing(choices)
    save.mutate(choices)
  }

  if (!canEdit) {
    return (
      <p className="mt-1.5 text-xs text-ink-500">
        {guardian.alertsOptOut ? 'Opted out of SMS and WhatsApp alerts' : 'Receives alerts'}
        {agreed && ` · WhatsApp agreed ${printDate(guardian.whatsappAgreedOn!)}`}
      </p>
    )
  }

  return (
    <fieldset className="mt-2 flex flex-wrap gap-x-5 gap-y-1 text-xs text-ink-600">
      <legend className="sr-only">{`Alerts for ${guardian.fullName}`}</legend>
      <p className="w-full text-ink-500">Fee reminders, absence and results by text message:</p>
      <label className="inline-flex items-center gap-1.5">
        <input
          type="checkbox"
          className="size-3.5 rounded border-ink-300"
          checked={shown.alertsOptOut}
          onChange={(e) => choose({ alertsOptOut: e.target.checked, whatsappAgreed: shown.whatsappAgreed })}
        />
        No SMS or WhatsApp alerts
      </label>
      <label className="inline-flex items-center gap-1.5">
        <input
          type="checkbox"
          className="size-3.5 rounded border-ink-300"
          checked={shown.whatsappAgreed}
          onChange={(e) => choose({ alertsOptOut: shown.alertsOptOut, whatsappAgreed: e.target.checked })}
        />
        {agreed && shown.whatsappAgreed ? `Agreed to WhatsApp on ${printDate(guardian.whatsappAgreedOn!)}` : 'Agreed to WhatsApp'}
      </label>
    </fieldset>
  )
}
