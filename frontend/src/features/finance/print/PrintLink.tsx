import { Printer } from 'lucide-react'
import { Link } from 'react-router-dom'
import { cn } from '@/lib/cn'

/**
 * Opens a printout in a new tab, so the screen the clerk was on -- the
 * counter, a filtered list -- is still there when they come back.
 */
export function PrintLink({
  to,
  label,
  compact = false,
  className,
}: {
  to: string
  label: string
  /** Icon only, with the label for screen readers: for a table row. */
  compact?: boolean
  className?: string
}) {
  return (
    <Link
      to={to}
      target="_blank"
      rel="noopener"
      aria-label={compact ? label : undefined}
      title={compact ? label : undefined}
      className={cn(
        'inline-flex min-h-9 items-center gap-1.5 rounded-lg text-sm font-medium text-brand-700 hover:bg-brand-50',
        compact ? 'justify-center px-2' : 'min-h-10 border border-brand-200 bg-white px-4 shadow-xs',
        className,
      )}
    >
      <Printer className="size-4" aria-hidden="true" />
      {!compact && label}
    </Link>
  )
}
