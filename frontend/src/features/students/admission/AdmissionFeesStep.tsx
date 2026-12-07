import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { Receipt } from 'lucide-react'
import { useState } from 'react'
import { useNavigate, useParams } from 'react-router-dom'
import { fetchFirstBill, grantConcession, makeFirstBill, recordPayment } from '@/api/endpoints/finance'
import { fetchStudent } from '@/api/endpoints/students'
import type { ConcessionType, PaymentMethod, PaymentResponse } from '@/api/types'
import { PageContainer, PageHeader } from '@/components/layout/PageHeader'
import { Alert } from '@/components/ui/Alert'
import { Button } from '@/components/ui/Button'
import { Card, CardBody, CardHeader } from '@/components/ui/Card'
import { ErrorState, Skeleton } from '@/components/ui/States'
import { fieldStyles } from '@/components/ui/fieldStyles'
import { useAuth } from '@/features/auth/AuthProvider'
import { formatMoney, isPositive } from '@/features/finance/money'
import { PrintLink } from '@/features/finance/print/PrintLink'
import { localToday, showMonth } from '@/lib/dates'
import { errorText } from '../useStudentPdfs'
import { AdmissionSteps } from './AdmissionSteps'
import { StudentPlanPicker } from './StudentPlanPicker'

const METHODS: { value: PaymentMethod; label: string }[] = [
  { value: 'CASH', label: 'Cash' },
  { value: 'ONLINE', label: 'Online / UPI' },
  { value: 'CHEQUE', label: 'Cheque' },
  { value: 'BANK_TRANSFER', label: 'Bank transfer' },
  { value: 'CARD', label: 'Card' },
]

/**
 * Admission step 2, Fees (owner, 2026-12-07), right after the profile: the class's fees for this month, an
 * admission fee included even mid-year, made into the student's first bill with one click; then, if the family
 * pays now, "Collect admission fee now" with a receipt; then Documents. Optional all the way: "Skip for now"
 * leaves billing to the monthly run. A discount can be added first by whoever may give one. Shown to whoever makes
 * fee bills or collects fees; the server checks every call.
 */
