import { useContext } from 'react'
import { Link, useLocation } from 'react-router-dom'
import { cn } from '@/lib/cn'
import { SectionTabsContext } from './sectionTabsContext'

/** The row of tabs, when the screen shares its menu link with at least one other the caller may open. */
export function SectionTabs() {
  const section = useContext(SectionTabsContext)
  const { pathname } = useLocation()
  if (!section || section.tabs.length < 2) return null
  // The longest match, so /attendance/register lights Register, not Attendance.
  const current = section.tabs
    .filter((tab) => pathname === tab.to || pathname.startsWith(tab.to + '/'))
    .sort((a, b) => b.to.length - a.to.length)[0]
  return (
    <nav aria-label={`${section.label} sections`} className="-mt-1 mb-5 overflow-x-auto">
      <ul className="flex min-w-max gap-1 border-b border-ink-200">
        {section.tabs.map((tab) => {
          const on = tab === current
          return (
            <li key={tab.to}>
              <Link
                to={tab.to}
                aria-current={on ? 'page' : undefined}
                className={cn(
                  '-mb-px flex items-center gap-2 border-b-2 px-3 py-2.5 text-sm font-medium transition-colors',
                  on
                    ? 'border-brand-600 text-brand-700'
                    : 'border-transparent text-ink-600 hover:border-ink-300 hover:text-ink-900',
                )}
              >
                <tab.icon className="size-4 shrink-0" aria-hidden="true" />
                {tab.label}
              </Link>
            </li>
          )
        })}
      </ul>
    </nav>
  )
}
