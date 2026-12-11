import { ArrowLeft, ChevronRight, type LucideIcon } from 'lucide-react'
import { useContext, type ReactNode } from 'react'
import { Link, useLocation } from 'react-router-dom'
import { cn } from '@/lib/cn'
import { pageIdentity } from './pageIdentity'
import { SectionNext, SectionTabs } from './SectionTabs'
import { SectionTabsContext } from './sectionTabsContext'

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
  const section = useContext(SectionTabsContext)
  const Icon: LucideIcon | undefined = icon ?? identity?.icon
  // Where the page sits: "Fees · Fee records" for a tab, "Students" for a page of its own.
  const place = identity && section && section.label !== identity.group ? `${identity.group} · ${section.label}` : identity?.group
  // With tabs above the title, a laptop already shows where you are (the tabs and the lit menu link),
  // so the small line is for phones only, where the menu is hidden (owner, Step B).
  const tabsShown = !!section && section.tabs.length > 1

  // Every page wears its menu group's colour on its icon, found from the address, so no
  // page has to remember to (owner decision, 2026-10-16). Step B (2026-10-31) dropped the
  // coloured box around the title and kept the coloured icon as the group's accent.
  return (
    <div className="mb-6">
      {breadcrumbs && breadcrumbs.length > 0 && <Breadcrumbs items={breadcrumbs} />}
      {/* The buttons sit beside the title while both fit, and wrap onto their own row below it
          when they do not: the title keeps the width its words need and is never covered. Before,
          the buttons kept their width and squeezed the title to nothing at 700-1024 px. */}
      <div className="flex flex-wrap items-center justify-between gap-x-6 gap-y-3">
        <div data-page-title className="flex min-w-0 max-w-full items-center gap-3.5">
          {Icon && (
            <span
              className={cn(
                'flex size-10 shrink-0 items-center justify-center rounded-xl shadow-sm',
                identity ? identity.tone.tile : 'bg-brand-600 text-white shadow-brand-600/30',
              )}
              aria-hidden="true"
            >
              <Icon className="size-5" />
            </span>
          )}
          <div className="min-w-0">
            {(eyebrow ?? place) && (
              <p
                className={cn(
                  'mb-0.5 text-xs font-semibold uppercase tracking-wider',
                  identity?.tone.eyebrow ?? 'text-brand-700',
                  !eyebrow && tabsShown && 'lg:hidden',
                )}
              >
                {eyebrow ?? place}
              </p>
            )}
            <h1 className="text-2xl font-semibold tracking-tight text-ink-950">{title}</h1>
            {description && <p className="mt-0.5 text-sm text-ink-600">{description}</p>}
          </div>
        </div>
        {action && <div className="flex min-w-0 max-w-full flex-wrap items-center gap-2">{action}</div>}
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
    <div className={cn('mx-auto w-full px-4 py-5 animate-rise-in sm:px-6 lg:px-8 lg:py-6', WIDTHS[width])}>
      {/* The screens sharing this page's menu link, as tabs; nothing for a screen on its own. */}
      <SectionTabs />
      {children}
      {/* Steps in order (Settings): a "Next" link at the foot (owner, 2026-12-07). */}
      <SectionNext />
    </div>
  )
}
