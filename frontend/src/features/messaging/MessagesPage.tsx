import { keepPreviousData, useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { MessageSquareText, TriangleAlert } from 'lucide-react'
import { useState } from 'react'
import { Link } from 'react-router-dom'
import { ApiError } from '@/api/client'
import { fetchMessages, fetchMessagingSummary, sendMessageAgain } from '@/api/endpoints/messaging'
import type { MessageEntry, OutboxStatus, ParentAlert } from '@/api/types'
import { DataTable } from '@/components/data/DataTable'
import { type DataColumn, usePageFor, usePageSize } from '@/components/data/table'
import { PageContainer, PageHeader } from '@/components/layout/PageHeader'
import { Badge } from '@/components/ui/Badge'
import { Button } from '@/components/ui/Button'
import { Card, CardBody } from '@/components/ui/Card'
import { EmptyState, ErrorState, TableSkeleton } from '@/components/ui/States'
import { fieldStyles } from '@/components/ui/fieldStyles'
import { useToast } from '@/components/ui/ToastProvider'
import { ALERT_LABELS, CHANNEL_LABELS, STATUS_LABELS, STATUS_TONES } from './labels'
import { showPhone } from '@/lib/phone'

function when(iso: string): string {
  return new Date(iso).toLocaleString('en-IN', { dateStyle: 'medium', timeStyle: 'short' })
}

/**
 * Every SMS and WhatsApp message to parents: what, to whom (number masked),
 * how, and what became of it, with "Send again" for one that failed or was
 * not sent. School admins only (messaging:manage).
 */
export function MessagesPage() {
  const queryClient = useQueryClient()
  const toast = useToast()
  const [status, setStatus] = useState<OutboxStatus | ''>('')
  const [alert, setAlert] = useState<ParentAlert | ''>('')
  const [pageSize, setPageSize] = usePageSize('messages')
  const filters = { status: status || undefined, alert: alert || undefined }
  const [page, setPage] = usePageFor(JSON.stringify({ filters, pageSize }))

  const query = useQuery({
    queryKey: ['messaging', 'messages', { ...filters, page, pageSize }],
    queryFn: () => fetchMessages(page, pageSize, filters),
    placeholderData: keepPreviousData,
  })
  const summary = useQuery({ queryKey: ['messaging', 'summary'], queryFn: fetchMessagingSummary })

  const again = useMutation({
    mutationFn: sendMessageAgain,
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: ['messaging'] })
      toast.success('Queued to send again.')
    },
    onError: (error) => toast.error(error instanceof ApiError ? error.message : 'It could not be sent again.'),
  })

  const columns: DataColumn<MessageEntry>[] = [
    { key: 'when', header: 'When', value: (m) => when(m.createdAt), cell: (m) => <span className="whitespace-nowrap text-xs">{when(m.createdAt)}</span> },
    {
      key: 'alert',
      header: 'Alert',
      value: (m) => ALERT_LABELS[m.alert],
      cell: (m) => (
        <>
          <p className="font-medium text-ink-900">{ALERT_LABELS[m.alert]}</p>
          <p className="text-xs text-ink-500">{m.studentName ?? '—'}</p>
        </>
      ),
    },
    {
      key: 'to',
      header: 'To',
      value: (m) => m.recipientName,
      cell: (m) => (
        <>
          <p className="text-ink-800">{m.recipientName ?? '—'}</p>
          <p className="font-mono text-xs text-ink-500">{m.phone || '—'} · {CHANNEL_LABELS[m.channel]}</p>
        </>
      ),
    },
    {
      key: 'message',
      header: 'Message',
      hideWhenNarrow: true,
      value: (m) => m.body,
      cell: (m) => <p className="line-clamp-2 max-w-md text-xs text-ink-600" title={m.body}>{m.body}</p>,
    },
    {
      key: 'status',
      header: 'Status',
      value: (m) => STATUS_LABELS[m.status],
      cell: (m) => (
        <>
          <Badge tone={STATUS_TONES[m.status]}>{STATUS_LABELS[m.status]}</Badge>
          {m.detail && m.status !== 'TEST' && <p className="mt-1 max-w-56 text-xs text-ink-500">{m.detail}</p>}
        </>
      ),
    },
    {
      key: 'actions',
      header: 'Actions',
      screenOnly: true,
      align: 'right',
      value: () => null,
      cell: (m) =>
        m.canSendAgain ? (
          <Button size="sm" variant="secondary" onClick={() => again.mutate(m.id)} disabled={again.isPending}
            aria-label={`Send again to ${m.recipientName ?? 'the parent'}`}>
            Send again
          </Button>
        ) : null,
    },
  ]

  const data = query.data
  const s = summary.data

  return (
    <PageContainer width="wide">
      <PageHeader
        title="Parent messages"
        description="SMS and WhatsApp alerts to primary guardians, and what became of each."
        action={
          <Link
            to="/settings/parent-alerts"
            className="inline-flex min-h-10 items-center gap-2 rounded-lg border border-ink-200 bg-white px-4 py-2 text-sm font-medium text-ink-800 shadow-xs transition-colors hover:bg-ink-50"
          >
            Alert settings
          </Link>
        }
      />

      {s && (
        <div className="mb-4 space-y-3">
          {s.capReached && (
            <p role="alert" className="flex items-start gap-2 rounded-lg border border-warning-200 bg-warning-50 px-3 py-2 text-sm text-warning-700">
              <TriangleAlert className="mt-0.5 size-4 shrink-0" aria-hidden="true" />
              Today's limit of {s.dailyCap} messages was reached, so the rest were not sent. Raise the limit in
              Settings, then send them again below.
            </p>
          )}
          <div className="flex flex-wrap items-center gap-x-6 gap-y-2 text-sm text-ink-600">
            {s.testMode && <Badge tone="info">Test mode — nothing is sent to any phone</Badge>}
            <span>Today: <strong className="text-ink-900">{s.handedToday}</strong> of {s.dailyCap}</span>
            <span>This month: <strong className="text-ink-900">{s.thisMonth}</strong></span>
            <span>Waiting to send: <strong className="text-ink-900">{s.queued}</strong></span>
          </div>
        </div>
      )}

      <div className="mb-4 flex flex-wrap gap-3">
        <div className="min-w-40">
          <label htmlFor="messages-status" className="mb-1 block text-xs font-medium text-ink-600">Status</label>
          <select id="messages-status" className={fieldStyles} value={status} onChange={(e) => setStatus(e.target.value as OutboxStatus | '')}>
            <option value="">All</option>
            {(Object.keys(STATUS_LABELS) as OutboxStatus[]).map((k) => <option key={k} value={k}>{STATUS_LABELS[k]}</option>)}
          </select>
        </div>
        <div className="min-w-40">
          <label htmlFor="messages-alert" className="mb-1 block text-xs font-medium text-ink-600">Alert</label>
          <select id="messages-alert" className={fieldStyles} value={alert} onChange={(e) => setAlert(e.target.value as ParentAlert | '')}>
            <option value="">All</option>
            {(Object.keys(ALERT_LABELS) as ParentAlert[]).map((k) => <option key={k} value={k}>{ALERT_LABELS[k]}</option>)}
          </select>
        </div>
      </div>

      <Card>
        <CardBody className="p-0">
          {query.isPending && <TableSkeleton rows={6} columns={5} />}
          {query.isError && (
            <ErrorState
              message={query.error instanceof ApiError ? query.error.message : 'The messages could not be loaded.'}
              onRetry={() => void query.refetch()}
            />
          )}
          {data && data.content.length === 0 && (
            <EmptyState
              icon={<MessageSquareText className="size-6" aria-hidden="true" />}
              title="No messages in this view"
              description="Messages from the last 30 days appear here as alerts are raised."
            />
          )}
          {data && data.content.length > 0 && (
            <DataTable
              columns={columns}
              page={data}
              rowKey={(m) => m.id}
              caption="Parent messages"
              noun="messages"
              onPageChange={setPage}
              pageSize={pageSize}
              onPageSizeChange={setPageSize}
              isFetching={query.isFetching}
              mobileRow={(m) => (
                <div className="px-4 py-3.5">
                  <div className="flex items-center justify-between gap-2">
                    <p className="font-medium text-ink-900">{ALERT_LABELS[m.alert]} · {m.studentName ?? '—'}</p>
                    <Badge tone={STATUS_TONES[m.status]}>{STATUS_LABELS[m.status]}</Badge>
                  </div>
                  <p className="mt-0.5 text-xs text-ink-500">{m.recipientName} · {showPhone(m.phone)} · {CHANNEL_LABELS[m.channel]} · {when(m.createdAt)}</p>
                  {m.canSendAgain && (
                    <Button className="mt-2" size="sm" variant="secondary" onClick={() => again.mutate(m.id)}>
                      Send again
                    </Button>
                  )}
                </div>
              )}
            />
          )}
        </CardBody>
      </Card>
    </PageContainer>
  )
}
