import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { createMemoryRouter, RouterProvider } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { DemoBar } from './DemoBar'

const auth = vi.hoisted(() => ({ user: null as null | { demoSchool?: boolean }, signOut: vi.fn() }))
vi.mock('@/features/auth/AuthProvider', () => ({ useAuth: () => auth }))

function renderBar() {
  const router = createMemoryRouter(
    [{ path: '/', element: <p>Main page</p> }, { path: '/dashboard', element: <DemoBar /> }],
    { initialEntries: ['/dashboard'] },
  )
  render(<RouterProvider router={router} />)
  return router
}

beforeEach(() => {
  vi.clearAllMocks()
  auth.signOut.mockResolvedValue(undefined)
})

describe('Demo bar (owner, 2026-11-09)', () => {
  it('shows nothing in a real school', () => {
    auth.user = { demoSchool: false }
    renderBar()
    expect(screen.queryByText(/Demo school/)).not.toBeInTheDocument()
  })

  it('says it is the demo school where nothing is saved, and leaves to the main page', async () => {
    auth.user = { demoSchool: true }
    const router = renderBar()
    expect(screen.getByRole('status')).toHaveTextContent('Demo school: look around, nothing is saved')
    await userEvent.click(screen.getByRole('button', { name: 'Leave demo' }))
    expect(auth.signOut).toHaveBeenCalled()
    expect(await screen.findByText('Main page')).toBeInTheDocument()
    expect(router.state.location.pathname).toBe('/')
  })
})
