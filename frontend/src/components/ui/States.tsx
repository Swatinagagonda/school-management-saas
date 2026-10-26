import { AlertCircle, Inbox, RefreshCw } from 'lucide-react'
import type { ReactNode } from 'react'
import { cn } from '@/lib/cn'
import { Button } from './Button'

/**
 * The three non-happy-path states every data screen must implement.
 *
 * Bundled in one file so that "did I handle loading, empty and error?" is a
 * single import away. A screen missing one of these is incomplete, not done.
 */

/* -------------------------------------------------------------------------- */

interface SkeletonProps {
  className?: string
}

/** Shimmer placeholder. Preserves layout so content does not jump on arrival. */
export function Skeleton({ className }: SkeletonProps) {
  return (
    <div
      className={cn('animate-pulse rounded-md bg-ink-200/70', className)}
      aria-hidden="true"
    />
  )
}

/**
 * Whole-page placeholder, shown while a lazily-loaded route arrives.
 *
 * Shaped like a page header over a card rather than a spinner: the layout is
 * roughly where the real content will be, so the screen does not jump when it
 * lands. On a fast connection it is never seen; on a slow one it is the
 * difference between "loading" and "nothing happened when I tapped that".
 */
export function PageSkeleton() {
  return (
    <div className="mx-auto max-w-7xl px-4 py-6 sm:px-6 lg:px-8 lg:py-8" role="status" aria-label="Loading">
      <span className="sr-only">Loading</span>
      <Skeleton className="h-8 w-56" />
      <Skeleton className="mt-2 h-4 w-80 max-w-full" />
      <div className="mt-6 rounded-xl border border-ink-200/80 bg-white p-5 shadow-card">
        <TableSkeleton rows={6} columns={4} />
      </div>
    </div>
  )
}

/** Skeleton shaped like a table, for list screens. */
export function TableSkeleton({ rows = 5, columns = 4 }: { rows?: number; columns?: number }) {
  return (
    <div className="space-y-3 p-1" role="status" aria-label="Loading">
      <span className="sr-only">Loading</span>
      {Array.from({ length: rows }).map((_, rowIndex) => (
        <div key={rowIndex} className="flex gap-4">
          {Array.from({ length: columns }).map((_, colIndex) => (
            <Skeleton
              key={colIndex}
              className={cn('h-4 flex-1', colIndex === 0 && 'max-w-[2rem]')}
            />
          ))}
        </div>
      ))}
    </div>
  )
}

/* -------------------------------------------------------------------------- */

interface EmptyStateProps {
  title: string
  description?: string
  icon?: ReactNode
  action?: ReactNode
  className?: string
}

/**
 * Shown when there is genuinely nothing to display.
 *
 * Always offers a next step. A blank screen with "No data" tells the user
 * nothing about what to do, which is how products feel broken when they are
 * merely new.
 */
export function EmptyState({
  title,
  description,
  icon,
  action,
  className,
}: EmptyStateProps) {
  return (
    <div className={cn('flex flex-col items-center justify-center px-6 py-12 text-center', className)}>
      <div className="mb-4 flex size-12 items-center justify-center rounded-2xl bg-brand-50 text-brand-500 ring-1 ring-brand-100 ring-offset-4 ring-offset-white [&_svg]:size-6">
        {icon ?? <Inbox className="size-6" aria-hidden="true" />}
      </div>
      <h3 className="text-[15px] font-semibold text-ink-900">{title}</h3>
      {description && (
        <p className="mt-1 max-w-sm text-sm text-ink-500">{description}</p>
      )}
      {action && <div className="mt-5">{action}</div>}
    </div>
  )
}

/* -------------------------------------------------------------------------- */

interface ErrorStateProps {
  title?: string
  message: string
  /** Shown in small print so a user can quote it in a support request. */
  correlationId?: string
  onRetry?: () => void
  className?: string
}

export function ErrorState({
  title = 'Something went wrong',
  message,
  correlationId,
  onRetry,
  className,
}: ErrorStateProps) {
  return (
    <div
      role="alert"
      className={cn('flex flex-col items-center justify-center px-6 py-12 text-center', className)}
    >
      <div className="mb-4 flex size-12 items-center justify-center rounded-2xl bg-danger-50 text-danger-600 ring-1 ring-danger-100 ring-offset-4 ring-offset-white">
        <AlertCircle className="size-6" aria-hidden="true" />
      </div>
      <h3 className="text-[15px] font-semibold text-ink-900">{title}</h3>
      <p className="mt-1 max-w-md text-sm text-ink-500">{message}</p>
      {correlationId && (
        <p className="mt-2 font-mono text-xs text-ink-500">Reference: {correlationId}</p>
      )}
      {onRetry && (
        <Button
          variant="secondary"
          size="sm"
          className="mt-5"
          onClick={onRetry}
          leftIcon={<RefreshCw className="size-4" aria-hidden="true" />}
        >
          Try again
        </Button>
      )}
    </div>
  )
}
