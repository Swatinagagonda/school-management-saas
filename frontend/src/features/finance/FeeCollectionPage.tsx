import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { AlertCircle, ChevronDown, Receipt, Search, Wallet } from 'lucide-react'
import { useState } from 'react'
import { Link } from 'react-router-dom'
import { ApiError } from '@/api/client'
import { fetchStudents } from '@/api/endpoints/students'
import {
  fetchBillingCheck,
  fetchStudentInvoices,
  fetchStudentPayments,
  recordPayment,
} from '@/api/endpoints/finance'
import type { InvoiceStatus, InvoiceSummary, PaymentMethod, PaymentResponse, StudentSummary } from '@/api/types'
import { Badge, type BadgeTone } from '@/components/ui/Badge'
import { Button } from '@/components/ui/Button'
import { Card, CardBody, CardHeader } from '@/components/ui/Card'
import { PageContainer, PageHeader } from '@/components/layout/PageHeader'
import { EmptyState, ErrorState, TableSkeleton } from '@/components/ui/States'
import { fieldStyles } from '@/components/ui/fieldStyles'
import { useAuth } from '@/features/auth/AuthProvider'
import { useDebounced } from '@/hooks/useDebounced'
import { localToday, monthName, showDate, showMonth } from '@/lib/dates'
import { LEFT_STATUSES, STUDENT_STATUS_LABEL } from '@/features/students/statusLabels'
import { compareMoney, formatMoney, formatMoneyShort, isPositive } from './money'
import { PrintLink } from './print/PrintLink'

const STATUS_TONES: Record<InvoiceStatus, BadgeTone> = {
  DRAFT: 'neutral',
  ISSUED: 'info',
  PARTIALLY_PAID: 'warning',
  PAID: 'success',
  OVERDUE: 'danger',
  VOID: 'neutral',
}

const METHODS: { value: PaymentMethod; label: string }[] = [
  { value: 'CASH', label: 'Cash' },
  { value: 'CHEQUE', label: 'Cheque' },
  { value: 'BANK_TRANSFER', label: 'Bank transfer' },
  { value: 'CARD', label: 'Card' },
  { value: 'ONLINE', label: 'Online / UPI' },
]

const RELATIONSHIP: Record<string, string> = { FATHER: 'Father', MOTHER: 'Mother' }

/**
 * "Grade 5 A · Father: Ramesh Rao": enough to tell two students of the same name apart (owner, 2026-11-02).
 */
function whoLine(student: StudentSummary): string {
  // A former student is still found here, so their dues can be collected (owner, 2026-11-06).
  const place = LEFT_STATUSES.includes(student.status)
    ? `Left${student.leftOn ? ` ${showDate(student.leftOn)}` : ''} · ${STUDENT_STATUS_LABEL[student.status]}`
    : [student.className, student.sectionName].filter(Boolean).join(' ')
  const parent = student.primaryGuardianName
    ? `${RELATIONSHIP[student.primaryGuardianRelationship ?? ''] ?? 'Guardian'}: ${student.primaryGuardianName}`
    : ''
  return [place || 'Not in a class', parent].filter(Boolean).join(' · ')
}

/** "Paid ₹2,500", or what is still due of the bill: "₹1,000 due of ₹2,500". */
function billAmount(invoice: InvoiceSummary): string {
  return isPositive(invoice.balanceAmount)
    ? `${formatMoneyShort(invoice.balanceAmount)} due of ${formatMoneyShort(invoice.netAmount)}`
    : `Paid ${formatMoneyShort(invoice.netAmount)}`
}

/** Methods the server refuses without a reference number. */
const NEEDS_REFERENCE: PaymentMethod[] = ['CHEQUE', 'BANK_TRANSFER', 'ONLINE']

/**
 * The fee counter.
 *
 * Designed around what actually happens: a parent arrives, the clerk finds
 * them by name or admission number, sees what is owed, and takes money. The
 * amount defaults to the full outstanding balance because that is the
 * overwhelmingly common case, and allocation is left to the server's
 * oldest-first rule rather than asked of the clerk.
 */
