import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useState } from 'react'
import { ApiError } from '@/api/client'
import { requestLoan } from '@/api/endpoints/payroll'
import { fetchStaff } from '@/api/endpoints/staff'
import { Button } from '@/components/ui/Button'
import { Modal } from '@/components/ui/Modal'
import { useToast } from '@/components/ui/ToastProvider'
import { fieldStyles } from '@/components/ui/fieldStyles'
import { isPositive } from '@/features/finance/money'
import { localMonth } from '@/lib/dates'

const AMOUNT = /^\d{1,10}(\.\d{1,2})?$/

/**
 * Records a loan request. A school admin approves it; until then nothing is
 * handed over or deducted.
 */
export function NewLoanDialog({ open, onClose }: { open: boolean; onClose: () => void }) {
  const queryClient = useQueryClient()
  const toast = useToast()
  const [staffId, setStaffId] = useState('')
  const [amount, setAmount] = useState('')
  const [by, setBy] = useState<'months' | 'instalment'>('months')
  const [months, setMonths] = useState('10')
  const [instalment, setInstalment] = useState('')
  const [startPeriod, setStartPeriod] = useState(localMonth())
  const [reason, setReason] = useState('')
  const [error, setError] = useState<string | null>(null)

  const staff = useQuery({
    queryKey: ['staff', 'loan-picker'],
    queryFn: () => fetchStaff({ status: 'ACTIVE', size: 100, sort: 'firstName,asc' }),
    enabled: open,
  })

  const save = useMutation({
    mutationFn: () =>
      requestLoan({
        staffId,
        amount: amount.trim(),
        ...(by === 'months' ? { months: Number(months) } : { instalment: instalment.trim() }),
        startPeriod,
        reason: reason.trim(),
      }),
    onSuccess: (loan) => {
      void queryClient.invalidateQueries({ queryKey: ['payroll', 'loans'] })
      toast.success(`Loan ${loan.loanNumber} recorded. A school admin needs to approve it.`)
      close()
    },
    onError: (err) => setError(err instanceof ApiError ? err.message : 'Could not record the loan.'),
  })

  function close() {
    setStaffId('')
    setAmount('')
    setInstalment('')
    setMonths('10')
    setReason('')
    setError(null)
    onClose()
  }

  const amountOk = AMOUNT.test(amount.trim()) && isPositive(amount.trim())
  const repayOk = by === 'months'
    ? /^\d{1,3}$/.test(months) && Number(months) >= 1 && Number(months) <= 120
    : AMOUNT.test(instalment.trim()) && isPositive(instalment.trim())
  const valid = staffId !== '' && amountOk && repayOk && /^\d{4}-\d{2}$/.test(startPeriod) && reason.trim() !== ''

  return (
    <Modal
      open={open}
      onClose={close}
      size="md"
      title="New staff loan"
      description="Interest-free. Repaid from salary each month once a school admin approves it."
      footer={
        <>
          <Button variant="secondary" onClick={close}>Cancel</Button>
          <Button onClick={() => { setError(null); save.mutate() }} isLoading={save.isPending} disabled={!valid}>
            Record request
          </Button>
        </>
      }
    >
      <div className="grid gap-4 sm:grid-cols-2">
        <div className="sm:col-span-2">
          <label htmlFor="loan-staff" className="mb-1 block text-sm font-medium text-ink-700">Staff member</label>
          <select id="loan-staff" className={fieldStyles} value={staffId} onChange={(e) => setStaffId(e.target.value)}>
            <option value="">{staff.isPending ? 'Loading staff…' : 'Choose…'}</option>
            {staff.data?.content.map((s) => (
              <option key={s.id} value={s.id}>{s.fullName} · {s.employeeNumber}</option>
            ))}
          </select>
        </div>
        <div>
          <label htmlFor="loan-amount" className="mb-1 block text-sm font-medium text-ink-700">Amount</label>
          <input id="loan-amount" className={fieldStyles} inputMode="decimal" value={amount}
            placeholder="20000" onChange={(e) => setAmount(e.target.value)} />
        </div>
        <div>
          <label htmlFor="loan-start" className="mb-1 block text-sm font-medium text-ink-700">First month to deduct</label>
          <input id="loan-start" type="month" className={fieldStyles} value={startPeriod}
            onChange={(e) => setStartPeriod(e.target.value)} />
        </div>
        <fieldset className="sm:col-span-2">
          <legend className="mb-1.5 text-sm font-medium text-ink-700">Repay</legend>
          <div className="flex flex-wrap items-center gap-x-5 gap-y-2 text-sm text-ink-800">
            <label className="inline-flex items-center gap-2">
              <input type="radio" name="repay-by" checked={by === 'months'} onChange={() => setBy('months')} />
              Over
              <input aria-label="Number of months" inputMode="numeric" className={`${fieldStyles} w-20!`}
                value={months} disabled={by !== 'months'} onChange={(e) => setMonths(e.target.value.trim())} />
              months
            </label>
            <label className="inline-flex items-center gap-2">
              <input type="radio" name="repay-by" checked={by === 'instalment'} onChange={() => setBy('instalment')} />
              At
              <input aria-label="Monthly instalment" inputMode="decimal" className={`${fieldStyles} w-28!`}
                value={instalment} disabled={by !== 'instalment'} onChange={(e) => setInstalment(e.target.value)} />
              a month
            </label>
          </div>
          <p className="mt-1 text-xs text-ink-500">
            A month whose pay is too small repays less, and the loan runs a little longer.
          </p>
        </fieldset>
        <div className="sm:col-span-2">
          <label htmlFor="loan-reason" className="mb-1 block text-sm font-medium text-ink-700">Reason</label>
          <input id="loan-reason" className={fieldStyles} maxLength={255} value={reason}
            placeholder="For example: medical expenses" onChange={(e) => setReason(e.target.value)} />
        </div>
        {error && <p role="alert" className="text-sm text-danger-700 sm:col-span-2">{error}</p>}
      </div>
    </Modal>
  )
}
