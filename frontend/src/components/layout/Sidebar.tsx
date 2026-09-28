import { GraduationCap, PanelLeftClose, PanelLeftOpen } from 'lucide-react'
import { Link, useLocation } from 'react-router-dom'
import { cn } from '@/lib/cn'
import { useAuth } from '@/features/auth/AuthProvider'
import { locate, visibleGroups } from './navigation'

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
  const current = locate(useLocation().pathname)?.item.to

  return (
    <div className="flex h-full flex-col bg-navy-950 bg-linear-to-b from-navy-900 to-navy-950 text-white">
      {/* Identity */}
      <div className={cn('flex h-16 shrink-0 items-center gap-3 border-b border-white/[0.07]', collapsed ? 'justify-center px-2' : 'px-5', onNavigate && 'pr-14')}>
        <span className="flex size-9 shrink-0 items-center justify-center rounded-xl bg-linear-to-br from-brand-400 to-brand-600 shadow-[0_4px_12px_-2px_rgb(37_99_235/0.5)]">
          <GraduationCap className="size-5 text-white" aria-hidden="true" />
        </span>
        {!collapsed && (
          <div className="min-w-0">
            <p className="truncate text-sm font-semibold leading-5 text-white" title={user?.schoolName}>
              {user?.schoolName ?? 'School Management'}
            </p>
            <p className="truncate text-xs text-white/50">School workspace</p>
          </div>
        )}
      </div>

      <nav
        aria-label="Main"
        className={cn('scroll-thin-dark flex-1 overflow-y-auto overscroll-contain py-4', collapsed ? 'px-2' : 'px-3')}
      >
        {groups.map((group, index) => (
          <div key={group.label} className={cn(index > 0 && (collapsed ? 'mt-3 border-t border-white/[0.07] pt-3' : 'mt-5'))}>
            {collapsed ? (
              <p className="sr-only">{group.label}</p>
            ) : (
              <p className="mb-1.5 px-3 text-[11px] font-semibold uppercase tracking-[0.08em] text-white/40">
                {group.label}
              </p>
            )}
            <ul className="space-y-0.5">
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
          </div>
        ))}
      </nav>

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