export function FeeCollectionPage() {
  const queryClient = useQueryClient()
  const { can } = useAuth()

  const [search, setSearch] = useState('')
  const debouncedSearch = useDebounced(search, 300)
  // The search list closes once a student is picked; typing opens it again.
  const [listOpen, setListOpen] = useState(true)
  // The picked student is kept, so their name and class stay when the search changes.
  const [picked, setPicked] = useState<StudentSummary | null>(null)
  const selectedStudentId = picked?.id ?? null
  const [showPaid, setShowPaid] = useState(false)

  // Null until typed in: the box then shows the full balance (owner, 2026-11-02), still editable.
  const [amount, setAmount] = useState<string | null>(null)
  const [method, setMethod] = useState<PaymentMethod>('CASH')
  const [reference, setReference] = useState('')
  // Today by default; an earlier day when a payment is entered late (a
  // cheque counted yesterday, a bank slip that arrived this morning).
  const [paymentDate, setPaymentDate] = useState(localToday())
  const [error, setError] = useState<string | null>(null)
  const [receipt, setReceipt] = useState<PaymentResponse | null>(null)

  const studentsQuery = useQuery({
    queryKey: ['students', 'fee-search', debouncedSearch],
    queryFn: () =>
      // Every student on record, former ones included (marked "Left"), so dues can still be collected.
      fetchStudents({ search: debouncedSearch, page: 0, size: 10 }),
    enabled: debouncedSearch.length >= 2,
  })

  // "October fee bills are not made yet", for those who make them, and only for a month in which the fee
  // setup has fees due (quarterly and termly schools have months with nothing due).
  const billingQuery = useQuery({
    queryKey: ['finance', 'billing-check'],
    queryFn: fetchBillingCheck,
    enabled: can('fee:generate'),
  })
  const unbilled = (billingQuery.data ?? []).filter((month) => month.feesDue && !month.billsMade)

  const invoicesQuery = useQuery({
    queryKey: ['finance', 'invoices', 'student', selectedStudentId],
    queryFn: () => fetchStudentInvoices(selectedStudentId!),
    enabled: Boolean(selectedStudentId),
  })

  const paymentsQuery = useQuery({
    queryKey: ['finance', 'payments', 'student', selectedStudentId],
    queryFn: () => fetchStudentPayments(selectedStudentId!),
    enabled: Boolean(selectedStudentId),
  })

  const invoices = invoicesQuery.data ?? []
  const outstanding = invoices.filter((i) => isPositive(i.balanceAmount) && i.status !== 'VOID')
  // Unpaid first, oldest first; paid and void bills folded below.
  const unpaid = [...outstanding].sort((a, b) => a.billingPeriod.localeCompare(b.billingPeriod))
  const settled = invoices.filter((i) => !outstanding.includes(i))

  // Summed by the server on every invoice row; adding them here is display
  // only, and uses the string comparator rather than parseFloat.
  const totalDue = outstanding.reduce((total, invoice) => {
    const [whole = '0', frac = '00'] = invoice.balanceAmount.split('.')
    return total + BigInt(whole) * 100n + BigInt(frac.padEnd(2, '0').slice(0, 2))
  }, 0n)

  const totalDueString = `${totalDue / 100n}.${String(totalDue % 100n).padStart(2, '0')}`
  const amountShown = amount ?? (outstanding.length > 0 ? totalDueString : '')

  function selectStudent(student: StudentSummary) {
    setPicked(student)
    setListOpen(false)
    setShowPaid(false)
    setAmount(null)
    setError(null)
    setReceipt(null)
  }

  const submit = useMutation({
    mutationFn: () =>
      recordPayment({
        studentId: selectedStudentId!,
        amount: amountShown,
        method,
        referenceNumber: reference || undefined,
        paymentDate: paymentDate || undefined,
        // Empty: let the server settle oldest invoices first, which is what
        // a clerk taking a round sum means.
        allocations: [],
      }),
    onSuccess: (payment) => {
      void queryClient.invalidateQueries({ queryKey: ['finance'] })
      setReceipt(payment)
      setAmount(null)
      setReference('')
      setPaymentDate(localToday())
    },
  })

  async function onSubmit() {
    setError(null)
    try {
      await submit.mutateAsync()
    } catch (err) {
      setError(err instanceof ApiError ? err.message : 'Could not record this payment.')
    }
  }


  return (
    <PageContainer>
      <PageHeader
        title="Fee collection"
        description="Find a family, see what is owed, take payment."
      />

      {unbilled.length > 0 && (
        <div
          data-testid="bills-not-made"
          className="mb-4 flex flex-wrap items-center gap-x-3 gap-y-1 rounded-lg border border-warning-200 bg-warning-50 px-3 py-2.5 text-sm text-warning-800"
        >
          <AlertCircle className="size-4 shrink-0" aria-hidden="true" />
          <span className="flex-1">
            {unbilled.map((month) => monthName(month.period)).join(' and ')} fee bills are not made yet.
          </span>
          <Link to="/fees/invoices" className="font-medium text-warning-900 underline underline-offset-2 hover:no-underline">
            Make them in Fee bills
          </Link>
        </div>
      )}

      <Card className="mb-6">
        <CardBody>
          <div className="space-y-1.5">
            <label htmlFor="search" className="block text-sm font-medium text-ink-700">
              Find a student
            </label>
            <div className="relative">
              <Search
                className="pointer-events-none absolute left-3 top-2.5 size-4 text-ink-400"
                aria-hidden="true"
              />
              <input
                id="search"
                className={`${fieldStyles} pl-9`}
                placeholder="Name or admission number"
                value={search}
                onChange={(e) => {
                  setSearch(e.target.value)
                  setListOpen(true)
                }}
              />
            </div>
          </div>

          {listOpen && debouncedSearch.length >= 2 && studentsQuery.data && (
            <ul className="mt-3 divide-y divide-ink-200 rounded-md border border-ink-200">
              {studentsQuery.data.content.length === 0 && (
                <li className="px-3 py-3 text-sm text-ink-500">No students matched.</li>
              )}
              {studentsQuery.data.content.map((student) => (
                <li key={student.id}>
                  <button
                    type="button"
                    onClick={() => selectStudent(student)}
                    className={`flex w-full items-center justify-between gap-3 px-3 py-2.5 text-left text-sm hover:bg-ink-50 ${
                      student.id === selectedStudentId ? 'bg-brand-50' : ''
                    }`}
                  >
                    <span className="min-w-0">
                      <span className="flex items-center gap-2 font-medium text-ink-900">
                        {student.fullName}
                        {LEFT_STATUSES.includes(student.status) && <Badge tone="warning">Left</Badge>}
                      </span>
                      <span className="block text-xs text-ink-500">{whoLine(student)}</span>
                    </span>
                    <span className="shrink-0 text-xs text-ink-500">{student.admissionNumber}</span>
                  </button>
                </li>
              ))}
            </ul>
          )}
        </CardBody>
      </Card>

      {error && (
        <div
          role="alert"
          className="mb-4 flex items-start gap-2 rounded-lg border border-danger-100 bg-danger-50/70 px-3 py-2.5 text-sm text-danger-700"
        >
          <AlertCircle className="mt-0.5 size-4 shrink-0" aria-hidden="true" />
          <span>{error}</span>
        </div>
      )}

      {receipt && (
        <div
          role="status"
          className="mb-4 flex flex-wrap items-center gap-2 rounded-lg border border-success-100 bg-success-50/70 px-3 py-2 text-sm text-success-700"
        >
          <Receipt className="size-4 shrink-0" aria-hidden="true" />
          <span className="flex-1">Payment recorded. Receipt {receipt.receiptNumber}.</span>
          <PrintLink to={`/print/receipt/${receipt.id}`} label="Print receipt" />
        </div>
      )}

      {!selectedStudentId && (
        <Card>
          <CardBody className="p-0">
            <EmptyState
              icon={<Wallet className="size-6" aria-hidden="true" />}
              title="No student selected"
              description="Search above to bring up a family's outstanding fees."
            />
          </CardBody>
        </Card>
      )}

      {selectedStudentId && (
        <div className="grid gap-6 lg:grid-cols-5">
          <div className="lg:col-span-3">
            <Card>
              <CardHeader
                title={picked ? picked.fullName : 'Outstanding fee bills'}
                description={[
                  picked && `${whoLine(picked)} · ${picked.admissionNumber}`,
                  outstanding.length > 0 && `${outstanding.length} unpaid · ${formatMoney(totalDueString)} due`,
                ].filter(Boolean).join(' · ')}
              />
              <CardBody className="p-0">
                {invoicesQuery.isPending && <TableSkeleton rows={3} columns={4} />}

                {invoicesQuery.isError && (
                  <ErrorState
                    message={
                      invoicesQuery.error instanceof ApiError
                        ? invoicesQuery.error.message
                        : 'An unexpected error occurred.'
                    }
                    onRetry={() => void invoicesQuery.refetch()}
                  />
                )}

                {invoicesQuery.data && invoices.length === 0 && (
                  <EmptyState
                    icon={<Receipt className="size-6" aria-hidden="true" />}
                    title="No fee bills"
                    description="This student has not been billed yet."
                  />
                )}

                {unpaid.length > 0 && (
                  <ul className="divide-y divide-ink-200">
                    {unpaid.map((invoice) => (
                      <li
                        key={invoice.id}
                        className="flex flex-wrap items-center gap-3 px-5 py-3"
                      >
                        <div className="min-w-0 flex-1">
                          <div className="flex items-center gap-2">
                            <p className="text-sm font-medium text-ink-900">
                              {invoice.invoiceNumber}
                            </p>
                            <Badge tone={STATUS_TONES[invoice.status]}>
                              {invoice.status.replace('_', ' ').toLowerCase()}
                            </Badge>
                          </div>
                          <p className="mt-0.5 text-xs text-ink-500">
                            {showMonth(invoice.billingPeriod)} · due {showDate(invoice.dueDate)}
                            {isPositive(invoice.fineAmount) ? ` · late fee ${formatMoney(invoice.fineAmount)}` : ''}
                            {invoice.fineWaived ? ' · late fee waived' : ''}
                          </p>
                        </div>
                        <p className="text-right text-sm font-medium text-ink-900">{billAmount(invoice)}</p>
                      </li>
                    ))}
                  </ul>
                )}

                {settled.length > 0 && (
                  <div className="border-t border-ink-200">
                    <button
                      type="button"
                      onClick={() => setShowPaid((open) => !open)}
                      aria-expanded={showPaid}
                      className="flex w-full items-center gap-2 px-5 py-3 text-left text-sm font-medium text-brand-700 hover:bg-ink-50"
                    >
                      <ChevronDown className={`size-4 transition-transform ${showPaid ? 'rotate-180' : ''}`} aria-hidden="true" />
                      {showPaid ? 'Hide' : 'Show'} {settled.length} paid {settled.length === 1 ? 'bill' : 'bills'}
                    </button>
                    {showPaid && (
                      <ul className="divide-y divide-ink-200 border-t border-ink-200">
                        {settled.map((invoice) => (
                      <li
                        key={invoice.id}
                        className="flex flex-wrap items-center gap-3 px-5 py-3"
                      >
                        <div className="min-w-0 flex-1">
                          <div className="flex items-center gap-2">
                            <p className="text-sm font-medium text-ink-900">
                              {invoice.invoiceNumber}
                            </p>
                            <Badge tone={STATUS_TONES[invoice.status]}>
                              {invoice.status.replace('_', ' ').toLowerCase()}
                            </Badge>
                          </div>
                          <p className="mt-0.5 text-xs text-ink-500">
                            {showMonth(invoice.billingPeriod)} · due {showDate(invoice.dueDate)}
                            {isPositive(invoice.fineAmount) ? ` · late fee ${formatMoney(invoice.fineAmount)}` : ''}
                            {invoice.fineWaived ? ' · late fee waived' : ''}
                          </p>
                        </div>
                        <p className="text-right text-sm font-medium text-ink-900">{billAmount(invoice)}</p>
                      </li>
                        ))}
                      </ul>
                    )}
                  </div>
                )}
              </CardBody>
            </Card>

            {paymentsQuery.data && paymentsQuery.data.length > 0 && (
              <Card className="mt-6">
                <CardHeader title="Recent receipts" />
                <CardBody className="p-0">
                  <ul className="divide-y divide-ink-200">
                    {paymentsQuery.data.slice(0, 6).map((payment) => (
                      <li key={payment.id} className="flex items-center gap-3 px-5 py-2.5">
                        <div className="min-w-0 flex-1">
                          <p className="text-sm text-ink-900">{payment.receiptNumber}</p>
                          <p className="text-xs text-ink-500">
                            {showDate(payment.paymentDate)} · {payment.method.replace('_', ' ').toLowerCase()}
                            {payment.reversal ? ` · reverses ${payment.reversalOfReceipt}` : ''}
                            {payment.receivedByName ? ` · received by ${payment.receivedByName}` : ''}
                          </p>
                        </div>
                        <span
                          className={`text-sm font-medium ${
                            compareMoney(payment.amount, '0') < 0
                              ? 'text-danger-700'
                              : 'text-ink-900'
                          }`}
                        >
                          {formatMoney(payment.amount)}
                        </span>
                        <PrintLink
                          to={`/print/receipt/${payment.id}`}
                          label={`Print receipt ${payment.receiptNumber}`}
                          compact
                        />
                      </li>
                    ))}
                  </ul>
                </CardBody>
              </Card>
            )}
          </div>

          <div className="lg:col-span-2">
            <Card>
              <CardHeader title="Take payment" />
              <CardBody className="space-y-4">
                <div className="space-y-1.5">
                  <label htmlFor="amount" className="block text-sm font-medium text-ink-700">
                    Amount
                  </label>
                  <input
                    id="amount"
                    className={fieldStyles}
                    inputMode="decimal"
                    placeholder="0.00"
                    value={amountShown}
                    onChange={(e) => setAmount(e.target.value)}
                  />
                  {outstanding.length > 0 && (
                    <button
                      type="button"
                      className="text-xs text-brand-700 hover:underline"
                      onClick={() => setAmount(totalDueString)}
                    >
                      Pay full balance ({formatMoney(totalDueString)})
                    </button>
                  )}
                </div>

                <div className="space-y-1.5">
                  <label htmlFor="method" className="block text-sm font-medium text-ink-700">
                    Method
                  </label>
                  <select
                    id="method"
                    className={fieldStyles}
                    value={method}
                    onChange={(e) => setMethod(e.target.value as PaymentMethod)}
                  >
                    {METHODS.map((m) => (
                      <option key={m.value} value={m.value}>
                        {m.label}
                      </option>
                    ))}
                  </select>
                </div>

                <div className="space-y-1.5">
                  <label htmlFor="paymentDate" className="block text-sm font-medium text-ink-700">
                    Date received
                  </label>
                  <input
                    id="paymentDate"
                    type="date"
                    className={fieldStyles}
                    value={paymentDate}
                    max={localToday()}
                    onChange={(e) => setPaymentDate(e.target.value)}
                  />
                </div>

                {NEEDS_REFERENCE.includes(method) && (
                  <div className="space-y-1.5">
                    <label
                      htmlFor="reference"
                      className="block text-sm font-medium text-ink-700"
                    >
                      Reference
                    </label>
                    <input
                      id="reference"
                      className={fieldStyles}
                      placeholder="Cheque or transaction number"
                      value={reference}
                      onChange={(e) => setReference(e.target.value)}
                    />
                    <p className="text-xs text-ink-500">
                      Required — without it the payment cannot be reconciled against a bank
                      statement.
                    </p>
                  </div>
                )}

                <p className="text-xs text-ink-500">
                  Payment is applied to the oldest unpaid fee bill first.
                </p>

                <Button
                  className="w-full"
                  onClick={() => void onSubmit()}
                  isLoading={submit.isPending}
                  disabled={!amountShown || outstanding.length === 0}
                >
                  Record payment
                </Button>
              </CardBody>
            </Card>
          </div>
        </div>
      )}
    </PageContainer>
  )
}
