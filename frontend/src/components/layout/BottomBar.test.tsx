import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { ROLE_PERMISSIONS } from '@/test/rolePermissions'
import { BottomBar } from './BottomBar'
import { bottomTabs } from './bottomTabs'
import { visibleGroups } from './navigation'

const auth = vi.hoisted(() => ({ permissions: [] as string[] }))
vi.mock('@/features/auth/AuthProvider', () => ({
  useAuth: () => ({ user: { permissions: auth.permissions }, can: (p: string) => auth.permissions.includes(p) }),
}))
vi.mock('@/features/leave/hooks', () => ({
  usePendingLeave: (on: boolean) => ({ data: on ? [{ yours: false }, { yours: false }] : undefined }),
  usePendingStudentLeave: () => ({ data: undefined }),
}))

const can = (role: string) => (p: string) => ROLE_PERMISSIONS[role]!.includes(p)

function renderAt(path: string, role: string, onOpenMenu = vi.fn()) {
  auth.permissions = ROLE_PERMISSIONS[role]!
  render(
    <QueryClientProvider client={new QueryClient()}>
      <MemoryRouter initialEntries={[path]}>
        <BottomBar menuOpen={false} onOpenMenu={onOpenMenu} />
      </MemoryRouter>
    </QueryClientProvider>,
  )
  return within(screen.getByRole('navigation', { name: 'Quick' }))
}

beforeEach(() => vi.clearAllMocks())

describe("The phone's bottom bar", () => {
  it("gives each role the three pages agreed with the owner, beside Home and Menu", () => {
    const labels = (role: string) => bottomTabs(can(role)).map((t) => t.label)
    expect(labels('SCHOOL_ADMIN')).toEqual(['Students', 'Attendance', 'Fees'])
    expect(labels('PRINCIPAL')).toEqual(['Students', 'Attendance', 'Notices'])
    expect(labels('TEACHER')).toEqual(['Students', 'Attendance', 'Notices'])
    expect(labels('ACCOUNTANT')).toEqual(['Fees', 'Students', 'Notices'])
    expect(labels('OFFICE_CLERK')).toEqual(['Students', 'Enquiries', 'Notices'])
    // A scan-only gatekeeper has none of these pages: Home and Menu alone.
    expect(labels('GATEKEEPER')).toEqual([])
  })

  it('never offers a page the menu does not list for that role', () => {
    for (const role of Object.keys(ROLE_PERMISSIONS)) {
      const pages = visibleGroups(can(role)).flatMap((g) => g.items.flatMap((i) => i.tabs ?? [i])).map((p) => p.to)
      for (const tab of bottomTabs(can(role))) expect(pages, `${role}: ${tab.label}`).toContain(tab.to)
    }
  })

  it('lights the page you are on: Home on the dashboard, Students on a student, Fees anywhere in fees', () => {
    const bar = renderAt('/', 'SCHOOL_ADMIN')
    expect(bar.getByRole('link', { name: /^Home/ })).toHaveAttribute('aria-current', 'page')
    expect(bar.getByRole('link', { name: 'Students' })).not.toHaveAttribute('aria-current')
  })

  it('a student record lights Students, and a fee record lights Fees', () => {
    let bar = renderAt('/students/abc', 'SCHOOL_ADMIN')
    expect(bar.getByRole('link', { name: 'Students' })).toHaveAttribute('aria-current', 'page')
    document.body.innerHTML = ''
    bar = renderAt('/fees/invoices', 'SCHOOL_ADMIN')
    expect(bar.getByRole('link', { name: 'Fees' })).toHaveAttribute('aria-current', 'page')
    expect(bar.getByRole('link', { name: /^Home/ })).not.toHaveAttribute('aria-current')
  })

  it('shows on Home how many leave requests wait on the reader, and Menu opens the full menu', async () => {
    const onOpenMenu = vi.fn()
    const bar = renderAt('/students', 'PRINCIPAL', onOpenMenu)
    expect(bar.getByRole('link', { name: /^Home/ })).toHaveAccessibleName(/^Home ?, 2 waiting$/)
    expect(bar.getByTestId('bottom-count')).toHaveTextContent('2')
    await userEvent.click(bar.getByRole('button', { name: 'Menu' }))
    expect(onOpenMenu).toHaveBeenCalledTimes(1)
  })

  it('is for phones only', () => {
    expect(screen.queryByRole('navigation')).toBeNull()
    renderAt('/', 'TEACHER')
    expect(screen.getByRole('navigation', { name: 'Quick' })).toHaveClass('sm:hidden')
  })
})
