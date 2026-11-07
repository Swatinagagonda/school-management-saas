import { keepPreviousData, useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useId, useState } from 'react'
import { ApiError } from '@/api/client'
import { fetchAiSettings, fetchAiUsage, updateAiSettings } from '@/api/endpoints/ai'
import type { AiOutcome, AiStatus, AiUsageEntry } from '@/api/types'
import { AI_FEATURE_LABELS } from '@/features/ai/labels'
import { DataTable } from '@/components/data/DataTable'
import { type DataColumn, usePageFor, usePageSize } from '@/components/data/table'
import { PageContainer, PageHeader } from '@/components/layout/PageHeader'
import { Badge, type BadgeTone } from '@/components/ui/Badge'
import { Button } from '@/components/ui/Button'
import { Card, CardBody, CardHeader } from '@/components/ui/Card'
import { EmptyState, ErrorState, Skeleton, TableSkeleton } from '@/components/ui/States'
import { fieldStyles } from '@/components/ui/fieldStyles'
import { useToast } from '@/components/ui/ToastProvider'
import { showDate } from '@/lib/dates'
import { useSaved } from '@/lib/useSaved'

const OUTCOME_LABELS: Record<AiOutcome, string> = {
  OK: 'Answered',
  FAILED: 'No answer',
  BLOCKED: 'Not sent',
  REFUSED: 'Declined',
}
const OUTCOME_TONES: Record<AiOutcome, BadgeTone> = {
  OK: 'success',
  FAILED: 'warning',
  BLOCKED: 'neutral',
  REFUSED: 'neutral',
}

/**
 * Settings, AI: switch the assistant on or off for this school, set a
 * monthly limit, and read the log. The log never holds the text itself.
 * Admin and principal only (ai:configure); the server checks.
 */
export function AiSettingsPage() {
  return (
    <PageContainer>
      <PageHeader
        title="AI assistant"
        description="Help writing notices and report card remarks, and answers from the app's guide. The AI only fills a box; a person always presses Save or Send."
      />
      <div className="space-y-6">
        <SwitchCard />
        <UsageCard />
      </div>
    </PageContainer>
  )
}

function SwitchCard() {
  const id = useId()
  const queryClient = useQueryClient()
  const toast = useToast()
  const query = useQuery({ queryKey: ['ai', 'settings'], queryFn: fetchAiSettings })
  const [enabled, setEnabled] = useState<boolean | null>(null)
  const [limit, setLimit] = useState<string | null>(null)
  const button = useSaved()
  const save = useMutation({
    mutationFn: (s: AiStatus) =>
      updateAiSettings({ enabled: enabled ?? s.enabled, monthlyLimit: Number(limit ?? s.monthlyLimit) }),
    onSuccess: (saved) => {
      queryClient.setQueryData(['ai', 'settings'], saved)
      void queryClient.invalidateQueries({ queryKey: ['ai', 'status'] })
      setEnabled(null)
      setLimit(null)
      button.markSaved()
      toast.success('AI settings saved.')
    },
  })

  if (query.isPending) return <Skeleton className="h-64 w-full" />
  if (query.isError) {
    return (
      <ErrorState
        message={query.error instanceof ApiError ? query.error.message : 'The settings could not be loaded.'}
        onRetry={() => void query.refetch()}
      />
    )
  }
  const s = query.data
  const limitValue = limit ?? String(s.monthlyLimit)
  const limitValid = /^\d+$/.test(limitValue) && Number(limitValue) <= 100000

  return (
    <Card>
      <CardHeader
        title="On or off"
        action={<Badge tone={s.enabled ? 'success' : 'neutral'}>{s.enabled ? 'On' : 'Off'}</Badge>}
      />
      <CardBody>
        <form
          className="space-y-4"
          onSubmit={(e) => {
            e.preventDefault()
            if (limitValid) save.mutate(s)
          }}
        >
          {!s.inPlan && (
            <p className="rounded-lg border border-warning-100 bg-warning-50 px-3 py-2 text-sm text-warning-700">
              Your plan does not include the AI assistant. Contact us to upgrade.
            </p>
          )}
          <p className="text-sm text-ink-700">
            Uses this month: <span className="font-semibold tabular-nums">{s.usedThisMonth}</span> of{' '}
            <span className="tabular-nums">{s.monthlyLimit}</span>
          </p>
          <p className={s.external
            ? 'rounded-lg border border-ink-100 bg-ink-50 px-3 py-2 text-sm text-ink-700'
            : 'rounded-lg border border-info-100 bg-info-50 px-3 py-2 text-sm text-info-700'}>
            Service: {s.providerLabel}.{' '}
            {s.external
              ? 'Only school-wide wording and marks without names are sent. Names, phone numbers, emails and addresses never leave the school.'
              : 'Answers are samples, for trying the screens.'}
          </p>
          <label className="flex items-start gap-3 text-sm">
            <input type="checkbox" className="mt-0.5 size-4 rounded border-ink-300" checked={enabled ?? s.enabled}
              onChange={(e) => setEnabled(e.target.checked)} />
            <span>
              <span className="font-medium text-ink-900">Use the AI assistant in this school</span>
              <span className="block text-xs text-ink-500">Shows the AI buttons on notices, report card remarks and Help.</span>
            </span>
          </label>
          <div className="max-w-48">
            <label htmlFor={`${id}-limit`} className="mb-1.5 block text-sm font-medium text-ink-700">Requests a month</label>
            <input id={`${id}-limit`} inputMode="numeric" className={fieldStyles} value={limitValue}
              aria-invalid={!limitValid} onChange={(e) => setLimit(e.target.value.trim())} />
            {!limitValid && <p className="mt-1 text-xs text-danger-700">A whole number from 0 to 100000.</p>}
          </div>
          {save.isError && (
            <p role="alert" className="rounded-lg border border-danger-100 bg-danger-50 px-3 py-2 text-sm text-danger-700">
              {save.error instanceof ApiError ? save.error.message : 'The settings could not be saved.'}
            </p>
          )}
          <div className="flex justify-end">
            <Button type="submit" isLoading={save.isPending} saved={button.saved} disabled={!limitValid}>Save</Button>
          </div>
        </form>
      </CardBody>
    </Card>
  )
}

