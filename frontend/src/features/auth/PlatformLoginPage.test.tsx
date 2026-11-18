import { render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { createMemoryRouter, RouterProvider } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { ApiError } from '@/api/client'
import { PlatformLoginPage } from './PlatformLoginPage'

const signIn = vi.hoisted(() => vi.fn())

vi.mock('@/features/auth/AuthProvider', () => ({
  useAuth: () => ({ signIn, user: null }),
}))

function renderAt(path: string) {
  const router = createMemoryRouter(
    [
      { path: '/platform/sign-in', element: <PlatformLoginPage /> },
      { path: '/platform/schools', element: <p>Super Admin home</p> },
      { path: '/', element: <p>Main portal page</p> },
    ],
    { initialEntries: [path] },
  )
  render(<RouterProvider router={router} />)
}

beforeEach(() => {
  signIn.mockReset()
})

describe('Platform sign-in', () => {
  it('signs in at the platform door and goes straight to the Super Admin home', async () => {
    const user = userEvent.setup()
    signIn.mockResolvedValue(undefined)
    renderAt('/platform/sign-in')

    expect(screen.getByRole('heading', { name: 'Platform sign-in' })).toBeInTheDocument()
    await user.type(screen.getByLabelText('Email', { exact: true }), 'admin@localhost')
    await user.type(screen.getByLabelText('Password', { exact: true }), 'Correct-Horse-2026')
    await user.click(screen.getByRole('button', { name: 'Sign in' }))

    expect(signIn).toHaveBeenCalledWith('admin@localhost', 'Correct-Horse-2026', true)
    expect(await screen.findByText('Super Admin home')).toBeInTheDocument()
  })

  it('a school account is answered like a wrong password, and stays on the page', async () => {
    const user = userEvent.setup()
    signIn.mockRejectedValue(new ApiError(401, 'INVALID_CREDENTIALS', 'Invalid email or password.'))
    renderAt('/platform/sign-in')

    await user.type(screen.getByLabelText('Email', { exact: true }), 'admin@demo-valley.test')
    await user.type(screen.getByLabelText('Password', { exact: true }), 'Correct-Horse-2026')
    await user.click(screen.getByRole('button', { name: 'Sign in' }))

    expect(await screen.findByText(/Invalid email or password/)).toBeInTheDocument()
    await waitFor(() => expect(screen.queryByText('Super Admin home')).not.toBeInTheDocument())
  })
})
