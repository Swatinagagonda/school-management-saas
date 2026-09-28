import { ArrowUpRight } from 'lucide-react'
import type { ReactNode } from 'react'
import { Link } from 'react-router-dom'
import { cn } from '@/lib/cn'
import { Skeleton } from './States'

export type StatTone = 'brand' | 'success' | 'warning' | 'danger' | 'info' | 'neutral'

const TILES: Record<StatTone, string> = {
  brand: 'bg-brand-50 text-brand-600 ring-brand-100',
  success: 'bg-success-50 text-success-600 ring-success-100',
  warning: 'bg-warning-50 text-warning-600 ring-warning-100',
  danger: 'bg-danger-50 text-danger-600 ring-danger-100',
  info: 'bg-info-50 text-info-600 ring-info-100',
  neutral: 'bg-ink-100 text-ink-600 ring-ink-200',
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
        <p className="text-sm font-medium text-ink-500">{label}</p>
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
    'relative block rounded-xl border border-ink-200/80 bg-white p-5 shadow-card',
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
