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

beforeEach(() => vi.clearAllMocks())

/**
 * Two doors, one check.
 *
 * The pages are allowed to look and read differently; what they must never do
 * is behave differently, because a difference is what tells an attacker which
 * addresses exist and what kind of account they are.
 */
describe('Separate sign-in pages', () => {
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

    await userEvent.type(screen.getByLabelText('Email'), 'someone@example.com')
    await userEvent.type(screen.getByLabelText('Password'), 'Correct-Horse-2026')
    await userEvent.click(screen.getByRole('button', { name: button }))

    expect(signIn).toHaveBeenCalledWith('someone@example.com', 'Correct-Horse-2026')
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
