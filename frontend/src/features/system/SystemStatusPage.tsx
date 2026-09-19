import { useQuery } from '@tanstack/react-query'
import { KeyRound, LogOut, Server, ShieldCheck } from 'lucide-react'
import { ApiError } from '@/api/client'
import { fetchCurrentUser } from '@/api/endpoints/auth'
import { Badge } from '@/components/ui/Badge'
import { Button } from '@/components/ui/Button'
import { Card, CardBody, CardHeader } from '@/components/ui/Card'
import { ErrorState, Skeleton } from '@/components/ui/States'
import { useAuth } from '@/features/auth/AuthProvider'

/**
 * Authenticated landing page for Phase 3.
 *
 * Calls GET /api/v1/auth/me with a real bearer token and renders what the
 * server returns. No mock data: if the token is rejected, this screen shows
 * the real error.
 *
 * Replaced by the dashboard in Phase 5.
 */
export function SystemStatusPage() {
  const { user, signOut } = useAuth()

  const { data, isPending, isError, error, refetch } = useQuery({
    queryKey: ['auth', 'me'],
    queryFn: fetchCurrentUser,
  })

  return (
    <div className="mx-auto max-w-3xl px-4 py-10 sm:px-6">
      <header className="mb-8 flex items-start justify-between gap-4">
        <div className="flex items-center gap-3">
          <div className="flex size-10 items-center justify-center rounded-lg bg-brand-600 text-white">
            <Server className="size-5" aria-hidden="true" />
          </div>
          <div>
            <h1 className="text-xl font-semibold text-ink-900">School Management</h1>
            <p className="text-sm text-ink-500">Phase 3 &mdash; authentication</p>
          </div>
        </div>

        <Button
          variant="secondary"
          size="sm"
          onClick={() => void signOut()}
          leftIcon={<LogOut className="size-4" aria-hidden="true" />}
        >
          Sign out
        </Button>
      </header>

      <Card>
        <CardHeader
          title="Authenticated session"
          description="Live call to GET /api/v1/auth/me with a bearer token"
          action={
            data ? (
              <Badge tone="success" withDot>
                Verified
              </Badge>
            ) : isError ? (
              <Badge tone="danger" withDot>
                Failed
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
              title="Could not load your session"
              message={error instanceof ApiError ? error.message : 'An unexpected error occurred.'}
              correlationId={error instanceof ApiError ? error.correlationId : undefined}
              onRetry={() => void refetch()}
            />
          )}

          {data && (
            <dl className="divide-y divide-ink-200">
              <Row label="Name" value={data.fullName} />
              <Row label="Email" value={data.email} />
              <Row label="Roles" value={data.roles.join(', ')} />
              <Row
                label="Account type"
                value={data.platformUser ? 'Platform operator' : (data.schoolName ?? 'School user')}
              />
            </dl>
          )}
        </CardBody>
      </Card>

      {data && (
        <Card className="mt-6">
          <CardHeader
            title="Permissions"
            description={`${data.permissions.length} granted by your role${data.roles.length > 1 ? 's' : ''}`}
          />
          <CardBody>
            <div className="flex flex-wrap gap-2">
              {data.permissions.length === 0 ? (
                <p className="text-sm text-ink-500">No permissions granted.</p>
              ) : (
                [...data.permissions].sort().map((permission) => (
                  <Badge key={permission} tone="brand">
                    {permission}
                  </Badge>
                ))
              )}
            </div>

            {user?.platformUser && (
              <div className="mt-4 flex items-start gap-2 rounded-md border border-info-100 bg-info-50 px-3 py-2.5 text-sm text-info-600">
                <ShieldCheck className="mt-0.5 size-4 shrink-0" aria-hidden="true" />
                <span>
                  A platform operator holds only <code>platform:manage</code>. School data
                  permissions are deliberately withheld.
                </span>
              </div>
            )}
          </CardBody>
        </Card>
      )}

      <Card className="mt-6">
        <CardBody>
          <div className="mb-3 flex items-center gap-2 text-ink-700">
            <KeyRound className="size-4" aria-hidden="true" />
            <h2 className="text-sm font-semibold">What is protecting this page</h2>
          </div>
          <ul className="space-y-1.5">
            {[
              'Signed JWT access token, 15 minute lifetime',
              'Rotating refresh token, revocable server-side',
              'BCrypt password hashing (cost 12)',
              'Account lockout after 5 failed attempts',
              'Deny by default: every endpoint requires authentication',
            ].map((item) => (
              <li key={item} className="flex gap-2 text-sm text-ink-600">
                <span
                  className="mt-1.5 size-1 shrink-0 rounded-full bg-ink-400"
                  aria-hidden="true"
                />
                {item}
              </li>
            ))}
          </ul>
        </CardBody>
      </Card>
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
