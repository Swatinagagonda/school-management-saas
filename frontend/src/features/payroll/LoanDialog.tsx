import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { ReceiptText } from 'lucide-react'
import { useState } from 'react'
import { ApiError } from '@/api/client'
import { approveLoan, cancelLoan, fetchLoan, rejectLoan, repayLoan } from '@/api/endpoints/payroll'
import type { PaymentMethod } from '@/api/types'
import { Badge } from '@/components/ui/Badge'
import { Button } from '@/components/ui/Button'
import { Modal } from '@/components/ui/Modal'
import { PersonPhoto } from '@/components/ui/PersonPhoto'
import { useToast } from '@/components/ui/ToastProvider'
import { fieldStyles } from '@/components/ui/fieldStyles'
import { formatMoney, isPositive } from '@/features/finance/money'
import { PrintLink } from '@/features/finance/print/PrintLink'
import { methodLabel, monthLabel, printDate } from '@/features/finance/print/format'
import { localToday } from '@/lib/dates'
import { LOAN_STATUS_LABELS, LOAN_STATUS_TONES, SLIP_STATUS_LABELS } from './labels'

const METHODS: PaymentMethod[] = ['CASH', 'BANK_TRANSFER', 'CHEQUE', 'ONLINE']

type Mode = 'view' | 'approve' | 'reject' | 'cancel' | 'repay'

/**
 * One loan: where repayment stands and every deduction month by month.
 * A school admin approves or rejects a request; anyone who manages payroll
 * can withdraw a request or record money paid back by hand.
 */
