import { useMutation, useQueryClient } from '@tanstack/react-query'
import { Trash2 } from 'lucide-react'
import { useState } from 'react'
import { ApiError } from '@/api/client'
import {
  addSlipLine,
  cancelSlip,
  deleteDraftSlip,
  issueSlip,
  paySlip,
  removeSlipLine,
  skipSlipLoan,
  unskipSlipLoan,
} from '@/api/endpoints/payroll'
import type { PaymentMethod, SalaryMonth, SalarySlip, SlipLineKind } from '@/api/types'
import { Alert } from '@/components/ui/Alert'
import { Badge } from '@/components/ui/Badge'
import { Button } from '@/components/ui/Button'
import { useConfirm } from '@/components/ui/ConfirmProvider'
import { Modal } from '@/components/ui/Modal'
import { PersonPhoto } from '@/components/ui/PersonPhoto'
import { useToast } from '@/components/ui/ToastProvider'
import { fieldStyles } from '@/components/ui/fieldStyles'
import { formatMoney, isPositive } from '@/features/finance/money'
import { PrintLink } from '@/features/finance/print/PrintLink'
import { methodLabel, monthLabel, printDate } from '@/features/finance/print/format'
import { localToday } from '@/lib/dates'
import { SLIP_STATUS_LABELS, SLIP_STATUS_TONES, cutExplanation } from './labels'

const METHODS: PaymentMethod[] = ['BANK_TRANSFER', 'CASH', 'CHEQUE', 'ONLINE']

type Mode = 'view' | 'pay' | 'cancel'

/**
 * One salary slip: how the figures were reached, bonuses and deductions while
 * it is a draft, then issue, pay or cancel.
 */
