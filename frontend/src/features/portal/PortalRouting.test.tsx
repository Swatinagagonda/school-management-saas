import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen, waitFor, within } from '@testing-library/react'
import { createMemoryRouter, RouterProvider } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import * as portalApi from '@/api/endpoints/portal'
import type { AuthenticatedUser } from '@/api/types'
import { ProtectedRoute } from '@/features/auth/ProtectedRoute'
import { parentUser, renderPortal, studentUser, teacherUser, user } from './testing'

const auth = vi.hoisted(() => ({ current: null as AuthenticatedUser | null }))

vi.mock('@/features/auth/AuthProvider', () => ({
  useAuth: () => ({
    user: auth.current,
    isInitialising: false,
    isAuthenticated: auth.current !== null,
    signIn: async () => {},
    signOut: async () => {},
    can: (permission: string) => auth.current?.permissions.includes(permission) ?? false,
    hasRole: (role: string) => auth.current?.roles.includes(role) ?? false,
  }),
}))

vi.mock('@/api/endpoints/portal', async (importOriginal) => ({
  ...(await importOriginal<typeof import('@/api/endpoints/portal')>()),
  fetchPortalDashboard: vi.fn(),
  fetchProfile: vi.fn(),
}))

vi.mock('@/api/endpoints/notifications', () => ({
  fetchUnreadCount: vi.fn().mockResolvedValue({ unread: 0 }),
}))

const api = vi.mocked(portalApi)

beforeEach(() => {
  vi.clearAllMocks()
  api.fetchPortalDashboard.mockResolvedValue({ viewer: 'PARENT', notices: 0, children: [] })
})

describe('Getting into the portal', () => {
  it('sends a signed-out visitor to the portal door, not the staff one', async () => {
    auth.current = null
    renderPortal('/portal')
    expect(await screen.findByText('Portal login page at /portal/login')).toBeInTheDocument()
  })

  it('does not loop when the portal door itself is reached signed out', async () => {
    auth.current = null
    renderPortal('/portal/login')
    expect(await screen.findByText('Portal login page at /portal/login')).toBeInTheDocument()
  })

  it('sends an account with a temporary password to change it first', async () => {
    auth.current = user({ mustChangePassword: true })
    renderPortal('/portal/children')
    expect(await screen.findByText('Change password at /change-password')).toBeInTheDocument()
    expect(api.fetchPortalDashboard).not.toHaveBeenCalled()
  })

  it('keeps staff without a portal permission out, back on the staff side', async () => {
    auth.current = teacherUser()
    renderPortal('/portal')
    expect(await screen.findByText('Staff home at /')).toBeInTheDocument()
  })

  it('shows a not-found page inside the portal for an unknown address', async () => {
    auth.current = parentUser()
    renderPortal('/portal/no-such-page')
    expect(await screen.findByRole('heading', { name: 'Page not found' })).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Go to the home page' })).toHaveAttribute('href', '/portal')
    expect(screen.getAllByRole('navigation', { name: 'Portal' }).length).toBeGreaterThan(0)
  })

  it("gives a parent one row: the chosen child's pages, then Notices and My alerts", async () => {
    auth.current = parentUser()
    api.fetchPortalDashboard.mockResolvedValue({
      viewer: 'PARENT', notices: 0,
      children: [{ id: 'c1', fullName: 'Asha Khan', className: 'Grade 5', sectionName: 'A', attendancePercentage: null,
        belowMinimum: false, publishedResults: 0, balanceDue: '0.00' }],
    })
    renderPortal('/portal')
    const [nav] = await screen.findAllByRole('navigation', { name: 'Portal' })
    if (!nav) throw new Error('portal navigation rendered')
    await within(nav).findByRole('link', { name: 'Attendance' })
    const labels = within(nav).getAllByRole('link').map((link) => link.textContent?.trim())
    expect(labels).toEqual(['Home', 'Attendance', 'Results', 'Progress', 'Timetable', 'Homework', 'Profile', 'Leave', 'Bus', 'Fees', 'Payments', 'Notices', 'My alerts'])
    expect(within(nav).getByRole('link', { name: 'Leave' })).toHaveAttribute('href', '/portal/children/c1/leave')
    // The child's bus (owner, 2026-12-24, step T3): parents only.
    expect(within(nav).getByRole('link', { name: 'Bus' })).toHaveAttribute('href', '/portal/children/c1/bus')
  })

  it('sends a parent away from the student-only pages', async () => {
    auth.current = parentUser()
    const router = renderPortal('/portal/me/attendance')
    await waitFor(() => expect(router.state.location.pathname).toBe('/portal'))
    expect(api.fetchProfile).not.toHaveBeenCalled()
  })
})

describe('Crossing between staff and portal (D2)', () => {
  it('offers a teacher-parent a way back to the staff screens', async () => {
    auth.current = user({ roles: ['TEACHER', 'PARENT'], permissions: ['student:read', 'portal:parent', 'portal:fees'] })
    renderPortal('/portal')
    expect(await screen.findByRole('link', { name: 'Staff view' })).toHaveAttribute('href', '/')
  })

  it('offers a parent-only account no staff link', async () => {
    auth.current = parentUser()
    renderPortal('/portal')
    await screen.findByRole('heading', { name: /Welcome/ })
    expect(screen.queryByRole('link', { name: 'Staff view' })).not.toBeInTheDocument()
  })
})

describe('The staff area', () => {
  function renderStaffArea() {
    const router = createMemoryRouter(
      [
        { path: '/', element: <ProtectedRoute staffArea><p>Staff dashboard</p></ProtectedRoute> },
        { path: '/portal', element: <p>Portal home</p> },
      ],
      { initialEntries: ['/'] },
    )
    render(
      <QueryClientProvider client={new QueryClient()}>
        <RouterProvider router={router} />
      </QueryClientProvider>,
    )
  }

  it('sends a parent who signs in to the portal', async () => {
    auth.current = parentUser()
    renderStaffArea()
    expect(await screen.findByText('Portal home')).toBeInTheDocument()
  })

  it('sends a student who signs in to the portal', async () => {
    auth.current = studentUser()
    renderStaffArea()
    expect(await screen.findByText('Portal home')).toBeInTheDocument()
  })

  it('leaves staff, including a teacher-parent, on the staff screens', async () => {
    auth.current = user({ roles: ['TEACHER', 'PARENT'], permissions: ['student:read', 'portal:parent'] })
    renderStaffArea()
    expect(await screen.findByText('Staff dashboard')).toBeInTheDocument()
  })
})
