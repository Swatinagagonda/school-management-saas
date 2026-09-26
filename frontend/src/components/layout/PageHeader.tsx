import { ArrowLeft, ChevronRight } from 'lucide-react'
import type { ReactNode } from 'react'
import { Link } from 'react-router-dom'
import { cn } from '@/lib/cn'

export interface Crumb {
  label: string
  /** Omitted for the current page. */
  to?: string
}

/**
 * Consistent page title block. Every screen uses it, so they all align.
 *
 * `breadcrumbs` places the page in the product ("Students / Ayesha Khan");
 * `eyebrow` is a small label above the title for a page with no parent.
 */
export function PageHeader({
  title,
  description,
  action,
  breadcrumbs,
  eyebrow,
}: {
  title: ReactNode
  description?: ReactNode
  action?: ReactNode
  breadcrumbs?: Crumb[]
  eyebrow?: ReactNode
}) {
  return (
    <div className="mb-6 lg:mb-8">
      {breadcrumbs && breadcrumbs.length > 0 && <Breadcrumbs items={breadcrumbs} />}
      <div className="flex flex-col gap-4 sm:flex-row sm:items-end sm:justify-between">
        <div className="min-w-0">
          {eyebrow && (
            <p className="mb-1 text-xs font-semibold uppercase tracking-wider text-brand-600">{eyebrow}</p>
          )}
          <h1 className="text-2xl font-semibold tracking-tight text-ink-950">{title}</h1>
          {description && <p className="mt-1 text-sm text-ink-500">{description}</p>}
        </div>
        {action && <div className="flex shrink-0 flex-wrap items-center gap-2">{action}</div>}
      </div>
    </div>
  )
}

export function Breadcrumbs({ items }: { items: Crumb[] }) {
  return (
    <nav aria-label="Breadcrumb" className="mb-3">
      <ol className="flex flex-wrap items-center gap-1 text-sm text-ink-500">
        {items.map((item, index) => (
          <li key={`${item.label}-${index}`} className="flex min-w-0 items-center gap-1">
            {index > 0 && <ChevronRight className="size-3.5 shrink-0 text-ink-300" aria-hidden="true" />}
            {item.to ? (
              <Link to={item.to} className="truncate rounded-sm font-medium hover:text-brand-700">
                {item.label}
              </Link>
            ) : (
              <span aria-current="page" className="truncate text-ink-700">
                {item.label}
              </span>
            )}
          </li>
        ))}
      </ol>
    </nav>
  )
}

/** "Back to …" above a page that has one obvious parent. */
export function BackLink({ to, children, className }: { to: string; children: ReactNode; className?: string }) {
  return (
    <Link
      to={to}
      className={cn(
        'group mb-4 inline-flex items-center gap-1.5 rounded-md text-sm font-medium text-ink-500 hover:text-brand-700',
        className,
      )}
    >
      <ArrowLeft className="size-4 transition-transform group-hover:-translate-x-0.5" aria-hidden="true" />
      {children}
    </Link>
  )
}

const WIDTHS = {
  /** Lists, dashboards, grids: use the room. */
  wide: 'max-w-7xl',
  /** Detail pages and mixed layouts. The same measure as `wide`, so the
      content's left edge never jumps between screens. */
  default: 'max-w-7xl',
  /** Forms and settings: short lines are easier to fill in. */
  narrow: 'max-w-3xl',
}

/** Standard page padding and width, shared so screens do not drift apart. */
export function PageContainer({
  children,
  width = 'default',
}: {
  children: ReactNode
  width?: keyof typeof WIDTHS
}) {
  return (
    <div className={cn('mx-auto w-full px-4 py-6 animate-rise-in sm:px-6 lg:px-8 lg:py-8', WIDTHS[width])}>
      {children}
    </div>
  )
}
