import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen, waitFor } from '@testing-library/react'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import * as api from '@/api/endpoints/subscription'
import type { SchoolSubscription } from '@/api/types'
import { PlanBanner } from './PlanBanner'

const auth = vi.hoisted(() => ({ permissions: [] as string[] }))
vi.mock('@/features/auth/AuthProvider', () => ({
  useAuth: () => ({ user: { id: 'u1', platformUser: false }, can: (p: string) => auth.permissions.includes(p) }),
}))
vi.mock('@/api/endpoints/subscription', () => ({ fetchSubscription: vi.fn() }))

const mocked = vi.mocked(api)

const BASE: SchoolSubscription = {
  phase: 'ACTIVE', planName: 'Starter', endsOn: '2026-12-31', daysLeft: 54, readOnlyFrom: '2027-01-08', warn: false,
}

function renderBanner() {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  return render(<QueryClientProvider client={client}><PlanBanner /></QueryClientProvider>)
}

beforeEach(() => {
  vi.resetAllMocks()
  auth.permissions = []
})

describe('Plan banner', () => {
  it('read-only: everyone is told they can view and download but not change anything', async () => {
    mocked.fetchSubscription.mockResolvedValue({ ...BASE, phase: 'READ_ONLY', endsOn: '2026-10-01', daysLeft: -37 })
    renderBanner()
    expect(await screen.findByRole('status')).toHaveTextContent('Read-only.')
    expect(screen.getByRole('status')).toHaveTextContent('view and download everything, but not add or change anything')
  })

  it('ended but in its grace days: the person who runs the school sees the read-only date; others see nothing', async () => {
    mocked.fetchSubscription.mockResolvedValue({ ...BASE, phase: 'EXPIRED', endsOn: '2026-11-03', readOnlyFrom: '2026-11-11', daysLeft: -4, warn: true })
    auth.permissions = ['school:configure']
    const { unmount } = renderBanner()
    expect(await screen.findByRole('status')).toHaveTextContent(/after that the school becomes read-only/)
    unmount()

    auth.permissions = []
    renderBanner()
    await waitFor(() => expect(mocked.fetchSubscription).toHaveBeenCalledTimes(2))
    expect(screen.queryByRole('status')).not.toBeInTheDocument()
  })

  it('an active plan shows no banner', async () => {
    mocked.fetchSubscription.mockResolvedValue(BASE)
    renderBanner()
    await waitFor(() => expect(mocked.fetchSubscription).toHaveBeenCalled())
    expect(screen.queryByRole('status')).not.toBeInTheDocument()
  })
})
