import type { UseQueryResult } from '@tanstack/react-query'
import type { ReactNode } from 'react'
import { ApiError } from '@/api/client'
import { Card, CardBody } from '@/components/ui/Card'
import { EmptyState, ErrorState, TableSkeleton } from '@/components/ui/States'
import { describePortalError } from './portalErrors'

interface PortalQueryProps<T> {
  query: UseQueryResult<T>
  /** How the thing is named in a not-found message, e.g. "this child". */
  subject?: string
  /** When true for the loaded data, `empty` is shown instead of `children`. */
  isEmpty?: (data: T) => boolean
  empty?: ReactNode
  /** Loading placeholder; a small table skeleton by default. */
  skeleton?: ReactNode
  children: (data: T) => ReactNode
}

/**
 * The four states of every portal screen: loading, error, empty, loaded.
 *
 * One component so no portal page can forget one of them.
 */
export function PortalQuery<T>({ query, subject, isEmpty, empty, skeleton, children }: PortalQueryProps<T>) {
  if (query.isPending) {
    return (
      <>
        {skeleton ?? (
          <Card>
            <CardBody>
              <TableSkeleton rows={4} columns={3} />
            </CardBody>
          </Card>
        )}
      </>
    )
  }

  if (query.isError) {
    const copy = describePortalError(query.error, subject)
    return (
      <Card>
        <CardBody>
          <ErrorState
            title={copy.title}
            message={copy.message}
            correlationId={query.error instanceof ApiError ? query.error.correlationId : undefined}
            onRetry={copy.retryable ? () => void query.refetch() : undefined}
          />
        </CardBody>
      </Card>
    )
  }

  const data = query.data as T
  if (isEmpty?.(data)) {
    return (
      <Card>
        <CardBody>{empty ?? <EmptyState title="Nothing to show yet" />}</CardBody>
      </Card>
    )
  }

  return <>{children(data)}</>
}
