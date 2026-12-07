import { render, screen } from '@testing-library/react'
import { isValidElement, type ReactElement } from 'react'
import { MemoryRouter } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { ROLE_PERMISSIONS } from '@/test/rolePermissions'
import { NAV_GROUPS, visibleTabs } from './navigation'
import { RoleOnly } from './RoleOnly'

const who = vi.hoisted(() => ({ permissions: [] as string[], roles: [] as string[] }))
vi.mock('@/features/auth/AuthProvider', () => ({
  useAuth: () => ({ can: (p: string) => who.permissions.includes(p), hasRole: (r: string) => who.roles.includes(r) }),
}))

beforeEach(() => {
  who.permissions = []
  who.roles = []
})

/** A page that would ask the server for its data the moment it shows. */
const askServer = vi.fn()
function PageThatLoads() {
  askServer()
  return <h1>The real page</h1>
}

/**
 * "This page is not part of your role" (owner, 2026-11-19). For looks only: the server still refuses.
 * The nine pages a Principal or Teacher could reach by typing the address, with the menu's permission.
 */
const GUARDED: [path: string, permission: string | string[], role: 'PRINCIPAL' | 'TEACHER'][] = [
  ['homework', ['homework:read', 'homework:post'], 'PRINCIPAL'],
  ['messages', 'messaging:manage', 'PRINCIPAL'],
  ['settings/school', 'school:read', 'PRINCIPAL'],
  // ID cards became their own menu link (2026-11-30): the design moved from Settings.
  ['id-cards/design', 'id_card:design', 'PRINCIPAL'],
  ['id-cards', 'id_card:bulk', 'TEACHER'],
  // Admin access: the principal's alone (2026-11-30).
  ['admin-access', 'role:manage', 'TEACHER'],
  ['settings/campuses', 'school:read', 'PRINCIPAL'],
  ['settings/parent-alerts', 'messaging:manage', 'PRINCIPAL'],
  ['settings/online-payments', 'payment_gateway:manage', 'PRINCIPAL'],
  ['staff/attendance', 'staff_attendance:read', 'TEACHER'],
  ['payroll', 'payroll:read', 'TEACHER'],
]

function guard(permission: string | string[]) {
  return Array.isArray(permission)
    ? <RoleOnly anyPermission={permission}><PageThatLoads /></RoleOnly>
    : <RoleOnly permission={permission}><PageThatLoads /></RoleOnly>
}

describe('Not part of your role', () => {
  it.each(GUARDED)('%s: the %s-less role sees one calm line, and the page never asks the server', (_path, permission, role) => {
    askServer.mockClear()
    who.permissions = ROLE_PERMISSIONS[role]!
    render(<MemoryRouter>{guard(permission)}</MemoryRouter>)
    expect(screen.getByRole('heading', { name: 'This page is not part of your role' })).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Back to the dashboard' })).toHaveAttribute('href', '/')
    expect(screen.queryByText(/Something went wrong/)).not.toBeInTheDocument()
    expect(askServer).not.toHaveBeenCalled()
  })

  it('a role that has the page sees the page itself', () => {
    who.permissions = ROLE_PERMISSIONS.SCHOOL_ADMIN!
    render(<MemoryRouter>{guard('school:read')}</MemoryRouter>)
    expect(screen.getByRole('heading', { name: 'The real page' })).toBeInTheDocument()
  })

  it('each of the nine routes is wrapped, with the same permission as the menu', async () => {
    const { router } = await import('@/app/router')
    const routes = router.routes.flatMap((r) => [r, ...(r.children ?? [])])
    for (const [path, permission] of GUARDED) {
      const route = routes.find((r) => r.path === path)
      expect(route, path).toBeDefined()
      const element = route!.element as ReactElement<{ permission?: string; anyPermission?: string[] }>
      expect(isValidElement(element) && element.type === RoleOnly, path).toBe(true)
      if (Array.isArray(permission)) expect(element.props.anyPermission, path).toEqual(permission)
      else expect(element.props.permission, path).toBe(permission)
    }
  }, 30_000)
})

describe('The timetable tab reads "My timetable" for a teacher (2026-11-19)', () => {
  const timetable = NAV_GROUPS.flatMap((g) => g.items).find((i) => i.label === 'Timetable')!
  const labels = (role: string) => visibleTabs(timetable, (p) => ROLE_PERMISSIONS[role]!.includes(p)).map((t) => t.label)

  it('a teacher, without the staff list, sees My timetable', () => {
    expect(labels('TEACHER')).toContain('My timetable')
    expect(labels('TEACHER')).not.toContain('Teacher timetable')
  })

  it('the principal and the admin still see Teacher timetable', () => {
    expect(labels('PRINCIPAL')).toContain('Teacher timetable')
    expect(labels('SCHOOL_ADMIN')).toContain('Teacher timetable')
  })
})

/** The principal has no "My leave" (owner, 2026-12-07); every other role keeps it. */
describe("My leave is not the principal's", () => {
  const myLeave = <RoleOnly permission="leave:request" notForRole="PRINCIPAL"><PageThatLoads /></RoleOnly>

  it('the principal, typing the address, sees one calm line and the page never asks the server', () => {
    askServer.mockClear()
    who.permissions = ['leave:request', 'leave:approve']
    who.roles = ['PRINCIPAL']
    render(<MemoryRouter>{myLeave}</MemoryRouter>)
    expect(screen.getByRole('heading', { name: 'This page is not part of your role' })).toBeInTheDocument()
    expect(askServer).not.toHaveBeenCalled()
  })

  it('a teacher still opens it', () => {
    who.permissions = ROLE_PERMISSIONS.TEACHER!
    who.roles = ['TEACHER']
    render(<MemoryRouter>{myLeave}</MemoryRouter>)
    expect(screen.getByRole('heading', { name: 'The real page' })).toBeInTheDocument()
  })

  it('the route is wrapped that way', async () => {
    const { router } = await import('@/app/router')
    const route = router.routes.flatMap((r) => [r, ...(r.children ?? [])]).find((r) => r.path === 'leave/mine')!
    const element = route.element as ReactElement<{ permission?: string; notForRole?: string }>
    expect(isValidElement(element) && element.type === RoleOnly).toBe(true)
    expect(element.props.permission).toBe('leave:request')
    expect(element.props.notForRole).toBe('PRINCIPAL')
  }, 30_000)
})