function UsageCard() {
  const [pageSize, setPageSize] = usePageSize('ai-usage')
  const [page, setPage] = usePageFor(JSON.stringify({ pageSize }))
  const query = useQuery({
    queryKey: ['ai', 'usage', { page, pageSize }],
    queryFn: () => fetchAiUsage(page, pageSize),
    placeholderData: keepPreviousData,
  })

  const columns: DataColumn<AiUsageEntry>[] = [
    { key: 'usedOn', header: 'Day', value: (u) => u.usedOn, cell: (u) => <span className="whitespace-nowrap">{showDate(u.usedOn)}</span> },
    { key: 'who', header: 'Who', value: (u) => u.userName, cell: (u) => u.userName ?? '—' },
    { key: 'feature', header: 'For', value: (u) => AI_FEATURE_LABELS[u.feature], cell: (u) => AI_FEATURE_LABELS[u.feature] },
    {
      key: 'outcome',
      header: 'Result',
      value: (u) => OUTCOME_LABELS[u.outcome],
      cell: (u) => <Badge tone={OUTCOME_TONES[u.outcome]}>{OUTCOME_LABELS[u.outcome]}</Badge>,
    },
    {
      key: 'size',
      header: 'Characters sent / back',
      hideWhenNarrow: true,
      value: (u) => u.charsSent,
      cell: (u) => <span className="tabular-nums text-xs">{u.charsSent} / {u.charsReceived}</span>,
    },
    { key: 'model', header: 'Model', hideWhenNarrow: true, value: (u) => u.model, cell: (u) => <span className="text-xs">{u.model ?? u.provider}</span> },
  ]

  return (
    <Card>
      <CardHeader title="Log" description="Each request: who, what for and how it ended. The text itself is never kept." />
      <CardBody>
        {query.isPending ? (
          <TableSkeleton rows={4} />
        ) : query.isError ? (
          <ErrorState message="The log could not be loaded." onRetry={() => void query.refetch()} />
        ) : query.data.content.length === 0 ? (
          <EmptyState title="No AI requests yet" description="Each request will show here." />
        ) : (
          <DataTable
            columns={columns}
            page={query.data}
            rowKey={(u) => String(u.id)}
            caption="AI log"
            noun="requests"
            onPageChange={setPage}
            pageSize={pageSize}
            onPageSizeChange={setPageSize}
            isFetching={query.isFetching}
            mobileRow={(u) => (
              <div className="px-4 py-3">
                <div className="flex items-center justify-between gap-2">
                  <p className="font-medium text-ink-900">{AI_FEATURE_LABELS[u.feature]}</p>
                  <Badge tone={OUTCOME_TONES[u.outcome]}>{OUTCOME_LABELS[u.outcome]}</Badge>
                </div>
                <p className="mt-0.5 text-xs text-ink-500">{showDate(u.usedOn)} · {u.userName ?? '—'}</p>
              </div>
            )}
          />
        )}
      </CardBody>
    </Card>
  )
}
