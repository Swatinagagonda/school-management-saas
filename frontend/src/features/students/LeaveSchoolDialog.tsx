import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useState } from 'react'
import { ApiError } from '@/api/client'
import { fetchStudentInvoices } from '@/api/endpoints/finance'
import { fetchStudentDocuments } from '@/api/endpoints/documents'
import { changeStudentStatus } from '@/api/endpoints/students'
import type { StudentStatus } from '@/api/types'
import { Alert } from '@/components/ui/Alert'
import { Button } from '@/components/ui/Button'
import { Modal } from '@/components/ui/Modal'
import { fieldStyles } from '@/components/ui/fieldStyles'
import { useAuth } from '@/features/auth/AuthProvider'
import { formatMoney, isPositive } from '@/features/finance/money'
import { localToday } from '@/lib/dates'
import { originalsToReturn } from './documents'
import { LEFT_STATUSES, STUDENT_STATUS_LABEL } from './statusLabels'

/** Adds money strings without a float: "1200.50" + "300" is "1500.50". */
function addAmounts(amounts: string[]): string {
  const paise = amounts.reduce((total, amount) => {
    const [whole = '0', fraction = '00'] = amount.split('.')
    return total + BigInt(whole) * 100n + BigInt(fraction.padEnd(2, '0').slice(0, 2))
  }, 0n)
  return `${paise / 100n}.${String(paise % 100n).padStart(2, '0')}`
}

/**
 * Marking a student as having left the school: Withdrawn, Transferred or Passed out, with the day and the
 * reason (owner, 2026-11-06). The record is kept, never deleted. Unpaid fees and originals still to give back
 * are said, but never stop the office (they stay on the student's record).
 */
export function LeaveSchoolDialog({ student, initialStatus, open, onClose, onDone }: {
  student: { id: string; fullName: string }
  initialStatus?: StudentStatus
  open: boolean
  onClose: () => void
  onDone?: () => void
}) {
  const queryClient = useQueryClient()
  const { can } = useAuth()
  const [status, setStatus] = useState<StudentStatus>(initialStatus ?? 'WITHDRAWN')
  const [leftOn, setLeftOn] = useState(localToday())
  const [reason, setReason] = useState('')
  const [error, setError] = useState<string | null>(null)

  const billsQuery = useQuery({
    queryKey: ['finance', 'invoices', 'student', student.id],
    queryFn: () => fetchStudentInvoices(student.id),
    enabled: open && can('invoice:read'),
  })
  const unpaid = (billsQuery.data ?? []).filter((bill) => bill.status !== 'VOID' && isPositive(bill.balanceAmount))
  // Originals the school still holds go back to the family; said here, never blocking.
  const documentsQuery = useQuery({
    queryKey: ['students', student.id, 'documents'],
    queryFn: () => fetchStudentDocuments(student.id),
    enabled: open,
  })
  const originals = originalsToReturn(documentsQuery.data ?? [])

  const save = useMutation({
    mutationFn: () => changeStudentStatus(student.id, { status, leftOn, reason: reason.trim() || undefined }),
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: ['students'] })
      void queryClient.invalidateQueries({ queryKey: ['academics'] })
      void queryClient.invalidateQueries({ queryKey: ['dashboard'] })
      onDone?.()
      onClose()
    },
  })

  async function onSave() {
    setError(null)
    try {
      await save.mutateAsync()
    } catch (err) {
      setError(err instanceof ApiError ? err.message : 'Could not save this.')
    }
  }

  return (
    <Modal
      open={open}
      onClose={onClose}
      title={`${student.fullName} is leaving the school`}
      description="Their record, fees and marks are kept and can be found under Former students."
      footer={
        <>
          <Button variant="secondary" onClick={onClose}>Cancel</Button>
          <Button onClick={() => void onSave()} isLoading={save.isPending}>
            Mark as {STUDENT_STATUS_LABEL[status]}
          </Button>
        </>
      }
    >
      <div className="space-y-4">
        {error && <Alert tone="danger">{error}</Alert>}
        {unpaid.length > 0 && (
          <Alert tone="warning">
            {formatMoney(addAmounts(unpaid.map((bill) => bill.balanceAmount)))} is still unpaid on {unpaid.length}{' '}
            {unpaid.length === 1 ? 'fee bill' : 'fee bills'}. You can still mark them as left; the bills stay on their
            record.
          </Alert>
        )}
        {originals.length > 0 && (
          <Alert tone="warning">
            Originals to return: {originals.map((document) => document.name).join(', ')}. Mark each as returned on
            their page when it goes back.
          </Alert>
        )}
        <fieldset>
          <legend className="mb-1.5 block text-sm font-medium text-ink-700">Left as</legend>
          <div className="flex flex-wrap gap-x-5 gap-y-2">
            {LEFT_STATUSES.map((value) => (
              <label key={value} className="flex items-center gap-2 text-sm text-ink-800">
                <input
                  type="radio"
                  name="left-as"
                  className="size-4 text-brand-600"
                  checked={status === value}
                  onChange={() => setStatus(value)}
                />
                {STUDENT_STATUS_LABEL[value]}
              </label>
            ))}
          </div>
        </fieldset>
        <div className="space-y-1.5">
          <label htmlFor="left-on" className="block text-sm font-medium text-ink-700">Date left</label>
          <input id="left-on" type="date" className={fieldStyles} value={leftOn} max={localToday()} onChange={(e) => setLeftOn(e.target.value)} />
        </div>
        <div className="space-y-1.5">
          <label htmlFor="left-reason" className="block text-sm font-medium text-ink-700">Reason</label>
          <input
            id="left-reason"
            className={fieldStyles}
            maxLength={255}
            placeholder="e.g. Family moved to Pune"
            value={reason}
            onChange={(e) => setReason(e.target.value)}
          />
          <p className="text-xs text-ink-500">Optional. Printed on the transfer certificate.</p>
        </div>
      </div>
    </Modal>
  )
}
