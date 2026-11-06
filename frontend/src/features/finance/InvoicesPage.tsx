import { keepPreviousData, useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { AlertCircle, FileText, Play } from 'lucide-react'
import { useState } from 'react'
import { ApiError } from '@/api/client'
import { fetchClasses } from '@/api/endpoints/academics'
import { Link, useSearchParams } from 'react-router-dom'
import { fetchInvoices, generateInvoices } from '@/api/endpoints/finance'
import type { GenerateInvoicesResponse, InvoiceStatus, InvoiceSummary } from '@/api/types'
import { Badge, type BadgeTone } from '@/components/ui/Badge'
import { Button } from '@/components/ui/Button'
import { Card, CardBody, CardHeader } from '@/components/ui/Card'
import { PageContainer, PageHeader } from '@/components/layout/PageHeader'
import { EmptyState, ErrorState, TableSkeleton } from '@/components/ui/States'
import { fieldStyles } from '@/components/ui/fieldStyles'
import { useAuth } from '@/features/auth/AuthProvider'
import { DataTable } from '@/components/data/DataTable'
import { type ClassFilter, type DataColumn, exportColumns, fetchAllPages, NO_CLASS_FILTER, usePageFor, usePageSize } from '@/components/data/table'
import { ExportMenu } from '@/components/data/ExportMenu'
import { FilterBar } from '@/components/data/FilterBar'
import { useCampusScope } from '@/features/scope/useCampusScope'
import { formatMoney, isPositive } from './money'
import { PrintLink } from './print/PrintLink'
import { WaiveFineDialog } from './WaiveFineDialog'
import { localMonth, localToday, showDate, showMonth } from '@/lib/dates'

const STATUS_TONES: Record<InvoiceStatus, BadgeTone> = {
  DRAFT: 'neutral',
  ISSUED: 'info',
  PARTIALLY_PAID: 'warning',
  PAID: 'success',
  OVERDUE: 'danger',
  VOID: 'neutral',
}

function statusLabel(status: InvoiceStatus): string {
  const lower = status.replace('_', ' ').toLowerCase()
  return lower.charAt(0).toUpperCase() + lower.slice(1)
}

const COLUMNS: DataColumn<InvoiceSummary>[] = [
  {
    key: 'student',
    header: 'Student',
    value: (i) => i.studentName,
    cell: (i) => (
      <>
        <p className="font-medium text-ink-900">{i.studentName}</p>
        <p className="text-xs text-ink-500">{i.invoiceNumber} · {showMonth(i.billingPeriod)}</p>
      </>
    ),
  },
  { key: 'admission', header: 'Admission no.', exportOnly: true, value: (i) => i.admissionNumber },
  { key: 'number', header: 'Bill no.', exportOnly: true, value: (i) => i.invoiceNumber },
  { key: 'period', header: 'Period', exportOnly: true, value: (i) => i.billingPeriod },
  { key: 'due', header: 'Due', value: (i) => i.dueDate,
    cell: (i) => <span className="whitespace-nowrap">{showDate(i.dueDate)}</span> },
  { key: 'net', header: 'Amount', kind: 'money', value: (i) => i.netAmount },
  { key: 'discount', header: 'Discount', kind: 'money', value: (i) => i.discountAmount },
  { key: 'fine', header: 'Late fee', kind: 'money', value: (i) => i.fineAmount },
  { key: 'paid', header: 'Paid', kind: 'money', value: (i) => i.paidAmount },
  { key: 'balance', header: 'Balance', kind: 'money', value: (i) => i.balanceAmount },
  {
    key: 'status',
    header: 'Status',
    value: (i) => statusLabel(i.status),
    cell: (i) => <Badge tone={STATUS_TONES[i.status]}>{statusLabel(i.status)}</Badge>,
  },
]

/** A late fee that an accountant may still clear. */
function canWaive(invoice: InvoiceSummary): boolean {
  return isPositive(invoice.fineAmount) && !invoice.fineWaived && invoice.status !== 'PAID' && invoice.status !== 'VOID'
}

/** The row actions: print the voucher, and waive the late fee where allowed. */
function InvoiceActions({ invoice, onWaive }: { invoice: InvoiceSummary; onWaive?: (i: InvoiceSummary) => void }) {
  return (
    <div className="flex items-center justify-end gap-1">
      {onWaive && canWaive(invoice) && (
        <Button variant="ghost" size="sm" onClick={() => onWaive(invoice)}>
          Waive late fee
        </Button>
      )}
      {invoice.status !== 'VOID' && (
        <PrintLink to={`/print/voucher/${invoice.id}`} label={`Print voucher ${invoice.invoiceNumber}`} compact />
      )}
    </div>
  )
}

/** The print link's query: the month plus whatever campus, class and section are chosen. */
function voucherQuery(period: string, campusId: string, filter: ClassFilter): string {
  const params = new URLSearchParams({ period })
  if (campusId) params.set('campusId', campusId)
  if (filter.classId) params.set('classId', filter.classId)
  if (filter.sectionId) params.set('sectionId', filter.sectionId)
  return params.toString()
}

function currentPeriod(): string {
  return localMonth()
}

function today(): string {
  return localToday()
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
  const [waiving, setWaiving] = useState<InvoiceSummary | null>(null)
  const onWaive = can('fee:waive') ? (invoice: InvoiceSummary) => setWaiving(invoice) : undefined
  const columns: DataColumn<InvoiceSummary>[] = [
    ...COLUMNS,
    {
      key: 'actions',
      header: 'Actions',
      screenOnly: true,
      align: 'right',
      value: () => '',
      cell: (i) => <InvoiceActions invoice={i} onWaive={onWaive} />,
    },
  ]

  const [period, setPeriod] = useState(currentPeriod())
  const [issueDate, setIssueDate] = useState(today())
  const [classId, setClassId] = useState('')
  const [sectionId, setSectionId] = useState('')
  const [voucherPeriod, setVoucherPeriod] = useState(currentPeriod())
  const [pageSize, setPageSize] = usePageSize('invoices')
  // A class and section named in the link (the class list's "Fees") start the filter; changeable and clearable.
  const [params] = useSearchParams()
  const [classFilter, setClassFilter] = useState<ClassFilter>(() =>
    params.get('classId') ? { classId: params.get('classId')!, sectionId: params.get('sectionId') ?? '' } : NO_CLASS_FILTER,
  )
  const [statusFilter, setStatusFilter] = useState<InvoiceStatus | ''>('')
  const { campusId, campuses } = useCampusScope()
  const [error, setError] = useState<string | null>(null)
  const [result, setResult] = useState<GenerateInvoicesResponse | null>(null)

  const classesQuery = useQuery({
    queryKey: ['academics', 'classes'],
    queryFn: fetchClasses,
    enabled: canGenerate,
  })

  const filters = {
    campusId: campusId || undefined,
    classId: classFilter.classId || undefined,
    sectionId: classFilter.sectionId || undefined,
    status: statusFilter || undefined,
  }
  const filtered = Boolean(campusId || classFilter.classId || statusFilter)

  const [page, setPage] = usePageFor(JSON.stringify({ filters, pageSize }))

  const invoicesQuery = useQuery({
    queryKey: ['finance', 'invoices', { ...filters, page, pageSize }],
    queryFn: () => fetchInvoices(page, pageSize, filters),
    placeholderData: keepPreviousData,
  })

  async function buildExport() {
    const { rows, truncated } = await fetchAllPages((p, size) => fetchInvoices(p, size, filters))
    const campus = campuses.find((c) => c.id === campusId)?.name
    return {
      truncated,
      request: {
        fileName: `fee-bills-${today()}`,
        title: 'Fee bills',
        subtitle: [campus, statusFilter && statusLabel(statusFilter), `${rows.length} fee bills`]
          .filter(Boolean).join(' · '),
        columns: exportColumns(COLUMNS),
        rows,
      },
    }
  }

  const run = useMutation({
    mutationFn: () =>
      generateInvoices({
        billingPeriod: period,
        issueDate,
        classId: classId || undefined,
        sectionId: sectionId || undefined,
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
      setError(err instanceof ApiError ? err.message : 'Could not make the fee bills.')
    }
  }


  const invoices = invoicesQuery.data

  return (
    <PageContainer width="wide">
      <PageHeader
        title="Fee bills"
        description="Generate a billing period and review what was issued."
      />

      <WaiveFineDialog invoice={waiving} onClose={() => setWaiving(null)} />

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
        // Tinted, with its own icon, so it is not mistaken for the filters below.
        <Card className="mb-6 border-brand-100! bg-linear-to-br from-brand-50/70 to-white">
          <CardHeader
            title="Make this month's fee bills"
            icon={<Play className="size-[18px]" aria-hidden="true" />}
            description="Bills every student for the month chosen. Doing it twice is safe: nobody is billed twice."
          />
          <CardBody>
            <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-4">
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
                  onChange={(e) => {
                    setClassId(e.target.value)
                    setSectionId('')
                  }}
                >
                  <option value="">All classes</option>
                  {classesQuery.data?.map((schoolClass) => (
                    <option key={schoolClass.id} value={schoolClass.id}>
                      {schoolClass.name}
                    </option>
                  ))}
                </select>
              </div>

              <div className="space-y-1.5">
                <label htmlFor="section" className="block text-sm font-medium text-ink-700">
                  Section
                </label>
                <select
                  id="section"
                  className={fieldStyles}
                  value={sectionId}
                  onChange={(e) => setSectionId(e.target.value)}
                  disabled={!classId}
                >
                  <option value="">{classId ? 'All sections' : 'Choose a class first'}</option>
                  {classesQuery.data
                    ?.find((schoolClass) => schoolClass.id === classId)
                    ?.sections.map((section) => (
                      <option key={section.id} value={section.id}>
                        {section.name}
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
                  {result.generated} fee bill(s) made for {showMonth(result.billingPeriod)} ·{' '}
                  {formatMoney(result.totalBilled)}
                </p>
                <p className="mt-1 text-ink-600">
                  {result.skippedAlreadyInvoiced} already billed (skipped) ·{' '}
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

      <FilterBar
        value={classFilter}
        onChange={setClassFilter}
        onClear={() => setStatusFilter('')}
        hasOtherFilters={Boolean(statusFilter)}
      >
        <div className="min-w-40 flex-1 sm:flex-none">
          <label htmlFor="filter-status" className="mb-1 block text-xs font-medium text-ink-600">Status</label>
          <select
            id="filter-status"
            className={fieldStyles}
            value={statusFilter}
            onChange={(e) => setStatusFilter(e.target.value as InvoiceStatus | '')}
          >
            <option value="">All statuses</option>
            {(Object.keys(STATUS_TONES) as InvoiceStatus[]).map((s) => (
              <option key={s} value={s}>{statusLabel(s)}</option>
            ))}
          </select>
        </div>
        <div className="flex flex-wrap items-end gap-2 sm:ml-auto">
          <div className="min-w-36">
            <label htmlFor="voucher-month" className="mb-1 block text-xs font-medium text-ink-600">
              Vouchers for
            </label>
            <input
              id="voucher-month"
              type="month"
              className={fieldStyles}
              value={voucherPeriod}
              onChange={(e) => setVoucherPeriod(e.target.value)}
            />
          </div>
          {voucherPeriod && (
            <PrintLink
              to={`/print/vouchers?${voucherQuery(voucherPeriod, campusId, classFilter)}`}
              label="Print unpaid vouchers"
              className="border border-ink-200"
            />
          )}
          <ExportMenu build={buildExport} disabled={!invoices || invoices.totalElements === 0} csv />
        </div>
      </FilterBar>

      <Card>
        <CardHeader title="All fee bills" />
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

          {invoices && invoices.content.length === 0 && !filtered && (
            <EmptyState
              icon={<FileText className="size-6" aria-hidden="true" />}
              title="No fee bills yet"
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

          {invoices && invoices.content.length === 0 && filtered && (
            <EmptyState
              icon={<FileText className="size-6" aria-hidden="true" />}
              title="No fee bills match those filters"
              description="Choose another class, section or status."
            />
          )}

          {invoices && invoices.content.length > 0 && (
            <DataTable
              columns={columns}
              page={invoices}
              rowKey={(i) => i.id}
              caption="Fee bills"
              noun="fee bills"
              onPageChange={setPage}
              pageSize={pageSize}
              onPageSizeChange={setPageSize}
              isFetching={invoicesQuery.isFetching}
              mobileRow={(invoice) => (
                <div className="flex flex-wrap items-center gap-3 px-4 py-3">
                  <div className="min-w-0 flex-1">
                    <div className="flex items-center gap-2">
                      <p className="truncate text-sm font-medium text-ink-900">{invoice.studentName}</p>
                      <Badge tone={STATUS_TONES[invoice.status]}>{statusLabel(invoice.status)}</Badge>
                    </div>
                    <p className="mt-0.5 text-xs text-ink-500">
                      {invoice.invoiceNumber} · {showMonth(invoice.billingPeriod)} · due {showDate(invoice.dueDate)}
                    </p>
                    <InvoiceBreakdown invoice={invoice} />
                  </div>
                  <div className="text-right">
                    <p className="text-sm font-medium text-ink-900">{formatMoney(invoice.balanceAmount)}</p>
                    <p className="text-xs text-ink-500">of {formatMoney(invoice.netAmount)}</p>
                  </div>
                  <div className="w-full">
                    <InvoiceActions invoice={invoice} onWaive={onWaive} />
                  </div>
                </div>
              )}
            />
          )}
        </CardBody>
      </Card>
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
    invoice.fineWaived && 'late fee waived',
  ].filter(Boolean)
  if (parts.length === 0) return null
  return <p className="mt-0.5 text-xs text-ink-500">{parts.join(' · ')}</p>
}
