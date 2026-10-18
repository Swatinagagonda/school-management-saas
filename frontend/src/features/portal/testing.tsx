import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { configure, render } from '@testing-library/react'
import { createMemoryRouter, RouterProvider } from 'react-router-dom'
import { ApiError } from '@/api/client'
import type { ApiErrorCode, AuthenticatedUser } from '@/api/types'
import { portalRoute } from './routes'
import { Where } from './Where.testing'

/**
 * Test harness for the portal: the real route tree, a memory router and a
 * fresh query cache per render. The portal API module and useAuth are mocked
 * by each test file, so these tests exercise the routing, guards and screens
 * exactly as shipped without a backend.
 */

// Portal pages are lazy routes: the first render of each one waits for its
// module, which on a cold test run can take longer than the 1s default.
configure({ asyncUtilTimeout: 5000 })

export function user(overrides: Partial<AuthenticatedUser> = {}): AuthenticatedUser {
  return {
    id: 'u-1',
    email: 'someone@school.test',
    firstName: 'Amina',
    lastName: 'Khan',
    fullName: 'Amina Khan',
    roles: ['PARENT'],
    permissions: ['portal:parent', 'portal:fees'],
    schoolId: 's-1',
    schoolName: 'Green Valley School',
    platformUser: false,
    mustChangePassword: false,
    ...overrides,
  }
}

export const parentUser = () => user()
export const feelessParentUser = () => user({ permissions: ['portal:parent'] })
export const studentUser = () =>
  user({ firstName: 'Ayesha', fullName: 'Ayesha Khan', roles: ['STUDENT'], permissions: ['portal:student'] })
export const teacherUser = () => user({ roles: ['TEACHER'], permissions: ['student:read', 'attendance:mark'] })

/** A stand-in for useAuth, built from a user (or signed out). */
export function authFor(current: AuthenticatedUser | null) {
  return {
    user: current,
    isInitialising: false,
    isAuthenticated: current !== null,
    signIn: async () => {},
    signOut: async () => {},
    can: (permission: string) => current?.permissions.includes(permission) ?? false,
    hasRole: (role: string) => current?.roles.includes(role) ?? false,
  }
}

export function apiError(status: number, code: ApiErrorCode, message = 'Server said no'): ApiError {
  return new ApiError(status, code, message)
}

export function renderPortal(path: string) {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  const router = createMemoryRouter(
    [
      portalRoute,
      { path: '/', element: <Where label="Staff home" /> },
      { path: '/login', element: <Where label="Login page" /> },
      // Public, exactly as in the real route table: without it the portal
      // tree would swallow /portal/login and the guard would loop.
      { path: '/portal/login', element: <Where label="Portal login page" /> },
      { path: '/change-password', element: <Where label="Change password" /> },
    ],
    { initialEntries: [path] },
  )
  render(
    <QueryClientProvider client={client}>
      <RouterProvider router={router} />
    </QueryClientProvider>,
  )
  return router
}
