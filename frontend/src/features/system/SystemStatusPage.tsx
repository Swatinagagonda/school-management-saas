import { useQuery } from '@tanstack/react-query'
import { Activity, Database, Server } from 'lucide-react'
import { ApiError } from '@/api/client'
import { fetchSystemInfo } from '@/api/endpoints/system'
import { Badge } from '@/components/ui/Badge'
import { Card, CardBody, CardHeader } from '@/components/ui/Card'
import { ErrorState, Skeleton } from '@/components/ui/States'

/**
 * Phase 1 verification screen.
 *
 * Its only job is to prove, visibly, that React -> Axios -> REST -> Spring Boot
 * works end to end against the real backend. There is no mock data anywhere:
 * if the API is down, this screen shows the real error.
 *
 * It is replaced by the real dashboard in Phase 5.
 */
export function SystemStatusPage() {
  const { data, isPending, isError, error, refetch } = useQuery({
    queryKey: ['system', 'info'],
    queryFn: fetchSystemInfo,
  })

  return (
    <div className="mx-auto max-w-3xl px-4 py-10 sm:px-6">
      <header className="mb-8">
        <div className="flex items-center gap-3">
          <div className="flex size-10 items-center justify-center rounded-lg bg-brand-600 text-white">
            <Server className="size-5" aria-hidden="true" />
          </div>
          <div>
            <h1 className="text-xl font-semibold text-ink-900">
              School Management SaaS
            </h1>
            <p className="text-sm text-ink-500">Phase 1 &mdash; foundation</p>
          </div>
        </div>
      </header>

      <Card>
        <CardHeader
          title="Backend connection"
          description="Live call to GET /api/v1/system/info"
          action={
            data ? (
              <Badge tone="success" withDot>
                Connected
              </Badge>
            ) : isError ? (
              <Badge tone="danger" withDot>
                Unavailable
              </Badge>
            ) : (
              <Badge tone="neutral" withDot>
                Checking
              </Badge>
            )
          }
        />

        <CardBody>
          {isPending && (
            <div className="space-y-3" role="status" aria-label="Loading">
              <span className="sr-only">Loading</span>
              <Skeleton className="h-4 w-1/3" />
              <Skeleton className="h-4 w-1/2" />
              <Skeleton className="h-4 w-2/5" />
            </div>
          )}

          {isError && (
            <ErrorState
              title="Cannot reach the backend"
              message={
                error instanceof ApiError
                  ? error.message
                  : 'An unexpected error occurred.'
              }
              correlationId={
                error instanceof ApiError ? error.correlationId : undefined
              }
              onRetry={() => void refetch()}
            />
          )}

          {data && (
            <dl className="divide-y divide-ink-200">
              <Row label="Application" value={data.application} />
              <Row label="Version" value={data.version} />
              <Row label="Status" value={data.status} />
              <Row
                label="Server time"
                value={new Date(data.serverTime).toLocaleString()}
              />
            </dl>
          )}
        </CardBody>
      </Card>

      <div className="mt-6 grid gap-4 sm:grid-cols-2">
        <InfoTile
          icon={<Activity className="size-4" aria-hidden="true" />}
          title="What works now"
          items={[
            'Spring Boot 4.1.1 on Java 25',
            'PostgreSQL 18 via Flyway',
            'Global error handling',
            'React 19 + Tailwind v4',
          ]}
        />
        <InfoTile
          icon={<Database className="size-4" aria-hidden="true" />}
          title="Next: Phase 2"
          items={[
            'Schools and plans tables',
            'Base entity and auditing',
            'First Flyway migration',
            'Repository tests',
          ]}
        />
      </div>
    </div>
  )
}

function Row({ label, value }: { label: string; value: string }) {
  return (
    <div className="flex justify-between gap-4 py-2.5 text-sm">
      <dt className="text-ink-500">{label}</dt>
      <dd className="font-medium text-ink-900">{value}</dd>
    </div>
  )
}

function InfoTile({
  icon,
  title,
  items,
}: {
  icon: React.ReactNode
  title: string
  items: string[]
}) {
  return (
    <Card>
      <CardBody>
        <div className="mb-3 flex items-center gap-2 text-ink-700">
          {icon}
          <h2 className="text-sm font-semibold">{title}</h2>
        </div>
        <ul className="space-y-1.5">
          {items.map((item) => (
            <li key={item} className="flex gap-2 text-sm text-ink-600">
              <span className="mt-1.5 size-1 shrink-0 rounded-full bg-ink-400" aria-hidden="true" />
              {item}
            </li>
          ))}
        </ul>
      </CardBody>
    </Card>
  )
}
