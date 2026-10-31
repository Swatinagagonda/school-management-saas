import { ChevronDown, MoreHorizontal } from 'lucide-react'
import type { ReactNode } from 'react'
import { Link } from 'react-router-dom'
import { Menu, type MenuItem } from '@/components/ui/Menu'
import { cn } from '@/lib/cn'
import { useTableWidth } from './tableWidth'

/** One thing a row offers, drawn as a button, an icon or a menu item depending on room. */
export interface RowAction {
  /** In the menu: "View profile". */
  label: string
  /** On the button: "View". */
  short: string
  /** For screen readers and speech, naming the row: "View Asha Rao". */
  accessibleName: string
  tone: 'brand' | 'success' | 'warning'
  icon: ReactNode
  /** A link, or a button when onSelect is given. */
  to?: string
  onSelect?: () => void
  /** In the steady layout: shown on the row as a button with its word; the rest go in "More". */
  pinned?: boolean
}

/** Tinted and clearly coloured: blue, green, amber, from our own tones. */
const TONES: Record<RowAction['tone'], string> = {
  brand: 'border-brand-200 bg-brand-50 text-brand-700 hover:bg-brand-100 hover:text-brand-800',
  success: 'border-success-200 bg-success-50 text-success-700 hover:bg-success-100',
  warning: 'border-warning-200 bg-warning-50 text-warning-700 hover:bg-warning-100',
}
const BUTTON =
  'inline-flex h-8 items-center justify-center gap-1.5 rounded-lg border text-xs font-medium whitespace-nowrap shadow-xs transition-colors focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-brand-500'

/**
 * The actions in a list's "Actions" column, in one of three ways chosen by
 * how wide the table is (measured by DataTable):
 *
 * - from `labelsFrom` px: a coloured button per action, with its word;
 * - from `iconsFrom` px: the same as small coloured icons, the word as tooltip;
 * - narrower, or with no thresholds: one "⋯" button and its menu, tooltip
 *   "Actions", named "Actions for Asha Rao".
 *
 * Only that one set is drawn. The menu floats on the page, because list
 * tables scroll inside their own box and would otherwise clip it.
 */
export function RowActions({ name, actions, labelsFrom, iconsFrom, steady = false }: {
  /** Whose row this is, for the menu's accessible name: "Asha Rao". */
  name: string
  actions: RowAction[]
  /** The table width (px) from which the actions show with their words. */
  labelsFrom?: number
  /** The table width (px) from which they show as icons. */
  iconsFrom?: number
  /**
   * The same at every width (Step C, 2026-10-31): the pinned actions as
   * buttons with words, the others in one "More" menu. For a list whose rows
   * open the record when clicked, so View is not needed on the row.
   */
  steady?: boolean
}) {
  const width = useTableWidth()
  if (steady) return <SteadyActions name={name} actions={actions} />
  const layout =
    width == null ? 'menu'
    : labelsFrom != null && width >= labelsFrom ? 'labels'
    : iconsFrom != null && width >= iconsFrom ? 'icons'
    : 'menu'

  if (layout === 'menu') {
    const items: MenuItem[] = actions.map((a) =>
      a.onSelect
        ? { kind: 'button', label: a.label, onSelect: a.onSelect, icon: a.icon }
        : { kind: 'link', label: a.label, to: a.to!, icon: a.icon },
    )
    return (
      <Menu
        label={`Actions for ${name}`}
        floating
        triggerTitle="Actions"
        trigger={<MoreHorizontal className="size-4" aria-hidden="true" />}
        triggerClassName="inline-flex size-8 items-center justify-center rounded-lg border border-ink-200 bg-white text-ink-500 shadow-xs transition-colors hover:bg-ink-50 hover:text-ink-900 aria-expanded:bg-ink-50"
        items={items}
      />
    )
  }

  return (
    <div className="inline-flex items-center gap-1.5">
      {actions.map((a) => {
        const className = cn(BUTTON, TONES[a.tone], layout === 'labels' ? 'px-2.5' : 'w-8')
        const title = layout === 'icons' ? a.short : undefined
        const content = (
          <>
            <span className="[&>svg]:size-3.5" aria-hidden="true">{a.icon}</span>
            {layout === 'labels' && a.short}
          </>
        )
        return a.onSelect ? (
          <button key={a.label} type="button" className={className} title={title} aria-label={a.accessibleName} onClick={a.onSelect}>
            {content}
          </button>
        ) : (
          <Link key={a.label} to={a.to!} className={className} title={title} aria-label={a.accessibleName}>
            {content}
          </Link>
        )
      })}
    </div>
  )
}

/**
 * RowActions with `steady`: pinned actions as buttons with words, then "More ▾" for the rest. On a
 * table under 48rem (a tablet, or a 1024 window beside the menu) the same buttons drop their words
 * and keep their icons, names and tooltips, so the row never scrolls sideways.
 */
const WORD = '@max-3xl:sr-only'
const TIGHT = '@max-3xl:w-8 @max-3xl:px-0!'

function SteadyActions({ name, actions }: { name: string; actions: RowAction[] }) {
  const pinned = actions.filter((a) => a.pinned)
  const more: MenuItem[] = actions
    .filter((a) => !a.pinned)
    .map((a) =>
      a.onSelect
        ? { kind: 'button', label: a.label, onSelect: a.onSelect, icon: a.icon }
        : { kind: 'link', label: a.label, to: a.to!, icon: a.icon },
    )
  if (pinned.length === 0 && more.length === 0) return null
  return (
    <div className="inline-flex items-center gap-1.5 @max-3xl:gap-1">
      {pinned.map((a) => {
        const className = cn(BUTTON, TONES[a.tone], 'px-2.5', TIGHT)
        const content = (
          <>
            <span className="[&>svg]:size-3.5" aria-hidden="true">{a.icon}</span>
            <span className={WORD}>{a.short}</span>
          </>
        )
        return a.onSelect ? (
          <button key={a.label} type="button" className={className} title={a.short} aria-label={a.accessibleName} onClick={a.onSelect}>
            {content}
          </button>
        ) : (
          <Link key={a.label} to={a.to!} className={className} title={a.short} aria-label={a.accessibleName}>
            {content}
          </Link>
        )
      })}
      {more.length > 0 && (
        <Menu
          label={`More actions for ${name}`}
          floating
          triggerTitle="More"
          trigger={
            <>
              <span className={WORD}>More</span>
              <ChevronDown className="size-3.5" aria-hidden="true" />
            </>
          }
          triggerClassName={cn(BUTTON, 'gap-1 border-ink-200 bg-white px-2.5 text-ink-700 hover:bg-ink-50 hover:text-ink-900 aria-expanded:bg-ink-50', TIGHT)}
          items={more}
        />
      )}
    </div>
  )
}
