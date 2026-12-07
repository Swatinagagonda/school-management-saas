import { useContext } from 'react'
import { ArrowRight } from 'lucide-react'
import { Link, useLocation } from 'react-router-dom'
import { cn } from '@/lib/cn'
import { SectionTabsContext } from './sectionTabsContext'

/** The row of tabs, when the screen shares its menu link with at least one other the caller may open. */
export function SectionTabs() {
  const section = useContext(SectionTabsContext)
  const current = useCurrentTab()
  if (!section || section.tabs.length < 2) return null
  // Steps in order (Settings, owner 2026-12-07): a simple flow, "1 School profile → 2 Campuses → …", the current
  // step marked; it wraps instead of squeezing names, and "Next" sits at the page's foot.
  if (section.ordered) {
    return (
      <nav aria-label={`${section.label} steps`} className="-mt-1 mb-5">
        <ol className="flex flex-wrap items-center gap-x-1 gap-y-2 text-sm">
          {section.tabs.map((tab, index) => {
            const on = tab === current
            return (
              <li key={tab.to} className="flex items-center gap-1">
                {index > 0 && <ArrowRight className="size-3.5 shrink-0 text-ink-300" aria-hidden="true" />}
                <Link
                  to={tab.to}
                  aria-current={on ? 'step' : undefined}
                  className={cn(
                    'inline-flex items-center gap-1.5 whitespace-nowrap rounded-full px-2.5 py-1',
                    on ? 'bg-brand-600 font-semibold text-white' : 'text-ink-700 hover:bg-ink-100',
                  )}
                >
                  <span className={cn('text-xs font-semibold', on ? 'text-white/90' : 'text-ink-500')}>{index + 1}</span>
                  {tab.label}
                </Link>
              </li>
            )
          })}
        </ol>
      </nav>
    )
  }
  return (
    <nav aria-label={`${section.label} sections`} className="-mt-1 mb-5 overflow-x-auto">
      <ul className="flex min-w-max gap-1 border-b border-ink-200">
        {section.tabs.map((tab) => {
          const on = tab === current
          return (
            <li key={tab.to} className="flex items-center">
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

/** The tab the page is on: the longest match, so /attendance/register lights Register, not Attendance. */
function useCurrentTab() {
  const section = useContext(SectionTabsContext)
  const { pathname } = useLocation()
  return section?.tabs
    .filter((tab) => pathname === tab.to || pathname.startsWith(tab.to + '/'))
    .sort((a, b) => b.to.length - a.to.length)[0]
}

/** "Next: Campuses →" at the foot of a page whose tabs are steps in order (owner, 2026-12-07). */
export function SectionNext() {
  const section = useContext(SectionTabsContext)
  const current = useCurrentTab()
  if (!section?.ordered || !current) return null
  const next = section.tabs[section.tabs.indexOf(current) + 1]
  if (!next) return null
  return (
    <div className="mt-8 flex justify-end">
      <Link to={next.to}
        className="inline-flex min-h-10 items-center gap-2 rounded-lg px-4 text-sm font-medium text-brand-700 ring-1 ring-brand-200 hover:bg-brand-50">
        Next: {next.label}
        <ArrowRight className="size-4" aria-hidden="true" />
      </Link>
    </div>
  )
}
