import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { AlertCircle, FileText, Play } from 'lucide-react'
import { useState } from 'react'
import { ApiError } from '@/api/client'
import { fetchClasses } from '@/api/endpoints/academics'
import { Link } from 'react-router-dom'
import { fetchInvoices, generateInvoices } from '@/api/endpoints/finance'
import type { GenerateInvoicesResponse, InvoiceStatus, InvoiceSummary } from '@/api/types'
import { Badge, type BadgeTone } from '@/components/ui/Badge'
import { Button } from '@/components/ui/Button'
import { Card, CardBody, CardHeader } from '@/components/ui/Card'
import { PageContainer, PageHeader } from '@/components/layout/PageHeader'
import { EmptyState, ErrorState, TableSkeleton } from '@/components/ui/States'
import { fieldStyles } from '@/components/ui/fieldStyles'
import { useAuth } from '@/features/auth/AuthProvider'
import { formatMoney, isPositive } from './money'

const STATUS_TONES: Record<InvoiceStatus, BadgeTone> = {
  DRAFT: 'neutral',
  ISSUED: 'info',
  PARTIALLY_PAID: 'warning',
  PAID: 'success',
  OVERDUE: 'danger',
  VOID: 'neutral',
}

function currentPeriod(): string {
  return new Date().toISOString().slice(0, 7)
}

function today(): string {
  return new Date().toISOString().slice(0, 10)
}

/**
 * Invoices, and the run that creates them.
 *
 * The generation panel reports skipped counts as prominently as generated
 * ones, because that is how an operator sees idempotence working: running
 * April twice must generate nothing the second time and say so, rather than
 * leaving them wondering whether it double-billed.
 */
