import { Home, Menu as MenuIcon } from 'lucide-react'
import { Link, useLocation } from 'react-router-dom'
import { useAuth } from '@/features/auth/AuthProvider'
import { usePendingLeave, usePendingStudentLeave } from '@/features/leave/hooks'
import { cn } from '@/lib/cn'
import { bottomTabs, type Tab } from './bottomTabs'
import { locate } from './navigation'

/**
 * The office's tab bar on a phone: Home, the reader's three everyday pages,
 * and Menu, which opens the full menu. Below `sm` only; the portal's bar is
 * the model, so the two look alike.
 */
export function BottomBar({ menuOpen, onOpenMenu }: { menuOpen: boolean; onOpenMenu: () => void }) {
  const { user, can } = useAuth()
  const { pathname } = useLocation()
  const here = locate(pathname)
  const tabs = bottomTabs(can, user?.staffMember === true)
  // Waiting on the reader: the same count as Leave requests in the menu.
  const pendingLeave = usePendingLeave(can('leave:approve'))
  const pendingStudentLeave = usePendingStudentLeave(can('attendance:mark') || can('leave:approve'))
  const waiting = (pendingLeave.data?.filter((r) => !r.yours).length ?? 0) + (pendingStudentLeave.data?.requests.length ?? 0)

  const homeLit = pathname === '/' || here?.group === 'Home'
  const lit = (tab: Tab) => (tab.group ? here?.group === tab.group : here?.parent.label === tab.parent)
  const itemClass = (on: boolean) =>
    cn('group flex w-full flex-col items-center gap-1 py-2 text-[11px] font-medium transition-colors', on ? 'text-brand-700' : 'text-ink-500')
  const pill = (on: boolean) =>
    cn('relative flex h-7 w-12 items-center justify-center rounded-full transition-colors', on ? 'bg-brand-100' : 'group-hover:bg-ink-100')

  return (
    <nav
      aria-label="Quick"
      className="fixed inset-x-0 bottom-0 z-30 border-t border-ink-200/80 bg-white/95 pb-[env(safe-area-inset-bottom)] shadow-[0_-4px_16px_-8px_rgb(15_23_42/0.12)] backdrop-blur-md sm:hidden"
    >
      <ul className="grid px-1" style={{ gridTemplateColumns: `repeat(${tabs.length + 2}, minmax(0, 1fr))` }}>
        <li>
          <Link to="/" aria-current={homeLit ? 'page' : undefined} className={itemClass(homeLit)}>
            <span className={pill(homeLit)}>
              <Home className="size-5" aria-hidden="true" />
              {waiting > 0 && (
                <span aria-hidden="true" className="absolute -right-0.5 -top-1 min-w-4 rounded-full bg-amber-400 px-1 text-center text-[10px] font-semibold leading-4 text-navy-950 tabular-nums" data-testid="bottom-count">
                  {waiting}
                </span>
              )}
            </span>
            Home
            {waiting > 0 && <span className="sr-only">, {waiting} waiting</span>}
          </Link>
        </li>
        {tabs.map((tab) => {
          const on = lit(tab)
          return (
            <li key={tab.to}>
              <Link to={tab.to} aria-current={on ? 'page' : undefined} className={itemClass(on)}>
                <span className={pill(on)}>
                  <tab.icon className="size-5" aria-hidden="true" />
                </span>
                {tab.label}
              </Link>
            </li>
          )
        })}
        <li>
          <button type="button" onClick={onOpenMenu} aria-expanded={menuOpen} className={itemClass(false)}>
            <span className={pill(false)}>
              <MenuIcon className="size-5" aria-hidden="true" />
            </span>
            Menu
          </button>
        </li>
      </ul>
    </nav>
  )
}