export function SlipDialog({
  slip,
  canManage: mayManage,
  onClose,
}: {
  slip: SalarySlip | null
  canManage: boolean
  onClose: () => void
}) {
  const queryClient = useQueryClient()
  const toast = useToast()
  const confirm = useConfirm()
  const [mode, setMode] = useState<Mode>('view')
  const [error, setError] = useState<string | null>(null)
  const [kind, setKind] = useState<SlipLineKind>('BONUS')
  const [label, setLabel] = useState('')
  const [amount, setAmount] = useState('')
  const [paidOn, setPaidOn] = useState(localToday())
  const [method, setMethod] = useState<PaymentMethod>('BANK_TRANSFER')
  const [reference, setReference] = useState('')
  const [reason, setReason] = useState('')

  /**
   * Puts the server's answer straight into the month, then refreshes the
   * totals -- and the loans, whose balances move when a slip is issued,
   * cancelled or skipped.
   */
  function updated(next: SalarySlip) {
    queryClient.setQueryData<SalaryMonth>(['payroll', 'month', next.period], (month) =>
      month ? { ...month, slips: month.slips.map((s) => (s.id === next.id ? next : s)) } : month,
    )
    void queryClient.invalidateQueries({ queryKey: ['payroll', 'month', next.period] })
    void queryClient.invalidateQueries({ queryKey: ['payroll', 'loans'] })
  }

  const fail = (fallback: string) => (err: unknown) => setError(err instanceof ApiError ? err.message : fallback)

  const addLine = useMutation({
    mutationFn: () => addSlipLine(slip!.id, { kind, label: label.trim(), amount: amount.trim() }),
    onSuccess: (next) => {
      updated(next)
      setLabel('')
      setAmount('')
    },
    onError: fail('Could not add that line.'),
  })
  const removeLine = useMutation({
    mutationFn: (lineId: string) => removeSlipLine(slip!.id, lineId),
    onSuccess: updated,
    onError: fail('Could not remove that line.'),
  })
  const skipLoan = useMutation({
    mutationFn: (loanId: string) => skipSlipLoan(slip!.id, loanId),
    onSuccess: updated,
    onError: fail('Could not skip the loan this month.'),
  })
  const unskipLoan = useMutation({
    mutationFn: (loanId: string) => unskipSlipLoan(slip!.id, loanId),
    onSuccess: updated,
    onError: fail('Could not deduct the loan.'),
  })
  const issue = useMutation({
    mutationFn: () => issueSlip(slip!.id),
    onSuccess: (next) => {
      updated(next)
      toast.success(`Slip ${next.slipNumber} issued.`)
    },
    onError: fail('Could not issue the slip.'),
  })
  const pay = useMutation({
    mutationFn: () => paySlip(slip!.id, { paidOn, method, reference: reference.trim() || undefined }),
    onSuccess: (next) => {
      updated(next)
      setMode('view')
      toast.success(`${next.staffName} marked paid. The payment is in expenses.`)
    },
    onError: fail('Could not record the payment.'),
  })
  const cancel = useMutation({
    mutationFn: () => cancelSlip(slip!.id, reason.trim()),
    onSuccess: (next) => {
      updated(next)
      setMode('view')
      toast.success(`Slip ${next.slipNumber} cancelled.`)
    },
    onError: fail('Could not cancel the slip.'),
  })
  const remove = useMutation({
    mutationFn: () => deleteDraftSlip(slip!.id),
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: ['payroll', 'month', slip!.period] })
      void queryClient.invalidateQueries({ queryKey: ['payroll', 'loans'] })
      toast.success('Draft deleted.')
      close()
    },
    onError: fail('Could not delete the draft.'),
  })

  function close() {
    setMode('view')
    setError(null)
    setLabel('')
    setAmount('')
    setReference('')
    setReason('')
    onClose()
  }

  if (!slip) return <Modal open={false} onClose={close} title="Salary slip" />

  // Nobody changes, issues or pays their own slip; the server refuses it too.
  const canManage = mayManage && !slip.yours
  const draft = slip.status === 'DRAFT'
  const negative = slip.netPay.startsWith('-')
  const amountValid = /^\d{1,10}(\.\d{1,2})?$/.test(amount.trim()) && isPositive(amount.trim())
  const bonuses = slip.lines.filter((l) => l.kind === 'BONUS')
  const deductions = slip.lines.filter((l) => l.kind === 'DEDUCTION' && !l.loanId)
  const repayments = slip.lines.filter((l) => l.loanId)

  const footer = (
    <>
      {slip.status !== 'CANCELLED' && (
        <PrintLink to={`/print/salary-slip/${slip.id}`} label="Print slip" className="mr-auto" />
      )}
      {canManage && draft && (
        <>
          <Button
            variant="dangerGhost"
            onClick={async () => {
              if (await confirm({ title: 'Delete this draft?', description: 'Generating the month again makes a new one.', tone: 'danger', confirmLabel: 'Delete draft' })) {
                setError(null)
                remove.mutate()
              }
            }}
            isLoading={remove.isPending}
          >
            Delete draft
          </Button>
          <Button onClick={() => { setError(null); issue.mutate() }} isLoading={issue.isPending} disabled={negative}>
            Issue slip
          </Button>
        </>
      )}
      {canManage && slip.status === 'ISSUED' && mode === 'view' && (
        <>
          <Button variant="ghost" onClick={() => setMode('cancel')}>Cancel slip</Button>
          <Button onClick={() => setMode('pay')}>Mark paid</Button>
        </>
      )}
      {mode === 'pay' && (
        <>
          <Button variant="secondary" onClick={() => setMode('view')}>Back</Button>
          <Button
            onClick={() => { setError(null); pay.mutate() }}
            isLoading={pay.isPending}
            disabled={!paidOn || (method !== 'CASH' && reference.trim() === '')}
          >
            Record payment
          </Button>
        </>
      )}
      {mode === 'cancel' && (
        <>
          <Button variant="secondary" onClick={() => setMode('view')}>Back</Button>
          <Button
            variant="danger"
            onClick={() => { setError(null); cancel.mutate() }}
            isLoading={cancel.isPending}
            disabled={reason.trim() === ''}
          >
            Cancel slip
          </Button>
        </>
      )}
    </>
  )

  return (
    <Modal
      open
      onClose={close}
      size="md"
      title={slip.staffName}
      description={`${slip.slipNumber} · ${monthLabel(slip.period)}`}
      footer={footer}
    >
      <div className="space-y-5">
        {slip.yours && slip.status !== 'PAID' && slip.status !== 'CANCELLED' && (
          <Alert tone="info">This is your own salary slip. Someone else must change, issue or pay it.</Alert>
        )}
        <div className="flex items-center gap-3">
          <PersonPhoto name={slip.staffName} photoUrl={slip.photoUrl} size="lg" />
          <div className="min-w-0 flex-1 text-sm">
            <p className="truncate text-ink-600">
              {[slip.employeeNumber, slip.designation, slip.department].filter(Boolean).join(' · ')}
            </p>
            <Badge tone={SLIP_STATUS_TONES[slip.status]} className="mt-1">{SLIP_STATUS_LABELS[slip.status]}</Badge>
          </div>
        </div>

        <section aria-label="Attendance">
          <h3 className="mb-2 text-xs font-semibold uppercase tracking-wide text-ink-500">Attendance</h3>
          <dl className="grid grid-cols-3 gap-2 text-sm sm:grid-cols-4">
            <Count label="Present" value={slip.presentDays} />
            <Count label="Late" value={slip.lateDays} />
            <Count label="Half day" value={slip.halfDays} />
            <Count label="Absent" value={slip.absentDays} />
            <Count label="Leave" value={slip.leaveDays} />
            <Count label="Offs and holidays" value={slip.offDays} />
            <Count label="Not marked" value={slip.unmarkedDays} warn={slip.unmarkedDays > 0} />
            {slip.notEmployedDays > 0 && <Count label="Before joining" value={slip.notEmployedDays} />}
          </dl>
          {draft && slip.unmarkedDays > 0 && (
            <p className="mt-2 text-xs text-warning-700">
              Days nobody marked are paid. Put the staff register right, then generate the month again.
            </p>
          )}
        </section>

        <section aria-label="Pay">
          <h3 className="mb-2 text-xs font-semibold uppercase tracking-wide text-ink-500">Pay</h3>
          <table className="w-full text-sm">
            <tbody className="divide-y divide-ink-100">
              <Row label="Basic salary" amount={slip.basicSalary} />
              <Row label="Less attendance" detail={cutExplanation(slip)} amount={slip.attendanceCut} minus />
              {bonuses.map((line) => (
                <Row key={line.id} label={line.label} detail="Bonus" amount={line.amount}
                  onRemove={canManage && draft ? () => removeLine.mutate(line.id) : undefined} />
              ))}
              {deductions.map((line) => (
                <Row key={line.id} label={line.label} detail="Deduction" amount={line.amount} minus
                  onRemove={canManage && draft ? () => removeLine.mutate(line.id) : undefined} />
              ))}
              {repayments.map((line) => (
                <Row key={line.id} label={line.label} amount={line.amount} minus
                  detail={line.balanceAfter != null ? `${formatMoney(line.balanceAfter)} left on the loan after this month` : 'Loan'}
                  onSkip={canManage && draft ? () => { setError(null); skipLoan.mutate(line.loanId!) } : undefined} />
              ))}
              <tr className="border-t-2 border-ink-300">
                <th scope="row" className="py-2 text-left font-semibold text-ink-900">Net pay</th>
                <td className="py-2 text-right text-base font-bold tabular-nums text-ink-900">{formatMoney(slip.netPay)}</td>
              </tr>
            </tbody>
          </table>
          {negative && (
            <Alert tone="danger" className="mt-2">The deductions are more than the pay. Remove one before issuing.</Alert>
          )}
          {slip.skippedLoans.length > 0 && (
            <ul className="mt-2 space-y-1 text-xs text-ink-600" aria-label="Loans skipped this month">
              {slip.skippedLoans.map((loan) => (
                <li key={loan.loanId} className="flex flex-wrap items-center gap-2">
                  Loan {loan.loanNumber} is not deducted this month.
                  {canManage && draft && (
                    <button type="button" className="font-medium text-brand-700 underline"
                      onClick={() => { setError(null); unskipLoan.mutate(loan.loanId) }}>
                      Deduct it after all
                    </button>
                  )}
                </li>
              ))}
            </ul>
          )}
        </section>

        {canManage && draft && (
          <form
            className="grid gap-2 rounded-lg bg-ink-50 p-3 sm:grid-cols-[8rem_1fr_8rem_auto] sm:items-end"
            aria-label="Add a bonus or deduction"
            onSubmit={(e) => {
              e.preventDefault()
              setError(null)
              addLine.mutate()
            }}
          >
            <div>
              <label htmlFor="line-kind" className="mb-1 block text-xs font-medium text-ink-600">Type</label>
              <select id="line-kind" className={fieldStyles} value={kind} onChange={(e) => setKind(e.target.value as SlipLineKind)}>
                <option value="BONUS">Bonus</option>
                <option value="DEDUCTION">Deduction</option>
              </select>
            </div>
            <div>
              <label htmlFor="line-label" className="mb-1 block text-xs font-medium text-ink-600">What for</label>
              <input id="line-label" className={fieldStyles} maxLength={80} value={label}
                placeholder={kind === 'BONUS' ? 'Festival bonus' : 'Advance recovery'}
                onChange={(e) => setLabel(e.target.value)} />
            </div>
            <div>
              <label htmlFor="line-amount" className="mb-1 block text-xs font-medium text-ink-600">Amount</label>
              <input id="line-amount" className={fieldStyles} inputMode="decimal" value={amount}
                onChange={(e) => setAmount(e.target.value)} />
            </div>
            <Button type="submit" variant="secondary" isLoading={addLine.isPending}
              disabled={label.trim() === '' || !amountValid}>
              Add
            </Button>
          </form>
        )}

        {mode === 'pay' && (
          <section aria-label="Record payment" className="grid gap-3 rounded-lg bg-ink-50 p-3 sm:grid-cols-3">
            <div>
              <label htmlFor="paid-on" className="mb-1 block text-xs font-medium text-ink-600">Paid on</label>
              <input id="paid-on" type="date" className={fieldStyles} value={paidOn} max={localToday()}
                onChange={(e) => setPaidOn(e.target.value)} />
            </div>
            <div>
              <label htmlFor="paid-method" className="mb-1 block text-xs font-medium text-ink-600">Paid by</label>
              <select id="paid-method" className={fieldStyles} value={method}
                onChange={(e) => setMethod(e.target.value as PaymentMethod)}>
                {METHODS.map((m) => <option key={m} value={m}>{methodLabel(m)}</option>)}
              </select>
            </div>
            <div>
              <label htmlFor="paid-ref" className="mb-1 block text-xs font-medium text-ink-600">
                Reference{method === 'CASH' ? ' (optional)' : ''}
              </label>
              <input id="paid-ref" className={fieldStyles} maxLength={80} value={reference}
                placeholder={method === 'CHEQUE' ? 'Cheque number' : 'UTR or transaction number'}
                onChange={(e) => setReference(e.target.value)} />
            </div>
            <p className="text-xs text-ink-500 sm:col-span-3">
              {formatMoney(slip.netPay)} is added to expenses under &ldquo;Staff salaries&rdquo;.
            </p>
          </section>
        )}

        {mode === 'cancel' && (
          <section aria-label="Cancel slip" className="space-y-1 rounded-lg bg-ink-50 p-3">
            <label htmlFor="cancel-reason" className="block text-xs font-medium text-ink-600">Reason</label>
            <input id="cancel-reason" className={fieldStyles} maxLength={255} value={reason}
              placeholder="For example: attendance was wrong"
              onChange={(e) => setReason(e.target.value)} />
            <p className="text-xs text-ink-500">The slip is kept with the reason. Generate the month again for a new one.</p>
          </section>
        )}

        {slip.status === 'PAID' && (
          <p className="text-sm text-ink-700">
            Paid on {printDate(slip.paidOn)} by {methodLabel(slip.paymentMethod ?? '')}
            {slip.paymentReference ? ` (${slip.paymentReference})` : ''}.
          </p>
        )}
        {slip.status === 'CANCELLED' && (
          <p className="text-sm text-ink-700">Cancelled: {slip.cancelReason}</p>
        )}

        {error && <p role="alert" className="text-sm text-danger-700">{error}</p>}
      </div>
    </Modal>
  )
}