export function AdmissionFeesStep() {
  const { id = '' } = useParams()
  const navigate = useNavigate()
  const queryClient = useQueryClient()
  const { can } = useAuth()
  const next = `/students/admit/${id}/documents`
  const student = useQuery({ queryKey: ['students', id], queryFn: () => fetchStudent(id), enabled: Boolean(id) })
  const bill = useQuery({ queryKey: ['students', id, 'first-bill'], queryFn: () => fetchFirstBill(id), enabled: Boolean(id), retry: false })
  const [problem, setProblem] = useState<string | null>(null)
  const [paid, setPaid] = useState<PaymentResponse | null>(null)

  const make = useMutation({
    mutationFn: () => makeFirstBill(id),
    onSuccess: () => {
      setProblem(null)
      void queryClient.invalidateQueries({ queryKey: ['students', id, 'first-bill'] })
    },
    onError: (err) => setProblem(errorText(err, 'Could not make the fee bill.')),
  })

  const b = bill.data
  const existing = b?.existing ?? null

  return (
    <PageContainer width="narrow">
      <AdmissionSteps current="fees" studentId={id} />
      <PageHeader
        title="Fees"
        description={student.data ? `${student.data.fullName} · ${student.data.admissionNumber}` : 'The class fees for this student.'}
      />
      <div className="space-y-6">
        {problem && <Alert tone="danger">{problem}</Alert>}

        {/* The plan first, so the bill follows it (owner, 2026-12-07); only for yearly class fees, before any bill. */}
        {!bill.data?.existing && <StudentPlanPicker studentId={id} />}

        {bill.isLoading && <Skeleton className="h-40 w-full" />}
        {bill.isError && (
          <ErrorState title="No fee bill to make" message={errorText(bill.error, 'Could not read the fee list.')} />
        )}

        {b && (
          <Card>
            <CardHeader
              title={existing ? `Fee bill ${existing.invoiceNumber}` : `Fees for ${showMonth(b.billingPeriod)}`}
              description={`From the fee list of ${b.className}.`}
            />
            <CardBody className="space-y-4">
              {/* A mid-year joiner on a yearly list (owner, 2026-12-07): only the months left. */}
              {b.planNote && <Alert tone="info">{b.planNote}</Alert>}
              <table className="w-full text-sm">
                <thead>
                  <tr className="text-left text-ink-500">
                    <th className="py-1 font-medium">Fee</th>
                    <th className="py-1 text-right font-medium">Amount</th>
                    <th className="py-1 text-right font-medium">Discount</th>
                    <th className="py-1 text-right font-medium">To pay</th>
                  </tr>
                </thead>
                <tbody>
                  {b.lines.map((line) => (
                    <tr key={line.feeHeadId} className="border-t border-ink-100">
                      <td className="py-1.5 text-ink-900">
                        {line.name}
                        {line.oneTime && <span className="ml-1 text-xs text-ink-500">(once)</span>}
                      </td>
                      <td className="py-1.5 text-right">{formatMoney(line.amount)}</td>
                      <td className="py-1.5 text-right">{isPositive(line.discount) ? formatMoney(line.discount) : '—'}</td>
                      <td className="py-1.5 text-right">{formatMoney(line.net)}</td>
                    </tr>
                  ))}
                </tbody>
                <tfoot>
                  <tr className="border-t border-ink-200 font-semibold text-ink-950">
                    <td className="py-2">Total</td>
                    <td className="py-2 text-right">{formatMoney(b.totalAmount)}</td>
                    <td className="py-2 text-right">{isPositive(b.discountAmount) ? formatMoney(b.discountAmount) : '—'}</td>
                    <td className="py-2 text-right">{formatMoney(existing ? existing.netAmount : b.netAmount)}</td>
                  </tr>
                </tfoot>
              </table>

              {!existing && b.lines.length === 0 && (
                <Alert tone="info">Nothing on this fee list is due this month. The monthly run will bill this student.</Alert>
              )}
              {!existing && b.lines.length > 0 && (
                <Button onClick={() => make.mutate()} isLoading={make.isPending}>
                  Make the fee bill
                </Button>
              )}
              {existing && <Alert tone="success">The fee bill is made. The monthly run will not bill this month again.</Alert>}
            </CardBody>
          </Card>
        )}

        {b && !existing && b.lines.length > 0 && can('fee:waive') && (
          <DiscountBox
            studentId={id}
            heads={b.lines.map((l) => ({ id: l.feeHeadId, name: l.name }))}
            onAdded={() => void queryClient.invalidateQueries({ queryKey: ['students', id, 'first-bill'] })}
          />
        )}

        {existing && can('fee:collect') && (
          paid ? (
            <Alert tone="success" title="Payment recorded">
              <span className="flex flex-wrap items-center gap-3">
                <Receipt className="size-4 shrink-0" aria-hidden="true" />
                Receipt {paid.receiptNumber}.
                <PrintLink to={`/print/receipt/${paid.id}`} label="Print receipt" />
              </span>
            </Alert>
          ) : (
            isPositive(existing.balanceAmount) && (
              <CollectBox studentId={id} balance={existing.balanceAmount} onPaid={(payment) => {
                setPaid(payment)
                void queryClient.invalidateQueries({ queryKey: ['students', id, 'first-bill'] })
              }} />
            )
          )
        )}

        <div className="sticky bottom-[calc(4.5rem+env(safe-area-inset-bottom))] z-10 -mx-4 flex justify-end gap-3 border-t border-ink-200 bg-canvas/95 px-4 py-3 backdrop-blur sm:static sm:mx-0 sm:border-0 sm:bg-transparent sm:p-0">
          <Button type="button" variant={existing ? 'primary' : 'secondary'} onClick={() => navigate(next)}>
            {existing ? 'Continue' : 'Skip for now'}
          </Button>
        </div>
      </div>
    </PageContainer>
  )
}

