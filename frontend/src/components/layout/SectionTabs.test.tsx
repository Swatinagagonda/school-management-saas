import { render, screen } from '@testing-library/react'
import { School, Building2, FileCheck2 } from 'lucide-react'
import { MemoryRouter } from 'react-router-dom'
import { describe, expect, it } from 'vitest'
import { NAV_GROUPS } from './navigation'
import { SectionNext, SectionTabs } from './SectionTabs'
import { SectionTabsContext, type SectionTabsValue } from './sectionTabsContext'

const TABS = [
  { label: 'School profile', to: '/settings/school', icon: School },
  { label: 'Campuses', to: '/settings/campuses', icon: Building2 },
  { label: 'Documents', to: '/settings/documents', icon: FileCheck2 },
]

function renderAt(path: string, value: SectionTabsValue) {
  const { container } = render(
    <MemoryRouter initialEntries={[path]}>
      <SectionTabsContext.Provider value={value}>
        <SectionTabs />
        <SectionNext />
      </SectionTabsContext.Provider>
    </MemoryRouter>,
  )
  return container
}

/* Settings are steps in order (owner, 2026-12-07): drawn as a flow, with "Next". */
describe('Steps in order', () => {
  it('Settings is marked as steps in order', () => {
    const settings = NAV_GROUPS.flatMap((g) => g.items).find((i) => i.label === 'Settings')!
    expect(settings.ordered).toBe(true)
  })

  it('drawn as a simple flow: numbered steps with arrows, the current one marked, Next at the foot', () => {
    const container = renderAt('/settings/campuses', { label: 'Settings', tabs: TABS, ordered: true })
    const flow = screen.getByRole('navigation', { name: 'Settings steps' })
    expect(flow).toHaveTextContent('1School profile2Campuses3Documents')
    expect(screen.getByRole('link', { name: /^2\s*Campuses$/ })).toHaveAttribute('aria-current', 'step')
    expect(container.querySelectorAll('nav li svg.lucide-arrow-right')).toHaveLength(2)
    expect(screen.getByRole('link', { name: /Next: Documents/ })).toHaveAttribute('href', '/settings/documents')
  })

  it('no Next on the last step', () => {
    renderAt('/settings/documents', { label: 'Settings', tabs: TABS, ordered: true })
    expect(screen.queryByRole('link', { name: /Next:/ })).not.toBeInTheDocument()
  })

  it('other tab rows stay as they were: plain tabs, no Next', () => {
    renderAt('/settings/school', { label: 'Fee records', tabs: TABS })
    expect(screen.getByRole('navigation', { name: 'Fee records sections' })).toBeInTheDocument()
    expect(screen.queryByRole('link', { name: /Next:/ })).not.toBeInTheDocument()
  })
})
