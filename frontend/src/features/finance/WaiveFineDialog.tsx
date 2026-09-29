import { useMutation, useQueryClient } from '@tanstack/react-query'
import { useState } from 'react'
import { ApiError } from '@/api/client'
import { waiveFine } from '@/api/endpoints/finance'
import type { InvoiceSummary } from '@/api/types'
import { Button } from '@/components/ui/Button'
import { Modal } from '@/components/ui/Modal'
import { useToast } from '@/components/ui/ToastProvider'
import { fieldStyles } from '@/components/ui/fieldStyles'
import { formatMoney } from './money'

/**
 * Clears one invoice's late fee for good, with a reason kept on the invoice.
 *
 * For one-off cases. A family that should never pay late fees gets a
 * concession ticked "also exempt from late fee" instead.
 */
export function WaiveFineDialog({ invoice, onClose }: { invoice: InvoiceSummary | null; onClose: () => void }) {
  const queryClient = useQueryClient()
  const toast = useToast()
  const [reason, setReason] = useState('')
  const [error, setError] = useState<string | null>(null)

  const waive = useMutation({
    mutationFn: () => waiveFine(invoice!.id, reason.trim()),
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: ['finance'] })
      toast.success(`Late fee waived on ${invoice!.invoiceNumber}.`)
      close()
    },
    onError: (err) => setError(err instanceof ApiError ? err.message : 'Could not waive the late fee.'),
  })

  function close() {
    setReason('')
    setError(null)
    onClose()
  }

  return (
    <Modal
      open={invoice != null}
      onClose={close}
      title="Waive late fee"
      description={
        invoice
          ? `${invoice.studentName} · ${invoice.invoiceNumber} · late fee ${formatMoney(invoice.fineAmount)}`
          : undefined
      }
      footer={
        <>
          <Button variant="secondary" onClick={close}>Cancel</Button>
          <Button
            onClick={() => {
              setError(null)
              waive.mutate()
            }}
            isLoading={waive.isPending}
            disabled={reason.trim().length === 0}
          >
            Waive late fee
          </Button>
        </>
      }
    >
      <div className="space-y-1.5">
        <label htmlFor="waive-reason" className="block text-sm font-medium text-ink-700">
          Reason
        </label>
        <input
          id="waive-reason"
          className={fieldStyles}
          maxLength={255}
          value={reason}
          onChange={(e) => setReason(e.target.value)}
          placeholder="For example: parent was in hospital"
        />
        <p className="text-xs text-ink-500">
          Kept on the invoice. The late fee will not come back on this invoice.
        </p>
        {error && <p role="alert" className="text-sm text-danger-700">{error}</p>}
      </div>
    </Modal>
  )
}
