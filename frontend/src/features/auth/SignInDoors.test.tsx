import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { createMemoryRouter, RouterProvider } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { ApiError } from '@/api/client'
import { LoginPage } from './LoginPage'
import { PortalLoginPage } from './PortalLoginPage'

const signIn = vi.hoisted(() => vi.fn())

vi.mock('@/features/auth/AuthProvider', () => ({
  useAuth: () => ({ signIn, user: null }),
}))

function renderAt(path: string) {
  const router = createMemoryRouter(
    [
      { path: '/login', element: <LoginPage /> },
      { path: '/portal/login', element: <PortalLoginPage /> },
      { path: '/', element: <p>Staff workspace</p> },
      { path: '/register', element: <p>Register</p> },
      { path: '/forgot-password', element: <p>Forgot</p> },
    ],
    { initialEntries: [path] },
  )
  render(<RouterProvider router={router} />)
  return router
}

/** The family page opens on "Phone number": these tests use email and password. */
async function emailTab(path: string) {
  if (path.startsWith('/portal')) await userEvent.click(screen.getByRole('tab', { name: 'Email and password' }))
}

beforeEach(() => vi.clearAllMocks())

/**
 * Two doors, one check.
 *
 * The pages are allowed to look and read differently; what they must never do
 * is behave differently, because a difference is what tells an attacker which
 * addresses exist and what kind of account they are.
 */
describe('Separate sign-in pages', () => {
  it.each(['/login', '/portal/login'])('%s wears the landing page artwork', (path) => {
    renderAt(path)
    expect(document.querySelectorAll('[data-illustration]').length).toBeGreaterThan(0)
  })

  it('the staff door speaks to the office and points families across', () => {
    renderAt('/login')
    expect(screen.getByRole('heading', { name: 'Welcome back' })).toBeInTheDocument()
    expect(screen.getByText('Sign in to your school workspace.')).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Go to the family portal' })).toHaveAttribute(
      'href',
      '/portal/login',
    )
  })

  it('the family door speaks to parents and points staff across', () => {
    renderAt('/portal/login')
    expect(screen.getByRole('heading', { name: 'Parent & Student Portal' })).toBeInTheDocument()
    expect(
      screen.getByText('Sign in to see attendance, results, fees and school notices.'),
    ).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Go to the staff sign-in' })).toHaveAttribute(
      'href',
      '/login',
    )
    // A family is never invited to register a school.
    expect(screen.queryByRole('link', { name: /register your school/i })).not.toBeInTheDocument()
  })

  it.each([
    ['/login', 'Sign in'],
    ['/portal/login', 'Sign in to the portal'],
  ])('%s sends the same credentials through the same call', async (path, button) => {
    signIn.mockResolvedValue(undefined)
    renderAt(path)

    await emailTab(path)
    await userEvent.type(screen.getByLabelText('Email'), 'someone@example.com')
    await userEvent.type(screen.getByLabelText('Password'), 'Correct-Horse-2026')
    await userEvent.click(screen.getByRole('button', { name: button }))

    expect(signIn).toHaveBeenCalledWith('someone@example.com', 'Correct-Horse-2026', false)
  })

  /**
   * The point of the whole arrangement: neither page may add a message of its
   * own about who the account belongs to. Both show the server's words and
   * nothing else.
   */
  it.each(['/login', '/portal/login'])(
    '%s shows the server’s refusal verbatim, adding nothing about the account',
    async (path) => {
      signIn.mockRejectedValue(
        new ApiError(401, 'INVALID_CREDENTIALS', 'Email or password is incorrect.'),
      )
      renderAt(path)

      await emailTab(path)
      await userEvent.type(screen.getByLabelText('Email'), 'parent@example.com')
      await userEvent.type(screen.getByLabelText('Password'), 'wrong')
      await userEvent.click(screen.getByRole('button', { name: /sign in/i }))

      const alert = await screen.findByRole('alert')
      expect(alert).toHaveTextContent('Email or password is incorrect.')
      // No "this is a parent account", no "wrong page", no hint of either.
      expect(alert.textContent).not.toMatch(/parent|staff|portal|wrong page|account type/i)
    },
  )
})

/**
 * The landing page's four cards open these same two pages with `?as=`.
 *
 * <p>It dresses the page -- heading, sub-heading, icon colour -- and must do
 * nothing else. A card that changed what was sent, or what came back, would
 * turn a cosmetic choice into a way of asking the server which kind of
 * account an address is.
 */
describe('A door opened from a landing card', () => {
  it.each([
    ['/login?as=principal', 'Principal sign-in'],
    ['/login?as=staff', 'Staff sign-in'],
    ['/portal/login?as=parent', 'Parent sign-in'],
    ['/portal/login?as=student', 'Student sign-in'],
  ])('%s is headed "%s" and offers a way back', (path, heading) => {
    renderAt(path)
    expect(screen.getByRole('heading', { name: heading })).toBeInTheDocument()
    expect(screen.getByRole('link', { name: /Back to all portals/ })).toHaveAttribute('href', '/')
  })

  it.each([
    ['/login?as=principal'],
    ['/login?as=staff'],
    ['/portal/login?as=parent'],
    ['/portal/login?as=student'],
  ])('%s sends exactly what an undressed door sends', async (path) => {
    signIn.mockResolvedValue(undefined)
    renderAt(path)

    await emailTab(path)
    await userEvent.type(screen.getByLabelText('Email'), 'someone@example.com')
    await userEvent.type(screen.getByLabelText('Password'), 'Correct-Horse-2026')
    await userEvent.click(screen.getByRole('button', { name: /sign in/i }))

    // Two arguments, the same two, whichever card was chosen. The key never
    // reaches the server.
    expect(signIn).toHaveBeenCalledWith('someone@example.com', 'Correct-Horse-2026', false)
  })

  it.each([
    ['a parent key on the staff door', '/login?as=parent', 'Welcome back'],
    ['a staff key on the family door', '/portal/login?as=staff', 'Parent & Student Portal'],
    ['a key that is not one', '/login?as=headmaster', 'Welcome back'],
  ])('%s is ignored: the page keeps its own words', (_case, path, heading) => {
    renderAt(path)
    expect(screen.getByRole('heading', { name: heading })).toBeInTheDocument()
    // Nothing to go back to, because nothing sent them here.
    expect(screen.queryByRole('link', { name: /Back to all portals/ })).not.toBeInTheDocument()
  })
})

/** The principal's and the staff's doors point to each other (owner, 2026-11-13). */
describe('Principal and staff doors', () => {
  it('the principal door links to the staff sign-in', () => {
    renderAt('/login?as=principal')
    expect(screen.getByRole('link', { name: 'Go to the staff sign-in' })).toHaveAttribute('href', '/login?as=staff')
    expect(screen.queryByRole('link', { name: 'Go to the principal sign-in' })).toBeNull()
  })

  it('the staff door links to the principal sign-in', () => {
    renderAt('/login?as=staff')
    expect(screen.getByRole('link', { name: 'Go to the principal sign-in' })).toHaveAttribute('href', '/login?as=principal')
    expect(screen.queryByRole('link', { name: 'Go to the staff sign-in' })).toBeNull()
  })

  it('the plain staff page shows neither', () => {
    renderAt('/login')
    expect(screen.queryByRole('link', { name: 'Go to the staff sign-in' })).toBeNull()
    expect(screen.queryByRole('link', { name: 'Go to the principal sign-in' })).toBeNull()
  })
})
