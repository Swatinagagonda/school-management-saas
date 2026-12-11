import { keepPreviousData, useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { CreditCard } from 'lucide-react'
import { useId, useState } from 'react'
import { ApiError } from '@/api/client'
import {
  checkOnlinePaymentKeys,
  fetchOnlinePayments,
  fetchOnlinePaymentSettings,
  markRefunded,
  updateOnlinePaymentSettings,
} from '@/api/endpoints/onlinePayments'
import type { OnlinePaymentEntry, OnlinePaymentSettings, OnlinePaymentStatus } from '@/api/types'
import { DataTable } from '@/components/data/DataTable'
import { type DataColumn, usePageFor, usePageSize } from '@/components/data/table'
import { PageContainer, PageHeader } from '@/components/layout/PageHeader'
import { Badge, type BadgeTone } from '@/components/ui/Badge'
import { Button } from '@/components/ui/Button'
import { Card, CardBody, CardHeader } from '@/components/ui/Card'
import { Modal } from '@/components/ui/Modal'
import { EmptyState, ErrorState, Skeleton, TableSkeleton } from '@/components/ui/States'
import { fieldStyles } from '@/components/ui/fieldStyles'
import { useToast } from '@/components/ui/ToastProvider'
import { formatMoney } from '@/features/finance/money'
import { useSaved } from '@/lib/useSaved'
import { SecretInput } from '@/components/ui/SecretInput'

const STATUS_LABELS: Record<OnlinePaymentStatus, string> = {
  RECORDED: 'Recorded',
  REFUND_DUE: 'Refund due',
  REFUNDED: 'Refunded',
}
const STATUS_TONES: Record<OnlinePaymentStatus, BadgeTone> = {
  RECORDED: 'success',
  REFUND_DUE: 'danger',
  REFUNDED: 'neutral',
}

function when(iso: string): string {
  return new Date(iso).toLocaleString('en-IN', { dateStyle: 'medium', timeStyle: 'short' })
}

/**
 * Settings, Online payments: the school's own Razorpay keys, and every
 * payment the gateway reported -- recorded as a receipt, or Refund due with
 * the reason, to be refunded in Razorpay and marked refunded here.
 * School admins only (payment_gateway:manage); the server checks.
 */
export function OnlinePaymentsPage() {
  return (
    <PageContainer width="wide">
      <PageHeader
        title="Online payments"
        description="Parents pay fees by UPI from a link in the reminder or the portal; each payment becomes a normal receipt."
      />
      <div className="space-y-6">
        <GatewayCard />
        <PaymentsCard />
      </div>
    </PageContainer>
  )
}

function GatewayCard() {
  const id = useId()
  const queryClient = useQueryClient()
  const toast = useToast()
  const query = useQuery({ queryKey: ['online-payments', 'settings'], queryFn: fetchOnlinePaymentSettings })
  const [keyId, setKeyId] = useState<string | null>(null)
  const [keySecret, setKeySecret] = useState('')
  const [webhookSecret, setWebhookSecret] = useState('')
  const [enabled, setEnabled] = useState<boolean | null>(null)
  const [liveAllowed, setLiveAllowed] = useState<boolean | null>(null)

  const button = useSaved()
  const save = useMutation({
    mutationFn: (s: OnlinePaymentSettings) =>
      updateOnlinePaymentSettings({
        enabled: enabled ?? s.enabled,
        liveAllowed: liveAllowed ?? s.liveAllowed,
        keyId: keyId ?? s.keyId,
        keySecret: keySecret || null,
        webhookSecret: webhookSecret || null,
      }),
    onSuccess: (saved) => {
      queryClient.setQueryData(['online-payments', 'settings'], saved)
      setKeyId(null)
      setKeySecret('')
      setWebhookSecret('')
      setEnabled(null)
      setLiveAllowed(null)
      button.markSaved()
      toast.success('Online payment settings saved.')
    },
  })
  const check = useMutation({ mutationFn: checkOnlinePaymentKeys })

  if (query.isPending) return <Skeleton className="h-72 w-full" />
  if (query.isError) {
    return (
      <ErrorState
        message={query.error instanceof ApiError ? query.error.message : 'The settings could not be loaded.'}
        onRetry={() => void query.refetch()}
      />
    )
  }
  const s = query.data

  return (
    <Card>
      <CardHeader
        title="Razorpay account"
        description="The school's own account: payments go straight to it."
        action={
          s.ready ? (
            <Badge tone={s.liveKey ? 'success' : 'info'}>{s.liveKey ? 'Taking live payments' : 'On — test mode'}</Badge>
          ) : (
            <Badge tone="neutral">Off</Badge>
          )
        }
      />
      <CardBody>
        {!s.available ? (
          <p className="text-sm text-ink-600">
            Online payments need an encryption key on the server (PAYMENTS_ENCRYPTION_KEY). Ask whoever runs the
            server to set it.
          </p>
        ) : (
          <form
            className="space-y-4"
            onSubmit={(e) => {
              e.preventDefault()
              save.mutate(s)
            }}
          >
            {s.gateway === 'simulated' && (
              <p className="rounded-lg border border-info-100 bg-info-50 px-3 py-2 text-sm text-info-700">
                The server uses the simulated gateway: no money moves and Razorpay is not contacted. Any keys work.
              </p>
            )}
            <div className="grid gap-4 sm:grid-cols-3">
              <div>
                <label htmlFor={`${id}-key`} className="mb-1.5 block text-sm font-medium text-ink-700">Key id</label>
                <input id={`${id}-key`} className={fieldStyles} value={keyId ?? s.keyId ?? ''} placeholder="rzp_test_…"
                  autoComplete="off" onChange={(e) => setKeyId(e.target.value)} />
              </div>
              <div>
                <label htmlFor={`${id}-secret`} className="mb-1.5 block text-sm font-medium text-ink-700">Key secret</label>
                <SecretInput id={`${id}-secret`} className={fieldStyles} value={keySecret} autoComplete="new-password"
                  placeholder={s.keySecretSet ? `Set, ending ${s.keySecretEnding}` : 'Not set'}
                  onChange={(e) => setKeySecret(e.target.value)} />
              </div>
              <div>
                <label htmlFor={`${id}-webhook`} className="mb-1.5 block text-sm font-medium text-ink-700">Webhook secret</label>
                <SecretInput id={`${id}-webhook`} className={fieldStyles} value={webhookSecret} autoComplete="new-password"
                  placeholder={s.webhookSecretSet ? 'Set' : 'Not set'} onChange={(e) => setWebhookSecret(e.target.value)} />
              </div>
            </div>
            <p className="text-xs text-ink-500">
              Secrets are stored encrypted and never shown again; leave a box empty to keep what is stored. In
              Razorpay, add a webhook for the event <span className="font-mono">payment_link.paid</span> to:
            </p>
            <p className="break-all rounded-lg bg-ink-50 px-3 py-2 font-mono text-xs text-ink-800">{s.webhookUrl}</p>
            <div className="space-y-2 text-sm">
              <label className="flex items-start gap-3">
                <input type="checkbox" className="mt-0.5 size-4 rounded border-ink-300" checked={enabled ?? s.enabled}
                  onChange={(e) => setEnabled(e.target.checked)} />
                <span>
                  <span className="font-medium text-ink-900">Take fee payments online</span>
                  <span className="block text-xs text-ink-500">Adds a pay link to fee reminders and Pay now to the parent portal.</span>
                </span>
              </label>
              <label className="flex items-start gap-3">
                <input type="checkbox" className="mt-0.5 size-4 rounded border-ink-300" checked={liveAllowed ?? s.liveAllowed}
                  onChange={(e) => setLiveAllowed(e.target.checked)} />
                <span>
                  <span className="font-medium text-ink-900">Allow live payments</span>
                  <span className="block text-xs text-ink-500">Live keys (rzp_live_) take real money; they are used only with this on.</span>
                </span>
              </label>
            </div>
            {save.isError && (
              <p role="alert" className="rounded-lg border border-danger-100 bg-danger-50 px-3 py-2 text-sm text-danger-700">
                {save.error instanceof ApiError ? save.error.message : 'The settings could not be saved.'}
              </p>
            )}
            {check.data && <p role="status" className="text-sm text-ink-700">{check.data.message}</p>}
            <div className="flex flex-wrap justify-end gap-3">
              <Button type="button" variant="secondary" isLoading={check.isPending} onClick={() => check.mutate()}
                disabled={!s.keySecretSet}>
                Test the connection
              </Button>
              <Button type="submit" isLoading={save.isPending} saved={button.saved}>Save</Button>
            </div>
          </form>
        )}
      </CardBody>
    </Card>
  )
}

function PaymentsCard() {
  const queryClient = useQueryClient()
  const toast = useToast()
  const [status, setStatus] = useState<OnlinePaymentStatus | ''>('')
  const [pageSize, setPageSize] = usePageSize('online-payments')
  const [page, setPage] = usePageFor(JSON.stringify({ status, pageSize }))
  const [refunding, setRefunding] = useState<OnlinePaymentEntry | null>(null)
  const query = useQuery({
    queryKey: ['online-payments', 'list', { status, page, pageSize }],
    queryFn: () => fetchOnlinePayments(page, pageSize, status || undefined),
    placeholderData: keepPreviousData,
  })

  const columns: DataColumn<OnlinePaymentEntry>[] = [
    { key: 'paidAt', header: 'Paid', value: (p) => when(p.paidAt), cell: (p) => <span className="whitespace-nowrap text-xs">{when(p.paidAt)}</span> },
    {
      key: 'student',
      header: 'Student',
      value: (p) => p.studentName,
      cell: (p) => (
        <>
          <p className="font-medium text-ink-900">{p.studentName ?? 'Unknown'}</p>
          <p className="font-mono text-xs text-ink-500">{p.invoiceNumber ?? '—'}</p>
        </>
      ),
    },
    { key: 'amount', header: 'Amount', kind: 'money', value: (p) => p.amount, cell: (p) => <span className="font-medium">{formatMoney(p.amount)}</span> },
    {
      key: 'status',
      header: 'Status',
      value: (p) => STATUS_LABELS[p.status],
      cell: (p) => (
        <>
          <Badge tone={STATUS_TONES[p.status]}>{STATUS_LABELS[p.status]}</Badge>
          {p.receiptNumber && <p className="mt-1 font-mono text-xs text-ink-600">{p.receiptNumber}</p>}
          {p.reason && <p className="mt-1 max-w-64 text-xs text-ink-500">{p.reason}</p>}
          {p.refundNote && <p className="mt-1 max-w-64 text-xs text-ink-500">{p.refundNote}</p>}
        </>
      ),
    },
    {
      key: 'gateway',
      header: 'Razorpay payment',
      hideWhenNarrow: true,
      value: (p) => p.gatewayPaymentId,
      cell: (p) => (
        <>
          <p className="font-mono text-xs text-ink-700">{p.gatewayPaymentId}</p>
          <p className="text-xs text-ink-500">{p.confirmedBy === 'WEBHOOK' ? 'Signed webhook' : "Gateway's API"}</p>
        </>
      ),
    },
    {
      key: 'actions',
      header: 'Actions',
      screenOnly: true,
      align: 'right',
      value: () => null,
      cell: (p) =>
        p.status === 'REFUND_DUE' ? (
          <Button size="sm" variant="secondary" onClick={() => setRefunding(p)}
            aria-label={`Mark refunded: ${p.gatewayPaymentId}`}>
            Mark refunded
          </Button>
        ) : null,
    },
  ]
  const data = query.data

  return (
    <Card>
      <CardHeader
        title="Payments received online"
        description="Refund due: money reached the school but failed a check. Refund it in Razorpay, then mark it here."
        action={
          <select aria-label="Status" className={`${fieldStyles} w-40`} value={status}
            onChange={(e) => setStatus(e.target.value as OnlinePaymentStatus | '')}>
            <option value="">All</option>
            {(Object.keys(STATUS_LABELS) as OnlinePaymentStatus[]).map((k) => <option key={k} value={k}>{STATUS_LABELS[k]}</option>)}
          </select>
        }
      />
      <CardBody className="p-0">
        {query.isPending && <TableSkeleton rows={4} columns={5} />}
        {query.isError && (
          <ErrorState message={query.error instanceof ApiError ? query.error.message : 'The payments could not be loaded.'}
            onRetry={() => void query.refetch()} />
        )}
        {data && data.content.length === 0 && (
          <EmptyState icon={<CreditCard className="size-6" aria-hidden="true" />} title="No online payments yet"
            description="Payments parents make online appear here." />
        )}
        {data && data.content.length > 0 && (
          <DataTable
            columns={columns}
            page={data}
            rowKey={(p) => p.id}
            caption="Payments received online"
            noun="payments"
            onPageChange={setPage}
            pageSize={pageSize}
            onPageSizeChange={setPageSize}
            isFetching={query.isFetching}
            mobileRow={(p) => (
              <div className="px-4 py-3.5">
                <div className="flex items-center justify-between gap-2">
                  <p className="font-medium text-ink-900">{p.studentName ?? 'Unknown'} · {formatMoney(p.amount)}</p>
                  <Badge tone={STATUS_TONES[p.status]}>{STATUS_LABELS[p.status]}</Badge>
                </div>
                <p className="mt-0.5 text-xs text-ink-500">{p.receiptNumber ?? p.reason} · {when(p.paidAt)}</p>
                {p.status === 'REFUND_DUE' && (
                  <Button className="mt-2" size="sm" variant="secondary" onClick={() => setRefunding(p)}>Mark refunded</Button>
                )}
              </div>
            )}
          />
        )}
      </CardBody>
      {refunding && (
        <RefundedDialog
          entry={refunding}
          onClose={() => setRefunding(null)}
          onDone={() => {
            setRefunding(null)
            void queryClient.invalidateQueries({ queryKey: ['online-payments', 'list'] })
            toast.success('Marked refunded.')
          }}
        />
      )}
    </Card>
  )
}

function RefundedDialog({ entry, onClose, onDone }: { entry: OnlinePaymentEntry; onClose: () => void; onDone: () => void }) {
  const formId = useId()
  const [note, setNote] = useState('')
  const save = useMutation({ mutationFn: () => markRefunded(entry.id, note.trim()), onSuccess: onDone })
  return (
    <Modal
      open
      onClose={onClose}
      title="Mark refunded"
      description={`${formatMoney(entry.amount)} · ${entry.gatewayPaymentId}. Refund it in Razorpay first; this only records that it was done.`}
      footer={
        <>
          <Button variant="secondary" onClick={onClose}>Cancel</Button>
          <Button type="submit" form={formId} isLoading={save.isPending} disabled={note.trim().length < 5}>Mark refunded</Button>
        </>
      }
    >
      <form id={formId} onSubmit={(e) => { e.preventDefault(); save.mutate() }}>
        <label htmlFor={`${formId}-note`} className="mb-1.5 block text-sm font-medium text-ink-700">How it was refunded</label>
        <textarea id={`${formId}-note`} className={fieldStyles} rows={3} maxLength={500} value={note}
          placeholder="For example: refunded in Razorpay on 7 Oct, refund id rfnd_…" onChange={(e) => setNote(e.target.value)} />
        {save.isError && (
          <p role="alert" className="mt-2 text-sm text-danger-700">
            {save.error instanceof ApiError ? save.error.message : 'It could not be saved.'}
          </p>
        )}
      </form>
    </Modal>
  )
}
