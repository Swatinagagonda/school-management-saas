import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { PageHeader } from './PageHeader'
import { visibleGroups } from './navigation'
import { pageIdentity } from './pageIdentity'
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
    // An office admin's long menu.
    auth.permissions = ['student:read', 'staff:read', 'staff_attendance:read', 'academics:read', 'attendance:read',
      'invoice:read', 'fee:collect', 'report:financial', 'school:read', 'payroll:read']
  })

  it('shows every group by name, but only the current page\'s group open', () => {
    const { nav } = renderSidebar('/fees/invoices')
    // Every group is named, so Finance, Administration and the rest are on screen without scrolling.
    for (const group of ['People', 'Finance', 'Administration']) {
      expect(nav.getByText(group)).toBeInTheDocument()
    }
    expect(nav.getByRole('link', { name: 'Invoices' })).toHaveAttribute('aria-current', 'page')
    expect(nav.queryByRole('link', { name: 'Students' })).not.toBeInTheDocument()
    expect(nav.getByRole('button', { name: 'People' })).toHaveAttribute('aria-expanded', 'false')
    // The current page's group cannot be folded away.
    expect(nav.getByRole('button', { name: 'Finance' })).toBeDisabled()
  })

  it('opens a group on click, and remembers it on this device', async () => {
    const user = userEvent.setup()
    const { nav, view } = renderSidebar('/')
    await user.click(nav.getByRole('button', { name: 'People' }))
    expect(nav.getByRole('button', { name: 'People' })).toHaveAttribute('aria-expanded', 'true')
    expect(nav.getByRole('link', { name: 'Students' })).toBeInTheDocument()

    view.unmount()
    const again = renderSidebar('/').nav
    expect(again.getByRole('link', { name: 'Students' })).toBeInTheDocument()

    await user.click(again.getByRole('button', { name: 'People' }))
    expect(again.queryByRole('link', { name: 'Students' })).not.toBeInTheDocument()
  })

  it("a short menu, such as a gatekeeper's, is never folded: their screens stay one tap away", () => {
    auth.permissions = ['staff_attendance:mark', 'staff_attendance:read']
    const { nav } = renderSidebar('/')
    expect(nav.getByRole('link', { name: 'Scan attendance' })).toBeInTheDocument()
    expect(nav.queryByRole('button', { name: 'People' })).not.toBeInTheDocument()
  })

  it("marks each group with its own icon in the group's colour, where a dot used to be", () => {
    const { nav } = renderSidebar('/')
    const expected: Record<string, [icon: string, colour: string]> = {
      Overview: ['lucide-gauge', 'text-brand-400'],
      People: ['lucide-users-round', 'text-violet-400'],
      Finance: ['lucide-indian-rupee', 'text-success-500'],
      Administration: ['lucide-settings', 'text-ink-300'],
    }
    for (const [group, [icon, colour]] of Object.entries(expected)) {
      const heading = nav.getByText(group).parentElement!
      const glyph = heading.querySelector('svg[data-group-icon]')!
      expect(glyph, group).toHaveClass(icon, colour)
      // Decoration only: the heading's name is still just the group's name.
      expect(glyph).toHaveAttribute('aria-hidden', 'true')
      expect(heading.querySelector('.rounded-full')).toBeNull()
    }
    expect(nav.getByRole('button', { name: 'People' })).toBeInTheDocument()
  })

  it('My leave is only for a login linked to a staff record', () => {
    expect(visibleGroups(() => true, true).flatMap((g) => g.items).map((i) => i.label)).toContain('My leave')
    expect(visibleGroups(() => true, false).flatMap((g) => g.items).map((i) => i.label)).not.toContain('My leave')
  })

  it('a short menu, which is never folded, has the icons too', () => {
    auth.permissions = ['staff_attendance:mark', 'staff_attendance:read']
    const { nav } = renderSidebar('/')
    expect(nav.getByText('People').querySelector('svg[data-group-icon]')).toHaveClass('lucide-users-round', 'text-violet-400')
  })

  it('folds Reports too, though it holds one page, and keeps it open on a report', async () => {
    const user = userEvent.setup()
    const { nav, view } = renderSidebar('/')
    expect(nav.getByRole('button', { name: 'Reports' })).toHaveAttribute('aria-expanded', 'false')
    expect(nav.queryByRole('link', { name: 'Report hub' })).not.toBeInTheDocument()
    await user.click(nav.getByRole('button', { name: 'Reports' }))
    expect(nav.getByRole('link', { name: 'Report hub' })).toBeInTheDocument()
    // The home page is never folded away.
    expect(nav.queryByRole('button', { name: 'Overview' })).not.toBeInTheDocument()
    expect(nav.getByRole('link', { name: 'Dashboard' })).toBeInTheDocument()

    view.unmount()
    window.localStorage.clear()
    const onReport = renderSidebar('/reports').nav
    expect(onReport.getByRole('button', { name: 'Reports' })).toBeDisabled()
    expect(onReport.getByRole('link', { name: 'Report hub' })).toHaveAttribute('aria-current', 'page')
  })

  it('still works when the browser will not store anything', async () => {
    const setItem = vi.spyOn(Storage.prototype, 'setItem').mockImplementation(() => {
      throw new Error('blocked')
    })
    const user = userEvent.setup()
    const { nav } = renderSidebar('/')
    await user.click(nav.getByRole('button', { name: 'Finance' }))
    expect(nav.getByRole('link', { name: 'Invoices' })).toBeInTheDocument()
    setItem.mockRestore()
  })
})

describe('Page header colours', () => {
  it('takes each page\'s menu icon and group colour from its address', () => {
    expect(pageIdentity('/fees/invoices')).toMatchObject({ group: 'Finance' })
    expect(pageIdentity('/fees/invoices')!.tone.tile).toContain('bg-success-600')
    expect(pageIdentity('/staff/abc')).toMatchObject({ group: 'People' })
    expect(pageIdentity('/staff/abc')!.tone.tile).toContain('bg-violet-600')
    expect(pageIdentity('/timetable/periods')!.tone.tile).toContain('bg-teal-600')
    // The portal's own pages: Leave is its own, not Home.
    expect(pageIdentity('/portal/leave')).toMatchObject({ group: 'Leave' })
    expect(pageIdentity('/settings/school')!.tone.tile).toContain('bg-ink-700')
    expect(pageIdentity('/portal/children/x/invoices')).toMatchObject({ group: 'Children' })
  })

  it('shows the group name above the title, in a band of the group\'s colour', () => {
    render(
      <MemoryRouter initialEntries={['/fees/invoices']}>
        <PageHeader title="Invoices" description="What was billed." />
      </MemoryRouter>,
    )
    const title = screen.getByRole('heading', { level: 1, name: 'Invoices' })
    expect(screen.getByText('Finance')).toBeInTheDocument()
    expect(title.closest('.rounded-2xl')).toHaveClass('from-success-50')
  })
})
