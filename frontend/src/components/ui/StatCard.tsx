import { ArrowUpRight } from 'lucide-react'
import type { ReactNode } from 'react'
import { Link } from 'react-router-dom'
import { cn } from '@/lib/cn'
import { Skeleton } from './States'

export type StatTone = 'brand' | 'success' | 'warning' | 'danger' | 'info' | 'neutral'

/** A solid tile in the card's colour, so the meaning reads before the number. */
const TILES: Record<StatTone, string> = {
  brand: 'bg-brand-600 text-white ring-brand-600/20',
  success: 'bg-success-600 text-white ring-success-600/20',
  warning: 'bg-warning-500 text-white ring-warning-500/20',
  danger: 'bg-danger-600 text-white ring-danger-600/20',
  info: 'bg-info-600 text-white ring-info-600/20',
  neutral: 'bg-ink-600 text-white ring-ink-600/20',
}

/** The card itself is tinted by what it means: money in green, owed amber, spent red. */
const SURFACES: Record<StatTone, string> = {
  brand: 'border-brand-100 bg-linear-to-br from-brand-50 to-white',
  success: 'border-success-100 bg-linear-to-br from-success-50 to-white',
  warning: 'border-warning-100 bg-linear-to-br from-warning-50 to-white',
  danger: 'border-danger-100 bg-linear-to-br from-danger-50 to-white',
  info: 'border-info-100 bg-linear-to-br from-info-50 to-white',
  neutral: 'border-ink-200/80 bg-linear-to-br from-ink-50 to-white',
}

interface StatCardProps {
  label: string
  value: ReactNode
  icon?: ReactNode
  tone?: StatTone
  /** One line under the figure: context, never a made-up trend. */
  detail?: ReactNode
  /** Makes the whole card a link to where the figure comes from. */
  to?: string
  /** Something under the detail, e.g. a progress bar. */
  children?: ReactNode
  isLoading?: boolean
  className?: string
}

/**
 * A headline figure. Every value shown in one comes from the API; a card
 * whose data is unavailable is left out rather than filled with a zero.
 */
export function StatCard({
  label,
  value,
  icon,
  tone = 'brand',
  detail,
  to,
  children,
  isLoading = false,
  className,
}: StatCardProps) {
  const body = (
    <>
      <div className="flex items-start justify-between gap-3">
        <p className="text-sm font-medium text-ink-600">{label}</p>
        {icon && (
          <span className={cn('flex size-9 shrink-0 items-center justify-center rounded-lg ring-1', TILES[tone])}>
            {icon}
          </span>
        )}
      </div>
      {isLoading ? (
        <>
          <Skeleton className="mt-2 h-8 w-24" />
          <Skeleton className="mt-2 h-3.5 w-32" />
        </>
      ) : (
        <>
          <p className="-mt-1 truncate text-[1.75rem] font-semibold leading-tight tracking-tight text-ink-950 tabular">
            {value}
          </p>
          {detail && <div className="mt-1 text-sm text-ink-500">{detail}</div>}
          {children && <div className="mt-3">{children}</div>}
        </>
      )}
      {to && (
        <ArrowUpRight
          className="absolute bottom-4 right-4 size-4 text-ink-300 transition-colors group-hover:text-brand-600"
          aria-hidden="true"
        />
      )}
    </>
  )

  const surface = cn(
    'relative block rounded-xl border p-5 shadow-card',
    SURFACES[tone],
    to && 'group transition-[box-shadow,border-color,transform] duration-200 hover:-translate-y-0.5 hover:border-brand-200 hover:shadow-raised',
    className,
  )

  return to ? (
    <Link to={to} className={surface}>
      {body}
    </Link>
  ) : (
    <div className={surface}>{body}</div>
  )
}