export function InvoicesPage() {
  const queryClient = useQueryClient()
  const { can } = useAuth()
  const canGenerate = can('fee:generate')

  const [period, setPeriod] = useState(currentPeriod())
  const [issueDate, setIssueDate] = useState(today())
  const [classId, setClassId] = useState('')
  const [page, setPage] = useState(0)
  const [error, setError] = useState<string | null>(null)
  const [result, setResult] = useState<GenerateInvoicesResponse | null>(null)

  const classesQuery = useQuery({
    queryKey: ['academics', 'classes'],
    queryFn: fetchClasses,
    enabled: canGenerate,
  })

  const invoicesQuery = useQuery({
    queryKey: ['finance', 'invoices', page],
    queryFn: () => fetchInvoices(page, 20),
  })

  const run = useMutation({
    mutationFn: () =>
      generateInvoices({
        billingPeriod: period,
        issueDate,
        classId: classId || undefined,
      }),
    onSuccess: (response) => {
      void queryClient.invalidateQueries({ queryKey: ['finance'] })
      setResult(response)
    },
  })

  async function onGenerate() {
    setError(null)
    setResult(null)
    try {
      await run.mutateAsync()
    } catch (err) {
      setError(err instanceof ApiError ? err.message : 'Could not generate invoices.')
    }
  }


  const invoices = invoicesQuery.data

  return (
    <PageContainer width="wide">
      <PageHeader
        title="Invoices"
        description="Generate a billing period and review what was issued."
      />

      {error && (
        <div
          role="alert"
          className="mb-4 flex items-start gap-2 rounded-lg border border-danger-100 bg-danger-50/70 px-3 py-2.5 text-sm text-danger-700"
        >
          <AlertCircle className="mt-0.5 size-4 shrink-0" aria-hidden="true" />
          <span>{error}</span>
        </div>
      )}

      {canGenerate && (
        <Card className="mb-6">
          <CardHeader
            title="Generate invoices"
            description="Re-running the same period is safe: nobody is billed twice."
          />
          <CardBody>
            <div className="grid gap-4 sm:grid-cols-3">
              <div className="space-y-1.5">
                <label htmlFor="period" className="block text-sm font-medium text-ink-700">
                  Billing period
                </label>
                <input
                  id="period"
                  type="month"
                  className={fieldStyles}
                  value={period}
                  onChange={(e) => setPeriod(e.target.value)}
                />
              </div>

              <div className="space-y-1.5">
                <label htmlFor="issueDate" className="block text-sm font-medium text-ink-700">
                  Issue date
                </label>
                <input
                  id="issueDate"
                  type="date"
                  className={fieldStyles}
                  value={issueDate}
                  onChange={(e) => setIssueDate(e.target.value)}
                />
              </div>

              <div className="space-y-1.5">
                <label htmlFor="class" className="block text-sm font-medium text-ink-700">
                  Class
                </label>
                <select
                  id="class"
                  className={fieldStyles}
                  value={classId}
                  onChange={(e) => setClassId(e.target.value)}
                >
                  <option value="">All classes</option>
                  {classesQuery.data?.map((schoolClass) => (
                    <option key={schoolClass.id} value={schoolClass.id}>
                      {schoolClass.name}
                    </option>
                  ))}
                </select>
              </div>
            </div>

            <div className="mt-4 flex justify-end">
              <Button
                onClick={() => void onGenerate()}
                isLoading={run.isPending}
                leftIcon={<Play className="size-4" aria-hidden="true" />}
              >
                Generate
              </Button>
            </div>

            {result && (
              <div className="mt-4 rounded-md border border-ink-200 bg-ink-50 px-4 py-3 text-sm">
                <p className="font-medium text-ink-900">
                  {result.generated} invoice(s) generated for {result.billingPeriod} ·{' '}
                  {formatMoney(result.totalBilled)}
                </p>
                <p className="mt-1 text-ink-600">
                  {result.skippedAlreadyInvoiced} already invoiced (skipped) ·{' '}
                  {result.skippedNoStructure} without a fee structure
                </p>
                {result.warnings.length > 0 && (
                  <ul className="mt-2 list-inside list-disc text-xs text-warning-700">
                    {result.warnings.map((warning) => (
                      <li key={warning}>{warning}</li>
                    ))}
                  </ul>
                )}
              </div>
            )}
          </CardBody>
        </Card>
      )}

      <Card>
        <CardHeader title="All invoices" />
        <CardBody className="p-0">
          {invoicesQuery.isPending && <TableSkeleton rows={6} columns={5} />}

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

          {invoices && invoices.content.length === 0 && (
            <EmptyState
              icon={<FileText className="size-6" aria-hidden="true" />}
              title="No invoices yet"
              description="Set what each class pays in Fee setup, then generate a billing period."
              action={
                can('invoice:read') ? (
                  <Link to="/fees/setup" className="text-sm font-medium text-brand-600 hover:text-brand-700">
                    Go to fee setup
                  </Link>
                ) : undefined
              }
            />
          )}

          {invoices && invoices.content.length > 0 && (
            <ul className="divide-y divide-ink-200">
              {invoices.content.map((invoice) => (
                <li key={invoice.id} className="flex flex-wrap items-center gap-3 px-5 py-3">
                  <div className="min-w-0 flex-1">
                    <div className="flex items-center gap-2">
                      <p className="truncate text-sm font-medium text-ink-900">
                        {invoice.studentName}
                      </p>
                      <Badge tone={STATUS_TONES[invoice.status]}>
                        {invoice.status.replace('_', ' ').toLowerCase()}
                      </Badge>
                    </div>
                    <p className="mt-0.5 text-xs text-ink-500">
                      {invoice.invoiceNumber} · {invoice.billingPeriod} · due {invoice.dueDate}
                    </p>
                    <InvoiceBreakdown invoice={invoice} />
                  </div>

                  <div className="text-right">
                    <p className="text-sm font-medium text-ink-900">
                      {formatMoney(invoice.balanceAmount)}
                    </p>
                    <p className="text-xs text-ink-500">of {formatMoney(invoice.netAmount)}</p>
                  </div>
                </li>
              ))}
            </ul>
          )}
        </CardBody>
      </Card>

      {invoices && invoices.totalPages > 1 && (
        <div className="mt-4 flex items-center justify-between">
          <p className="text-xs text-ink-500">
            Page {invoices.page + 1} of {invoices.totalPages}
          </p>
          <div className="flex gap-2">
            <Button
              variant="secondary"
              size="sm"
              disabled={invoices.page === 0}
              onClick={() => setPage((p) => Math.max(0, p - 1))}
            >
              Previous
            </Button>
            <Button
              variant="secondary"
              size="sm"
              disabled={invoices.page + 1 >= invoices.totalPages}
              onClick={() => setPage((p) => p + 1)}
            >
              Next
            </Button>
          </div>
        </div>
      )}
    </PageContainer>
  )
}

/**
 * Paid so far, discount and late fee -- only the ones that are not zero, so
 * an ordinary unpaid invoice stays a single line.
 */
function InvoiceBreakdown({ invoice }: { invoice: InvoiceSummary }) {
  const parts = [
    isPositive(invoice.paidAmount) && `paid ${formatMoney(invoice.paidAmount)}`,
    isPositive(invoice.discountAmount) && `discount ${formatMoney(invoice.discountAmount)}`,
    isPositive(invoice.fineAmount) && `late fee ${formatMoney(invoice.fineAmount)}`,
  ].filter(Boolean)
  if (parts.length === 0) return null
  return <p className="mt-0.5 text-xs text-ink-500">{parts.join(' · ')}</p>
}
