import { ChevronDown, PanelLeftClose, PanelLeftOpen } from 'lucide-react'
import { useState } from 'react'
import { Link, useLocation } from 'react-router-dom'
import { cn } from '@/lib/cn'
import { useAuth } from '@/features/auth/AuthProvider'
import { ThemeToggle } from '@/components/ui/ThemeToggle'
import { BRAND_NAME } from '@/features/landing/brand'
import { locate, visibleGroups } from './navigation'
import { groupTone } from './pageIdentity'
import { SchoolMark } from './SchoolMark'

const OPEN_GROUPS_KEY = 'sidebar.openGroups'
/** More menu items than this, and the groups fold. */
const FOLD_FROM_ITEMS = 12

/** The groups this person opened, remembered on this device only. */
function readOpenGroups(): string[] {
  try {
    const stored = JSON.parse(window.localStorage.getItem(OPEN_GROUPS_KEY) ?? '[]')
    return Array.isArray(stored) ? stored.filter((g): g is string => typeof g === 'string') : []
  } catch {
    return []
  }
}

function writeOpenGroups(groups: string[]) {
  try {
    window.localStorage.setItem(OPEN_GROUPS_KEY, JSON.stringify(groups))
  } catch {
    // Storage blocked or full: the menu still works, it just forgets.
  }
}

interface SidebarProps {
  onNavigate?: () => void
  /** Icon-only rail (desktop). Labels stay available to screen readers. */
  collapsed?: boolean
  onToggleCollapsed?: () => void
}

/**
 * The navigation rail: the product's identity at the top, the caller's
 * permitted screens in labelled groups, and (on desktop) a collapse control.
 *
 * Deep navy so the workspace beside it stays bright; blue marks where you
 * are. See `navigation.ts` for what is listed and why hiding is not security.
 */