export function LoanDialog({
  loanId,
  canManage,
  canApprove: mayApprove,
  onClose,
}: {
  loanId: string
  canManage: boolean
  canApprove: boolean
  onClose: () => void
}) {
  const queryClient = useQueryClient()
  const toast = useToast()
  const [mode, setMode] = useState<Mode>('view')
  const [error, setError] = useState<string | null>(null)
  const [date, setDate] = useState(localToday())
  const [method, setMethod] = useState<PaymentMethod>('CASH')
  const [reference, setReference] = useState('')
  const [reason, setReason] = useState('')
  const [amount, setAmount] = useState('')
  // The repayment just recorded, so its receipt can be printed straight away.
  const [receipt, setReceipt] = useState<{ id: string; receiptNumber: string } | null>(null)

  const detail = useQuery({ queryKey: ['payroll', 'loans', 'detail', loanId], queryFn: () => fetchLoan(loanId) })

  const done = (message: string) => () => {
    void queryClient.invalidateQueries({ queryKey: ['payroll', 'loans'] })
    // Draft slips show what is left on each loan.
    void queryClient.invalidateQueries({ queryKey: ['payroll', 'month'] })
    setMode('view')
    setReason('')
    setReference('')
    setAmount('')
    toast.success(message)
  }
  const fail = (fallback: string) => (err: unknown) => setError(err instanceof ApiError ? err.message : fallback)
  const ref = () => reference.trim() || undefined

  const approve = useMutation({
    mutationFn: () => approveLoan(loanId, { disbursedOn: date, method, reference: ref() }),
    onSuccess: done('Loan approved. It is in expenses under “Staff loans”.'),
    onError: fail('Could not approve the loan.'),
  })
  const reject = useMutation({
    mutationFn: () => rejectLoan(loanId, reason.trim()),
    onSuccess: done('Loan rejected.'),
    onError: fail('Could not reject the loan.'),
  })
  const cancel = useMutation({
    mutationFn: () => cancelLoan(loanId, reason.trim()),
    onSuccess: done('Loan request withdrawn.'),
    onError: fail('Could not withdraw the request.'),
  })
  const repay = useMutation({
    mutationFn: () => repayLoan(loanId, { amount: amount.trim(), paidOn: date, method, reference: ref() }),
    onSuccess: (result) => {
      setReceipt({ id: result.id, receiptNumber: result.receiptNumber })
      done(`Repayment recorded. Receipt ${result.receiptNumber}.`)()
    },
    onError: fail('Could not record the repayment.'),
  })

  const loan = detail.data?.loan
  // Nobody approves, rejects or records a repayment on their own loan; the server refuses it too.
  const canApprove = mayApprove && !loan?.yours
  const canRepay = canManage && !loan?.yours
  const needsRef = method !== 'CASH' && reference.trim() === ''
  const amountOk = /^\d{1,10}(\.\d{1,2})?$/.test(amount.trim()) && isPositive(amount.trim())

  const go = (m: Mode) => () => {
    setError(null)
    setReceipt(null)
    setMode(m)
  }
  const run = (mutation: { mutate: () => void }) => () => {
    setError(null)
    mutation.mutate()
  }

  const footer = loan && (
    <>
      {mode === 'view' && loan.status === 'REQUESTED' && (
        <>
          {canManage && <Button variant="ghost" onClick={go('cancel')}>Withdraw request</Button>}
          {canApprove && <Button variant="secondary" onClick={go('reject')}>Reject</Button>}
          {canApprove && <Button onClick={go('approve')}>Approve</Button>}
        </>
      )}
      {mode === 'view' && loan.status === 'APPROVED' && canRepay && (
        <Button variant="secondary" onClick={go('repay')}>Record repayment by hand</Button>
      )}
      {mode !== 'view' && <Button variant="secondary" onClick={go('view')}>Back</Button>}
      {mode === 'approve' && (
        <Button onClick={run(approve)} isLoading={approve.isPending} disabled={!date || needsRef}>
          Approve and hand over {formatMoney(loan.amount)}
        </Button>
      )}
      {mode === 'reject' && (
        <Button variant="danger" onClick={run(reject)} isLoading={reject.isPending} disabled={!reason.trim()}>
          Reject loan
        </Button>
      )}
      {mode === 'cancel' && (
        <Button variant="danger" onClick={run(cancel)} isLoading={cancel.isPending} disabled={!reason.trim()}>
          Withdraw request
        </Button>
      )}
      {mode === 'repay' && (
        <Button onClick={run(repay)} isLoading={repay.isPending} disabled={!amountOk || !date || needsRef}>
          Record repayment
        </Button>
      )}
    </>
  )

  return (
    <Modal
      open
      onClose={onClose}
      size="md"
      title={loan ? `${loan.staffName} · ${loan.loanNumber}` : 'Staff loan'}
      description={loan ? `${loan.reason}` : undefined}
      footer={footer || undefined}
    >
      {detail.isPending && <p className="py-6 text-center text-sm text-ink-500">Loading…</p>}
      {detail.isError && <p role="alert" className="text-sm text-danger-700">The loan could not be loaded.</p>}
      {loan && detail.data && (
        <div className="space-y-5">
          <div className="flex items-center gap-3">
            <PersonPhoto name={loan.staffName} photoUrl={loan.photoUrl} size="lg" />
            <div className="min-w-0 flex-1 text-sm">
              <p className="truncate text-ink-600">{[loan.employeeNumber, loan.designation].filter(Boolean).join(' · ')}</p>
              <Badge tone={LOAN_STATUS_TONES[loan.status]} className="mt-1">{LOAN_STATUS_LABELS[loan.status]}</Badge>
            </div>
          </div>

          <dl className="grid grid-cols-2 gap-2 text-sm sm:grid-cols-4">
            <Figure label="Amount" value={formatMoney(loan.amount)} />
            <Figure label="Each month" value={formatMoney(loan.instalment)} />
            <Figure label="Repaid" value={formatMoney(loan.repaid)} />
            <Figure label="Left to repay" value={formatMoney(loan.remaining)} strong />
          </dl>

          {loan.yours && (loan.status === 'REQUESTED' || loan.status === 'APPROVED') && (
            <p role="note" className="rounded-lg bg-info-50 px-3 py-2 text-sm text-info-800">
              This is your own loan. Someone else must approve it or record a repayment.
            </p>
          )}

          <p className="text-sm text-ink-700">
            Deducted from salary from {monthLabel(loan.startPeriod)}.
            {loan.disbursedOn && ` Handed over on ${printDate(loan.disbursedOn)} by ${methodLabel(loan.disbursementMethod ?? '')}${loan.disbursementReference ? ` (${loan.disbursementReference})` : ''}.`}
            {loan.decisionNote && ` ${loan.status === 'REJECTED' ? 'Rejected' : 'Withdrawn'}: ${loan.decisionNote}`}
          </p>

          {receipt && (
            <div
              role="status"
              className="flex flex-wrap items-center gap-2 rounded-lg border border-success-100 bg-success-50/70 px-3 py-2 text-sm text-success-700"
            >
              <ReceiptText className="size-4 shrink-0" aria-hidden="true" />
              <span className="flex-1">Repayment recorded. Receipt {receipt.receiptNumber}.</span>
              <PrintLink to={`/print/loan-receipt/${receipt.id}`} label="Print receipt" />
            </div>
          )}

          {detail.data.history.length > 0 && (
            <section aria-label="Repayments">
              <h3 className="mb-2 text-xs font-semibold uppercase tracking-wide text-ink-500">Repayments</h3>
              <table className="w-full text-sm">
                <thead>
                  <tr className="border-b border-ink-200 text-left text-xs text-ink-500">
                    <th className="py-1.5 font-medium">When</th>
                    <th className="py-1.5 font-medium">How</th>
                    <th className="py-1.5 text-right font-medium">Amount</th>
                    <th className="py-1.5 text-right font-medium">Left after</th>
                    <th className="w-9 py-1.5"><span className="sr-only">Receipt</span></th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-ink-100">
                  {detail.data.history.map((entry, i) => (
                    <tr key={i} className={entry.slipStatus === 'DRAFT' ? 'text-ink-500' : 'text-ink-900'}>
                      <td className="py-1.5">{entry.period ? monthLabel(entry.period) : printDate(entry.date)}</td>
                      <td className="py-1.5">
                        {entry.source === 'SALARY'
                          ? `Salary ${entry.slipNumber}${entry.slipStatus === 'DRAFT' ? ` (${SLIP_STATUS_LABELS.DRAFT.toLowerCase()})` : ''}`
                          : `By hand${entry.receiptNumber ? ` · ${entry.receiptNumber}` : ''}${entry.reference ? ` · ${entry.reference}` : ''}`}
                      </td>
                      <td className="py-1.5 text-right tabular-nums">{formatMoney(entry.amount)}</td>
                      <td className="py-1.5 text-right tabular-nums">{formatMoney(entry.balanceAfter)}</td>
                      <td className="py-0.5 text-right">
                        {entry.repaymentId && (
                          <PrintLink compact to={`/print/loan-receipt/${entry.repaymentId}`}
                            label={`Print receipt ${entry.receiptNumber ?? ''}`.trim()} />
                        )}
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
              {detail.data.history.some((e) => e.slipStatus === 'DRAFT') && (
                <p className="mt-1 text-xs text-ink-500">A draft slip counts once it is issued.</p>
              )}
            </section>
          )}
          {detail.data.skippedPeriods.length > 0 && (
            <p className="text-sm text-ink-700">
              Not deducted in {detail.data.skippedPeriods.map(monthLabel).join(', ')}.
            </p>
          )}

          {(mode === 'approve' || mode === 'repay') && (
            <section aria-label={mode === 'approve' ? 'Hand over' : 'Repayment'} className="grid gap-3 rounded-lg bg-ink-50 p-3 sm:grid-cols-2">
              {mode === 'repay' && (
                <div>
                  <label htmlFor="loan-repay-amount" className="mb-1 block text-xs font-medium text-ink-600">Amount</label>
                  <input id="loan-repay-amount" className={fieldStyles} inputMode="decimal" value={amount}
                    placeholder={loan.remaining} onChange={(e) => setAmount(e.target.value)} />
                </div>
              )}
              <div>
                <label htmlFor="loan-date" className="mb-1 block text-xs font-medium text-ink-600">
                  {mode === 'approve' ? 'Handed over on' : 'Paid on'}
                </label>
                <input id="loan-date" type="date" className={fieldStyles} value={date} max={localToday()}
                  onChange={(e) => setDate(e.target.value)} />
              </div>
              <div>
                <label htmlFor="loan-method" className="mb-1 block text-xs font-medium text-ink-600">How</label>
                <select id="loan-method" className={fieldStyles} value={method}
                  onChange={(e) => setMethod(e.target.value as PaymentMethod)}>
                  {METHODS.map((m) => <option key={m} value={m}>{methodLabel(m)}</option>)}
                </select>
              </div>
              <div>
                <label htmlFor="loan-ref" className="mb-1 block text-xs font-medium text-ink-600">
                  Reference{method === 'CASH' ? ' (optional)' : ''}
                </label>
                <input id="loan-ref" className={fieldStyles} maxLength={80} value={reference}
                  onChange={(e) => setReference(e.target.value)} />
              </div>
              {mode === 'approve' && (
                <p className="text-xs text-ink-500 sm:col-span-2">
                  {formatMoney(loan.amount)} is added to expenses under &ldquo;Staff loans&rdquo;.
                </p>
              )}
            </section>
          )}

          {(mode === 'reject' || mode === 'cancel') && (
            <section aria-label="Reason" className="space-y-1 rounded-lg bg-ink-50 p-3">
              <label htmlFor="loan-reason-note" className="block text-xs font-medium text-ink-600">Reason</label>
              <input id="loan-reason-note" className={fieldStyles} maxLength={255} value={reason}
                onChange={(e) => setReason(e.target.value)} />
            </section>
          )}

          {error && <p role="alert" className="text-sm text-danger-700">{error}</p>}
        </div>
      )}
    </Modal>
  )
}

function Figure({ label, value, strong = false }: { label: string; value: string; strong?: boolean }) {
  return (
    <div className="rounded-lg bg-ink-50 px-2.5 py-1.5">
      <dt className="text-xs text-ink-500">{label}</dt>
      <dd className={`tabular-nums text-ink-900 ${strong ? 'font-bold' : 'font-semibold'}`}>{value}</dd>
    </div>
  )
}
