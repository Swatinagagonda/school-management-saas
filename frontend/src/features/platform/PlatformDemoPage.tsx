import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { ApiError } from '@/api/client'
import { fetchDemoStatus, startDemoRebuild, type DemoHistoryEntry } from '@/api/endpoints/platform'
import { PageContainer, PageHeader } from '@/components/layout/PageHeader'
import { Badge } from '@/components/ui/Badge'
import { Button } from '@/components/ui/Button'
import { Card, CardBody } from '@/components/ui/Card'
import { useConfirm } from '@/components/ui/ConfirmProvider'
import { EmptyState, ErrorState, Skeleton } from '@/components/ui/States'
import { useToast } from '@/components/ui/ToastProvider'

const WHEN = new Intl.DateTimeFormat('en-IN', { day: 'numeric', month: 'short', hour: 'numeric', minute: '2-digit' })

const STATUS_TONE = { RUNNING: 'info', DONE: 'success', FAILED: 'danger', REFUSED: 'warning' } as const
const STATUS_WORD = { RUNNING: 'Running', DONE: 'Done', FAILED: 'Failed', REFUSED: 'Refused' } as const
const BY_WORD = { NIGHTLY: 'Nightly', BY_HAND: 'By hand', TEST: 'Test' } as const

/**
 * Super Admin, Demo school (owner, 2026-11-09): the live copy, a rebuild by
 * hand (asked to confirm first), and the history of rebuilds and cleanups.
 */
export function PlatformDemoPage() {
  const queryClient = useQueryClient()
  const toast = useToast()
  const confirm = useConfirm()
  const query = useQuery({
    queryKey: ['platform', 'demo'],
    queryFn: fetchDemoStatus,
    // While a rebuild runs, look again every few seconds.
    refetchInterval: (q) => (q.state.data?.running ? 5000 : false),
  })
  const rebuild = useMutation({
    mutationFn: startDemoRebuild,
    onSuccess: (message) => { toast.success(message); void queryClient.invalidateQueries({ queryKey: ['platform', 'demo'] }) },
    onError: (e) => toast.error(e instanceof ApiError ? e.message : 'The rebuild could not be started.'),
  })

  async function askAndRebuild() {
    const ok = await confirm({
      title: 'Rebuild the demo school now?',
      description: 'A fresh copy is built in the background. Visitors keep using the current copy until the new one is complete; if the build fails, the current copy stays. Demo copies older than 7 days are then deleted.',
      confirmLabel: 'Rebuild now',
    })
    if (ok) rebuild.mutate()
  }

  if (query.isPending) return <PageContainer><Skeleton className="h-64 w-full" /></PageContainer>
  if (query.isError) return <PageContainer><ErrorState message="The demo school could not be loaded." onRetry={() => void query.refetch()} /></PageContainer>
  const s = query.data

  return (
    <PageContainer>
      <PageHeader
        title="Demo school"
        description="The read-only school visitors open from the main page. It is never listed with the schools and never counted."
        action={
          <Button onClick={() => void askAndRebuild()} isLoading={rebuild.isPending} disabled={s.running}>
            {s.running ? 'Rebuild running…' : 'Rebuild demo school now'}
          </Button>
        }
      />
      <Card>
        <CardBody className="grid gap-4 sm:grid-cols-3">
          <div>
            <p className="text-xs font-medium uppercase tracking-wide text-ink-500">Live copy</p>
            <p className="mt-1 text-lg font-semibold text-ink-950">{s.liveDemoId ?? 'None yet'}</p>
            {s.liveReadyAt && <p className="text-sm text-ink-600">Ready since {WHEN.format(new Date(s.liveReadyAt))}</p>}
          </div>
          <div>
            <p className="text-xs font-medium uppercase tracking-wide text-ink-500">Nightly rebuild</p>
            <p className="mt-1 text-lg font-semibold text-ink-950">{s.nightlyOn ? 'On, 3 am' : 'Off'}</p>
            <p className="text-sm text-ink-600">Switched with DEMO_NIGHTLY_REBUILD in .env.</p>
          </div>
          <div>
            <p className="text-xs font-medium uppercase tracking-wide text-ink-500">Now</p>
            <p className="mt-1 text-lg font-semibold text-ink-950">{s.running ? 'A rebuild is running' : 'Idle'}</p>
          </div>
        </CardBody>
      </Card>

      <h2 className="mb-3 mt-8 text-base font-semibold text-ink-900">History</h2>
      {s.history.length === 0 ? (
        <EmptyState title="No rebuilds yet" description="Rebuilds and cleanups appear here, newest first." />
      ) : (
        <Card>
          <ul className="divide-y divide-ink-200">
            {s.history.map((h) => <HistoryRow key={h.id} entry={h} />)}
          </ul>
        </Card>
      )}
    </PageContainer>
  )
}

function HistoryRow({ entry: h }: { entry: DemoHistoryEntry }) {
  return (
    <li className="px-4 py-3 sm:px-6">
      <div className="flex flex-wrap items-center gap-2">
        <span className="font-medium text-ink-900">{h.kind === 'REBUILD' ? 'Rebuild' : 'Cleanup'}</span>
        <Badge tone={STATUS_TONE[h.status]}>{STATUS_WORD[h.status]}</Badge>
        {h.demoId && <span className="text-sm text-ink-600">{h.demoId}</span>}
        {h.kind === 'CLEANUP' && h.deletedCount != null && <span className="text-sm text-ink-600">{h.deletedCount} deleted</span>}
        <span className="ml-auto text-sm text-ink-500">{WHEN.format(new Date(h.startedAt))} · {BY_WORD[h.startedBy]}{h.doneBy ? `, ${h.doneBy}` : ''}</span>
      </div>
      {h.detail && <p className="mt-1 text-sm text-ink-600">{h.detail}</p>}
    </li>
  )
}
