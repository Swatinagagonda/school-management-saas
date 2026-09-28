import { render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { createMemoryRouter, RouterProvider } from 'react-router-dom'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { ApiError } from '@/api/client'
import * as authApi from '@/api/endpoints/auth'
import { ForgotPasswordPage } from './ForgotPasswordPage'
import { LoginPage } from './LoginPage'
import { ResetPasswordPage } from './ResetPasswordPage'
import { TemporaryPasswordDialog } from './TemporaryPasswordDialog'

vi.mock('@/api/endpoints/auth', () => ({
  requestPasswordReset: vi.fn(),
  resetPasswordWithLink: vi.fn(),
}))

vi.mock('@/features/auth/AuthProvider', () => ({
  useAuth: () => ({ signIn: vi.fn(), user: null }),
}))

const api = vi.mocked(authApi)
const GENERIC = 'If that email belongs to an account, a link to reset the password is on its way.'

function renderAt(path: string, element: React.ReactNode) {
  const router = createMemoryRouter(
    [
      { path: path.split(/[?#]/)[0] ?? path, element },
      { path: '/login', element: <p>Sign-in page</p> },
      { path: '/forgot-password', element: <p>Forgot page</p> },
    ],
    { initialEntries: [path] },
  )
  render(<RouterProvider router={router} />)
  return router
}

beforeEach(() => {
  vi.clearAllMocks()
})

afterEach(() => {
  window.history.replaceState(null, '', '/')
})

describe('Sign-in page', () => {
  it('offers a way in without the password', () => {
    renderAt('/login', <LoginPage />)
    expect(screen.getByRole('link', { name: 'Forgot password?' })).toHaveAttribute('href', '/forgot-password')
  })
})

describe('Forgot password', () => {
  it("asks for a link and shows the server's neutral reply", async () => {
    api.requestPasswordReset.mockResolvedValue(GENERIC)
    renderAt('/forgot-password', <ForgotPasswordPage />)

    await userEvent.type(screen.getByLabelText('Email'), 'sara@home.test')
    await userEvent.click(screen.getByRole('button', { name: 'Send reset link' }))

    expect(await screen.findByRole('heading', { name: 'Check your email' })).toBeInTheDocument()
    expect(screen.getByText(GENERIC)).toBeInTheDocument()
    expect(screen.getByText('sara@home.test')).toBeInTheDocument()
    // The other way back in, for when no email arrives.
    expect(screen.getByText(/school office can reset your password/)).toBeInTheDocument()
    expect(api.requestPasswordReset).toHaveBeenCalledWith('sara@home.test')
  })

  it('checks the address before asking the server', async () => {
    renderAt('/forgot-password', <ForgotPasswordPage />)
    await userEvent.type(screen.getByLabelText('Email'), 'not-an-email')
    await userEvent.click(screen.getByRole('button', { name: 'Send reset link' }))
    expect(await screen.findByText('Enter a valid email address')).toBeInTheDocument()
    expect(api.requestPasswordReset).not.toHaveBeenCalled()
  })
})

describe('Choosing a new password from a link', () => {
  it('reads the token from the link, saves the password, and hides the token from the address bar', async () => {
    window.history.replaceState(null, '', '/reset-password#token=abc123')
    api.resetPasswordWithLink.mockResolvedValue()
    renderAt('/reset-password', <ResetPasswordPage />)

    await waitFor(() => expect(window.location.hash).toBe(''))
    await userEvent.type(screen.getByLabelText(/^New password/), 'BrandNewSecret4321')
    await userEvent.type(screen.getByLabelText(/^Confirm new password/), 'BrandNewSecret4321')
    await userEvent.click(screen.getByRole('button', { name: 'Save new password' }))

    expect(await screen.findByRole('heading', { name: 'Password changed' })).toBeInTheDocument()
    expect(api.resetPasswordWithLink).toHaveBeenCalledWith('abc123', 'BrandNewSecret4321')
  })

  it('explains a used or expired link and offers a new one', async () => {
    window.history.replaceState(null, '', '/reset-password#token=old')
    api.resetPasswordWithLink.mockRejectedValue(new ApiError(400, 'TOKEN_INVALID', 'This reset link is invalid'))
    renderAt('/reset-password', <ResetPasswordPage />)

    await userEvent.type(screen.getByLabelText(/^New password/), 'BrandNewSecret4321')
    await userEvent.type(screen.getByLabelText(/^Confirm new password/), 'BrandNewSecret4321')
    await userEvent.click(screen.getByRole('button', { name: 'Save new password' }))

    expect(await screen.findByRole('heading', { name: "This link can't be used" })).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Ask for a new link' })).toBeInTheDocument()
  })

  it('does not offer the form without a token', () => {
    renderAt('/reset-password', <ResetPasswordPage />)
    expect(screen.getByRole('heading', { name: "This link can't be used" })).toBeInTheDocument()
    expect(screen.queryByLabelText(/^New password/)).not.toBeInTheDocument()
  })

  it('checks length and confirmation first', async () => {
    window.history.replaceState(null, '', '/reset-password#token=abc123')
    renderAt('/reset-password', <ResetPasswordPage />)
    await userEvent.type(screen.getByLabelText(/^New password/), 'short')
    await userEvent.type(screen.getByLabelText(/^Confirm new password/), 'other')
    await userEvent.click(screen.getByRole('button', { name: 'Save new password' }))
    expect(await screen.findByText('Use at least 10 characters')).toBeInTheDocument()
    expect(screen.getByText('The two passwords do not match')).toBeInTheDocument()
    expect(api.resetPasswordWithLink).not.toHaveBeenCalled()
  })
})

describe("The school office's reset dialog", () => {
  it('sets a generated temporary password and shows it once to pass on', async () => {
    const onReset = vi.fn().mockResolvedValue(undefined)
    render(<TemporaryPasswordDialog name="Sara Rahman" onClose={() => {}} onReset={onReset} />)

    await userEvent.click(screen.getByRole('button', { name: 'Generate a password' }))
    const field = screen.getByLabelText(/^Temporary password/) as HTMLInputElement
    expect(field.value).toMatch(/^[A-Za-z2-9]{14}$/)
    const generated = field.value
    await userEvent.click(screen.getByRole('button', { name: 'Reset password' }))

    expect(await screen.findByRole('dialog', { name: 'Temporary password set' })).toBeInTheDocument()
    expect(screen.getByText(generated)).toBeInTheDocument()
    expect(onReset).toHaveBeenCalledWith(generated)
  })

  it("keeps the dialog open with the server's refusal", async () => {
    const onReset = vi.fn().mockRejectedValue(
      new ApiError(422, 'BUSINESS_RULE_VIOLATION', 'Use Change password to change your own password'),
    )
    render(<TemporaryPasswordDialog name="Probe Admin" onClose={() => {}} onReset={onReset} />)

    await userEvent.type(screen.getByLabelText(/^Temporary password/), 'OfficeTemp123456')
    await userEvent.click(screen.getByRole('button', { name: 'Reset password' }))

    expect(await screen.findByRole('alert')).toHaveTextContent('Use Change password to change your own password')
    expect(screen.getByRole('dialog', { name: 'Reset password for Probe Admin' })).toBeInTheDocument()
  })
})
