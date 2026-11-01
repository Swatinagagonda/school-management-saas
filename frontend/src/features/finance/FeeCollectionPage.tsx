import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { AlertCircle, Receipt, Search, Wallet } from 'lucide-react'
import { useState } from 'react'
import { ApiError } from '@/api/client'
import { fetchStudents } from '@/api/endpoints/students'
import {
  fetchStudentInvoices,
  fetchStudentPayments,
  recordPayment,
} from '@/api/endpoints/finance'
import type { InvoiceStatus, PaymentMethod, PaymentResponse } from '@/api/types'
import { Badge, type BadgeTone } from '@/components/ui/Badge'
import { Button } from '@/components/ui/Button'
import { Card, CardBody, CardHeader } from '@/components/ui/Card'
import { PageContainer, PageHeader } from '@/components/layout/PageHeader'
import { EmptyState, ErrorState, TableSkeleton } from '@/components/ui/States'
import { fieldStyles } from '@/components/ui/fieldStyles'
import { useDebounced } from '@/hooks/useDebounced'
import { localToday, showDate, showMonth } from '@/lib/dates'
import { compareMoney, formatMoney, isPositive } from './money'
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

  const [search, setSearch] = useState('')
  const debouncedSearch = useDebounced(search, 300)
  const [selectedStudentId, setSelectedStudentId] = useState<string | null>(null)

  const [amount, setAmount] = useState('')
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
      fetchStudents({ search: debouncedSearch, status: 'ACTIVE', page: 0, size: 10 }),
    enabled: debouncedSearch.length >= 2,
  })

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

  // Summed by the server on every invoice row; adding them here is display
  // only, and uses the string comparator rather than parseFloat.
  const totalDue = outstanding.reduce((total, invoice) => {
    const [whole = '0', frac = '00'] = invoice.balanceAmount.split('.')
    return total + BigInt(whole) * 100n + BigInt(frac.padEnd(2, '0').slice(0, 2))
  }, 0n)

  const totalDueString = `${totalDue / 100n}.${String(totalDue % 100n).padStart(2, '0')}`

  function selectStudent(id: string, due: string) {
    setSelectedStudentId(id)
    setAmount(due)
    setError(null)
    setReceipt(null)
  }

  const submit = useMutation({
    mutationFn: () =>
      recordPayment({
        studentId: selectedStudentId!,
        amount,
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
      setAmount('')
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


  const selected = studentsQuery.data?.content.find((s) => s.id === selectedStudentId)

  return (
    <PageContainer>
      <PageHeader
        title="Fee collection"
        description="Find a family, see what is owed, take payment."
      />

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
                onChange={(e) => setSearch(e.target.value)}
              />
            </div>
          </div>

          {debouncedSearch.length >= 2 && studentsQuery.data && (
            <ul className="mt-3 divide-y divide-ink-200 rounded-md border border-ink-200">
              {studentsQuery.data.content.length === 0 && (
                <li className="px-3 py-3 text-sm text-ink-500">No students matched.</li>
              )}
              {studentsQuery.data.content.map((student) => (
                <li key={student.id}>
                  <button
                    type="button"
                    onClick={() => selectStudent(student.id, '')}
                    className={`flex w-full items-center justify-between px-3 py-2.5 text-left text-sm hover:bg-ink-50 ${
                      student.id === selectedStudentId ? 'bg-brand-50' : ''
                    }`}
                  >
                    <span className="font-medium text-ink-900">{student.fullName}</span>
                    <span className="text-xs text-ink-500">{student.admissionNumber}</span>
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
                title={selected ? selected.fullName : 'Outstanding fee bills'}
                description={
                  outstanding.length > 0
                    ? `${outstanding.length} unpaid · ${formatMoney(totalDueString)} due`
                    : undefined
                }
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

                {invoices.length > 0 && (
                  <ul className="divide-y divide-ink-200">
                    {invoices.map((invoice) => (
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
                        <div className="text-right">
                          <p className="text-sm font-medium text-ink-900">
                            {formatMoney(invoice.balanceAmount)}
                          </p>
                          <p className="text-xs text-ink-500">
                            of {formatMoney(invoice.netAmount)}
                          </p>
                        </div>
                      </li>
                    ))}
                  </ul>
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
                    value={amount}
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
                  disabled={!amount || outstanding.length === 0}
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