/** "Collect admission fee now": the bill's balance by default; a smaller amount is a part payment. */
function CollectBox({ studentId, balance, onPaid }: { studentId: string; balance: string; onPaid: (p: PaymentResponse) => void }) {
  const [amount, setAmount] = useState(balance)
  const [method, setMethod] = useState<PaymentMethod>('CASH')
  const [problem, setProblem] = useState<string | null>(null)
  const collect = useMutation({
    mutationFn: () => recordPayment({ studentId, amount: amount.trim(), method, allocations: [] }),
    onSuccess: onPaid,
    onError: (err) => setProblem(errorText(err, 'Could not record the payment.')),
  })
  return (
    <Card>
      <CardHeader title="Collect admission fee now" description="Optional. The family can also pay later at Fee collection." />
      <CardBody className="space-y-4">
        {problem && <Alert tone="danger">{problem}</Alert>}
        <div className="grid gap-4 sm:grid-cols-2">
          <label className="block text-sm font-medium text-ink-700">
            Amount
            <input className={`${fieldStyles} mt-1`} inputMode="decimal" value={amount} onChange={(e) => setAmount(e.target.value)} />
          </label>
          <label className="block text-sm font-medium text-ink-700">
            Paid by
            <select className={`${fieldStyles} mt-1`} value={method} onChange={(e) => setMethod(e.target.value as PaymentMethod)}>
              {METHODS.map((m) => <option key={m.value} value={m.value}>{m.label}</option>)}
            </select>
          </label>
        </div>
        <Button onClick={() => collect.mutate()} isLoading={collect.isPending} disabled={!isPositive(amount.trim())}>
          Collect {formatMoney(amount.trim() || '0')}
        </Button>
      </CardBody>
    </Card>
  )
}

/** A discount before the bill is made: the same discount as Fee setup gives, from today. */
function DiscountBox({ studentId, heads, onAdded }: {
  studentId: string
  heads: { id: string; name: string }[]
  onAdded: () => void
}) {
  const [open, setOpen] = useState(false)
  const [head, setHead] = useState('')
  const [type, setType] = useState<ConcessionType>('PERCENTAGE')
  const needsHead = type === 'FIXED' && !head
  const [value, setValue] = useState('')
  const [reason, setReason] = useState('')
  const [problem, setProblem] = useState<string | null>(null)
  const add = useMutation({
    mutationFn: () => grantConcession({
      studentId, feeHeadId: head || undefined, concessionType: type, value: value.trim(), reason: reason.trim(),
      validFrom: localToday(),
    }),
    onSuccess: () => {
      setOpen(false)
      setValue('')
      setReason('')
      setProblem(null)
      onAdded()
    },
    onError: (err) => setProblem(errorText(err, 'Could not add the discount.')),
  })
  if (!open) {
    return <Button variant="ghost" onClick={() => setOpen(true)}>Add a discount first</Button>
  }
  return (
    <Card>
      <CardHeader title="Discount" description="Applied to this bill and every later one, as in Fee setup. On yearly class fees, an amount is per year." />
      <CardBody className="space-y-4">
        {problem && <Alert tone="danger">{problem}</Alert>}
        <div className="grid gap-4 sm:grid-cols-3">
          <label className="block text-sm font-medium text-ink-700">
            On
            <select className={`${fieldStyles} mt-1`} value={head} onChange={(e) => setHead(e.target.value)}>
              {/* A fixed amount names one fee (owner, 2026-12-07); a percentage may cover every fee. */}
              {type === 'PERCENTAGE' && <option value="">Every fee</option>}
              {heads.map((h) => <option key={h.id} value={h.id}>{h.name}</option>)}
            </select>
          </label>
          <label className="block text-sm font-medium text-ink-700">
            Kind
            <select className={`${fieldStyles} mt-1`} value={type} onChange={(e) => {
              const next = e.target.value as ConcessionType
              setType(next)
              // A fixed amount names one fee: the first fee is chosen for it.
              if (next === 'FIXED' && !head) setHead(heads[0]?.id ?? '')
            }}>
              <option value="PERCENTAGE">Percentage</option>
              <option value="FIXED">Amount</option>
            </select>
          </label>
          <label className="block text-sm font-medium text-ink-700">
            {type === 'PERCENTAGE' ? 'Percentage' : 'Amount'}
            <input className={`${fieldStyles} mt-1`} inputMode="decimal" value={value} onChange={(e) => setValue(e.target.value)} />
          </label>
        </div>
        <label className="block text-sm font-medium text-ink-700">
          Reason
          <input className={`${fieldStyles} mt-1`} value={reason} onChange={(e) => setReason(e.target.value)} placeholder="e.g. Sibling discount" />
        </label>
        <div className="flex gap-3">
          <Button onClick={() => add.mutate()} isLoading={add.isPending} disabled={!value.trim() || !reason.trim() || needsHead}>Add discount</Button>
          <Button variant="secondary" onClick={() => setOpen(false)}>Cancel</Button>
        </div>
      </CardBody>
    </Card>
  )
}
