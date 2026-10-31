import { ArrowLeft, ChevronRight, type LucideIcon } from 'lucide-react'
import type { ReactNode } from 'react'
import { Link, useLocation } from 'react-router-dom'
import { cn } from '@/lib/cn'
import { pageIdentity } from './pageIdentity'
import { SectionTabs } from './SectionTabs'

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
  icon,
}: {
  title: ReactNode
  description?: ReactNode
  action?: ReactNode
  breadcrumbs?: Crumb[]
  eyebrow?: ReactNode
  /** Instead of the menu item's icon. */
  icon?: LucideIcon
}) {
  const { pathname } = useLocation()
  const identity = pageIdentity(pathname)
  const Icon: LucideIcon | undefined = icon ?? identity?.icon

  // Every page wears its menu group's colour and its menu icon, found from
  // the address, so no page has to remember to (owner decision, 2026-10-16).
  return (
    <div className="mb-6 lg:mb-8">
      {breadcrumbs && breadcrumbs.length > 0 && <Breadcrumbs items={breadcrumbs} />}
      <div
        className={cn(
          'flex flex-col gap-4 rounded-2xl border bg-linear-to-r px-5 py-4 shadow-xs sm:flex-row sm:items-center sm:justify-between',
          identity ? identity.tone.band : 'from-brand-50 via-white to-white border-brand-100',
        )}
      >
        <div className="flex min-w-0 items-center gap-4">
          {Icon && (
            <span
              className={cn(
                'flex size-11 shrink-0 items-center justify-center rounded-xl shadow-md',
                identity ? identity.tone.tile : 'bg-brand-600 text-white shadow-brand-600/30',
              )}
              aria-hidden="true"
            >
              <Icon className="size-5" />
            </span>
          )}
          <div className="min-w-0">
            {(eyebrow ?? identity?.group) && (
              <p className={cn('mb-0.5 text-xs font-semibold uppercase tracking-wider', identity?.tone.eyebrow ?? 'text-brand-700')}>
                {eyebrow ?? identity?.group}
              </p>
            )}
            <h1 className="text-2xl font-semibold tracking-tight text-ink-950">{title}</h1>
            {description && <p className="mt-1 text-sm text-ink-600">{description}</p>}
          </div>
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
        'group mb-4 inline-flex items-center gap-1.5 rounded-md text-sm font-medium text-ink-600 hover:text-brand-700',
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
      {/* The screens sharing this page's menu link, as tabs; nothing for a screen on its own. */}
      <SectionTabs />
      {children}
    </div>
  )
}
