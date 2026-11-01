import { render, screen, within } from '@testing-library/react'
import { MemoryRouter } from 'react-router-dom'
import { describe, expect, it } from 'vitest'
import { NAV_GROUPS, visibleTabs } from './navigation'
import { PageContainer } from './PageHeader'
import { SectionTabsContext } from './sectionTabsContext'

const feeRecords = NAV_GROUPS.flatMap((g) => g.items).find((i) => i.label === 'Fee records')!

function renderAt(path: string, permissions: string[]) {
  const tabs = visibleTabs(feeRecords, (p) => permissions.includes(p))
  return render(
    <MemoryRouter initialEntries={[path]}>
      <SectionTabsContext.Provider value={{ label: 'Fee records', tabs }}>
        <PageContainer><p>The page</p></PageContainer>
      </SectionTabsContext.Provider>
    </MemoryRouter>,
  )
}

describe('The tabs above a screen', () => {
  it('lists the screens sharing the menu link that the caller may open, at their own addresses; the open one marked', () => {
    renderAt('/fees/receipts', ['invoice:read', 'report:financial'])
    const row = screen.getByRole('navigation', { name: 'Fee records sections' })
    const links = within(row).getAllByRole('link')
    expect(links.map((l) => [l.textContent, l.getAttribute('href')])).toEqual([
      ['Fee bills', '/fees/invoices'], ['Receipts', '/fees/receipts'],
      ['Daily collection', '/fees/daily'], ['Fees overdue', '/fees/defaulters'],
    ])
    expect(within(row).getByRole('link', { name: 'Receipts' })).toHaveAttribute('aria-current', 'page')
    expect(within(row).getByRole('link', { name: 'Fee bills' })).not.toHaveAttribute('aria-current')
    expect(screen.getByText('The page')).toBeInTheDocument()
  })

  it('leaves out a tab the caller may not open', () => {
    renderAt('/fees/invoices', ['invoice:read'])
    expect(screen.queryByRole('link', { name: 'Fees overdue' })).not.toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Fee bills' })).toHaveAttribute('aria-current', 'page')
  })

  it('a record under a tab keeps that tab marked', () => {
    renderAt('/fees/invoices/abc', ['invoice:read'])
    expect(screen.getByRole('link', { name: 'Fee bills' })).toHaveAttribute('aria-current', 'page')
  })

  it('no row at all for a screen on its own, or when only one tab is left', () => {
    renderAt('/fees/defaulters', ['report:financial'])
    expect(screen.queryByRole('navigation')).not.toBeInTheDocument()
    render(<MemoryRouter><PageContainer><p>Alone</p></PageContainer></MemoryRouter>)
    expect(screen.getAllByRole('paragraph').length).toBeGreaterThan(0)
  })
})
