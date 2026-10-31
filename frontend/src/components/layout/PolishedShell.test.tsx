import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { PageHeader } from './PageHeader'
import { visibleGroups } from './navigation'
import { pageIdentity } from './pageIdentity'
import { SectionTabsContext } from './sectionTabsContext'
import { Sidebar } from './Sidebar'

const auth = vi.hoisted(() => ({ permissions: [] as string[] }))

vi.mock('@/features/auth/AuthProvider', () => ({
  useAuth: () => ({
    user: { schoolName: 'Green Valley', permissions: auth.permissions },
    can: (permission: string) => auth.permissions.includes(permission),
  }),
}))

beforeEach(() => {
  auth.permissions = ['student:read', 'staff:read', 'invoice:read', 'fee:collect', 'report:financial', 'school:read']
  window.localStorage.clear()
})

function renderSidebar(path: string) {
  const view = render(
    <QueryClientProvider client={new QueryClient()}>
      <MemoryRouter initialEntries={[path]}>
        <Sidebar />
      </MemoryRouter>
    </QueryClientProvider>,
  )
  return { nav: within(screen.getByRole('navigation', { name: 'Main' })), view }
}

describe('Menu groups fold', () => {
  beforeEach(() => {
    // An office admin's menu: still long enough to fold (18 links), though Step A shortened it from 37.
    auth.permissions = ['student:read', 'enquiry:read', 'staff:read', 'staff_attendance:read', 'academics:read',
      'attendance:read', 'attendance:mark', 'result:read', 'timetable:read', 'invoice:read', 'fee:collect',
      'report:financial', 'school:read', 'payroll:read', 'notice:read', 'messaging:manage']
  })

  it('shows every group by name, but only the current page\'s group open', () => {
    const { nav } = renderSidebar('/fees/invoices')
    // Every group is named, so Fees, Administration and the rest are on screen without scrolling.
    for (const group of ['Students', 'Fees', 'Administration']) {
      expect(nav.getByText(group)).toBeInTheDocument()
    }
    // Invoices is a tab of Fee records: the menu link it sits under is the lit one.
    expect(nav.getByRole('link', { name: 'Fee records' })).toHaveAttribute('aria-current', 'page')
    expect(nav.queryByRole('link', { name: 'Students' })).not.toBeInTheDocument()
    expect(nav.getByRole('button', { name: 'Students' })).toHaveAttribute('aria-expanded', 'false')
    // The current page's group cannot be folded away.
    expect(nav.getByRole('button', { name: 'Fees' })).toBeDisabled()
  })

  it('opens a group on click, and remembers it on this device', async () => {
    const user = userEvent.setup()
    const { nav, view } = renderSidebar('/')
    await user.click(nav.getByRole('button', { name: 'Students' }))
    expect(nav.getByRole('button', { name: 'Students' })).toHaveAttribute('aria-expanded', 'true')
    expect(nav.getByRole('link', { name: 'Students' })).toBeInTheDocument()

    view.unmount()
    const again = renderSidebar('/').nav
    expect(again.getByRole('link', { name: 'Students' })).toBeInTheDocument()

    await user.click(again.getByRole('button', { name: 'Students' }))
    expect(again.queryByRole('link', { name: 'Students' })).not.toBeInTheDocument()
  })

  it("a short menu, such as a gatekeeper's, is never folded: their screens stay one tap away", () => {
    auth.permissions = ['staff_attendance:mark', 'staff_attendance:read']
    const { nav } = renderSidebar('/')
    // Staff attendance, with Scan attendance as its tab.
    expect(nav.getByRole('link', { name: 'Staff attendance' })).toHaveAttribute('href', '/staff/attendance')
    expect(nav.queryByRole('button', { name: 'Staff' })).not.toBeInTheDocument()
  })

  it('a gatekeeper who may only scan: the menu link opens the scanner', () => {
    auth.permissions = ['staff_attendance:mark']
    const { nav } = renderSidebar('/')
    expect(nav.getByRole('link', { name: 'Staff attendance' })).toHaveAttribute('href', '/scan')
  })

  it("marks each group with its own icon in the group's colour, where a dot used to be", () => {
    const { nav } = renderSidebar('/')
    const expected: Record<string, [icon: string, colour: string]> = {
      Home: ['lucide-gauge', 'text-brand-400'],
      Students: ['lucide-graduation-cap', 'text-violet-400'],
      Staff: ['lucide-users-round', 'text-teal-400'],
      Fees: ['lucide-indian-rupee', 'text-success-500'],
      Administration: ['lucide-settings', 'text-ink-300'],
    }
    for (const [group, [icon, colour]] of Object.entries(expected)) {
      const heading = nav.getAllByText(group)[0]!.parentElement!
      const glyph = heading.querySelector('svg[data-group-icon]')!
      expect(glyph, group).toHaveClass(icon, colour)
      // Decoration only: the heading's name is still just the group's name.
      expect(glyph).toHaveAttribute('aria-hidden', 'true')
      expect(heading.querySelector('.rounded-full')).toBeNull()
    }
    expect(nav.getByRole('button', { name: 'Students' })).toBeInTheDocument()
  })

  it('My leave is only for a login linked to a staff record', () => {
    expect(visibleGroups(() => true, true).flatMap((g) => g.items).map((i) => i.label)).toContain('My leave')
    expect(visibleGroups(() => true, false).flatMap((g) => g.items).map((i) => i.label)).not.toContain('My leave')
  })

  it('a short menu, which is never folded, has the icons too', () => {
    auth.permissions = ['staff_attendance:mark', 'staff_attendance:read']
    const { nav } = renderSidebar('/')
    expect(nav.getByText('Staff').querySelector('svg[data-group-icon]')).toHaveClass('lucide-users-round', 'text-teal-400')
  })

  it('a group of one link is never folded: Reports and Settings are one tap away; so is Home', () => {
    const { nav, view } = renderSidebar('/')
    for (const group of ['Reports', 'Administration', 'Home']) {
      expect(nav.queryByRole('button', { name: group })).not.toBeInTheDocument()
    }
    expect(nav.getByRole('link', { name: 'Reports' })).toHaveAttribute('href', '/reports')
    expect(nav.getByRole('link', { name: 'Settings' })).toHaveAttribute('href', '/settings/school')
    expect(nav.getByRole('link', { name: 'Dashboard' })).toBeInTheDocument()

    view.unmount()
    // Finance overview is a tab of Reports: Reports is lit there.
    const onOverview = renderSidebar('/finance').nav
    expect(onOverview.getByRole('link', { name: 'Reports' })).toHaveAttribute('aria-current', 'page')
  })

  it('still works when the browser will not store anything', async () => {
    const setItem = vi.spyOn(Storage.prototype, 'setItem').mockImplementation(() => {
      throw new Error('blocked')
    })
    const user = userEvent.setup()
    const { nav } = renderSidebar('/')
    await user.click(nav.getByRole('button', { name: 'Fees' }))
    expect(nav.getByRole('link', { name: 'Fee records' })).toBeInTheDocument()
    setItem.mockRestore()
  })
})

