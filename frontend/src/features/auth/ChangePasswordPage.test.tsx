import { render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { createMemoryRouter, RouterProvider } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { ApiError } from '@/api/client'
import * as authApi from '@/api/endpoints/auth'
import { ChangePasswordPage } from './ChangePasswordPage'

const auth = vi.hoisted(() => ({
  signIn: vi.fn(),
  signOut: vi.fn(),
}))

vi.mock('@/features/auth/AuthProvider', () => ({
  useAuth: () => ({
    user: { email: 'parent@school.test', mustChangePassword: true },
    signIn: auth.signIn,
    signOut: auth.signOut,
  }),
}))

vi.mock('@/api/endpoints/auth', () => ({ changePassword: vi.fn() }))

const api = vi.mocked(authApi)

function renderPage() {
  const router = createMemoryRouter(
    [
      { path: '/change-password', element: <ChangePasswordPage /> },
      { path: '/', element: <p>Home</p> },
      { path: '/login', element: <p>Login</p> },
    ],
    { initialEntries: ['/change-password'] },
  )
  render(<RouterProvider router={router} />)
}

async function fill(current: string, next: string, confirm = next) {
  await userEvent.type(screen.getByLabelText(/^Current password/), current)
  await userEvent.type(screen.getByLabelText(/^New password/), next)
  await userEvent.type(screen.getByLabelText(/^Confirm new password/), confirm)
  await userEvent.click(screen.getByRole('button', { name: 'Save password' }))
}

beforeEach(() => {
  vi.clearAllMocks()
})

describe('ChangePasswordPage', () => {
  it('explains why a temporary password must be replaced', () => {
    renderPage()
    expect(screen.getByRole('heading', { name: 'Choose your own password' })).toBeInTheDocument()
  })

  it('stays plain: the artwork belongs to the doors in, not to a signed-in screen', () => {
    renderPage()
    expect(document.querySelector('[data-illustration]')).toBeNull()
  })

  it('changes the password, then signs back in with the new one', async () => {
    api.changePassword.mockResolvedValue()
    auth.signIn.mockResolvedValue(undefined)

    renderPage()
    await fill('Temporary12345', 'MyOwnSecret67890')

    await waitFor(() => expect(screen.getByText('Home')).toBeInTheDocument())
    expect(api.changePassword).toHaveBeenCalledWith('Temporary12345', 'MyOwnSecret67890')
    expect(auth.signIn).toHaveBeenCalledWith('parent@school.test', 'MyOwnSecret67890')
  })

  it("shows the server's refusal and stays put", async () => {
    api.changePassword.mockRejectedValue(new ApiError(401, 'INVALID_CREDENTIALS', 'Current password is incorrect'))

    renderPage()
    await fill('WrongPassword1', 'MyOwnSecret67890')

    expect(await screen.findByRole('alert')).toHaveTextContent('Current password is incorrect')
    expect(auth.signIn).not.toHaveBeenCalled()
  })

  it('checks length and confirmation before asking the server', async () => {
    renderPage()
    await fill('Temporary12345', 'short', 'different')

    expect(await screen.findByText('Use at least 10 characters')).toBeInTheDocument()
    expect(screen.getByText('The two passwords do not match')).toBeInTheDocument()
    expect(api.changePassword).not.toHaveBeenCalled()
  })
})
