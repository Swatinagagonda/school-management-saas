import { render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { RouterProvider, createMemoryRouter } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import type { AuthenticatedUser } from '@/api/types'
import { SwitchAccountDialog } from './SwitchAccountDialog'
import { recentAccounts, rememberAccount } from './recentAccounts'
import { LoginPage } from './LoginPage'

const auth = vi.hoisted(() => ({ signOut: vi.fn(), signIn: vi.fn(), user: null as unknown }))
vi.mock('@/features/auth/AuthProvider', () => ({
  useAuth: () => ({ user: auth.user, signOut: auth.signOut, signIn: auth.signIn }),
}))

function person(over: Partial<AuthenticatedUser>): AuthenticatedUser {
  return {
    id: 'u', email: 'x@school.test', firstName: 'X', lastName: 'Y', fullName: 'X Y', roles: [], permissions: [],
    platformUser: false, mustChangePassword: false, ...over,
  }
}

const PRINCIPAL = person({ email: 'usha@school.test', fullName: 'Usha Menon', roles: ['PRINCIPAL'], permissions: ['student:read'] })
const ADMIN = person({ email: 'swati@school.test', fullName: 'Swati Kushnoore', roles: ['SCHOOL_ADMIN'], permissions: ['student:read'] })
const PARENT = person({ email: 'anjali@home.test', fullName: 'Anjali Sharma', roles: ['PARENT'], permissions: ['portal:parent', 'portal:fees'] })

function renderDialog() {
  const router = createMemoryRouter(
    [
      { path: '/', element: <SwitchAccountDialog onClose={() => {}} /> },
      { path: '/login', element: <p>Staff sign-in</p> },
      { path: '/portal/login', element: <p>Portal sign-in</p> },
    ],
    { initialEntries: ['/'] },
  )
  render(<RouterProvider router={router} />)
  return router
}

beforeEach(() => {
  vi.clearAllMocks()
  window.localStorage.clear()
  auth.signOut.mockResolvedValue(undefined)
})

describe('Switch account', () => {
  it('remembers the accounts used here, newest first, by name and role only', () => {
    rememberAccount(PARENT)
    rememberAccount(PRINCIPAL)
    rememberAccount(PARENT)
    const accounts = recentAccounts()
    expect(accounts.map((a) => a.email)).toEqual(['anjali@home.test', 'usha@school.test'])
    expect(accounts[1]).toMatchObject({ name: 'Usha Menon', role: 'Principal', door: '/login?as=staff' })
    expect(accounts[0]!.door).toBe('/portal/login?as=parent')
    expect(window.localStorage.getItem('recent-accounts')).not.toMatch(/password|token/i)
  })

  it('lists the other accounts; choosing one signs out and opens its sign-in with the email filled in', async () => {
    const user = userEvent.setup()
    rememberAccount(PRINCIPAL)
    rememberAccount(ADMIN)
    auth.user = ADMIN
    const router = renderDialog()

    const list = screen.getByRole('list', { name: 'Accounts used on this device' })
    // Not the one already signed in.
    expect(within(list).queryByText('Swati Kushnoore')).not.toBeInTheDocument()
    await user.click(within(list).getByRole('button', { name: /Usha Menon/ }))

    expect(auth.signOut).toHaveBeenCalled()
    await waitFor(() => expect(router.state.location.pathname).toBe('/login'))
    expect(router.state.location.search).toBe('?as=staff&email=usha%40school.test')
  })

  it('"Use another account" opens an empty sign-in; the list can be forgotten', async () => {
    const user = userEvent.setup()
    rememberAccount(PRINCIPAL)
    auth.user = ADMIN
    const router = renderDialog()

    await user.click(screen.getByRole('button', { name: 'Forget these accounts' }))
    expect(recentAccounts()).toEqual([])
    expect(screen.getByText(/No other account has been used on this device yet/)).toBeInTheDocument()

    await user.click(screen.getByRole('button', { name: 'Use another account' }))
    await waitFor(() => expect(router.state.location.pathname).toBe('/login'))
    expect(router.state.location.search).toBe('')
  })

  it('the sign-in page fills in the email from the link and waits for the password', () => {
    const router = createMemoryRouter([{ path: '/login', element: <LoginPage /> }], {
      initialEntries: ['/login?as=staff&email=usha%40school.test'],
    })
    render(<RouterProvider router={router} />)
    expect(screen.getByLabelText('Email')).toHaveValue('usha@school.test')
    expect(screen.getByLabelText('Password')).toHaveFocus()
  })
})