describe('Page header colours', () => {
  it('takes each page\'s menu icon and group colour from its address', () => {
    expect(pageIdentity('/fees/invoices')).toMatchObject({ group: 'Fees' })
    expect(pageIdentity('/fees/invoices')!.tone.tile).toContain('bg-success-600')
    expect(pageIdentity('/students/abc')).toMatchObject({ group: 'Students' })
    expect(pageIdentity('/students/abc')!.tone.tile).toContain('bg-violet-600')
    expect(pageIdentity('/staff/abc')).toMatchObject({ group: 'Staff' })
    expect(pageIdentity('/staff/abc')!.tone.tile).toContain('bg-teal-600')
    // A tab keeps its own icon: Period timings, under Timetable in Academics.
    expect(pageIdentity('/timetable/periods')).toMatchObject({ group: 'Academics' })
    expect(pageIdentity('/timetable/periods')!.tone.tile).toContain('bg-brand-600')
    // The portal's own pages: Leave is its own, not Home.
    expect(pageIdentity('/portal/leave')).toMatchObject({ group: 'Leave' })
    expect(pageIdentity('/settings/school')!.tone.tile).toContain('bg-ink-700')
    expect(pageIdentity('/portal/children/x/invoices')).toMatchObject({ group: 'Children' })
  })

  it('no coloured box any more: the coloured icon beside the title is the group\'s accent', () => {
    render(
      <MemoryRouter initialEntries={['/students']}>
        <PageHeader title="Students" description="Everyone on roll." />
      </MemoryRouter>,
    )
    const title = screen.getByRole('heading', { level: 1, name: 'Students' })
    expect(title.closest('.rounded-2xl')).toBeNull()
    expect(document.querySelector('.bg-violet-600')).not.toBeNull()
    // A page with no tabs names its group above the title, at every width.
    expect(screen.getByText('Students', { selector: 'p' })).not.toHaveClass('lg:hidden')
  })

  it('on a tab, the line above the title says the group and the menu link; hidden on a laptop, where the tabs show it', () => {
    const feeRecords = visibleGroups(() => true).flatMap((g) => g.items).find((i) => i.label === 'Fee records')!
    render(
      <MemoryRouter initialEntries={['/fees/invoices']}>
        <SectionTabsContext.Provider value={{ label: 'Fee records', tabs: feeRecords.tabs! }}>
          <PageHeader title="Invoices" description="What was billed." />
        </SectionTabsContext.Provider>
      </MemoryRouter>,
    )
    expect(screen.getByText('Fees · Fee records')).toHaveClass('lg:hidden')
    expect(document.querySelector('.bg-success-600')).not.toBeNull()
  })

  it('a link with only one tab left keeps the line on every width, as there is no tab row', () => {
    render(
      <MemoryRouter initialEntries={['/settings/school']}>
        <SectionTabsContext.Provider value={{ label: 'Settings', tabs: [] }}>
          <PageHeader title="School profile" />
        </SectionTabsContext.Provider>
      </MemoryRouter>,
    )
    expect(screen.getByText('Administration · Settings')).not.toHaveClass('lg:hidden')
  })
})
