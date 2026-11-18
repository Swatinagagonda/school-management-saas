import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import * as api from '@/api/endpoints/platform'
import { PlatformSchoolsPage } from './PlatformSchoolsPage'

vi.mock('@/api/endpoints/platform', () => ({ fetchPlatformSchools: vi.fn(), fetchEndingSoon: vi.fn() }))

const mocked = vi.mocked(api)

function renderPage() {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  return render(<QueryClientProvider client={client}><MemoryRouter><PlatformSchoolsPage /></MemoryRouter></QueryClientProvider>)
}

beforeEach(() => {
  vi.resetAllMocks()
  mocked.fetchEndingSoon.mockResolvedValue([])
  mocked.fetchPlatformSchools.mockResolvedValue({
    content: [{
      id: 'u7', schoolId: 'SCH007', name: 'Sunrise School', adminEmail: 'head@sunrise.in', planCode: 'FREE', planName: 'Free Forever',
      phase: 'TRIAL', trialEndsOn: '2026-11-20', paidUntil: null, daysLeft: 13, students: 120, lastLogin: null, test: false,
    }],
    page: 0, size: 20, totalElements: 1, totalPages: 1, first: true, last: true,
  })
})

describe('Super Admin, Schools', () => {
  it('hides test schools at first, and shows them when the box is unticked', async () => {
    const user = userEvent.setup()
    renderPage()
    expect((await screen.findAllByText('Sunrise School')).length).toBeGreaterThan(0)
    expect(mocked.fetchPlatformSchools).toHaveBeenLastCalledWith({ search: '', status: '', hideTest: true }, 0, 20)

    await user.click(screen.getByRole('checkbox', { name: 'Hide test schools' }))
    await waitFor(() => expect(mocked.fetchPlatformSchools).toHaveBeenLastCalledWith({ search: '', status: '', hideTest: false }, 0, 20))
  })

  it('searches by school ID and filters by status', async () => {
    const user = userEvent.setup()
    renderPage()
    await user.type(await screen.findByLabelText('Search schools'), 'SCH007')
    await user.selectOptions(screen.getByLabelText('Status'), 'EXPIRED')
    await waitFor(() => expect(mocked.fetchPlatformSchools).toHaveBeenLastCalledWith({ search: 'SCH007', status: 'EXPIRED', hideTest: true }, 0, 20))
  })
})