function Count({ label, value, warn = false }: { label: string; value: number; warn?: boolean }) {
  return (
    <div className={warn ? 'rounded-lg bg-warning-50 px-2.5 py-1.5' : 'rounded-lg bg-ink-50 px-2.5 py-1.5'}>
      <dt className="text-xs text-ink-500">{label}</dt>
      <dd className="font-semibold tabular-nums text-ink-900">{value}</dd>
    </div>
  )
}

function Row({
  label,
  detail,
  amount,
  minus = false,
  onRemove,
  onSkip,
}: {
  label: string
  detail?: string
  amount: string
  minus?: boolean
  onRemove?: () => void
  /** For a loan repayment: not this month. */
  onSkip?: () => void
}) {
  return (
    <tr>
      <th scope="row" className="py-2 text-left font-normal text-ink-800">
        {label}
        {detail && <span className="block text-xs text-ink-500">{detail}</span>}
      </th>
      <td className="py-2 text-right tabular-nums text-ink-900">
        <span className="inline-flex items-center gap-1">
          {minus ? `− ${formatMoney(amount)}` : formatMoney(amount)}
          {onRemove && (
            <button type="button" onClick={onRemove} aria-label={`Remove ${label}`}
              className="rounded p-1 text-ink-400 hover:bg-ink-100 hover:text-danger-600">
              <Trash2 className="size-3.5" aria-hidden="true" />
            </button>
          )}
        </span>
        {onSkip && (
          <button type="button" onClick={onSkip} aria-label={`Skip ${label} this month`}
            className="block w-full text-right text-xs font-medium text-brand-700 hover:underline">
            Skip this month
          </button>
        )}
      </td>
    </tr>
  )
}
