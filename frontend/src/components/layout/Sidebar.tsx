import { ChevronDown, PanelLeftClose, PanelLeftOpen } from 'lucide-react'
import { useState } from 'react'
import { Link, useLocation } from 'react-router-dom'
import { cn } from '@/lib/cn'
import { useAuth } from '@/features/auth/AuthProvider'
import { ThemeMenu } from '@/components/ui/ThemeMenu'
import { BRAND_NAME } from '@/features/landing/brand'
import { locate, PLATFORM_GROUPS, visibleGroups } from './navigation'
import { groupTone } from './pageIdentity'
import { SchoolMark } from './SchoolMark'
import { usePendingLeave, usePendingStudentLeave } from '@/features/leave/hooks'

const OPEN_GROUPS_KEY = 'sidebar.openGroups'
/** Shown as plain buttons at the top, with no heading (owner, 2026-10-31). */
const PLAIN_GROUP = 'Home'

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
 * permitted screens, and (on desktop) a collapse control.
 *
 * Home's links are plain buttons at the top. A group with several links the
 * caller may open is a dropdown with an arrow; a group with only one is that
 * one link, named after its page ("Settings", "Reports"), with no heading.
 * Which links are listed is unchanged (`visibleGroups`).
 *
 * Deep navy so the workspace beside it stays bright; blue marks where you
 * are. See `navigation.ts` for what is listed and why hiding is not security.
 */
export function Sidebar({ onNavigate, collapsed = false, onToggleCollapsed }: SidebarProps) {
  const { user, can } = useAuth()
  // The Super Admin belongs to no school: their own menu, never the school's (2026-11-07).
  const groups = user?.platformUser ? PLATFORM_GROUPS : visibleGroups(can, user?.staffMember === true)
  // Counts beside menu items: what is waiting on this reader there. The same
  // cache as the dashboard card, so a decision there lowers this at once.
  const pendingLeave = usePendingLeave(can('leave:approve'))
  const pendingStudentLeave = usePendingStudentLeave(can('attendance:mark') || can('leave:approve'))
  const counts: Record<string, number> = {
    pendingLeave: (pendingLeave.data?.filter((r) => !r.yours).length ?? 0) + (pendingStudentLeave.data?.requests.length ?? 0),
  }
  // One active item: the menu link the page sits under -- itself, or one of
  // its tabs -- by the longest match. Prefix matching alone would light up
  // both "Fee collection" (/fees) and "Fee records" (/fees/invoices).
  const located = locate(useLocation().pathname)
  const current = located?.parent.label
  // Groups fold, so every group's name fits on a laptop screen without
  // scrolling (owner request, 2026-10-16). The current page's group is
  // always open; others open when their name is clicked, and stay open.
  // Every group of two or more links is a dropdown, for every role (owner, 2026-10-31).
  const [openGroups, setOpenGroups] = useState<string[]>(readOpenGroups)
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
          const plain = group.label === PLAIN_GROUP
          const single = !plain && group.items.length === 1
          const foldable = !collapsed && !plain && !single
          const holdsCurrent = group.label === located?.group
          const open = !foldable || holdsCurrent || openGroups.includes(group.label)
          const listId = `nav-group-${index}`
          // Folded away, a group still shows what is waiting inside it.
          const waitingInside = group.items.reduce((n, item) => n + (item.count ? (counts[item.count] ?? 0) : 0), 0)
          return (
          <div key={group.label} className={cn(index > 0 && (collapsed ? 'mt-3 border-t border-white/[0.07] pt-3' : single ? 'mt-1' : 'mt-2'))}>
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
                {/* A space for the spoken name, "People 2 waiting"; a flex row does not draw it. */}
                {!open && waitingInside > 0 && ' '}
                {!open && waitingInside > 0 && (
                  <span className="rounded-full bg-amber-400 px-1.5 py-0.5 text-[11px] font-semibold leading-none tracking-normal text-navy-950 tabular-nums" data-testid="group-count">
                    {waitingInside}{' '}
                    <span className="sr-only">waiting</span>
                  </span>
                )}
                {!holdsCurrent && (
                  <ChevronDown className={cn('size-3.5 transition-transform', !open && '-rotate-90')} aria-hidden="true" />
                )}
              </button>
            ) : null}
            {open && (
            <ul id={listId} className={cn('space-y-0.5', foldable ? 'mb-2 mt-0.5' : '')}>
              {group.items.map((item) => {
                const here = item.label === current
                // A group of one: its link wears the group's icon, in the group's colour.
                const Icon = single ? group.icon : item.icon
                return (
                <li key={item.to}>
                  <Link
                    to={item.to}
                    onClick={onNavigate}
                    title={collapsed ? item.label : undefined}
                    aria-current={here ? 'page' : undefined}
                    className={cn(
                      'group relative flex items-center gap-3 rounded-lg text-sm font-medium transition-colors duration-150',
                      'focus-visible:outline-brand-300',
                      collapsed ? 'justify-center px-0 py-2.5' : 'px-3 py-2',
                      here
                        ? 'bg-white/[0.1] text-white shadow-[inset_0_0_0_1px_rgb(255_255_255/0.06)]'
                        : 'text-white/65 hover:bg-white/[0.06] hover:text-white',
                    )}
                  >
                    {here && (
                      <span
                        className={cn('absolute inset-y-1.5 w-1 rounded-r-full bg-brand-400', collapsed ? '-left-2' : '-left-3')}
                        aria-hidden="true"
                      />
                    )}
                    <Icon
                      className={cn(
                        'size-[18px] shrink-0 transition-colors',
                        here ? 'text-brand-300' : single ? groupTone(group.label).glyph : 'text-white/45 group-hover:text-white/80',
                      )}
                      aria-hidden="true"
                      data-group-icon={single ? '' : undefined}
                    />
                    <span className={cn('truncate', collapsed && 'sr-only')}>{item.label}</span>
                    {item.count && (counts[item.count] ?? 0) > 0 && ' '}
                    {item.count && (counts[item.count] ?? 0) > 0 && (
                      <span
                        className={cn(
                          'rounded-full bg-amber-400 text-[11px] font-semibold leading-none text-navy-950 tabular-nums',
                          collapsed ? 'absolute right-1 top-1 min-w-4 px-1 py-0.5 text-center' : 'ml-auto px-1.5 py-1',
                        )}
                        data-testid="menu-count"
                      >
                        {counts[item.count]}{' '}
                        <span className="sr-only">waiting</span>
                      </span>
                    )}
                  </Link>
                </li>
                )
              })}
            </ul>
            )}
          </div>
          )
        })}
      </nav>

      {/* The drawer on a phone: the theme button, which the full top bar has no room for. The same
          menu as the bar's: Light, Dark, Match device. */}
      {!onToggleCollapsed && (
        <div className="flex shrink-0 items-center justify-between border-t border-white/[0.07] px-4 py-1.5 text-sm font-medium text-white/80 sm:hidden">
          <span>Theme</span>
          <ThemeMenu tone="onDark" />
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