export function Sidebar({ onNavigate, collapsed = false, onToggleCollapsed }: SidebarProps) {
  const { user, can } = useAuth()
  const groups = visibleGroups(can)
  // One active item: the longest match. prefix matching alone would light up
  // both "Fee collection" (/fees) and "Invoices" (/fees/invoices).
  const located = locate(useLocation().pathname)
  const current = located?.item.to
  // Groups fold, so every group's name fits on a laptop screen without
  // scrolling (owner request, 2026-10-16). The current page's group is
  // always open; others open when their name is clicked, and stay open.
  const [openGroups, setOpenGroups] = useState<string[]>(readOpenGroups)
  // A short menu -- a gatekeeper's, a teacher's -- already fits: folding it
  // would only add a tap before their one or two screens.
  const longMenu = groups.reduce((n, group) => n + group.items.length, 0) > FOLD_FROM_ITEMS
  function toggle(label: string) {
    setOpenGroups((open) => {
      const next = open.includes(label) ? open.filter((g) => g !== label) : [...open, label]
      writeOpenGroups(next)
      return next
    })
  }

  return (
    <div data-fixed-colors className="flex h-full flex-col bg-navy-950 bg-linear-to-b from-navy-900 to-navy-950 text-white">
      {/* Identity */}
      <div className={cn('flex h-16 shrink-0 items-center gap-3 border-b border-white/[0.07]', collapsed ? 'justify-center px-2' : 'px-5', onNavigate && 'pr-14')}>
        <SchoolMark label={collapsed ? (user?.schoolName ?? 'School') : undefined} />
        {!collapsed && (
          <div className="min-w-0">
            <p className="truncate text-sm font-semibold leading-5 text-white" title={user?.schoolName}>
              {user?.schoolName ?? BRAND_NAME}
            </p>
            <p className="truncate text-xs text-white/50">School workspace</p>
          </div>
        )}
      </div>

      <nav
        aria-label="Main"
        className={cn('scroll-thin-dark flex-1 overflow-y-auto overscroll-contain py-4', collapsed ? 'px-2' : 'px-3')}
      >
        {groups.map((group, index) => {
          const foldable = longMenu && !collapsed && (group.items.length > 1 || group.foldable === true)
          const holdsCurrent = group.label === located?.group
          const open = !foldable || holdsCurrent || openGroups.includes(group.label)
          const listId = `nav-group-${index}`
          return (
          <div key={group.label} className={cn(index > 0 && (collapsed ? 'mt-3 border-t border-white/[0.07] pt-3' : 'mt-2'))}>
            {collapsed ? (
              <p className="sr-only">{group.label}</p>
            ) : foldable ? (
              <button
                type="button"
                onClick={() => toggle(group.label)}
                aria-expanded={open}
                aria-controls={listId}
                disabled={holdsCurrent}
                className={cn(
                  'flex w-full items-center gap-2 rounded-md px-3 py-1.5 text-[11px] font-semibold uppercase tracking-[0.08em] transition-colors',
                  'focus-visible:outline-brand-300',
                  open ? 'text-white/70' : 'text-white/45 hover:bg-white/[0.04] hover:text-white/80',
                  holdsCurrent && 'cursor-default',
                )}
              >
                <group.icon className={cn('size-3.5 shrink-0', groupTone(group.label).glyph)} aria-hidden="true" data-group-icon="" />
                <span className="flex-1 text-left">{group.label}</span>
                {!holdsCurrent && (
                  <ChevronDown className={cn('size-3.5 transition-transform', !open && '-rotate-90')} aria-hidden="true" />
                )}
              </button>
            ) : (
              <p className="mb-1 flex items-center gap-2 px-3 py-1.5 text-[11px] font-semibold uppercase tracking-[0.08em] text-white/45">
                <group.icon className={cn('size-3.5 shrink-0', groupTone(group.label).glyph)} aria-hidden="true" data-group-icon="" />
                {group.label}
              </p>
            )}
            {open && (
            <ul id={listId} className="mb-2 mt-0.5 space-y-0.5">
              {group.items.map((item) => (
                <li key={item.to}>
                  <Link
                    to={item.to}
                    onClick={onNavigate}
                    title={collapsed ? item.label : undefined}
                    aria-current={item.to === current ? 'page' : undefined}
                    className={cn(
                      'group relative flex items-center gap-3 rounded-lg text-sm font-medium transition-colors duration-150',
                      'focus-visible:outline-brand-300',
                      collapsed ? 'justify-center px-0 py-2.5' : 'px-3 py-2',
                      item.to === current
                        ? 'bg-white/[0.1] text-white shadow-[inset_0_0_0_1px_rgb(255_255_255/0.06)]'
                        : 'text-white/65 hover:bg-white/[0.06] hover:text-white',
                    )}
                  >
                    {item.to === current && (
                      <span
                        className={cn('absolute inset-y-1.5 w-1 rounded-r-full bg-brand-400', collapsed ? '-left-2' : '-left-3')}
                        aria-hidden="true"
                      />
                    )}
                    <item.icon
                      className={cn(
                        'size-[18px] shrink-0 transition-colors',
                        item.to === current ? 'text-brand-300' : 'text-white/45 group-hover:text-white/80',
                      )}
                      aria-hidden="true"
                    />
                    <span className={cn('truncate', collapsed && 'sr-only')}>{item.label}</span>
                  </Link>
                </li>
              ))}
            </ul>
            )}
          </div>
          )
        })}
      </nav>

      {/* The drawer on a phone: the theme button, which the full top bar has no room for. */}
      {!onToggleCollapsed && (
        <div className="flex shrink-0 items-center justify-between border-t border-white/[0.07] px-4 py-1.5 text-sm font-medium text-white/80 sm:hidden">
          <span>Theme</span>
          <ThemeToggle tone="onDark" />
        </div>
      )}

      {onToggleCollapsed && (
        <div className={cn('shrink-0 border-t border-white/[0.07] p-3', collapsed && 'px-2')}>
          <button
            type="button"
            onClick={onToggleCollapsed}
            aria-label={collapsed ? 'Expand navigation' : 'Collapse navigation'}
            aria-pressed={collapsed}
            className={cn(
              'flex w-full items-center gap-3 rounded-lg py-2 text-sm font-medium text-white/55 transition-colors hover:bg-white/[0.06] hover:text-white',
              'focus-visible:outline-brand-300',
              collapsed ? 'justify-center px-0' : 'px-3',
            )}
          >
            {collapsed ? (
              <PanelLeftOpen className="size-[18px]" aria-hidden="true" />
            ) : (
              <>
                <PanelLeftClose className="size-[18px]" aria-hidden="true" />
                Collapse
              </>
            )}
          </button>
        </div>
      )}
    </div>
  )
}
